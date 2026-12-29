import { useEffect, useRef, useState } from 'react';
import {
  bridge,
  type EpisodeItem,
  type StreamProbeResult,
  type StreamSource,
  type StreamSubtitle,
  type StremioSubtitleItem,
} from '../bridge/tauriBridge';
import type { PlayLaunchPayload } from '../screens/MediaDetailsScreen';
import { DEFAULT_STREMIO_ADDONS, usePreferencesStore } from '../state/usePreferencesStore';
import { useProfileStore } from '../state/useProfileStore';
import { useLibraryStore } from '../state/useLibraryStore';
import {
  deduplicateAndRankOptions,
  isRealImaxEdition,
  qualityPreferenceHeight,
  scheduleScrapersByTier,
  type EvaluatedStreamOption,
} from './streamEngine';
import { parseRegionPresetList } from './regionPresets';

const ANIME_SPECIALIST_IDS = new Set([
  'allanime', 'allwish', 'animekai', 'anizone', 'anikototv', 'anidb',
  'animepahe', 'animesalt', 'animedekho', 'animetsu', 'animeworld',
  'anime-sama', 'animezey', 'hianime', 'reanime', 'gogoanime', 'aniwave',
  'topcartoons', 'onlykdrama', 'animelok', 'toonhub',
]);

export function normalizeAddonBaseUrl(url: string): string {
  return url
    .trim()
    .replace(/\/manifest\.json\/?$/i, '')
    .replace(/\/+$/, '');
}

export function buildStremioSubtitleAddons(configuredUrls: string[]): string[] {
  const seen = new Set<string>();
  const result: string[] = [];
  for (const raw of configuredUrls) {
    const normalized = normalizeAddonBaseUrl(raw);
    if (!normalized) continue;
    const key = normalized.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    result.push(normalized);
  }
  return result;
}

export function extractNumericTmdbId(mediaId: string, tmdbId?: number | null): number | null {
  if (typeof tmdbId === 'number' && Number.isInteger(tmdbId) && tmdbId > 0) {
    return tmdbId;
  }
  const clean = (mediaId ?? '').trim();
  const match = clean.match(/^(?:tmdb:)?(\d+)$/i);
  if (!match) return null;
  const parsed = Number(match[1]);
  return Number.isInteger(parsed) && parsed > 0 ? parsed : null;
}

export function normalizeEpisodeLabel(label?: string | null): string | undefined {
  if (!label) return undefined;
  const trimmed = label.trim();
  if (!trimmed) return undefined;
  const m = trimmed.match(/^s(\d+)\s*e(\d+)$/i);
  if (m) {
    return `S${Number(m[1])}E${Number(m[2])}`;
  }
  return trimmed.toUpperCase();
}

export function selectNextProbeBatch<T extends { stream: { isTorrent?: boolean; url: string } }>(
  ranked: T[],
  probedUrls: Set<string>,
  maxTotalProbes = 8,
  batchSize = 4
): T[] {
  const remaining = Math.max(0, maxTotalProbes - probedUrls.size);
  if (remaining === 0) return [];
  return ranked
    .filter((o) => !o.stream.isTorrent && o.stream.url.startsWith('http') && !probedUrls.has(o.stream.url))
    .slice(0, remaining)
    .slice(0, batchSize);
}

export interface TryStartMutex {
  run: (force: boolean, task: (effectiveForce: boolean) => Promise<void>) => Promise<void>;
}

export function createTryStartMutex(): TryStartMutex {
  let activePromise: Promise<void> | null = null;
  let pending = false;
  let pendingForce = false;

  const run = (force: boolean, task: (effectiveForce: boolean) => Promise<void>): Promise<void> => {
    if (activePromise) {
      pending = true;
      if (force) pendingForce = true;
      return activePromise;
    }

    let nextForce = force;
    activePromise = (async () => {
      try {
        do {
          pending = false;
          pendingForce = false;
          await task(nextForce);
          nextForce = pendingForce;
        } while (pending);
      } finally {
        activePromise = null;
        pending = false;
        pendingForce = false;
      }
    })();

    return activePromise;
  };

  return { run };
}

