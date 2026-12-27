import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { listen } from '@tauri-apps/api/event';
import { LogicalSize, PhysicalPosition, PhysicalSize } from '@tauri-apps/api/dpi';
import { getCurrentWindow } from '@tauri-apps/api/window';
import {
  bridge,
  buildHistoryId,
  isTauriRuntime,
  type EpisodeItem,
  type MpvStateEvent,
  type StreamSource,
  type StreamSubtitle,
} from '../bridge/tauriBridge';
import { buildDspPresetString, usePlayerStore, type SleepTimerMode } from '../state/usePlayerStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useLibraryStore } from '../state/useLibraryStore';
import { useProfileStore } from '../state/useProfileStore';
import type { PlayLaunchPayload } from '../screens/MediaDetailsScreen';
import { extractNumericTmdbId, useAutoStreamResolver, type AutoResolvedSource } from '../streams/useAutoStreamResolver';
import type { EvaluatedStreamOption } from '../streams/streamEngine';
import { clampBrightnessOffset, clampVolume, resolveDoubleClickSeekSide } from './PlayerGestures';
import { PlayerControls } from './PlayerControls';
import { PlayerSheets } from './PlayerSheets';
import { EpisodesDrawer } from './EpisodesDrawer';
import { SkipIntroOverlay } from './SkipIntroOverlay';
import { NextEpisodeCountdownOverlay } from './NextEpisodeCountdownOverlay';
import { FailoverPill } from './FailoverPill';
import { GlassSurface, PrimaryButton, SecondaryButton } from '../components/GlassPrimitives';
import { AlertTriangle, WifiOff, Wrench } from '../components/ByngeIcons';
import { preferredAudioLanguages, parseRegionPresetList } from '../streams/regionPresets';

function SkipIntroConnected({ onSkipTo }: { onSkipTo: (target: number) => void }) {
  const positionSec = usePlayerStore((s) => s.positionSec);
  const skipIntervals = usePlayerStore((s) => s.skipIntervals);
  return <SkipIntroOverlay positionSec={positionSec} intervals={skipIntervals} onSkipTo={onSkipTo} />;
}

