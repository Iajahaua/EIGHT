import { useEffect, useMemo, useRef, useState } from 'react';
import {
  bridge,
  buildHistoryId,
  type EpisodeItem,
  type MediaDetails,
  type MediaItem,
  type PluginScraper,
  type StreamSource,
  type WatchlistEntry,
} from '../bridge/tauriBridge';

const ANIME_SPECIALIST_IDS = new Set([
  'allanime', 'allwish', 'animekai', 'anizone', 'anikototv', 'anidb',
  'animepahe', 'animesalt', 'animedekho', 'animetsu', 'animeworld',
  'anime-sama', 'animezey', 'hianime', 'reanime', 'gogoanime', 'aniwave',
  'topcartoons', 'onlykdrama', 'animelok', 'toonhub',
]);

function isAnimeSpecialist(p: PluginScraper): boolean {
  const repoLower = p.repositoryUrl.toLowerCase();
  if (repoLower.includes('thearcreactorguy/plugins')) return false;
  const types = p.supportedTypes.map((t) => t.toLowerCase().trim());
  if (types.length > 0 && types.every((t) => t === 'anime')) return true;
  const cleanId = p.id.split(':').pop()?.toLowerCase().trim() ?? '';
  const cleanName = p.name.toLowerCase().trim();
  return (
    ANIME_SPECIALIST_IDS.has(cleanId) ||
    cleanId.includes('anime') ||
    cleanId.includes('cartoon') ||
    cleanName.includes('anime') ||
    cleanName.includes('cartoon')
  );
}

function scraperSupportsType(p: PluginScraper, mediaType: string): boolean {
  if (!p.supportedTypes || p.supportedTypes.length === 0) return true;
  const target = mediaType === 'TV_SERIES' ? 'tv' : 'movie';
  return p.supportedTypes.some((t) => {
    const n = t.toLowerCase().trim();
    return n === target || n === 'all' || (target === 'tv' && (n === 'series' || n === 'show')) || n === 'anime';
  });
}

function dedupeStreams(list: StreamSource[]): StreamSource[] {
  const seen = new Set<string>();
  const out: StreamSource[] = [];
  for (const s of list) {
    const key = `${s.url}|${s.infoHash ?? ''}`;
    if (seen.has(key)) continue;
    seen.add(key);
    out.push(s);
  }
  return out;
}
import { DEFAULT_STREMIO_ADDONS, usePreferencesStore } from '../state/usePreferencesStore';
import { useLibraryStore } from '../state/useLibraryStore';
import { useProfileStore } from '../state/useProfileStore';
import {
  deduplicateAndRankOptions,
  qualityPreferenceHeight,
  resolveDetailsPlaybackTarget,
} from '../streams/streamEngine';
import { parseRegionPresetList } from '../streams/regionPresets';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';
import {
  AsymmetricAmbientGlow,
  ByngeModal,
  GlassSurface,
  PosterCard,
  PrimaryButton,
  ProgressBarThin,
  SecondaryButton,
  SectionHeader,
} from '../components/GlassPrimitives';
import { StreamsFinderSheet } from '../components/StreamsFinderSheet';
import { TrailerModal } from '../components/TrailerModal';
import { AmbientBackdropPlayer } from '../components/AmbientBackdropPlayer';
import { MultiEpisodeDownloadModal } from '../components/MultiEpisodeDownloadModal';
import { AddToPlaylistModal } from '../components/AddToPlaylistModal';
import { ArrowLeft, Bookmark, Calendar, Check, Download, Film, Layers, ListPlus, Play, Star } from '../components/ByngeIcons';

export interface PlayLaunchPayload {
  url: string;
  autoResolve?: boolean;
  title: string;
  subtitleLabel?: string;
  mediaId: string;
  tmdbId?: number | null;
  imdbId?: string | null;
  year?: number | null;
  genres?: string[];
  mediaType: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  seasonNumber?: number;
  episodeNumber?: number;
  episodeTitle?: string;
  seasonCount?: number;
  episodes?: EpisodeItem[];
  startPositionSec?: number;
  headers: Record<string, string>;
  candidates: StreamSource[];
  isOffline?: boolean;
  serverName?: string;
  resolutionLabel?: string;
  isImax?: boolean;
  torrentId?: number | null;
}