export interface AutoResolvedSource {
  url: string;
  headers: Record<string, string>;
  serverName: string;
  resolutionLabel: string;
  isOffline: boolean;
  isImax: boolean;
  isP2p: boolean;
  torrentId?: number;
  startPositionSec?: number;
  optionId?: string;
  subtitles?: StreamSubtitle[];
}

export interface AutoResolveState {
  isSearchingStreams: boolean;
  progress: { done: number; total: number } | null;
  evaluatedOptions: EvaluatedStreamOption[];
  episodes: EpisodeItem[];
  stremioSubtitles: StremioSubtitleItem[];
  resolvedMeta: {
    imdbId?: string | null;
    year?: number | null;
    genres: string[];
    seasonCount?: number;
  };
  noProvidersInstalled: boolean;
  error: string | null;
}

export function useAutoStreamResolver({
  payload,
  episodeKey,
  onStartStream,
  onHotUpgrade,
}: {
  payload: PlayLaunchPayload;
  episodeKey: string;
  onStartStream: (src: AutoResolvedSource) => void;
  onHotUpgrade: (src: AutoResolvedSource) => void;
}) {
  const {
    stremioAddonUrls,
    defaultQuality,
    contentRegionPresets,
    contentRegionPreset,
    preferredAudioLanguage,
    preferImax,
    debridEnabled,
    activeDebridProvider,
    debridApiKey,
    p2pEnabled,
    customTmdbApiKey,
    customFreekzToken,
  } = usePreferencesStore();
  const { activeProfileId } = useProfileStore();
  const { continueWatching } = useLibraryStore();

  const [state, setState] = useState<AutoResolveState>({
    isSearchingStreams: Boolean(payload.autoResolve),
    progress: null,
    evaluatedOptions: [],
    episodes: payload.episodes ?? [],
    stremioSubtitles: [],
    resolvedMeta: {
      imdbId: payload.imdbId,
      year: payload.year,
      genres: payload.genres ?? [],
      seasonCount: payload.seasonCount,
    },
    noProvidersInstalled: false,
    error: null,
  });

  const failedIdsRef = useRef<Set<string>>(new Set());
  const onStartRef = useRef(onStartStream);
  const onUpgradeRef = useRef(onHotUpgrade);
  onStartRef.current = onStartStream;
  onUpgradeRef.current = onHotUpgrade;

  const markFailedOption = (optId: string) => {
    failedIdsRef.current.add(optId);
  };

  useEffect(() => {
    let cancelled = false;
    let timedOut = false;
    let raceTimer: number | null = null;
    let watchdogTimer: number | null = null;
    let rerankTimer: number | null = null;
    const clearTimers = () => {
      if (raceTimer !== null) {
        window.clearTimeout(raceTimer);
        raceTimer = null;
      }
      if (watchdogTimer !== null) {
        window.clearTimeout(watchdogTimer);
        watchdogTimer = null;
      }
      if (rerankTimer !== null) {
        window.clearTimeout(rerankTimer);
        rerankTimer = null;
      }
    };

    failedIdsRef.current.clear();

    const activePresets = parseRegionPresetList(contentRegionPresets, contentRegionPreset);
    const preferredHeight = qualityPreferenceHeight(defaultQuality);
    const hasDebrid = debridEnabled && debridApiKey.trim().length > 0;
    const numericId = extractNumericTmdbId(payload.mediaId, payload.tmdbId);

    const buildStremioId = (resolvedImdbId: string | null | undefined) => {
      if (resolvedImdbId) {
        return payload.seasonNumber != null && payload.episodeNumber != null
          ? `${resolvedImdbId}:${payload.seasonNumber}:${payload.episodeNumber}`
          : resolvedImdbId;
      }
      return numericId != null ? `tmdb:${numericId}` : payload.mediaId;
    };

    const fetchStremioSubtitlesAsync = (stremioIdForSubs: string) => {
      const stremioSubType = payload.mediaType === 'TV_SERIES' ? 'series' : 'movie';
      const stremioSubAddons = buildStremioSubtitleAddons(stremioAddonUrls);
      if (stremioSubAddons.length === 0) return;
      void Promise.allSettled(
        stremioSubAddons.map((u) => bridge.catalogs.getStremioSubtitles(u, stremioSubType, stremioIdForSubs))
      ).then((results) => {
        if (cancelled) return;
        const collected: StremioSubtitleItem[] = [];
        const seenUrls = new Set<string>();
        for (const res of results) {
          if (res.status !== 'fulfilled') continue;
          for (const item of res.value) {
            if (!item.url || seenUrls.has(item.url)) continue;
            seenUrls.add(item.url);
            collected.push(item);
          }
        }
        if (collected.length > 0) {
          setState((prev) => ({ ...prev, stremioSubtitles: collected }));
        }
      });
    };

    // 1. If manual/non-auto source provided directly, seed candidates and run right away
    if (!payload.autoResolve && payload.url) {
      const initialRanked = deduplicateAndRankOptions(payload.candidates, {
        hints: {
          titles: [payload.title],
          year: payload.year,
          mediaType: payload.mediaType,
          season: payload.seasonNumber,
          episode: payload.episodeNumber,
        },
        hasDebrid,
        preferredHeight,
        activePresetIds: activePresets,
        manualAudioLang: preferredAudioLanguage || undefined,
        preferImax,
      });
      setState({
        isSearchingStreams: false,
        progress: null,
        evaluatedOptions: initialRanked,
        episodes: payload.episodes ?? [],
        stremioSubtitles: [],
        resolvedMeta: {
          imdbId: payload.imdbId,
          year: payload.year,
          genres: payload.genres ?? [],
          seasonCount: payload.seasonCount,
        },
        noProvidersInstalled: false,
        error: null,
      });
      onStartRef.current({
        url: payload.url,
        headers: payload.headers,
        serverName: payload.serverName ?? payload.candidates[0]?.name ?? 'EIGHT Stream',
        resolutionLabel: payload.resolutionLabel ?? payload.candidates[0]?.quality ?? 'Auto',
        isOffline: Boolean(payload.isOffline),
        isImax: Boolean(payload.isImax || isRealImaxEdition(payload.candidates[0]?.title ?? '')),
        isP2p: payload.url.includes('/torrent/'),
        startPositionSec: payload.startPositionSec,
        subtitles: payload.candidates[0]?.subtitles ?? [],
      });
      fetchStremioSubtitlesAsync(buildStremioId(payload.imdbId));
      return () => {
        cancelled = true;
      };
    }

    const resolvePlayableUrl = async (
      opt: EvaluatedStreamOption,
      isStale: () => boolean
    ): Promise<AutoResolvedSource | null> => {
      let finalUrl = (opt.stream.url ?? '').trim();
      let isP2p = false;
      let torrentId: number | undefined;
      const isTorrent =
        opt.stream.isTorrent ||
        finalUrl.startsWith('magnet:') ||
        (!finalUrl.startsWith('http') && Boolean(opt.stream.infoHash));

      if (isTorrent) {
        const magnet =
          opt.stream.infoHash && !finalUrl.startsWith('magnet:')
            ? `magnet:?xt=urn:btih:${opt.stream.infoHash}`
            : finalUrl;
        if (hasDebrid) {
          try {
            const res = await bridge.debrid.resolveStream(activeDebridProvider, debridApiKey, magnet, {
              season: payload.seasonNumber,
              episode: payload.episodeNumber,
              fileIdx: opt.stream.fileIdx ?? undefined,
            });
            if (cancelled || isStale()) return null;
            finalUrl = res.url;
          } catch {
            if (!p2pEnabled) return null;
          }
        }
        if (finalUrl.startsWith('magnet:') || (!finalUrl.startsWith('http') && opt.stream.infoHash)) {
          if (!p2pEnabled) return null;
          try {
            const handle = await bridge.p2p.startStream(magnet, {
              season: payload.seasonNumber,
              episode: payload.episodeNumber,
              fileIdx: opt.stream.fileIdx ?? undefined,
            });
            if (cancelled || isStale()) {
              void bridge.p2p.stopStream(handle.torrentId);
              return null;
            }
            finalUrl = handle.localStreamUrl;
            isP2p = true;
            torrentId = handle.torrentId;
          } catch {
            return null;
          }
        }
      }

      if (!finalUrl) return null;

      const hist = continueWatching.find(
        (h) =>
          h.mediaId === payload.mediaId &&
          h.profileId === activeProfileId &&
          (h.seasonNumber ?? null) === (payload.seasonNumber ?? null) &&
          (h.episodeNumber ?? null) === (payload.episodeNumber ?? null)
      );
      const startSec =
        payload.startPositionSec ??
        (hist && !hist.isCompleted && hist.currentPositionMs > 5000
          ? Math.round(hist.currentPositionMs / 1000)
          : undefined);

      return {
        url: finalUrl,
        headers: opt.stream.headers,
        serverName: opt.stream.name,
        resolutionLabel: opt.resolutionLabel,
        isOffline: false,
        isImax: opt.isImax,
        isP2p,
        torrentId,
        startPositionSec: startSec,
        optionId: opt.id,
        subtitles: opt.stream.subtitles ?? [],
      };
    };

    const run = async () => {
      let playbackStarted = false;
      const tryStartMutex = createTryStartMutex();
      let tryStartBestRef: ((force?: boolean) => Promise<void>) | null = null;

      const targetSeason = payload.seasonNumber ?? 1;
      const payloadEpisodes = payload.episodes ?? [];
      const targetSeasonEpisodes =
        payload.mediaType === 'TV_SERIES'
          ? payloadEpisodes.filter((ep) => ep.seasonNumber === targetSeason)
          : payloadEpisodes;

      setState((prev) => ({
        ...prev,
        isSearchingStreams: true,
        episodes:
          payload.mediaType !== 'TV_SERIES' || targetSeasonEpisodes.length > 0
            ? targetSeasonEpisodes
            : prev.episodes,
        error: null,
        noProvidersInstalled: false,
      }));

      // Watchdog at 15s ensures search never hangs indefinitely
      watchdogTimer = window.setTimeout(() => {
        if (cancelled) return;
        timedOut = true;
        void bridge.plugins.cancelAll();
        if (!playbackStarted && tryStartBestRef) {
          void tryStartBestRef(true).finally(() => {
            if (cancelled) return;
            setState((prev) => ({
              ...prev,
              isSearchingStreams: false,
              error: !playbackStarted ? 'No playable streams found for this title right now.' : null,
            }));
          });
        } else {
          setState((prev) => ({
            ...prev,
            isSearchingStreams: false,
            error: !playbackStarted ? 'No playable streams found for this title right now.' : null,
          }));
        }
      }, 15_000);

      // 1. Offline-first check matching Android PlayerViewModel
      try {
        const downloads = await bridge.downloads.list(activeProfileId);
        if (cancelled || timedOut) return;
        const epTag =
          payload.seasonNumber != null && payload.episodeNumber != null
            ? `S${payload.seasonNumber}E${payload.episodeNumber}`
            : undefined;
        const offlineHit = downloads.find(
          (d) =>
            d.status === 'COMPLETED' &&
            d.mediaId === payload.mediaId &&
            normalizeEpisodeLabel(d.episodeLabel) === normalizeEpisodeLabel(epTag)
        );
        if (offlineHit?.localPath) {
          clearTimers();
          setState((prev) => ({ ...prev, isSearchingStreams: false }));
          onStartRef.current({
            url: offlineHit.localPath,
            headers: {},
            serverName: 'Offline Storage',
            resolutionLabel: 'Local',
            isOffline: true,
            isImax: false,
            isP2p: false,
            startPositionSec: payload.startPositionSec,
          });
          fetchStremioSubtitlesAsync(buildStremioId(payload.imdbId));
          return;
        }
      } catch {
        // ignore offline check failure
      }

      // 2. Check providers
      let installed: Awaited<ReturnType<typeof bridge.plugins.list>>;
      try {
        installed = await bridge.plugins.list();
      } catch (err) {
        if (cancelled || timedOut) return;
        clearTimers();
        setState((prev) => ({
          ...prev,
          isSearchingStreams: false,
          error: err instanceof Error ? err.message : 'Failed to load stream providers.',
        }));
        return;
      }
      if (cancelled || timedOut) return;
      const enabledCustomAddons = stremioAddonUrls.filter((u) => !DEFAULT_STREMIO_ADDONS.includes(u));
      if (!installed.some((p) => p.enabled) && enabledCustomAddons.length === 0) {
        clearTimers();
        setState((prev) => ({
          ...prev,
          isSearchingStreams: false,
          noProvidersInstalled: true,
          error: 'No stream providers installed. Install a plugin repository or Stremio addon in Settings -> Plugins.',
        }));
        return;
      }

      // 3. Hydrate TMDB metadata & episodes if missing or switching to another season
      let imdbId = payload.imdbId ?? null;
      let year = payload.year ?? null;
      let genres = payload.genres ?? [];
      let seasonCount = payload.seasonCount ?? 1;
      let loadedEpisodes = targetSeasonEpisodes.length > 0 ? targetSeasonEpisodes : payloadEpisodes;
      const needDetails = !imdbId || genres.length === 0;
      const needEpisodes =
        payload.mediaType === 'TV_SERIES' &&
        targetSeasonEpisodes.length === 0;

      if (numericId != null && (needDetails || needEpisodes)) {
        try {
          const [det, eps] = await Promise.all([
            needDetails
              ? bridge.catalogs.getDetails(numericId, payload.mediaType, customTmdbApiKey || undefined)
              : Promise.resolve(null),
            needEpisodes
              ? bridge.catalogs.getEpisodes(numericId, targetSeason, customTmdbApiKey || undefined)
              : Promise.resolve(loadedEpisodes),
          ]);
          if (cancelled || timedOut) return;
          if (det) {
            imdbId = det.item.imdbId ?? imdbId;
            year = det.item.year ?? year;
            genres = det.item.genres.length > 0 ? det.item.genres : genres;
            seasonCount = det.seasonCount || seasonCount;
          }
          if (eps.length > 0) loadedEpisodes = eps;
          setState((prev) => ({
            ...prev,
            episodes: loadedEpisodes,
            resolvedMeta: { imdbId, year, genres, seasonCount },
          }));
        } catch {
          // continue with partial metadata
        }
      }

      // 4. Build 3-tier tasks
      const { tier0, tier1, tier2 } = scheduleScrapersByTier(
        installed,
        payload.mediaType,
        genres,
        activePresets,
        ANIME_SPECIALIST_IDS
      );

      const tmdbStr = numericId != null ? String(numericId) : '';
      const stremioId = buildStremioId(imdbId);

      const extraArgsJson = JSON.stringify({
        tmdbId: tmdbStr,
        id: tmdbStr,
        imdbId,
        title: payload.title,
        year,
        mediaType: payload.mediaType === 'TV_SERIES' ? 'tv' : 'movie',
        season: payload.seasonNumber ?? null,
        episode: payload.episodeNumber ?? null,
        seasonCount,
      });

      const makeScraperTask = (p: (typeof installed)[number]) => async () =>
        bridge.plugins.executeStreams({
          scraperId: p.id,
          tmdbId: tmdbStr,
          mediaType: payload.mediaType === 'TV_SERIES' ? 'tv' : 'movie',
          season: payload.seasonNumber,
          episode: payload.episodeNumber,
          tmdbApiKey: customTmdbApiKey || undefined,
          freekzToken: customFreekzToken || undefined,
          extraArgsJson,
        });

      const tier0Tasks: Array<() => Promise<StreamSource[]>> = [
        ...stremioAddonUrls.map((u) => () =>
          bridge.catalogs.getStremioStreams(u, payload.mediaType === 'TV_SERIES' ? 'series' : 'movie', stremioId)
        ),
        ...tier0.map(makeScraperTask),
      ];
      const tier1Tasks = tier1.map(makeScraperTask);
      const tier2Tasks = tier2.map(makeScraperTask);

      const total = tier0Tasks.length + tier1Tasks.length + tier2Tasks.length;
      let done = 0;
      const rawPool: StreamSource[] = [...payload.candidates];
      const probeCache = new Map<string, StreamProbeResult>();
      const probedUrls = new Set<string>();
      const hints = {
        titles: [payload.title],
        year,
        mediaType: payload.mediaType,
        season: payload.seasonNumber,
        episode: payload.episodeNumber,
      };

      let startedOption: EvaluatedStreamOption | null = null;
      let startedAtMs = 0;
      let hotUpgraded = false;
      let lastRerankMs = 0;
      const searchStartMs = Date.now();

      const rerank = () =>
        deduplicateAndRankOptions(rawPool, {
          hints,
          hasDebrid,
          preferredHeight,
          activePresetIds: activePresets,
          manualAudioLang: preferredAudioLanguage || undefined,
          preferImax,
          probes: probeCache,
          failedIds: failedIdsRef.current,
        });

      const tryStartBestInner = async (force: boolean) => {
        if (cancelled) return;
        let ranked = rerank();
        setState((prev) => ({ ...prev, evaluatedOptions: ranked }));
        if (ranked.length === 0) return;

        // Probe top 8 HTTP candidates incrementally
        const toProbe = selectNextProbeBatch(ranked, probedUrls, 8, 4);
        let probeUpdated = false;
        if (toProbe.length > 0) {
          await Promise.all(
            toProbe.map(async (o) => {
              probedUrls.add(o.stream.url);
              try {
                const pr = await bridge.net.probeStream(o.stream.url, o.stream.headers);
                probeCache.set(o.stream.url, pr);
                probeUpdated = true;
              } catch {
                // ignore individual probe failure
              }
            })
          );
          if (cancelled) return;
          if (probeUpdated) {
            ranked = rerank();
            setState((prev) => ({ ...prev, evaluatedOptions: ranked }));
          }
        }

        const playablePool = ranked.filter((o) => (o.finalScore ?? -999) > -500);
        const top = playablePool[0];
        if (!top) return;

        if (!playbackStarted) {
          const elapsed = Date.now() - searchStartMs;
          const isPrime =
            (top.healthCategory === 'EXCELLENT' || top.isCachedDebrid) &&
            top.matchScore >= 0.70 &&
            top.resolutionLabel !== '480p';
          if (force || isPrime || elapsed >= 1400 || (elapsed >= 650 && top.isDirect)) {
            for (const cand of playablePool.slice(0, 5)) {
              const resolved = await resolvePlayableUrl(cand, () => cancelled || playbackStarted);
              if (cancelled || playbackStarted) {
                if (resolved?.isP2p && resolved.torrentId != null) {
                  void bridge.p2p.stopStream(resolved.torrentId);
                }
                return;
              }
              if (resolved) {
                playbackStarted = true;
                startedOption = cand;
                startedAtMs = Date.now();
                onStartRef.current(resolved);
                return;
              }
              failedIdsRef.current.add(cand.id);
            }
          }
        } else if (!hotUpgraded && startedOption && Date.now() - startedAtMs <= 8000) {
          const curScore = startedOption.finalScore ?? 0;
          const newScore = top.finalScore ?? 0;
          const upgrade =
            (top.id !== startedOption.id && newScore >= curScore + 60 && top.matchScore >= 0.75) ||
            (startedOption.height > 0 && startedOption.height <= 480 && top.height >= 720 && newScore >= curScore + 35);
          if (upgrade) {
            const resolved = await resolvePlayableUrl(top, () => cancelled || hotUpgraded);
            if (cancelled || hotUpgraded) {
              if (resolved?.isP2p && resolved.torrentId != null) {
                void bridge.p2p.stopStream(resolved.torrentId);
              }
              return;
            }
            if (resolved) {
              hotUpgraded = true;
              startedOption = top;
              onUpgradeRef.current(resolved);
            }
          }
        }
      };

      const tryStartBest = (force = false) => tryStartMutex.run(force, tryStartBestInner);
      tryStartBestRef = tryStartBest;

      fetchStremioSubtitlesAsync(stremioId);

      const scheduleCoalescedRerank = () => {
        if (cancelled || timedOut) return;
        const now = Date.now();
        if (!playbackStarted || now - lastRerankMs >= 350) {
          if (rerankTimer !== null) {
            window.clearTimeout(rerankTimer);
            rerankTimer = null;
          }
          lastRerankMs = now;
          return tryStartBest(false);
        }
        if (rerankTimer === null) {
          const waitMs = Math.max(0, 350 - (now - lastRerankMs));
          rerankTimer = window.setTimeout(() => {
            rerankTimer = null;
            if (!cancelled && !timedOut) {
              lastRerankMs = Date.now();
              void tryStartBest(false);
            }
          }, waitMs);
        }
        return undefined;
      };

      const runQueue = async (taskList: Array<() => Promise<StreamSource[]>>, delayMs: number) => {
        if (delayMs > 0) {
          await new Promise((r) => setTimeout(r, delayMs));
        }
        if (cancelled || timedOut || taskList.length === 0) return;
        let cursor = 0;
        const worker = async () => {
          while (cursor < taskList.length && !cancelled && !timedOut) {
            const idx = cursor++;
            try {
              const found = await taskList[idx]();
              if (cancelled || timedOut) return;
              if (found.length > 0) {
                rawPool.push(...found);
                await scheduleCoalescedRerank();
              }
            } catch {
              // ignore individual scraper failure
            } finally {
              done += 1;
              if (!cancelled && !timedOut && (done === total || done % 2 === 0 || !playbackStarted)) {
                setState((prev) => ({ ...prev, progress: { done, total } }));
              }
            }
          }
        };
        await Promise.all(Array.from({ length: Math.min(6, taskList.length) }, () => worker()));
      };

      // Speed race fallback timer at 1500ms (cleared in cleanup alongside 15s watchdog)
      raceTimer = window.setTimeout(() => {
        raceTimer = null;
        if (!playbackStarted && !cancelled && !timedOut) {
          void tryStartBest(true);
        }
      }, 1500);

      await Promise.all([
        runQueue(tier0Tasks, 0),
        runQueue(tier1Tasks, tier0Tasks.length > 0 ? 120 : 0),
        runQueue(tier2Tasks, tier0Tasks.length + tier1Tasks.length > 0 ? 450 : 0),
      ]);

      const hadPendingRerank = rerankTimer !== null;
      clearTimers();
      if (cancelled || timedOut) return;

      if (!playbackStarted) {
        await tryStartBest(true);
      } else if (hadPendingRerank && !hotUpgraded && Date.now() - startedAtMs <= 8000) {
        await tryStartBest(false);
      } else {
        const finalRanked = rerank();
        setState((prev) => ({ ...prev, evaluatedOptions: finalRanked, progress: { done, total } }));
      }
      if (!cancelled && !timedOut) {
        setState((prev) => ({
          ...prev,
          progress: { done, total },
          isSearchingStreams: false,
          error: !playbackStarted ? 'No playable streams found for this title right now.' : null,
        }));
      }
    };

    void run();

    return () => {
      cancelled = true;
      clearTimers();
      void bridge.plugins.cancelAll();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [episodeKey]);

  return { ...state, markFailedOption };
}