export function PlayerScreen({
  payload,
  onExit,
  onOpenPlugins,
}: {
  payload: PlayLaunchPayload;
  onExit: () => void;
  onOpenPlugins?: () => void;
}) {
  const {
    seekIntervalSeconds,
    hardwareAcceleration,
    decoderMode,
    audioPassthrough,
    autoPlayNextEpisode,
    nextEpisodeCountdownSeconds,
    autoSkipIntro,
    smartFailoverEnabled,
    imaxPictureMode,
    autoCropLetterbox,
    subtitleSizePx,
    subtitleColor,
    subtitleBackgroundEnabled,
    subtitleOutlineEnabled,
    preferredAudioLanguage,
    subdlLanguage,
    contentRegionPresets,
    contentRegionPreset,
    customTmdbApiKey,
    externalPlayerKind,
    traktAccessToken,
    traktScrobbleEnabled,
    customTraktClientId,
    updatePref,
  } = usePreferencesStore();
  const { activeProfileId } = useProfileStore();
  const { continueWatching, upsertHistoryLocal } = useLibraryStore();

  const buffering = usePlayerStore((s) => s.buffering);
  const isLocked = usePlayerStore((s) => s.isLocked);
  const isFullscreen = usePlayerStore((s) => s.isFullscreen);
  const isPip = usePlayerStore((s) => s.isPip);
  const episodePanelOpen = usePlayerStore((s) => s.episodePanelOpen);
  const seekFeedback = usePlayerStore((s) => s.seekFeedback);
  const failoverBanner = usePlayerStore((s) => s.failoverBanner);
  const playbackError = usePlayerStore((s) => s.playbackError);
  const isP2pActive = usePlayerStore((s) => s.isP2pActive);
  const sleepTimerMode = usePlayerStore((s) => s.sleepTimerMode);
  const controlsVisible = usePlayerStore((s) => s.controlsVisible);
  const setMpvUpdate = usePlayerStore((s) => s.setMpvUpdate);
  const setControlsVisible = usePlayerStore((s) => s.setControlsVisible);
  const setSeekFeedback = usePlayerStore((s) => s.setSeekFeedback);
  const reset = usePlayerStore((s) => s.reset);

  const [activeTorrentId, setActiveTorrentId] = useState<number | null>(() => payload.torrentId ?? null);
  const [activeSubtitles, setActiveSubtitles] = useState<StreamSubtitle[]>(
    () => payload.candidates[0]?.subtitles ?? []
  );
  const activeTorrentIdRef = useRef<number | null>(payload.torrentId ?? null);
  activeTorrentIdRef.current = activeTorrentId;

  const stopPreviousTorrent = useCallback((nextId: number | null) => {
    const prevId = activeTorrentIdRef.current;
    if (prevId != null && prevId !== nextId) {
      void bridge.p2p.stopStream(prevId);
    }
    activeTorrentIdRef.current = nextId;
    setActiveTorrentId(nextId);
  }, []);

  const setSleepTimer = useCallback(
    (mode: SleepTimerMode) => {
      const secs = mode === 'off' || mode === 'episode' ? null : Number(mode) * 60;
      setMpvUpdate({ sleepTimerMode: mode, sleepSecondsLeft: secs });
    },
    [setMpvUpdate]
  );

  const [activePayload, setActivePayload] = useState<PlayLaunchPayload>(payload);
  const [activeEpisodes, setActiveEpisodes] = useState<EpisodeItem[]>(payload.episodes ?? []);
  const [activeSource, setActiveSource] = useState<{ url: string; headers: Record<string, string> }>({
    url: payload.url,
    headers: payload.headers,
  });
  const [resolveNonce, setResolveNonce] = useState(0);
  const [candidateIdx, setCandidateIdx] = useState(0);
  const [nextCountdownSec, setNextCountdownSec] = useState<number | null>(null);
  const [volumeHud, setVolumeHud] = useState<number | null>(null);
  const [autoSkipToast, setAutoSkipToast] = useState<string | null>(null);

  const surfaceRef = useRef<HTMLDivElement>(null);
  const dragState = useRef<{ startX: number; startY: number; side: 'left' | 'right'; startVal: number; dragging: boolean } | null>(null);
  const hold2xTimer = useRef<number | null>(null);
  const preHoldSpeedRef = useRef<number>(1.0);
  const idleTimer = useRef<number | null>(null);
  const seekTimer = useRef<number | null>(null);
  const volumeHudTimer = useRef<number | null>(null);
  const autoSkipToastTimer = useRef<number | null>(null);
  const resumeNoticeTimer = useRef<number | null>(null);
  const activeSubtitlesRef = useRef<StreamSubtitle[]>(activeSubtitles);
  activeSubtitlesRef.current = activeSubtitles;
  const lastHistorySaveRef = useRef<number>(0);
  const pendingStartPosRef = useRef<number | undefined>(payload.startPositionSec);
  const activeOptionIdRef = useRef<string | undefined>(undefined);
  const candidateIdxRef = useRef(0);
  const nextCountdownRef = useRef<number | null>(null);
  const upNextDismissedRef = useRef(false);
  const autoSkippedKeysRef = useRef<Set<string>>(new Set());
  const prevWindowBoundsRef = useRef<{ size: PhysicalSize; pos: PhysicalPosition } | null>(null);
  const isFirstPayloadMountRef = useRef(true);
  const autoPlayNextRef = useRef(autoPlayNextEpisode);
  const countdownSettingRef = useRef(nextEpisodeCountdownSeconds || 10);

  candidateIdxRef.current = candidateIdx;
  nextCountdownRef.current = nextCountdownSec;
  autoPlayNextRef.current = autoPlayNextEpisode;
  countdownSettingRef.current = Math.max(5, nextEpisodeCountdownSeconds || 10);

  const failedOptionIdsRef = useRef<Set<string>>(new Set());
  const failedCandidateUrlsRef = useRef<Set<string>>(new Set());
  const latestStateRef = useRef({
    activePayload,
    activeProfileId,
    traktScrobbleEnabled,
    traktAccessToken,
    customTraktClientId,
    upsertHistoryLocal,
  });
  latestStateRef.current = {
    activePayload,
    activeProfileId,
    traktScrobbleEnabled,
    traktAccessToken,
    customTraktClientId,
    upsertHistoryLocal,
  };

  const flushHistoryNow = useCallback((overridePosSec?: number) => {
    const st = usePlayerStore.getState();
    const posSec = overridePosSec ?? st.positionSec;
    if (st.durationSec <= 60 || posSec <= 5) return;
    const { activePayload: ap, activeProfileId: pid, upsertHistoryLocal: save } = latestStateRef.current;
    const now = Date.now();
    lastHistorySaveRef.current = now;
    save({
      id: buildHistoryId('default', ap.mediaId, ap.seasonNumber, ap.episodeNumber, pid),
      mediaId: ap.mediaId,
      title: ap.title,
      episodeTitle: ap.episodeTitle,
      seasonNumber: ap.seasonNumber,
      episodeNumber: ap.episodeNumber,
      posterUrl: ap.posterUrl,
      backdropUrl: ap.backdropUrl,
      currentPositionMs: Math.round(posSec * 1000),
      durationMs: Math.round(st.durationSec * 1000),
      lastWatchedTimestamp: now,
      isCompleted: posSec / st.durationSec > 0.92,
      provider: 'default',
      mediaType: ap.mediaType,
      isDismissedFromContinueWatching: false,
      profileId: pid,
    });
  }, []);

  // Sync incoming external payload changes (skip redundant object churn on initial mount)
  useEffect(() => {
    if (isFirstPayloadMountRef.current) {
      isFirstPayloadMountRef.current = false;
      return;
    }
    stopPreviousTorrent(payload.torrentId ?? null);
    failedOptionIdsRef.current.clear();
    failedCandidateUrlsRef.current.clear();
    setActivePayload(payload);
    setActiveEpisodes(payload.episodes ?? []);
    setActiveSource({ url: payload.url, headers: payload.headers });
    setActiveSubtitles(payload.candidates[0]?.subtitles ?? []);
    pendingStartPosRef.current = payload.startPositionSec;
    upNextDismissedRef.current = false;
    autoSkippedKeysRef.current.clear();
  }, [payload, stopPreviousTorrent]);

  const showVolumeHud = useCallback((vol: number) => {
    setVolumeHud(vol);
    if (volumeHudTimer.current) window.clearTimeout(volumeHudTimer.current);
    volumeHudTimer.current = window.setTimeout(() => setVolumeHud(null), 1200);
  }, []);

  const resetIdleTimer = useCallback(() => {
    setControlsVisible(true);
    if (idleTimer.current) window.clearTimeout(idleTimer.current);
    idleTimer.current = window.setTimeout(() => {
      if (!usePlayerStore.getState().paused && usePlayerStore.getState().activeSheet === 'none' && !usePlayerStore.getState().episodePanelOpen) {
        setControlsVisible(false);
      }
    }, 1800);
  }, [setControlsVisible]);

  // Auto-resolve streams (when autoResolve is enabled)
  const episodeKey = `${activePayload.mediaId}:${activePayload.seasonNumber ?? 0}:${activePayload.episodeNumber ?? 0}:${resolveNonce}`;

  useEffect(() => {
    failedOptionIdsRef.current.clear();
    failedCandidateUrlsRef.current.clear();
  }, [episodeKey]);

  const resolver = useAutoStreamResolver({
    payload: activePayload,
    episodeKey,
    onStartStream: useCallback(
      (src: AutoResolvedSource) => {
        activeOptionIdRef.current = src.optionId;
        const resumePos = src.startPositionSec ?? activePayload.startPositionSec;
        pendingStartPosRef.current = resumePos;
        stopPreviousTorrent(src.torrentId ?? null);
        setActiveSource((prev) =>
          prev.url === src.url && JSON.stringify(prev.headers) === JSON.stringify(src.headers)
            ? prev
            : { url: src.url, headers: src.headers }
        );
        setActiveSubtitles(src.subtitles ?? []);
        setMpvUpdate({
          activeServerName: src.serverName,
          activeResolutionLabel: src.resolutionLabel,
          isOfflinePlayback: src.isOffline,
          isImaxStream: src.isImax,
          isP2pActive: src.isP2p,
          playbackError: null,
          failoverBanner: null,
          resumeNoticeSec: resumePos && resumePos > 10 ? resumePos : null,
        });
        if (resumeNoticeTimer.current) window.clearTimeout(resumeNoticeTimer.current);
        if (resumePos && resumePos > 10) {
          resumeNoticeTimer.current = window.setTimeout(() => {
            setMpvUpdate({ resumeNoticeSec: null });
          }, 6000);
        }
      },
      [activePayload.startPositionSec, setMpvUpdate, stopPreviousTorrent]
    ),
    onHotUpgrade: useCallback(
      (src: AutoResolvedSource) => {
        const livePos = usePlayerStore.getState().positionSec;
        pendingStartPosRef.current = livePos > 2 ? livePos : activePayload.startPositionSec;
        activeOptionIdRef.current = src.optionId;
        stopPreviousTorrent(src.torrentId ?? null);
        setActiveSource({ url: src.url, headers: src.headers });
        if (src.subtitles && src.subtitles.length > 0) {
          setActiveSubtitles(src.subtitles);
        }
        setMpvUpdate({
          activeServerName: src.serverName,
          activeResolutionLabel: src.resolutionLabel,
          isOfflinePlayback: src.isOffline,
          isImaxStream: src.isImax,
          isP2pActive: src.isP2p,
          failoverBanner: `Upgraded to ${src.resolutionLabel} (${src.serverName})`,
        });
        window.setTimeout(() => setMpvUpdate({ failoverBanner: null }), 4000);
      },
      [activePayload.startPositionSec, setMpvUpdate, stopPreviousTorrent]
    ),
  });

  const resolverRef = useRef(resolver);
  resolverRef.current = resolver;

  useEffect(() => {
    if (resolver.episodes.length > 0) {
      const incomingSeason = resolver.episodes[0]?.seasonNumber;
      const currentSeason = activeEpisodes[0]?.seasonNumber;
      if (activeEpisodes.length === 0 || (incomingSeason != null && incomingSeason !== currentSeason && incomingSeason === activePayload.seasonNumber)) {
        setActiveEpisodes(resolver.episodes);
      }
    }
    setMpvUpdate({ isSearchingStreams: resolver.isSearchingStreams });
  }, [activeEpisodes, activePayload.seasonNumber, resolver.episodes, resolver.isSearchingStreams, setMpvUpdate]);

  // Guaranteed unmount-only cleanup so stream failover never tears down mpv_backdrop prematurely
  useEffect(() => {
    reset();
    return () => {
      if (idleTimer.current) window.clearTimeout(idleTimer.current);
      if (seekTimer.current) window.clearTimeout(seekTimer.current);
      if (volumeHudTimer.current) window.clearTimeout(volumeHudTimer.current);
      if (autoSkipToastTimer.current) window.clearTimeout(autoSkipToastTimer.current);
      if (resumeNoticeTimer.current) window.clearTimeout(resumeNoticeTimer.current);
      if (hold2xTimer.current) window.clearTimeout(hold2xTimer.current);
      flushHistoryNow();
      const st = usePlayerStore.getState();
      const latest = latestStateRef.current;
      if (latest.traktScrobbleEnabled && latest.traktAccessToken && st.durationSec > 0) {
        const numericId = extractNumericTmdbId(latest.activePayload.mediaId, latest.activePayload.tmdbId);
        if (numericId != null) {
          void bridge.sync.traktScrobble({
            accessToken: latest.traktAccessToken,
            action: 'stop',
            tmdbId: numericId,
            mediaType: latest.activePayload.mediaType,
            progressPercent: Math.min(100, (st.positionSec / st.durationSec) * 100),
            season: latest.activePayload.seasonNumber,
            episode: latest.activePayload.episodeNumber,
            customClientId: latest.customTraktClientId || undefined,
          });
        }
      }
      if (isTauriRuntime()) {
        const win = getCurrentWindow();
        void win.setAlwaysOnTop(false);
        if (prevWindowBoundsRef.current) {
          const { size, pos } = prevWindowBoundsRef.current;
          void win.setSize(size).then(() => win.setPosition(pos));
          prevWindowBoundsRef.current = null;
        }
      }
      reset();
      if (activeTorrentIdRef.current != null) {
        void bridge.p2p.stopStream(activeTorrentIdRef.current);
      }
      void bridge.player.stopAndHide();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Open or switch libmpv stream preserving playback state, fullscreen & per-source HTTP headers
  useEffect(() => {
    if (!activeSource.url) return;
    const st = usePlayerStore.getState();
    const initialAspect = st.aspectMode;
    const startSec = pendingStartPosRef.current;
    pendingStartPosRef.current = undefined;
    const regionLangs = preferredAudioLanguages(
      parseRegionPresetList(contentRegionPresets, contentRegionPreset),
      preferredAudioLanguage || undefined
    );
    const alangCsv = Array.from(new Set([...regionLangs, 'en'])).join(',');
    const slangCode = (subdlLanguage || 'en').split(',')[0]?.trim() || 'en';
    const extSubs = activeSubtitlesRef.current.slice(0, 10).map((s) => ({
      url: s.url,
      headers: s.headers,
      lang: s.lang,
      label: s.label ?? undefined,
    }));

    void bridge.player
      .open({
        url: activeSource.url,
        title: activePayload.title,
        headers: activeSource.headers,
        hardwareDecode: decoderMode === 'sw' ? false : decoderMode === 'hw' ? true : hardwareAcceleration,
        audioPassthrough,
        startPositionSec: startSec,
        fullscreen: st.isFullscreen,
        initialVolume: st.volume,
        initialSpeed: st.speed,
        initialAspect,
        initialDsp: buildDspPresetString(st.dialogueBoost, st.nightModeDrc, st.imaxTheaterAudio),
        initialAudioDelayMs: st.audioDelayMs,
        initialSubDelayMs: st.subDelayMs,
        initialBrightness: Math.round(st.brightnessOffset * 100),
        imaxPicture: imaxPictureMode,
        autoCrop: autoCropLetterbox,
        preferredAudioLang: alangCsv,
        preferredSubLang: slangCode,
        externalSubs: extSubs,
      })
      .then(() =>
        bridge.player.setSubStyle({
          sizePx: subtitleSizePx,
          color: subtitleColor,
          background: subtitleBackgroundEnabled,
          outline: subtitleOutlineEnabled,
        })
      );

    if (traktScrobbleEnabled && traktAccessToken) {
      const numericId = extractNumericTmdbId(activePayload.mediaId, activePayload.tmdbId);
      if (numericId != null) {
        void bridge.sync.traktScrobble({
          accessToken: traktAccessToken,
          action: 'start',
          tmdbId: numericId,
          mediaType: activePayload.mediaType,
          progressPercent: 0,
          season: activePayload.seasonNumber,
          episode: activePayload.episodeNumber,
          customClientId: customTraktClientId || undefined,
        });
      }
    }

    if (activePayload.mediaType === 'TV_SERIES' && activePayload.episodeNumber) {
      const numericId = extractNumericTmdbId(activePayload.mediaId, activePayload.tmdbId);
      if (numericId != null) {
        void bridge.catalogs
          .getSkipIntervals(numericId, activePayload.episodeNumber, activePayload.title)
          .then((list) => setMpvUpdate({ skipIntervals: list }));
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeSource]);

  // P2P Swarm Telemetry polling every 2s
  useEffect(() => {
    if (!isP2pActive || activeTorrentId == null) return;
    let alive = true;
    const poll = () => {
      void bridge.p2p.getStats(activeTorrentId).then((stats) => {
        if (alive && stats) {
          setMpvUpdate({ p2pStats: stats });
        }
      });
    };
    poll();
    const id = window.setInterval(poll, 2000);
    return () => {
      alive = false;
      window.clearInterval(id);
    };
  }, [activeTorrentId, isP2pActive, setMpvUpdate]);

  // Sleep Timer countdown
  useEffect(() => {
    if (sleepTimerMode === 'off' || sleepTimerMode === 'episode') return;
    const id = window.setInterval(() => {
      const left = usePlayerStore.getState().sleepSecondsLeft;
      if (left == null) return;
      if (left <= 1) {
        setSleepTimer('off');
        setMpvUpdate({ paused: true, failoverBanner: 'Sleep timer expired — playback paused' });
        void bridge.player.setPaused(true);
      } else {
        setMpvUpdate({ sleepSecondsLeft: left - 1 });
      }
    }, 1000);
    return () => window.clearInterval(id);
  }, [setMpvUpdate, setSleepTimer, sleepTimerMode]);

  // Resolve prev/next episodes in active season list
  const sortedEpisodes = useMemo(
    () => [...activeEpisodes].sort((a, b) => a.episodeNumber - b.episodeNumber),
    [activeEpisodes]
  );
  const currentEpIndex = sortedEpisodes.findIndex(
    (e) =>
      e.seasonNumber === (activePayload.seasonNumber ?? e.seasonNumber) &&
      e.episodeNumber === activePayload.episodeNumber
  );
  const prevEpisode = currentEpIndex > 0 ? sortedEpisodes[currentEpIndex - 1] : null;
  const nextEpisode =
    currentEpIndex >= 0 && currentEpIndex + 1 < sortedEpisodes.length
      ? sortedEpisodes[currentEpIndex + 1]
      : null;

  const switchToEpisode = useCallback(
    (ep: EpisodeItem) => {
      const existing = continueWatching.find(
        (h) =>
          h.mediaId === activePayload.mediaId &&
          h.seasonNumber === ep.seasonNumber &&
          h.episodeNumber === ep.episodeNumber
      );
      const savedSec =
        existing && !existing.isCompleted && existing.currentPositionMs > 5000
          ? Math.round(existing.currentPositionMs / 1000)
          : undefined;

      flushHistoryNow();
      upNextDismissedRef.current = false;
      autoSkippedKeysRef.current.clear();
      setNextCountdownSec(null);
      setActiveSource({ url: '', headers: {} });
      setActiveSubtitles([]);
      void bridge.player.setPaused(true);
      pendingStartPosRef.current = savedSec;
      stopPreviousTorrent(null);
      setMpvUpdate({
        episodePanelOpen: false,
        activeSheet: 'none',
        isP2pActive: false,
        p2pStats: null,
        playbackError: null,
        failoverBanner: null,
      });
      setActivePayload((prev) => ({
        ...prev,
        url: '',
        autoResolve: true,
        seasonNumber: ep.seasonNumber,
        episodeNumber: ep.episodeNumber,
        episodeTitle: ep.title,
        startPositionSec: savedSec,
        candidates: [],
      }));
      setResolveNonce((n) => n + 1);
    },
    [activePayload.mediaId, continueWatching, setMpvUpdate]
  );

  const changeSeason = useCallback(
    async (season: number) => {
      const numericId = extractNumericTmdbId(activePayload.mediaId, activePayload.tmdbId);
      if (numericId == null) return;
      try {
        const eps = await bridge.catalogs.getEpisodes(numericId, season, customTmdbApiKey || undefined);
        setActiveEpisodes(eps);
      } catch {
        // ignore season fetch error
      }
    },
    [activePayload.mediaId, activePayload.tmdbId, customTmdbApiKey]
  );

  // Countdown tick for NextEpisodeCountdownOverlay -> switches episode in-player!
  useEffect(() => {
    if (nextCountdownSec === null || nextCountdownSec <= 0) return;
    const id = window.setTimeout(() => {
      if (nextCountdownSec <= 1) {
        setNextCountdownSec(null);
        if (nextEpisode) {
          switchToEpisode(nextEpisode);
        } else {
          onExit();
        }
      } else {
        setNextCountdownSec(nextCountdownSec - 1);
      }
    }, 1000);
    return () => window.clearTimeout(id);
  }, [nextCountdownSec, nextEpisode, onExit, switchToEpisode]);

  // Subscribe once per mount to live mpv://state telemetry and save throttled resume history
  useEffect(() => {
    if (!isTauriRuntime()) return;
    let disposed = false;
    let unlistenFn: (() => void) | undefined;
    void listen<MpvStateEvent>('mpv://state', (ev) => {
      if (disposed) return;
      const st = ev.payload;
      const prevStore = usePlayerStore.getState();
      const selectedSub = st.tracks.find((t) => t.trackType === 'sub' && t.selected)?.id ?? null;
      const selectedAudio = st.tracks.find((t) => t.trackType === 'audio' && t.selected)?.id ?? null;

      setMpvUpdate({
        positionSec: st.positionSec,
        durationSec: st.durationSec,
        paused: st.paused,
        buffering: st.buffering,
        volume: st.volume,
        speed: st.speed,
        tracks: st.tracks,
        activeSubId: selectedSub,
        activeAudioId: selectedAudio,
      });

      if (autoSkipIntro && prevStore.skipIntervals.length > 0) {
        const iv = prevStore.skipIntervals.find(
          (s) => s.kind === 'op' && st.positionSec >= s.startSec && st.positionSec < s.endSec - 2
        );
        if (iv) {
          const key = `${iv.kind}:${iv.startSec}`;
          if (!autoSkippedKeysRef.current.has(key)) {
            autoSkippedKeysRef.current.add(key);
            void bridge.player.seek(iv.endSec, true);
            setAutoSkipToast('Auto-skipped Intro');
            if (autoSkipToastTimer.current) window.clearTimeout(autoSkipToastTimer.current);
            autoSkipToastTimer.current = window.setTimeout(() => setAutoSkipToast(null), 2600);
          }
        }
      }

      if (st.error) {
        if (smartFailoverEnabled) {
          const r = resolverRef.current;
          const evalOpts = r.evaluatedOptions;
          if (activeOptionIdRef.current && evalOpts.length > 1) {
            failedOptionIdsRef.current.add(activeOptionIdRef.current);
            r.markFailedOption(activeOptionIdRef.current);
            const fallbackOpt = evalOpts.find(
              (o) => !failedOptionIdsRef.current.has(o.id) && !o.stream.isTorrent
            );
            if (fallbackOpt) {
              activeOptionIdRef.current = fallbackOpt.id;
              stopPreviousTorrent(null);
              pendingStartPosRef.current = st.positionSec > 2 ? st.positionSec : undefined;
              setActiveSubtitles(fallbackOpt.stream.subtitles ?? []);
              setMpvUpdate({ failoverBanner: `Stream failed — switching to ${fallbackOpt.stream.name}...`, isP2pActive: false });
              setActiveSource({ url: fallbackOpt.stream.url, headers: fallbackOpt.stream.headers });
              return;
            }
          }
          if (activeSource.url) {
            failedCandidateUrlsRef.current.add(activeSource.url);
          }
          const nextCandIdx = activePayload.candidates.findIndex(
            (c, idx) => idx > candidateIdxRef.current && !failedCandidateUrlsRef.current.has(c.url) && !c.isTorrent
          );
          if (nextCandIdx >= 0) {
            const nextStream = activePayload.candidates[nextCandIdx];
            candidateIdxRef.current = nextCandIdx;
            setCandidateIdx(nextCandIdx);
            stopPreviousTorrent(null);
            setActiveSubtitles(nextStream.subtitles ?? []);
            setMpvUpdate({ failoverBanner: `Stream error — switching to ${nextStream.name}...`, isP2pActive: false });
            setActiveSource({ url: nextStream.url, headers: nextStream.headers });
            return;
          }
        }
        setMpvUpdate({ playbackError: st.error });
      }

      const now = Date.now();
      if (st.durationSec > 60 && st.positionSec > 5 && now - lastHistorySaveRef.current >= 10_000) {
        lastHistorySaveRef.current = now;
        upsertHistoryLocal({
          id: buildHistoryId(
            'default',
            activePayload.mediaId,
            activePayload.seasonNumber,
            activePayload.episodeNumber,
            activeProfileId
          ),
          mediaId: activePayload.mediaId,
          title: activePayload.title,
          episodeTitle: activePayload.episodeTitle,
          seasonNumber: activePayload.seasonNumber,
          episodeNumber: activePayload.episodeNumber,
          posterUrl: activePayload.posterUrl,
          backdropUrl: activePayload.backdropUrl,
          currentPositionMs: Math.round(st.positionSec * 1000),
          durationMs: Math.round(st.durationSec * 1000),
          lastWatchedTimestamp: now,
          isCompleted: st.positionSec / st.durationSec > 0.92,
          provider: 'default',
          mediaType: activePayload.mediaType,
          isDismissedFromContinueWatching: false,
          profileId: activeProfileId,
        });
      }

      if (prevStore.sleepTimerMode === 'episode' && st.durationSec > 60 && st.durationSec - st.positionSec <= 2) {
        setSleepTimer('off');
        setMpvUpdate({ paused: true, failoverBanner: 'Sleep timer: end of episode reached' });
        void bridge.player.setPaused(true);
        return;
      }

      if (
        autoPlayNextRef.current &&
        !upNextDismissedRef.current &&
        activePayload.mediaType === 'TV_SERIES' &&
        st.durationSec > 120 &&
        st.durationSec - st.positionSec <= 25 &&
        nextCountdownRef.current === null
      ) {
        setNextCountdownSec(countdownSettingRef.current);
      }
    }).then((fn) => {
      if (disposed) {
        fn();
      } else {
        unlistenFn = fn;
      }
    });

    return () => {
      disposed = true;
      if (unlistenFn) unlistenFn();
    };
  }, [activePayload, activeProfileId, autoSkipIntro, setMpvUpdate, setSleepTimer, smartFailoverEnabled, upsertHistoryLocal]);

  const togglePlay = useCallback(() => {
    if (isLocked) return;
    const next = !usePlayerStore.getState().paused;
    if (next) {
      flushHistoryNow();
    }
    setMpvUpdate({ paused: next });
    void bridge.player.setPaused(next);
    if (traktScrobbleEnabled && traktAccessToken) {
      const st = usePlayerStore.getState();
      const numericId = extractNumericTmdbId(activePayload.mediaId, activePayload.tmdbId);
      if (numericId != null && st.durationSec > 0) {
        void bridge.sync.traktScrobble({
          accessToken: traktAccessToken,
          action: next ? 'pause' : 'start',
          tmdbId: numericId,
          mediaType: activePayload.mediaType,
          progressPercent: (st.positionSec / st.durationSec) * 100,
          season: activePayload.seasonNumber,
          episode: activePayload.episodeNumber,
          customClientId: customTraktClientId || undefined,
        });
      }
    }
    resetIdleTimer();
  }, [
    activePayload.episodeNumber,
    activePayload.mediaId,
    activePayload.mediaType,
    activePayload.seasonNumber,
    activePayload.tmdbId,
    customTraktClientId,
    isLocked,
    resetIdleTimer,
    setMpvUpdate,
    traktAccessToken,
    traktScrobbleEnabled,
  ]);

  const seekDelta = useCallback(
    (delta: number) => {
      if (isLocked) return;
      void bridge.player.seek(delta, false);
      const label = delta >= 0 ? `+${delta}s` : `${delta}s`;
      setSeekFeedback({ label, side: delta >= 0 ? 'right' : 'left' });
      if (seekTimer.current) window.clearTimeout(seekTimer.current);
      seekTimer.current = window.setTimeout(() => setSeekFeedback(null), 650);
      resetIdleTimer();
    },
    [isLocked, resetIdleTimer, setSeekFeedback]
  );

  const toggleFullscreen = useCallback(() => {
    const next = !usePlayerStore.getState().isFullscreen;
    setMpvUpdate({ isFullscreen: next });
    void bridge.player.syncViewport(next);
  }, [setMpvUpdate]);

  const togglePip = useCallback(async () => {
    const next = !usePlayerStore.getState().isPip;
    setMpvUpdate({ isPip: next });
    if (!isTauriRuntime()) return;
    try {
      const win = getCurrentWindow();
      if (next) {
        const [size, pos] = await Promise.all([win.outerSize(), win.outerPosition()]);
        prevWindowBoundsRef.current = { size, pos };
        setMpvUpdate({ isFullscreen: false });
        void bridge.player.syncViewport(false);
        await win.setAlwaysOnTop(true);
        await win.setSize(new LogicalSize(448, 252));
      } else {
        await win.setAlwaysOnTop(false);
        if (prevWindowBoundsRef.current) {
          const { size, pos } = prevWindowBoundsRef.current;
          await win.setSize(size);
          await win.setPosition(pos);
          prevWindowBoundsRef.current = null;
        }
      }
    } catch {
      // ignore desktop resize capability fallback
    }
  }, [setMpvUpdate]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const tag = (document.activeElement as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') {
        if (e.key === 'Escape') {
          (document.activeElement as HTMLElement)?.blur();
        }
        return;
      }
      if (e.key === 'Escape') {
        const st = usePlayerStore.getState();
        if (st.activeSheet !== 'none') {
          st.setActiveSheet('none');
        } else if (st.episodePanelOpen) {
          st.setMpvUpdate({ episodePanelOpen: false });
        } else if (isFullscreen) {
          toggleFullscreen();
        } else {
          onExit();
        }
        return;
      }
      if (isLocked) return;

      const key = e.key.toLowerCase();
      const targetEl = e.target as HTMLElement | null;
      const onInteractiveBtn =
        tag === 'BUTTON' ||
        targetEl?.tagName === 'BUTTON' ||
        (typeof targetEl?.getAttribute === 'function' && targetEl.getAttribute('role') === 'button');
      if ((key === ' ' && !onInteractiveBtn) || key === 'k' || e.key === 'MediaPlayPause') {
        e.preventDefault();
        togglePlay();
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        seekDelta(seekIntervalSeconds);
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        seekDelta(-seekIntervalSeconds);
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        const nextVol = clampVolume(usePlayerStore.getState().volume + 5);
        setMpvUpdate({ volume: nextVol });
        showVolumeHud(nextVol);
        void bridge.player.setVolume(nextVol);
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        const nextVol = clampVolume(usePlayerStore.getState().volume - 5);
        setMpvUpdate({ volume: nextVol });
        showVolumeHud(nextVol);
        void bridge.player.setVolume(nextVol);
      } else if (key === 'f' || e.key === 'F11') {
        e.preventDefault();
        toggleFullscreen();
      } else if (key === 'm') {
        e.preventDefault();
        const curVol = usePlayerStore.getState().volume;
        const nextVol = curVol > 0 ? 0 : 100;
        setMpvUpdate({ volume: nextVol });
        showVolumeHud(nextVol);
        void bridge.player.setVolume(nextVol);
      } else if (e.key === 'MediaStop') {
        onExit();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isFullscreen, isLocked, onExit, seekDelta, seekIntervalSeconds, setMpvUpdate, showVolumeHud, toggleFullscreen, togglePlay]);

  const switchSource = useCallback(async (stream: StreamSource, opt?: EvaluatedStreamOption) => {
    flushHistoryNow();
    let resolvedUrl = stream.url;
    let nextTorrentId: number | null = null;
    let nextIsP2p = false;

    if (stream.isTorrent || resolvedUrl.startsWith('magnet:')) {
      const magnet = resolvedUrl.startsWith('magnet:')
        ? resolvedUrl
        : `magnet:?xt=urn:btih:${stream.infoHash ?? ''}`;
      const prefs = usePreferencesStore.getState();
      if (prefs.debridEnabled && prefs.debridApiKey.trim()) {
        try {
          const res = await bridge.debrid.resolveStream(prefs.activeDebridProvider, prefs.debridApiKey.trim(), magnet, {
            season: activePayload.seasonNumber,
            episode: activePayload.episodeNumber,
            fileIdx: stream.fileIdx ?? undefined,
          });
          resolvedUrl = res.url;
        } catch (err) {
          if (!prefs.p2pEnabled) {
            setMpvUpdate({ playbackError: err instanceof Error ? err.message : 'Debrid unrestrict failed' });
            return;
          }
        }
      }
      if (resolvedUrl.startsWith('magnet:') || (!resolvedUrl.startsWith('http') && stream.infoHash)) {
        if (!prefs.p2pEnabled) {
          setMpvUpdate({ playbackError: 'Enable P2P torrent streaming in Settings to play this magnet source.' });
          return;
        }
        try {
          const handle = await bridge.p2p.startStream(magnet, {
            season: activePayload.seasonNumber,
            episode: activePayload.episodeNumber,
            fileIdx: stream.fileIdx ?? undefined,
          });
          resolvedUrl = handle.localStreamUrl;
          nextTorrentId = handle.torrentId;
          nextIsP2p = true;
        } catch (err) {
          setMpvUpdate({ playbackError: err instanceof Error ? err.message : 'Failed to start P2P stream' });
          return;
        }
      }
    }

    stopPreviousTorrent(nextTorrentId);
    const idx = activePayload.candidates.findIndex((c) => c.url === stream.url);
    if (idx >= 0) {
      candidateIdxRef.current = idx;
      setCandidateIdx(idx);
    }
    pendingStartPosRef.current = usePlayerStore.getState().positionSec > 3 ? usePlayerStore.getState().positionSec : undefined;
    activeOptionIdRef.current = opt?.id;
    setActiveSubtitles(stream.subtitles ?? []);
    setActiveSource({ url: resolvedUrl, headers: stream.headers });
    setMpvUpdate({
      activeServerName: stream.name,
      activeResolutionLabel: opt?.resolutionLabel ?? stream.quality ?? 'Auto',
      isImaxStream: opt?.isImax ?? false,
      isP2pActive: nextIsP2p,
      p2pStats: null,
      playbackError: null,
      failoverBanner: null,
    });
  }, [activePayload.candidates, activePayload.episodeNumber, activePayload.seasonNumber, flushHistoryNow, setMpvUpdate, stopPreviousTorrent]);

  const imaxOption = useMemo(
    () => resolver.evaluatedOptions.find((o) => o.isImax) ?? null,
    [resolver.evaluatedOptions]
  );

  const subtitleLabel =
    activePayload.seasonNumber != null && activePayload.episodeNumber != null
      ? `S${activePayload.seasonNumber} · E${activePayload.episodeNumber}${activePayload.episodeTitle ? ` — ${activePayload.episodeTitle}` : ''}`
      : undefined;

  const seasonsList = useMemo(() => {
    const count = activePayload.seasonCount ?? resolver.resolvedMeta.seasonCount ?? 1;
    return Array.from({ length: Math.max(1, count) }, (_, i) => i + 1);
  }, [activePayload.seasonCount, resolver.resolvedMeta.seasonCount]);

  const fatalErrorMsg = playbackError || (resolver.error && !activeSource.url ? resolver.error : null);
  const allCandidates =
    resolver.evaluatedOptions.length > 0
      ? resolver.evaluatedOptions.map((o) => o.stream)
      : activePayload.candidates;

  return (
    <div
      ref={surfaceRef}
      data-testid="player-gesture-surface"
      onMouseMove={resetIdleTimer}
      onWheel={(e) => {
        if (isLocked) return;
        const nextVol = clampVolume(usePlayerStore.getState().volume + (e.deltaY < 0 ? 5 : -5));
        setMpvUpdate({ volume: nextVol });
        showVolumeHud(nextVol);
        void bridge.player.setVolume(nextVol);
      }}
      onPointerDown={(e) => {
        if (isLocked || !surfaceRef.current) return;
        try {
          surfaceRef.current.setPointerCapture(e.pointerId);
        } catch {
          // synthetic events in tests may lack active pointerId
        }
        const stNow = usePlayerStore.getState();
        const side = resolveDoubleClickSeekSide(e.clientX, surfaceRef.current.getBoundingClientRect());
        dragState.current = {
          startX: e.clientX,
          startY: e.clientY,
          side,
          startVal: side === 'left' ? stNow.brightnessOffset : stNow.volume,
          dragging: false,
        };
        if (hold2xTimer.current) window.clearTimeout(hold2xTimer.current);
        hold2xTimer.current = window.setTimeout(() => {
          if (dragState.current && !dragState.current.dragging && !usePlayerStore.getState().paused) {
            preHoldSpeedRef.current = usePlayerStore.getState().speed;
            setMpvUpdate({ speed: 2.0, isHold2x: true });
            void bridge.player.setSpeed(2.0);
          }
        }, 320);
      }}
      onPointerMove={(e) => {
        if (!dragState.current || isLocked) return;
        const dx = Math.abs(dragState.current.startX - e.clientX);
        const dy = dragState.current.startY - e.clientY;
        if (Math.abs(dy) < 12 && dx < 12) return;
        dragState.current.dragging = true;
        if (hold2xTimer.current) {
          window.clearTimeout(hold2xTimer.current);
          hold2xTimer.current = null;
        }
        if (Math.abs(dy) >= 12) {
          if (dragState.current.side === 'left') {
            const nextBright = clampBrightnessOffset(dragState.current.startVal + dy / 350);
            setMpvUpdate({ brightnessOffset: nextBright });
            void bridge.player.setBrightness(Math.round(nextBright * 100));
          } else {
            const nextVol = clampVolume(dragState.current.startVal + dy / 2);
            setMpvUpdate({ volume: nextVol });
            showVolumeHud(nextVol);
            void bridge.player.setVolume(nextVol);
          }
        }
      }}
      onPointerUp={(e) => {
        try {
          surfaceRef.current?.releasePointerCapture(e.pointerId);
        } catch {
          // ignore
        }
        const wasDragging = Boolean(dragState.current?.dragging);
        dragState.current = null;
        if (hold2xTimer.current) {
          window.clearTimeout(hold2xTimer.current);
          hold2xTimer.current = null;
        }
        if (usePlayerStore.getState().isHold2x) {
          const restoreSpeed = preHoldSpeedRef.current || 1.0;
          setMpvUpdate({ speed: restoreSpeed, isHold2x: false });
          void bridge.player.setSpeed(restoreSpeed);
        } else if (!wasDragging && !isLocked && e.target === surfaceRef.current) {
          if (usePlayerStore.getState().controlsVisible && usePlayerStore.getState().activeSheet === 'none') {
            setControlsVisible(false);
          } else {
            resetIdleTimer();
          }
        }
      }}
      onPointerCancel={(e) => {
        try {
          surfaceRef.current?.releasePointerCapture(e.pointerId);
        } catch {
          // ignore
        }
        dragState.current = null;
        if (hold2xTimer.current) {
          window.clearTimeout(hold2xTimer.current);
          hold2xTimer.current = null;
        }
        if (usePlayerStore.getState().isHold2x) {
          const restoreSpeed = preHoldSpeedRef.current || 1.0;
          setMpvUpdate({ speed: restoreSpeed, isHold2x: false });
          void bridge.player.setSpeed(restoreSpeed);
        }
      }}
      onClick={() => {
        if (!isLocked && !usePlayerStore.getState().controlsVisible) resetIdleTimer();
      }}
      onDoubleClick={(e) => {
        if (isLocked || !surfaceRef.current) return;
        const side = resolveDoubleClickSeekSide(e.clientX, surfaceRef.current.getBoundingClientRect());
        seekDelta(side === 'left' ? -seekIntervalSeconds : seekIntervalSeconds);
      }}
      className={`relative w-full h-full bg-transparent overflow-hidden select-none ${!controlsVisible ? 'cursor-none' : ''}`}
    >
      {seekFeedback && (
        <div
          className={`pointer-events-none absolute top-1/2 -translate-y-1/2 z-30 ${
            seekFeedback.side === 'left' ? 'left-16' : 'right-16'
          }`}
        >
          <GlassSurface radius="pill" className="px-4 py-2 text-sm font-bold text-white tabular-nums">
            {seekFeedback.label}
          </GlassSurface>
        </div>
      )}

      {volumeHud !== null && (
        <div className="pointer-events-none absolute top-16 left-8 z-30">
          <GlassSurface radius="pill" className="px-3.5 py-1.5 text-xs font-semibold text-white tabular-nums">
            Volume {volumeHud}%
          </GlassSurface>
        </div>
      )}

      {autoSkipToast && (
        <div className="pointer-events-none absolute bottom-32 right-8 z-30">
          <GlassSurface radius="pill" className="px-4 py-1.5 text-xs font-semibold text-[var(--accent-primary)]">
            {autoSkipToast}
          </GlassSurface>
        </div>
      )}

      {(buffering || (resolver.isSearchingStreams && !activeSource.url && !fatalErrorMsg)) && (
        <div className="absolute inset-0 flex items-center justify-center pointer-events-none z-10">
          <GlassSurface radius="pill" className="px-5 py-2.5 text-xs text-white flex items-center gap-2.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[var(--accent-primary)] animate-ping" />
            <span>
              {resolver.isSearchingStreams && !activeSource.url
                ? resolver.progress
                  ? `Finding best stream (${resolver.progress.done}/${resolver.progress.total})...`
                  : 'Resolving best stream automatically...'
                : 'Buffering stream...'}
            </span>
          </GlassSurface>
        </div>
      )}

      {fatalErrorMsg && (
        <div
          className="absolute inset-0 z-30 flex items-center justify-center bg-black/80 backdrop-blur-md p-6"
          onClick={(e) => e.stopPropagation()}
          onPointerDown={(e) => e.stopPropagation()}
        >
          <GlassSurface radius="card" className="bynge-glass-hud max-w-md w-full p-6 space-y-4 border border-white/15">
            <div className="flex items-center gap-3 text-[#FF453A]">
              {resolver.noProvidersInstalled ? <Wrench size={24} /> : <AlertTriangle size={24} />}
              <h3 className="text-base font-bold text-white">
                {resolver.noProvidersInstalled ? 'Streaming Provider Needed' : 'Playback Interrupted'}
              </h3>
            </div>
            <p className="text-xs text-[var(--text-secondary)] leading-relaxed">{fatalErrorMsg}</p>
            <div className="flex flex-wrap gap-2 pt-2">
              {resolver.noProvidersInstalled && onOpenPlugins ? (
                <PrimaryButton onClick={onOpenPlugins}>Open Plugins & Addons</PrimaryButton>
              ) : (
                <PrimaryButton
                  onClick={() => {
                    setMpvUpdate({ playbackError: null });
                    setResolveNonce((n) => n + 1);
                  }}
                >
                  Retry Stream
                </PrimaryButton>
              )}
              {allCandidates.length > 0 && (
                <SecondaryButton onClick={() => setMpvUpdate({ activeSheet: 'sources', playbackError: null })}>
                  Choose Source ({allCandidates.length})
                </SecondaryButton>
              )}
              {decoderMode !== 'sw' && (
                <SecondaryButton
                  onClick={() => {
                    updatePref('decoderMode', 'sw');
                    void bridge.player.setDecoder('sw');
                    setMpvUpdate({ playbackError: null });
                    setResolveNonce((n) => n + 1);
                  }}
                >
                  <WifiOff size={13} /> Try SW Decoder
                </SecondaryButton>
              )}
              <SecondaryButton onClick={onExit}>Go Back</SecondaryButton>
            </div>
          </GlassSurface>
        </div>
      )}

      <FailoverPill message={failoverBanner} />

      <SkipIntroConnected onSkipTo={(target) => void bridge.player.seek(target, true)} />

      <NextEpisodeCountdownOverlay
        visible={nextCountdownSec !== null && !isPip}
        secondsRemaining={nextCountdownSec ?? 0}
        nextEpisodeLabel={nextEpisode ? `S${nextEpisode.seasonNumber} · E${nextEpisode.episodeNumber}` : undefined}
        nextEpisodeTitle={nextEpisode?.title}
        thumbnailUrl={nextEpisode?.stillUrl ?? activePayload.backdropUrl}
        onPlayNextNow={() => {
          setNextCountdownSec(null);
          if (nextEpisode) {
            switchToEpisode(nextEpisode);
          } else {
            onExit();
          }
        }}
        onCancel={() => {
          upNextDismissedRef.current = true;
          setNextCountdownSec(null);
        }}
      />

      <PlayerControls
        title={activePayload.title}
        subtitleLabel={subtitleLabel}
        genres={activePayload.genres ?? resolver.resolvedMeta.genres}
        year={activePayload.year ?? resolver.resolvedMeta.year}
        hasEpisodes={activePayload.mediaType === 'TV_SERIES'}
        hasPrevEpisode={Boolean(prevEpisode)}
        hasNextEpisode={Boolean(nextEpisode)}
        streamCount={allCandidates.length}
        hasImaxStream={Boolean(imaxOption)}
        hasActiveUrl={Boolean(activeSource.url)}
        onExit={onExit}
        onTogglePlay={togglePlay}
        onSeekDelta={seekDelta}
        onSeekAbsolute={(sec) => void bridge.player.seek(sec, true)}
        onToggleFullscreen={toggleFullscreen}
        onTogglePip={() => void togglePip()}
        onSwitchImax={imaxOption ? () => switchSource(imaxOption.stream, imaxOption) : undefined}
        onPrevEpisode={prevEpisode ? () => switchToEpisode(prevEpisode) : undefined}
        onNextEpisode={nextEpisode ? () => switchToEpisode(nextEpisode) : undefined}
        onStartOver={() => {
          setMpvUpdate({ resumeNoticeSec: null });
          void bridge.player.seek(0, true);
        }}
        onOpenExternal={() => {
          if (activeSource.url) {
            void bridge.player.openInExternalPlayer(externalPlayerKind, activeSource.url, activePayload.title);
          }
        }}
        onCopyStreamUrl={() => {
          if (activeSource.url && navigator.clipboard) {
            void navigator.clipboard.writeText(activeSource.url).catch(() => {});
          }
        }}
      />

      <PlayerSheets
        title={activePayload.title}
        mediaId={activePayload.mediaId}
        tmdbId={activePayload.tmdbId}
        imdbId={activePayload.imdbId ?? resolver.resolvedMeta.imdbId}
        mediaType={activePayload.mediaType}
        seasonNumber={activePayload.seasonNumber}
        episodeNumber={activePayload.episodeNumber}
        currentUrl={activeSource.url}
        candidates={allCandidates}
        evaluatedOptions={resolver.evaluatedOptions}
        activeSubtitles={activeSubtitles}
        stremioSubtitles={resolver.stremioSubtitles}
        resolverProgress={resolver.progress}
        onSwitchSource={switchSource}
      />

      <EpisodesDrawer
        open={episodePanelOpen}
        seriesTitle={activePayload.title}
        mediaId={activePayload.mediaId}
        episodes={activeEpisodes}
        seasons={seasonsList}
        activeSeasonNumber={activePayload.seasonNumber}
        activeEpisodeNumber={activePayload.episodeNumber}
        onChangeSeason={(s) => void changeSeason(s)}
        onSelectEpisode={switchToEpisode}
        onClose={() => setMpvUpdate({ episodePanelOpen: false })}
      />
    </div>
  );
}