export function MediaDetailsScreen({
  item,
  onBack,
  onOpenDetails,
  onPlay,
  onOpenPlugins,
}: {
  item: MediaItem;
  onBack: () => void;
  onOpenDetails: (next: MediaItem) => void;
  onPlay: (payload: PlayLaunchPayload) => void;
  onOpenPlugins?: () => void;
}) {
  const {
    cardScaleMode,
    sectionLabelStyle,
    customTmdbApiKey,
    customFreekzToken,
    stremioAddonUrls,
    defaultQuality,
    contentRegionPreset,
    contentRegionPresets,
    preferredAudioLanguage,
    preferImax,
    debridEnabled,
    activeDebridProvider,
    debridApiKey,
    downloadDir,
    updatePref,
  } = usePreferencesStore();
  const { activeProfileId } = useProfileStore();
  const {
    watchlist,
    continueWatching,
    reminders,
    upsertWatchlistLocal,
    removeWatchlistLocal,
    upsertHistoryLocal,
    toggleReminderLocal,
  } = useLibraryStore();

  const [details, setDetails] = useState<MediaDetails | null>(null);
  const [selectedSeason, setSelectedSeason] = useState<number>(1);
  const [episodes, setEpisodes] = useState<EpisodeItem[]>([]);
  const [activeDetailsTab, setActiveDetailsTab] = useState<'episodes' | 'trailers' | 'similar' | 'details'>(
    item.mediaType === 'TV_SERIES' ? 'episodes' : 'similar'
  );
  const [streamsOpen, setStreamsOpen] = useState(false);
  const [streamsLoading, setStreamsLoading] = useState(false);
  const [streams, setStreams] = useState<StreamSource[]>([]);
  const [streamProgress, setStreamProgress] = useState<{ done: number; total: number } | null>(null);
  const [trailerOpen, setTrailerOpen] = useState(false);
  const [batchDlOpen, setBatchDlOpen] = useState(false);
  const [playlistModalOpen, setPlaylistModalOpen] = useState(false);
  const [watchlistMenuOpen, setWatchlistMenuOpen] = useState(false);
  const [p2pPromptStream, setP2pPromptStream] = useState<StreamSource | null>(null);
  const [noProvidersModal, setNoProvidersModal] = useState(false);
  const [activeEpisode, setActiveEpisode] = useState<EpisodeItem | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [downloadNotice, setDownloadNotice] = useState<string | null>(null);
  const searchRunIdRef = useRef(0);
  const aliveRef = useRef(true);
  const watchlistMenuRef = useRef<HTMLDivElement>(null);

  const numericId = extractNumericTmdbId(item.id, item.tmdbId);

  useEffect(() => {
    aliveRef.current = true;
    setDetails(null);
    setEpisodes([]);
    setSelectedSeason(1);
    setActiveDetailsTab(item.mediaType === 'TV_SERIES' ? 'episodes' : 'similar');
    setStreamsOpen(false);
    setStreamsLoading(false);
    setStreams([]);
    setStreamProgress(null);
    setTrailerOpen(false);
    setBatchDlOpen(false);
    setPlaylistModalOpen(false);
    setWatchlistMenuOpen(false);
    setP2pPromptStream(null);
    setNoProvidersModal(false);
    setActiveEpisode(null);
    setStatusError(null);
    setDownloadNotice(null);
    searchRunIdRef.current += 1;
    void bridge.plugins.cancelAll();
    return () => {
      aliveRef.current = false;
    };
  }, [item.id]);

  useEffect(() => {
    if (!watchlistMenuOpen) return;
    const onDown = (e: MouseEvent) => {
      if (watchlistMenuRef.current && !watchlistMenuRef.current.contains(e.target as Node)) {
        setWatchlistMenuOpen(false);
      }
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setWatchlistMenuOpen(false);
    };
    window.addEventListener('mousedown', onDown);
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('mousedown', onDown);
      window.removeEventListener('keydown', onKey);
    };
  }, [watchlistMenuOpen]);

  useEffect(() => {
    let alive = true;
    if (numericId == null) return;
    bridge.catalogs
      .getDetails(numericId, item.mediaType, customTmdbApiKey || undefined)
      .then((res) => {
        if (!alive) return;
        setDetails(res);
        if (res.seasons.length > 0) setSelectedSeason(res.seasons[0]);
      })
      .catch(() => {});
    return () => {
      alive = false;
    };
  }, [numericId, item.mediaType, customTmdbApiKey]);

  useEffect(() => {
    let alive = true;
    setEpisodes([]);
    if (item.mediaType !== 'TV_SERIES' || numericId == null) return;
    bridge.catalogs
      .getEpisodes(numericId, selectedSeason, customTmdbApiKey || undefined)
      .then((eps) => {
        if (alive) setEpisodes(eps);
      })
      .catch(() => {});
    return () => {
      alive = false;
    };
  }, [numericId, selectedSeason, item.mediaType, customTmdbApiKey]);

  const existingWatchlist = watchlist.find(
    (w) => w.mediaId === item.id && w.profileId === activeProfileId
  );
  const inWatchlist = Boolean(existingWatchlist);

  const setWatchlistStatus = (status: WatchlistEntry['status'] | null) => {
    if (!status) {
      removeWatchlistLocal(item.id, activeProfileId);
      return;
    }
    upsertWatchlistLocal({
      mediaId: item.id,
      profileId: activeProfileId,
      title: item.title,
      posterUrl: item.posterUrl,
      backdropUrl: item.backdropUrl,
      mediaType: item.mediaType,
      rating: item.rating,
      year: item.year,
      status,
      addedTimestamp: Date.now(),
    });
  };

  const toggleEpisodeWatched = (ep: EpisodeItem) => {
    const existing = continueWatching.find(
      (h) =>
        h.mediaId === item.id &&
        h.profileId === activeProfileId &&
        h.seasonNumber === ep.seasonNumber &&
        h.episodeNumber === ep.episodeNumber
    );
    const nextCompleted = !(existing?.isCompleted ?? false);
    const durMs = (ep.runtimeMinutes ?? 42) * 60_000;
    upsertHistoryLocal({
      id: existing?.id ?? buildHistoryId('default', item.id, ep.seasonNumber, ep.episodeNumber, activeProfileId),
      mediaId: item.id,
      title: details?.item.title ?? item.title,
      episodeTitle: ep.title,
      seasonNumber: ep.seasonNumber,
      episodeNumber: ep.episodeNumber,
      posterUrl: item.posterUrl,
      backdropUrl: details?.item.backdropUrl ?? item.backdropUrl,
      currentPositionMs: nextCompleted ? durMs : 0,
      durationMs: durMs,
      lastWatchedTimestamp: Date.now(),
      isCompleted: nextCompleted,
      provider: 'default',
      mediaType: 'TV_SERIES',
      isDismissedFromContinueWatching: nextCompleted,
      profileId: activeProfileId,
    });
  };

  useEffect(() => {
    return () => {
      searchRunIdRef.current += 1;
      void bridge.plugins.cancelAll();
    };
  }, []);

  const closeStreamsSheet = () => {
    searchRunIdRef.current += 1;
    setStreamsOpen(false);
    setStreamsLoading(false);
    void bridge.plugins.cancelAll();
  };

  const playbackTarget = resolveDetailsPlaybackTarget(
    details,
    episodes,
    item.mediaType,
    continueWatching,
    item.id,
    activeProfileId
  );

  const handleDirectAutoPlay = async (ep?: EpisodeItem) => {
    setStatusError(null);
    const targetEp = ep ?? playbackTarget.episode;
    const epTag = targetEp ? `S${targetEp.seasonNumber}E${targetEp.episodeNumber}` : undefined;
    try {
      const downloads = await bridge.downloads.list(activeProfileId);
      const offlineHit = downloads.find(
        (d) => d.status === 'COMPLETED' && d.mediaId === item.id && (d.episodeLabel ?? undefined) === epTag
      );
      if (offlineHit?.localPath) {
        onPlay({
          url: offlineHit.localPath,
          autoResolve: false,
          isOffline: true,
          serverName: 'Offline Storage',
          resolutionLabel: 'Local',
          title: details?.item.title ?? item.title,
          mediaId: item.id,
          tmdbId: Number.isFinite(numericId) ? numericId : null,
          imdbId: details?.item.imdbId ?? item.imdbId,
          year: details?.item.year ?? item.year,
          genres: details?.item.genres ?? item.genres,
          mediaType: item.mediaType,
          posterUrl: item.posterUrl,
          backdropUrl: details?.item.backdropUrl ?? item.backdropUrl,
          seasonNumber: targetEp?.seasonNumber,
          episodeNumber: targetEp?.episodeNumber,
          episodeTitle: targetEp?.title,
          seasonCount: details?.seasonCount,
          episodes,
          startPositionSec: ep ? undefined : playbackTarget.startPositionSec,
          headers: {},
          candidates: [],
        });
        return;
      }
      const installed = await bridge.plugins.list();
      const customAddons = stremioAddonUrls.filter((u) => !DEFAULT_STREMIO_ADDONS.includes(u));
      if (!installed.some((p) => p.enabled) && customAddons.length === 0) {
        setNoProvidersModal(true);
        return;
      }
    } catch {
      // proceed into player resolver cleanly
    }

    const hist = continueWatching.find(
      (h) =>
        h.mediaId === item.id &&
        h.profileId === activeProfileId &&
        (h.seasonNumber ?? null) === (targetEp?.seasonNumber ?? null) &&
        (h.episodeNumber ?? null) === (targetEp?.episodeNumber ?? null)
    );
    const resumeSec =
      hist && !hist.isCompleted && hist.currentPositionMs > 5000
        ? Math.round(hist.currentPositionMs / 1000)
        : undefined;

    onPlay({
      url: '',
      autoResolve: true,
      title: details?.item.title ?? item.title,
      mediaId: item.id,
      tmdbId: numericId,
      imdbId: details?.item.imdbId ?? item.imdbId,
      year: details?.item.year ?? item.year,
      genres: details?.item.genres ?? item.genres,
      mediaType: item.mediaType,
      posterUrl: item.posterUrl,
      backdropUrl: details?.item.backdropUrl ?? item.backdropUrl,
      seasonNumber: targetEp?.seasonNumber,
      episodeNumber: targetEp?.episodeNumber,
      episodeTitle: targetEp?.title,
      seasonCount: details?.seasonCount,
      episodes,
      startPositionSec: resumeSec,
      headers: {},
      candidates: [],
    });
  };

  const findStreams = async (ep?: EpisodeItem) => {
    const runId = ++searchRunIdRef.current;
    void bridge.plugins.cancelAll();
    const targetEp = ep ?? (item.mediaType === 'TV_SERIES' ? episodes[0] : undefined);
    setActiveEpisode(targetEp ?? null);
    setStreamsOpen(true);
    setStreamsLoading(true);
    setStreams([]);
    setStreamProgress(null);
    setStatusError(null);
    try {
      const installed = await bridge.plugins.list();
      if (searchRunIdRef.current !== runId) return;

      const genresLower = (details?.item.genres ?? item.genres ?? []).map((g) => g.toLowerCase());
      const isAnimation = genresLower.some((g) => g.includes('anim'));

      const eligible = installed
        .filter((p) => p.enabled && scraperSupportsType(p, item.mediaType))
        .filter((p) => isAnimation || !isAnimeSpecialist(p))
        .sort((a, b) => {
          const aOff = a.repositoryUrl.toLowerCase().includes('thearcreactorguy/plugins') ? 0 : 1;
          const bOff = b.repositoryUrl.toLowerCase().includes('thearcreactorguy/plugins') ? 0 : 1;
          if (aOff !== bOff) return aOff - bOff;
          return a.name.localeCompare(b.name);
        });

      const tmdbStr = numericId != null ? String(numericId) : '';
      const resolvedImdbId = details?.item.imdbId ?? item.imdbId ?? null;
      const stremioId = resolvedImdbId
        ? targetEp
          ? `${resolvedImdbId}:${targetEp.seasonNumber}:${targetEp.episodeNumber}`
          : resolvedImdbId
        : tmdbStr
          ? `tmdb:${tmdbStr}`
          : item.id;

      const extraArgsJson = JSON.stringify({
        tmdbId: tmdbStr,
        id: tmdbStr,
        imdbId: resolvedImdbId,
        title: details?.item.title ?? item.title,
        year: details?.item.year ?? item.year ?? null,
        mediaType: item.mediaType === 'TV_SERIES' ? 'tv' : 'movie',
        season: targetEp?.seasonNumber ?? null,
        episode: targetEp?.episodeNumber ?? null,
        seasonCount: details?.seasonCount ?? null,
      });

      const tasks: Array<() => Promise<StreamSource[]>> = [
        ...stremioAddonUrls.map((addonUrl) => () =>
          bridge.catalogs.getStremioStreams(
            addonUrl,
            item.mediaType === 'TV_SERIES' ? 'series' : 'movie',
            stremioId
          )
        ),
        ...eligible.map((p) => () =>
          bridge.plugins.executeStreams({
            scraperId: p.id,
            tmdbId: tmdbStr,
            mediaType: item.mediaType === 'TV_SERIES' ? 'tv' : 'movie',
            season: targetEp?.seasonNumber,
            episode: targetEp?.episodeNumber,
            tmdbApiKey: customTmdbApiKey || undefined,
            freekzToken: customFreekzToken || undefined,
            extraArgsJson,
          })
        ),
      ];

      let done = 0;
      const total = tasks.length;
      setStreamProgress({ done: 0, total });
      let cursor = 0;
      const CONCURRENCY = 6;

      const worker = async () => {
        while (cursor < tasks.length && searchRunIdRef.current === runId) {
          const idx = cursor++;
          try {
            const found = await tasks[idx]();
            if (searchRunIdRef.current !== runId) return;
            if (found.length > 0) {
              setStreams((prev) => {
                const merged = dedupeStreams([...prev, ...found]);
                const ranked = deduplicateAndRankOptions(merged, {
                  hints: {
                    titles: [details?.item.title ?? item.title],
                    year: details?.item.year ?? item.year,
                    mediaType: item.mediaType,
                    season: targetEp?.seasonNumber,
                    episode: targetEp?.episodeNumber,
                  },
                  hasDebrid: debridEnabled && debridApiKey.trim().length > 0,
                  preferredHeight: qualityPreferenceHeight(defaultQuality),
                  activePresetIds: parseRegionPresetList(contentRegionPresets, contentRegionPreset),
                  manualAudioLang: preferredAudioLanguage || undefined,
                  preferImax,
                });
                return ranked.map((r) => r.stream);
              });
            }
          } catch {
            // ignore individual scraper failure cleanly
          } finally {
            done += 1;
            if (searchRunIdRef.current === runId) {
              setStreamProgress({ done, total });
            }
          }
        }
      };

      await Promise.all(
        Array.from({ length: Math.min(CONCURRENCY, Math.max(1, tasks.length)) }, () => worker())
      );
    } catch (e) {
      if (searchRunIdRef.current === runId) {
        setStatusError(e instanceof Error ? e.message : 'Failed to fetch streams');
      }
    } finally {
      if (searchRunIdRef.current === runId) {
        setStreamsLoading(false);
      }
    }
  };

  const launchStream = async (stream: StreamSource) => {
    const runId = ++searchRunIdRef.current;
    setStreamsLoading(false);
    void bridge.plugins.cancelAll();
    setStatusError(null);
    let finalUrl = stream.url ?? '';
    let startedTorrentId: number | null = null;
    const isTorrentLike = stream.isTorrent || finalUrl.startsWith('magnet:') || (!finalUrl.startsWith('http') && Boolean(stream.infoHash));
    if (isTorrentLike) {
      const magnet = stream.infoHash && !finalUrl.startsWith('magnet:')
        ? `magnet:?xt=urn:btih:${stream.infoHash}`
        : finalUrl;
      if (debridEnabled && debridApiKey.trim()) {
        try {
          const resolved = await bridge.debrid.resolveStream(activeDebridProvider, debridApiKey, magnet, {
            season: activeEpisode?.seasonNumber,
            episode: activeEpisode?.episodeNumber,
            fileIdx: stream.fileIdx ?? undefined,
          });
          if (!aliveRef.current || searchRunIdRef.current !== runId) return;
          finalUrl = resolved.url;
        } catch (err) {
          if (!aliveRef.current) return;
          if (!usePreferencesStore.getState().p2pEnabled) {
            setStatusError(err instanceof Error ? err.message : 'Debrid unrestrict failed');
            return;
          }
        }
      }
      if (finalUrl.startsWith('magnet:') || (!finalUrl.startsWith('http') && stream.infoHash)) {
        if (!usePreferencesStore.getState().p2pEnabled) {
          setP2pPromptStream(stream);
          return;
        }
        try {
          const handle = await bridge.p2p.startStream(magnet, {
            season: activeEpisode?.seasonNumber,
            episode: activeEpisode?.episodeNumber,
            fileIdx: stream.fileIdx ?? undefined,
          });
          if (!aliveRef.current || searchRunIdRef.current !== runId) {
            void bridge.p2p.stopStream(handle.torrentId);
            return;
          }
          startedTorrentId = handle.torrentId;
          finalUrl = handle.localStreamUrl;
        } catch (err) {
          if (aliveRef.current) {
            setStatusError(err instanceof Error ? err.message : 'Failed to start P2P torrent stream');
          }
          return;
        }
      }
    }

    const savedHistory = continueWatching.find(
      (h) =>
        h.mediaId === item.id &&
        h.profileId === activeProfileId &&
        (h.seasonNumber ?? null) === (activeEpisode?.seasonNumber ?? null) &&
        (h.episodeNumber ?? null) === (activeEpisode?.episodeNumber ?? null)
    );
    const startPositionSec =
      savedHistory && !savedHistory.isCompleted && savedHistory.currentPositionMs > 5000
        ? Math.round(savedHistory.currentPositionMs / 1000)
        : undefined;

    onPlay({
      url: finalUrl,
      autoResolve: false,
      serverName: stream.name,
      resolutionLabel: stream.quality ?? undefined,
      isImax: /\bimax\b/i.test(`${stream.name} ${stream.title}`),
      title: details?.item.title ?? item.title,
      mediaId: item.id,
      tmdbId: numericId,
      imdbId: details?.item.imdbId ?? item.imdbId,
      year: details?.item.year ?? item.year,
      genres: details?.item.genres ?? item.genres,
      mediaType: item.mediaType,
      posterUrl: item.posterUrl,
      backdropUrl: details?.item.backdropUrl ?? item.backdropUrl,
      seasonNumber: activeEpisode?.seasonNumber,
      episodeNumber: activeEpisode?.episodeNumber,
      episodeTitle: activeEpisode?.title,
      seasonCount: details?.seasonCount,
      episodes,
      startPositionSec,
      headers: stream.headers,
      candidates: streams,
      torrentId: startedTorrentId,
    });
  };

  const handleDownload = async (stream: StreamSource) => {
    setStatusError(null);
    setDownloadNotice(null);
    try {
      await bridge.downloads.enqueue({
        profileId: activeProfileId,
        mediaId: item.id,
        title: item.title,
        episodeLabel: activeEpisode
          ? `S${activeEpisode.seasonNumber}E${activeEpisode.episodeNumber}`
          : undefined,
        posterUrl: item.posterUrl ?? undefined,
        sourceUrl: stream.url ?? '',
        headers: stream.headers,
        customDir: downloadDir || undefined,
      });
      setStreamsOpen(false);
      setDownloadNotice(`Download started: ${item.title}. Track progress in Library -> Downloads.`);
    } catch (err) {
      setStatusError(err instanceof Error ? err.message : 'Failed to queue download');
    }
  };

  const display = details?.item ?? item;
  const isReminded = useMemo(
    () => reminders.some((r) => r.profileId === activeProfileId && r.mediaId === item.id),
    [reminders, activeProfileId, item.id]
  );
  const isUnreleased = display.year != null && display.year > new Date().getFullYear();
  const realImaxStream = useMemo(
    () =>
      streams.find((s) =>
        /\b(imax([ ._-]?enhanced)?|open[ ._-]?matte)\b/i.test(`${s.name} ${s.title}`)
      ) ?? null,
    [streams]
  );

  const tabs: Array<{ id: 'episodes' | 'trailers' | 'similar' | 'details'; label: string }> = [
    ...(item.mediaType === 'TV_SERIES' ? [{ id: 'episodes' as const, label: 'Episodes' }] : []),
    ...(details?.trailerYoutubeKey ? [{ id: 'trailers' as const, label: 'Trailers' }] : []),
    ...((details?.recommendations.length ?? 0) > 0
      ? [{ id: 'similar' as const, label: 'More Like This' }]
      : []),
    { id: 'details' as const, label: 'Details' },
  ];
  const resolvedTab = tabs.some((t) => t.id === activeDetailsTab)
    ? activeDetailsTab
    : (tabs[0]?.id ?? 'details');

  return (
    <div className="h-full overflow-y-auto pb-28">
      <section className="relative min-h-[420px] flex flex-col justify-end p-8">
        <AsymmetricAmbientGlow />
        <AmbientBackdropPlayer
          youtubeKey={details?.trailerYoutubeKey}
          paused={trailerOpen || streamsOpen || batchDlOpen}
          fallbackBackdropUrl={display.backdropUrl ?? display.posterUrl}
          title={display.title}
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[var(--bg-app)] via-[var(--bg-app)]/70 to-black/30" />

        <button
          type="button"
          onClick={onBack}
          className="bynge-glass absolute z-10 top-5 left-6 w-10 h-10 rounded-full flex items-center justify-center text-white cursor-pointer"
          aria-label="Go back"
        >
          <ArrowLeft size={18} />
        </button>

        <div className="relative max-w-[760px] space-y-4">
          {display.logoUrl ? (
            <img src={display.logoUrl} alt={display.title} className="max-h-24 object-contain" />
          ) : (
            <h1 className="text-4xl font-bold text-white">{display.title}</h1>
          )}

          <div className="flex flex-wrap items-center gap-3 text-xs text-[var(--text-secondary)]">
            {display.year && <span className="tabular-nums">{display.year}</span>}
            {details?.runtimeMinutes && <span className="tabular-nums">{details.runtimeMinutes}m</span>}
            {display.rating != null && (
              <span className="inline-flex items-center gap-1 text-[#F5C518] font-semibold">
                <Star size={12} /> {display.rating.toFixed(1)}
              </span>
            )}
            {display.genres.slice(0, 3).map((g) => (
              <span key={g} className="px-2.5 py-0.5 rounded-full bg-white/8 text-white/85">
                {g}
              </span>
            ))}
          </div>

          <p className="text-sm text-[var(--text-secondary)] leading-relaxed">{display.overview}</p>

          <div className="flex flex-wrap items-center gap-3 pt-1 relative">
            {isUnreleased ? (
              <PrimaryButton
                onClick={() =>
                  void toggleReminderLocal({
                    profileId: activeProfileId,
                    mediaId: item.id,
                    tmdbId: numericId,
                    mediaType: item.mediaType,
                    title: display.title,
                    posterUrl: display.posterUrl,
                    backdropUrl: display.backdropUrl,
                    releaseDateIso: display.year ? `${display.year}-01-01` : undefined,
                  })
                }
              >
                {isReminded ? <Check size={16} /> : <Calendar size={16} />}
                {isReminded ? 'Reminded' : 'Remind Me'}
              </PrimaryButton>
            ) : (
              <PrimaryButton onClick={() => void handleDirectAutoPlay()}>
                <Play size={16} /> {playbackTarget.label}
              </PrimaryButton>
            )}
            {realImaxStream && (
              <SecondaryButton onClick={() => void launchStream(realImaxStream)}>
                <Play size={15} /> IMAX Edition
              </SecondaryButton>
            )}
            <SecondaryButton onClick={() => void findStreams(playbackTarget.episode ?? episodes[0])}>
              <Layers size={16} /> Sources
            </SecondaryButton>

            {!isUnreleased && (
              <SecondaryButton
                onClick={() =>
                  void toggleReminderLocal({
                    profileId: activeProfileId,
                    mediaId: item.id,
                    tmdbId: numericId,
                    mediaType: item.mediaType,
                    title: display.title,
                    posterUrl: display.posterUrl,
                    backdropUrl: display.backdropUrl,
                    releaseDateIso: display.year ? `${display.year}-01-01` : undefined,
                  })
                }
              >
                {isReminded ? <Check size={15} /> : <Calendar size={15} />}
                {isReminded ? 'Reminded' : 'Remind Me'}
              </SecondaryButton>
            )}

            <div ref={watchlistMenuRef} className="relative">
              <SecondaryButton
                onClick={() => {
                  if (!inWatchlist) {
                    setWatchlistStatus('TO_BE_WATCHED');
                  } else {
                    setWatchlistMenuOpen((v) => !v);
                  }
                }}
              >
                <Bookmark size={16} />{' '}
                {inWatchlist
                  ? existingWatchlist?.status === 'WATCHING'
                    ? 'Watching'
                    : existingWatchlist?.status === 'COMPLETED'
                      ? 'Completed'
                      : 'In Library'
                  : 'Add to Library'}
              </SecondaryButton>
              {watchlistMenuOpen && inWatchlist && (
                <div className="absolute bottom-12 left-0 w-48 rounded-[16px] bg-[#121620]/95 backdrop-blur-xl border border-white/15 p-1.5 shadow-2xl space-y-1 z-30">
                  {(
                    [
                      ['TO_BE_WATCHED', 'To be watched'],
                      ['WATCHING', 'Watching'],
                      ['COMPLETED', 'Completed'],
                    ] as Array<[WatchlistEntry['status'], string]>
                  ).map(([st, lbl]) => (
                    <button
                      key={st}
                      type="button"
                      onClick={() => {
                        setWatchlistStatus(st);
                        setWatchlistMenuOpen(false);
                      }}
                      className={`w-full px-3 py-2 rounded-[10px] text-left text-xs flex items-center justify-between cursor-pointer ${
                        existingWatchlist?.status === st
                          ? 'bg-[var(--accent-primary)]/20 text-[var(--accent-primary)] font-semibold'
                          : 'text-white hover:bg-white/10'
                      }`}
                    >
                      <span>{lbl}</span>
                      {existingWatchlist?.status === st && <Check size={13} />}
                    </button>
                  ))}
                  <button
                    type="button"
                    onClick={() => {
                      setWatchlistStatus(null);
                      setWatchlistMenuOpen(false);
                    }}
                    className="w-full px-3 py-2 rounded-[10px] text-left text-xs text-[#FF453A] hover:bg-red-500/15 cursor-pointer"
                  >
                    Remove from Library
                  </button>
                </div>
              )}
            </div>

            <SecondaryButton onClick={() => setPlaylistModalOpen(true)}>
              <ListPlus size={16} /> Add to Playlist
            </SecondaryButton>

            {details?.trailerYoutubeKey && (
              <SecondaryButton onClick={() => setTrailerOpen(true)}>
                <Film size={16} /> Watch Trailer
              </SecondaryButton>
            )}
          </div>
          {statusError && <div className="text-xs text-[#FF453A]">{statusError}</div>}
          {downloadNotice && <div className="text-xs text-[#34C759]">{downloadNotice}</div>}
        </div>
      </section>

      <div className="max-w-[1440px] mx-auto px-8 space-y-6 mt-4">
        <div
          role="tablist"
          aria-label="Details sections"
          className="flex items-center gap-6 border-b border-[var(--border-hairline)] overflow-x-auto"
        >
          {tabs.map((t) => {
            const active = resolvedTab === t.id;
            return (
              <button
                key={t.id}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => setActiveDetailsTab(t.id)}
                className={`relative pb-3 text-[13.5px] whitespace-nowrap cursor-pointer transition-colors ${
                  active
                    ? 'text-[var(--text-primary)] font-semibold'
                    : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)] font-medium'
                }`}
              >
                {t.label}
                {active && (
                  <span
                    aria-hidden="true"
                    className="absolute inset-x-0 bottom-0 h-[2px] rounded-full bg-[var(--accent-primary)]"
                  />
                )}
              </button>
            );
          })}
        </div>

        {item.mediaType === 'TV_SERIES' && resolvedTab === 'episodes' && (
          <section className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <SectionHeader title="Episodes" eyebrow="SERIES" styleMode={sectionLabelStyle} />
              <div className="flex items-center gap-2">
                {episodes.length > 0 && (
                  <SecondaryButton className="h-9 px-3.5 text-xs" onClick={() => setBatchDlOpen(true)}>
                    <Download size={14} /> Batch Download
                  </SecondaryButton>
                )}
                {(details?.seasons.length ?? 0) > 0 && (
                  <select
                    value={selectedSeason}
                    onChange={(e) => setSelectedSeason(Number(e.target.value))}
                    className="bynge-glass lg:hidden px-4 h-9 rounded-full text-xs text-white cursor-pointer"
                  >
                    {details!.seasons.map((s) => (
                      <option key={s} value={s} className="bg-[#0E1117]">
                        Season {s}
                      </option>
                    ))}
                  </select>
                )}
              </div>
            </div>

            <div className="flex flex-col lg:flex-row gap-6 items-start">
              {(details?.seasons.length ?? 0) > 0 && (
                <aside
                  aria-label="Seasons"
                  className="hidden lg:flex flex-col gap-1 w-[180px] shrink-0 sticky top-4"
                >
                  {details!.seasons.map((s) => (
                    <button
                      key={s}
                      type="button"
                      onClick={() => setSelectedSeason(s)}
                      className={`w-full px-3.5 h-9 rounded-[10px] text-left text-xs font-semibold cursor-pointer transition-colors ${
                        selectedSeason === s
                          ? 'bg-[var(--accent-primary)] text-[var(--accent-ink,#07080C)]'
                          : 'text-[var(--text-secondary)] hover:text-white hover:bg-white/[0.06]'
                      }`}
                    >
                      Season {s}
                    </button>
                  ))}
                </aside>
              )}

              <div className="flex-1 min-w-0 grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
                {episodes.map((ep) => {
                  const epHist = continueWatching.find(
                    (h) =>
                      h.mediaId === item.id &&
                      h.profileId === activeProfileId &&
                      h.seasonNumber === ep.seasonNumber &&
                      h.episodeNumber === ep.episodeNumber
                  );
                  const epProgress =
                    epHist && epHist.durationMs > 0
                      ? Math.min(1, epHist.currentPositionMs / epHist.durationMs)
                      : 0;
                  const watched = epHist?.isCompleted ?? false;
                  return (
                    <div key={`${ep.seasonNumber}-${ep.episodeNumber}`} className="relative group">
                      <button
                        type="button"
                        onClick={() => void handleDirectAutoPlay(ep)}
                        className="w-full bynge-press bynge-glass rounded-[14px] overflow-hidden text-left hover:border-[var(--accent-primary)]/45 cursor-pointer"
                      >
                        <div className="aspect-video bg-[var(--bg-surface-2)] relative">
                          {ep.stillUrl && (
                            <img src={ep.stillUrl} alt={ep.title} loading="lazy" decoding="async" className="w-full h-full object-cover" />
                          )}
                          <span className="absolute bottom-2 left-2 px-2 py-0.5 rounded-md text-[10px] font-bold bg-black/75 text-white tabular-nums font-mono">
                            E{ep.episodeNumber}
                          </span>
                          {epProgress > 0 && !watched && (
                            <div className="absolute inset-x-0 bottom-0">
                              <ProgressBarThin progress={epProgress} />
                            </div>
                          )}
                        </div>
                        <div className="p-3.5 space-y-1">
                          <div className="text-sm font-semibold text-white truncate pr-7">{ep.title}</div>
                          <div className="text-xs text-[var(--text-secondary)] line-clamp-2">{ep.overview}</div>
                        </div>
                      </button>
                      <button
                        type="button"
                        aria-label={`Mark E${ep.episodeNumber} ${watched ? 'unwatched' : 'watched'}`}
                        onClick={() => toggleEpisodeWatched(ep)}
                        className={`absolute top-2.5 right-2.5 w-7 h-7 rounded-full border flex items-center justify-center cursor-pointer transition-colors ${
                          watched
                            ? 'bg-emerald-500 border-emerald-400 text-[#07080C]'
                            : 'bg-black/65 border-white/25 text-white/75 hover:text-white'
                        }`}
                      >
                        <Check size={13} />
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>
          </section>
        )}

        {resolvedTab === 'trailers' && details?.trailerYoutubeKey && (
          <section className="space-y-3">
            <SectionHeader title="Trailers" styleMode={sectionLabelStyle} />
            <button
              type="button"
              onClick={() => setTrailerOpen(true)}
              className="bynge-glass rounded-[16px] overflow-hidden max-w-[540px] w-full text-left hover:border-white/30 cursor-pointer"
            >
              <div className="relative aspect-video bg-[var(--bg-surface-2)] flex items-center justify-center">
                {display.backdropUrl && (
                  <img
                    src={display.backdropUrl}
                    alt={`${display.title} trailer`}
                    className="absolute inset-0 w-full h-full object-cover opacity-70"
                  />
                )}
                <div className="relative w-14 h-14 rounded-full bg-[var(--accent-primary)] text-[var(--accent-ink,#07080C)] flex items-center justify-center">
                  <Play size={22} />
                </div>
              </div>
              <div className="p-4 text-sm font-semibold text-white">Official Trailer</div>
            </button>
          </section>
        )}

        {resolvedTab === 'similar' && (details?.recommendations.length ?? 0) > 0 && (
          <section>
            <SectionHeader title="More Like This" styleMode={sectionLabelStyle} />
            <div className="flex items-start gap-4 overflow-x-auto pb-2">
              {details!.recommendations.map((rec) => (
                <PosterCard
                  key={rec.id}
                  title={rec.title}
                  posterUrl={rec.posterUrl}
                  year={rec.year}
                  rating={rec.rating}
                  scale={cardScaleMode}
                  onClick={() => onOpenDetails(rec)}
                />
              ))}
            </div>
          </section>
        )}

        {resolvedTab === 'details' && (
          <div className="space-y-6">
            {(details?.cast.length ?? 0) > 0 && (
              <section>
                <SectionHeader title="Cast & Crew" styleMode={sectionLabelStyle} />
                <div className="flex items-start gap-4 overflow-x-auto pb-2">
                  {details!.cast.map((c) => (
                    <GlassSurface key={c.id} radius="m" className="w-32 shrink-0 p-2.5 text-center space-y-2">
                      <div className="w-16 h-16 mx-auto rounded-full overflow-hidden bg-white/10">
                        {c.profileUrl && <img src={c.profileUrl} alt={c.name} loading="lazy" decoding="async" className="w-full h-full object-cover" />}
                      </div>
                      <div className="text-xs font-semibold text-white truncate">{c.name}</div>
                      <div className="text-[10px] text-[var(--text-secondary)] truncate">{c.character}</div>
                    </GlassSurface>
                  ))}
                </div>
              </section>
            )}
            <GlassSurface radius="card" className="p-5 grid grid-cols-2 md:grid-cols-4 gap-4 text-xs">
              <div>
                <div className="text-[var(--text-muted)] uppercase tracking-wider text-[10px]">Type</div>
                <div className="text-white font-semibold mt-1">{item.mediaType === 'TV_SERIES' ? 'Series' : 'Movie'}</div>
              </div>
              <div>
                <div className="text-[var(--text-muted)] uppercase tracking-wider text-[10px]">Year</div>
                <div className="text-white font-mono tabular-nums mt-1">{display.year ?? 'TBA'}</div>
              </div>
              <div>
                <div className="text-[var(--text-muted)] uppercase tracking-wider text-[10px]">Runtime</div>
                <div className="text-white font-mono tabular-nums mt-1">{details?.runtimeMinutes ? `${details.runtimeMinutes}m` : '—'}</div>
              </div>
              <div>
                <div className="text-[var(--text-muted)] uppercase tracking-wider text-[10px]">IMDb / TMDB</div>
                <div className="text-white font-mono tabular-nums mt-1">{display.imdbId ?? item.id}</div>
              </div>
            </GlassSurface>
          </div>
        )}
      </div>

      <StreamsFinderSheet
        open={streamsOpen}
        title={activeEpisode ? `${display.title} · S${activeEpisode.seasonNumber}E${activeEpisode.episodeNumber}` : display.title}
        loading={streamsLoading}
        progress={streamProgress}
        streams={streams}
        preserveOrder={true}
        onClose={closeStreamsSheet}
        onSelectStream={(s) => void launchStream(s)}
        onDownloadStream={(s) => void handleDownload(s)}
      />

      <TrailerModal
        youtubeKey={trailerOpen ? details?.trailerYoutubeKey ?? null : null}
        title={display.title}
        onClose={() => setTrailerOpen(false)}
      />

      <MultiEpisodeDownloadModal
        open={batchDlOpen}
        seriesTitle={display.title}
        mediaId={item.id}
        tmdbId={numericId}
        imdbId={details?.item.imdbId ?? item.imdbId}
        posterUrl={item.posterUrl}
        year={display.year}
        genres={display.genres}
        episodes={episodes}
        onClose={() => setBatchDlOpen(false)}
        onComplete={(count) =>
          setDownloadNotice(`Queued ${count} episode(s) in Library -> Downloads.`)
        }
      />

      <AddToPlaylistModal
        item={display}
        open={playlistModalOpen}
        onClose={() => setPlaylistModalOpen(false)}
      />

      <ByngeModal
        open={Boolean(p2pPromptStream)}
        title="Enable P2P Torrent Streaming?"
        onClose={() => setP2pPromptStream(null)}
      >
        <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
          This stream uses BitTorrent peers via EIGHT's built-in `librqbit` engine. Enable P2P to
          stream and cache chunks locally (you can adjust speed limits in Settings → Storage & P2P).
        </p>
        <div className="flex justify-end gap-2 pt-2">
          <SecondaryButton onClick={() => setP2pPromptStream(null)}>Cancel</SecondaryButton>
          <PrimaryButton
            onClick={() => {
              const target = p2pPromptStream;
              updatePref('p2pEnabled', true);
              setP2pPromptStream(null);
              if (target) void launchStream(target);
            }}
          >
            Enable P2P & Play
          </PrimaryButton>
        </div>
      </ByngeModal>

      <ByngeModal
        open={noProvidersModal}
        title="Streaming provider needed"
        onClose={() => setNoProvidersModal(false)}
      >
        <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
          No active JS scrapers or Stremio addons are installed/enabled yet. Set up plugins or sync the curated Android repositories in Settings → Plugins.
        </p>
        <div className="flex justify-end gap-2 pt-2">
          <SecondaryButton onClick={() => setNoProvidersModal(false)}>Maybe later</SecondaryButton>
          {onOpenPlugins && (
            <PrimaryButton
              onClick={() => {
                setNoProvidersModal(false);
                onOpenPlugins();
              }}
            >
              Set up plugins
            </PrimaryButton>
          )}
        </div>
      </ByngeModal>
    </div>
  );
}
