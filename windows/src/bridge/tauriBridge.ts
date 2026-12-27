import { invoke } from '@tauri-apps/api/core';
import { getVersion } from '@tauri-apps/api/app';

export interface WatchlistEntry {
  mediaId: string;
  profileId: string;
  title: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  mediaType: string;
  rating?: number | null;
  year?: number | null;
  status: string;
  addedTimestamp: number;
  isDirty?: boolean;
  isDeleted?: boolean;
  clientUpdatedAtMs?: number;
}

export interface PlaybackHistoryEntry {
  id: string;
  mediaId: string;
  title: string;
  episodeTitle?: string | null;
  seasonNumber?: number | null;
  episodeNumber?: number | null;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  currentPositionMs: number;
  durationMs: number;
  lastWatchedTimestamp: number;
  isCompleted: boolean;
  provider?: string | null;
  mediaType?: string | null;
  episodeData?: string | null;
  isDismissedFromContinueWatching: boolean;
  profileId: string;
}

export interface BackupSummary {
  exportedAt: number;
  preferencesCount: number;
  profilesCount: number;
  savedContentCount: number;
  historyCount: number;
}

export interface UserProfile {
  id: string;
  name: string;
  profileType: 'ADMIN' | 'STANDARD' | 'KIDS' | 'GUEST';
  avatarId: string;
  hasPin?: boolean;
  pinHash?: string | null;
  createdAtMs?: number;
  isActive?: boolean;
}

export interface WindowsUpdateInfo {
  tagName: string;
  versionName: string;
  releaseTitle: string;
  changelog: string;
  publishedAt: string;
  installerUrl: string | null;
  installerSizeBytes: number;
  hasUpdate: boolean;
}

export interface MediaItem {
  id: string;
  tmdbId?: number | null;
  imdbId?: string | null;
  title: string;
  overview: string;
  mediaType: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  logoUrl?: string | null;
  rating?: number | null;
  year?: number | null;
  genres: string[];
}

export interface CastMember {
  id: number;
  name: string;
  character: string;
  profileUrl?: string | null;
}

export interface EpisodeItem {
  seasonNumber: number;
  episodeNumber: number;
  title: string;
  overview: string;
  stillUrl?: string | null;
  airDate?: string | null;
  runtimeMinutes?: number | null;
}

export interface MediaDetails {
  item: MediaItem;
  tagline?: string | null;
  runtimeMinutes?: number | null;
  seasonCount: number;
  seasons: number[];
  trailerYoutubeKey?: string | null;
  cast: CastMember[];
  recommendations: MediaItem[];
}

export interface CatalogRow {
  id: string;
  title: string;
  eyebrow?: string | null;
  isTop10: boolean;
  items: MediaItem[];
}

export interface TrailerStreamResult {
  streamUrl: string;
  mimeType: string;
  qualityLabel: string;
  audioUrl?: string | null;
}

export interface PluginScraper {
  id: string;
  repositoryUrl: string;
  repoId: string;
  name: string;
  description: string;
  version: string;
  filename: string;
  supportedTypes: string[];
  enabled: boolean;
  hasSettings: boolean;
  logo?: string | null;
}

export interface StreamSubtitle {
  url: string;
  lang: string;
  label?: string | null;
  headers?: Record<string, string>;
  mimeType?: string | null;
}

export interface StreamSource {
  name: string;
  title: string;
  url: string;
  quality?: string | null;
  size?: string | null;
  headers: Record<string, string>;
  subtitles: StreamSubtitle[];
  providerId?: string | null;
  isTorrent: boolean;
  seeders?: number | null;
  infoHash?: string | null;
  fileIdx?: number | null;
  trackers?: string[];
  language?: string | null;
  streamType?: string | null;
  hdrType?: string | null;
  codec?: string | null;
  audioFormat?: string | null;
}

export interface StremioSubtitleItem {
  url: string;
  lang: string;
  label?: string | null;
}

export interface ReminderEntry {
  id: string;
  profileId: string;
  mediaId: string;
  tmdbId?: number | null;
  mediaType: string;
  title: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  releaseDateIso?: string | null;
  nextEpisodeLabel?: string | null;
  createdAtMs: number;
  lastCheckedMs: number;
  bucket: 'TODAY' | 'THIS_WEEK' | 'UPCOMING' | 'TBA' | 'RELEASED' | string;
}

export interface ReminderToggleInput {
  profileId: string;
  mediaId: string;
  tmdbId?: number | null;
  mediaType: string;
  title: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  releaseDateIso?: string | null;
  nextEpisodeLabel?: string | null;
}

export interface PluginSearchResult {
  id: string;
  tmdbId?: number | null;
  imdbId?: string | null;
  title: string;
  overview: string;
  mediaType: string;
  posterUrl?: string | null;
  backdropUrl?: string | null;
  year?: number | null;
  rating?: number | null;
  sourceAddon: string;
}

export interface PlaylistEntryPayload {
  id: string;
  profileId: string;
  name: string;
  description?: string | null;
  colorToken?: string;
  createdAtMs: number;
  updatedAtMs: number;
}

export interface PlaylistItemEntryPayload {
  playlistId: string;
  mediaId: string;
  title: string;
  posterUrl?: string | null;
  mediaType: string;
  year?: number | null;
  positionOrder: number;
  addedAtMs: number;
}

export interface PlaylistWithItems {
  id: string;
  profileId: string;
  name: string;
  description?: string | null;
  colorToken?: string;
  createdAtMs: number;
  updatedAtMs: number;
  items: PlaylistItemEntryPayload[];
}

export interface SubDlSubtitleTrack {
  url: string;
  language: string;
  label: string;
  hearingImpaired: boolean;
}

export interface SkipInterval {
  kind: string;
  startSec: number;
  endSec: number;
}

export interface DownloadItem {
  id: string;
  profileId: string;
  mediaId: string;
  title: string;
  episodeLabel?: string | null;
  posterUrl?: string | null;
  sourceUrl: string;
  localPath: string;
  totalBytes: number;
  downloadedBytes: number;
  status: 'QUEUED' | 'DOWNLOADING' | 'PAUSED' | 'COMPLETED' | 'FAILED';
  errorMessage?: string | null;
  createdAtMs: number;
}

export interface P2pStreamHandle {
  torrentId: number;
  infoHash: string;
  fileIdx: number;
  fileName: string;
  totalBytes: number;
  localStreamUrl: string;
}

export interface P2pStats {
  torrentId: number;
  downloadedBytes: number;
  totalBytes: number;
  downloadKbps: number;
  uploadKbps: number;
  livePeers: number;
  bufferPercent: number;
}

export interface StreamProbeResult {
  latencyMs: number;
  probedSpeedBps: number;
  healthCategory: 'EXCELLENT' | 'AVERAGE' | 'POOR' | 'UNWATCHABLE';
  statusCode: number;
  contentType: string;
  finalUrl: string;
  looksHtml: boolean;
  detectedHls: boolean;
}

export interface MpvTrack {
  id: number;
  trackType: 'video' | 'audio' | 'sub';
  title?: string | null;
  lang?: string | null;
  selected: boolean;
}

export interface MpvStateEvent {
  positionSec: number;
  durationSec: number;
  paused: boolean;
  buffering: boolean;
  eofReached: boolean;
  volume: number;
  speed: number;
  tracks: MpvTrack[];
  error?: string | null;
}

const VALID_DEFAULT_AVATARS = new Set([
  'default1',
  'default2',
  'default3',
  'default4',
  'default5',
  'default6',
  'default7',
  'default8',
]);

export function normalizeAvatarId(rawId?: string | null): string {
  const trimmed = (rawId ?? '').trim();
  if (!trimmed) return 'default1';
  if (
    trimmed.startsWith('data:image/') ||
    trimmed.startsWith('custom:') ||
    trimmed.startsWith('file://') ||
    trimmed.startsWith('content://') ||
    trimmed.startsWith('/')
  ) {
    return trimmed;
  }
  const clean = trimmed.replace(/\.(png|webp)$/i, '').toLowerCase();
  return VALID_DEFAULT_AVATARS.has(clean) ? clean : 'default1';
}

export function buildHistoryId(
  provider: string | null | undefined,
  mediaId: string,
  seasonNumber?: number | null,
  episodeNumber?: number | null,
  profileId = 'default_user'
): string {
  const cleanProv = (provider?.trim() || 'default').toLowerCase();
  if (seasonNumber != null && episodeNumber != null) {
    return `${profileId}::${cleanProv}::${mediaId}_s${seasonNumber}_e${episodeNumber}`;
  }
  return `${profileId}::${cleanProv}::${mediaId}`;
}

export function isTauriRuntime(): boolean {
  return typeof window !== 'undefined' && '__TAURI_INTERNALS__' in window;
}

export async function safeInvoke<T>(
  cmd: string,
  args?: Record<string, unknown>,
  fallback?: T
): Promise<T> {
  if (!isTauriRuntime()) {
    if (fallback !== undefined) return fallback;
    throw new Error(`Tauri runtime unavailable for ${cmd}`);
  }
  return invoke<T>(cmd, args);
}

export async function safeInvokeVoid(
  cmd: string,
  args?: Record<string, unknown>
): Promise<void> {
  if (!isTauriRuntime()) return;
  await invoke<void>(cmd, args);
}

export async function getAppVersion(): Promise<string> {
  if (!isTauriRuntime()) return '2.0.0';
  try {
    return await getVersion();
  } catch {
    return '2.0.0';
  }
}

export const bridge = {
  ping: () => safeInvoke<string>('ping_backend', undefined, 'eight-windows-ok'),
  windowReady: () => safeInvokeVoid('window_ready'),
  db: {
    getWatchlist: (profileId: string) =>
      safeInvoke<WatchlistEntry[]>('db_get_watchlist', { profileId }, []),
    upsertWatchlist: (entry: WatchlistEntry) =>
      safeInvokeVoid('db_upsert_watchlist', {
        entry: {
          isDirty: true,
          isDeleted: false,
          clientUpdatedAtMs: Date.now(),
          ...entry,
        },
      }),
    removeWatchlist: (mediaId: string, profileId: string) =>
      safeInvokeVoid('db_remove_watchlist', { mediaId, profileId }),
    getContinueWatching: (profileId: string) =>
      safeInvoke<PlaybackHistoryEntry[]>('db_get_continue_watching', { profileId }, []),
    upsertHistory: (entry: PlaybackHistoryEntry) =>
      safeInvokeVoid('db_upsert_history', {
        entry: {
          isDirty: true,
          isDeleted: false,
          clientUpdatedAtMs: Date.now(),
          ...entry,
        },
      }),
    setPreference: (key: string, profileId: string, valueType: string, valueRaw: string) =>
      safeInvokeVoid('db_set_preference', { key, profileId, valueType, valueRaw }),
    getAllPreferences: (profileId: string) =>
      safeInvoke<Record<string, [string, string]>>('db_get_all_preferences', { profileId }, {}),
    getPlaylists: (profileId: string) =>
      safeInvoke<PlaylistWithItems[]>('db_get_playlists', { profileId }, []),
    upsertPlaylist: (playlist: PlaylistEntryPayload) =>
      safeInvokeVoid('db_upsert_playlist', { playlist }),
    deletePlaylist: (playlistId: string, profileId: string) =>
      safeInvokeVoid('db_delete_playlist', { playlistId, profileId }),
    addPlaylistItem: (item: PlaylistItemEntryPayload) =>
      safeInvokeVoid('db_add_playlist_item', { item }),
    removePlaylistItem: (playlistId: string, mediaId: string) =>
      safeInvokeVoid('db_remove_playlist_item', { playlistId, mediaId }),
  },
  profiles: {
    list: () => safeInvoke<UserProfile[]>('profiles_list', undefined, []),
    verifyPin: (profileId: string, pin: string) =>
      safeInvoke<boolean>('profiles_verify_pin', { profileId, pin }, true),
    create: (name: string, profileType: string, avatarId: string, pin?: string) =>
      safeInvoke<UserProfile>('profiles_create', { name, profileType, avatarId, pin }),
    switchProfile: (profileId: string, currentPin?: string) =>
      safeInvokeVoid('profiles_switch', { profileId, currentPin }),
    update: (params: {
      profileId: string;
      name: string;
      avatarId: string;
      pinAction?: 'keep' | 'set' | 'clear';
      newPin?: string;
      currentPin?: string;
    }) => safeInvoke<UserProfile>('profiles_update', params),
    deleteProfile: (profileId: string, currentPin?: string) =>
      safeInvokeVoid('profiles_delete', { profileId, currentPin }),
  },
  updater: {
    checkWindowsUpdate: (currentVersion = '1.2.0', githubToken?: string) =>
      safeInvoke<WindowsUpdateInfo>('check_windows_update', { currentVersion, githubToken }, {
        tagName: `win-v${currentVersion}`,
        versionName: currentVersion,
        releaseTitle: 'Up to date',
        changelog: '',
        publishedAt: '',
        installerUrl: null,
        installerSizeBytes: 0,
        hasUpdate: false,
      }),
    downloadAndLaunchInstaller: (url: string) =>
      safeInvokeVoid('download_and_launch_installer', { url }),
  },
  catalogs: {
    getHomeFeed: (
      region = 'GLOBAL',
      customTmdbKey?: string,
      filterTab = 'all',
      stremioAddons?: string[]
    ) =>
      safeInvoke<CatalogRow[]>(
        'get_home_feed',
        { region, filterTab, stremioAddons, customTmdbKey },
        []
      ),
    getHomeProgressiveRails: (
      region = 'GLOBAL',
      batchIndex: number,
      filterTab = 'all',
      customTmdbKey?: string
    ) =>
      safeInvoke<CatalogRow[]>(
        'get_home_progressive_rails',
        { region, filterTab, batchIndex, customTmdbKey },
        []
      ),
    discoverMedia: (params: {
      mediaFilter: string;
      genreId?: number;
      year?: number;
      sortBy?: string;
      page?: number;
      isAnime?: boolean;
      customTmdbKey?: string;
    }) => safeInvoke<MediaItem[]>('discover_media', params, []),
    searchMedia: (query: string, mediaFilter = 'ALL', customTmdbKey?: string) =>
      safeInvoke<MediaItem[]>('search_media', { query, mediaFilter, customTmdbKey }, []),
    getDetails: (tmdbId: number, mediaType: string, customTmdbKey?: string) =>
      safeInvoke<MediaDetails>('get_media_details', { tmdbId, mediaType, customTmdbKey }),
    getEpisodes: (tmdbId: number, seasonNumber: number, customTmdbKey?: string) =>
      safeInvoke<EpisodeItem[]>('get_episode_list', { tmdbId, seasonNumber, customTmdbKey }, []),
    getTrailerStream: (youtubeKey: string) =>
      safeInvoke<TrailerStreamResult | null>('get_trailer_stream', { youtubeKey }, null),
    getStremioStreams: async (addonBaseUrl: string, mediaType: string, mediaId: string): Promise<StreamSource[]> => {
      const raw = await safeInvoke<
        Array<{
          name: string;
          title: string;
          url?: string | null;
          infoHash?: string | null;
          fileIdx?: number | null;
          headers?: Record<string, string>;
          sources?: string[];
          subtitles?: Array<{ url: string; lang: string; label?: string | null }>;
        }>
      >('get_stremio_streams', { addonBaseUrl, mediaType, mediaId }, []);
      return raw.map((s) => {
        const cleanUrl = (s.url ?? '').trim();
        const isTorrent = !cleanUrl && Boolean(s.infoHash);
        const resolvedUrl = cleanUrl || (s.infoHash ? `magnet:?xt=urn:btih:${s.infoHash}` : '');
        return {
          name: s.name,
          title: s.title,
          url: resolvedUrl,
          headers: s.headers ?? {},
          subtitles: (s.subtitles ?? []).map((sub) => ({
            url: sub.url,
            lang: sub.lang,
            label: sub.label ?? null,
          })),
          providerId: 'stremio',
          isTorrent,
          infoHash: s.infoHash ?? undefined,
          fileIdx: s.fileIdx ?? undefined,
          trackers: s.sources ?? undefined,
        };
      });
    },
    getStremioSubtitles: (addonBaseUrl: string, mediaType: string, mediaId: string) =>
      safeInvoke<StremioSubtitleItem[]>('get_stremio_subtitles', { addonBaseUrl, mediaType, mediaId }, []),
    searchSubdl: (params: {
      tmdbId?: string;
      imdbId?: string;
      mediaType: string;
      season?: number;
      episode?: number;
      language: string;
      customSubdlKey?: string;
    }) => safeInvoke<SubDlSubtitleTrack[]>('search_subdl_subtitles', params, []),
    getSkipIntervals: (malId: number, episode: number, title?: string) =>
      safeInvoke<SkipInterval[]>('get_skip_intervals', { malId, episode, title }, []),
  },
  net: {
    probeStream: (url: string, headers: Record<string, string>) =>
      safeInvoke<StreamProbeResult>('net_probe_stream', { url, headers }, {
        latencyMs: 250,
        probedSpeedBps: 0,
        healthCategory: 'AVERAGE',
        statusCode: 200,
        contentType: '',
        finalUrl: url,
        looksHtml: false,
        detectedHls: false,
      }),
  },
  plugins: {
    installRepo: (manifestUrl: string) =>
      safeInvoke<PluginScraper[]>('plugins_install_repo', { manifestUrl }, []),
    syncCuratedRepos: (forceRefresh = false) =>
      safeInvoke<PluginScraper[]>('plugins_sync_curated_repos', { forceRefresh }, []),
    list: () => safeInvoke<PluginScraper[]>('plugins_list', undefined, []),
    setEnabled: (scraperId: string, enabled: boolean) =>
      safeInvokeVoid('plugins_set_enabled', { scraperId, enabled }),
    setSetting: (scraperId: string, key: string, value: string) =>
      safeInvokeVoid('plugins_set_setting', { scraperId, key, value }),
    deleteRepo: (repoUrlOrId: string) =>
      safeInvokeVoid('plugins_delete_repo', { repoUrlOrId }),
    importLocalJs: (name: string, filename: string, code: string) =>
      safeInvoke<PluginScraper>('plugins_import_local_js', { name, filename, code }),
    testScraper: (scraperId: string) =>
      safeInvoke<{ ok: boolean; streamCount: number; latencyMs: number; sampleName?: string | null; error?: string | null }>(
        'plugins_test_scraper',
        { scraperId }
      ),
    getLogs: () => safeInvoke<string[]>('plugins_get_logs', undefined, []),
    cancelAll: () => safeInvokeVoid('plugins_cancel_all'),
    executeStreams: (params: {
      scraperId: string;
      tmdbId: string;
      mediaType: string;
      season?: number;
      episode?: number;
      tmdbApiKey?: string;
      freekzToken?: string;
      extraArgsJson?: string;
    }) => safeInvoke<StreamSource[]>('plugins_execute_streams', params, []),
    searchMedia: (query: string, stremioAddons: string[]) =>
      safeInvoke<PluginSearchResult[]>('plugins_search_media', { query, stremioAddons }, []),
  },
  reminders: {
    toggle: (input: ReminderToggleInput) =>
      safeInvoke<boolean>('reminders_toggle', { input }, false),
    list: (profileId: string) =>
      safeInvoke<ReminderEntry[]>('reminders_list', { profileId }, []),
    refreshDates: (profileId: string, customTmdbKey?: string) =>
      safeInvoke<ReminderEntry[]>('reminders_refresh_dates', { profileId, customTmdbKey }, []),
  },
  debrid: {
    resolveStream: (
      provider: string,
      apiKey: string,
      magnetOrHash: string,
      opts?: { season?: number; episode?: number; fileIdx?: number }
    ) =>
      safeInvoke<{ url: string; filename: string; provider: string }>('debrid_resolve_stream', {
        provider,
        apiKey,
        magnetOrHash,
        season: opts?.season,
        episode: opts?.episode,
        fileIdx: opts?.fileIdx,
      }),
  },
  p2p: {
    startStream: (
      magnetOrUrl: string,
      opts?: { season?: number; episode?: number; fileIdx?: number }
    ) =>
      safeInvoke<P2pStreamHandle>('p2p_start_stream', {
        magnetOrUrl,
        season: opts?.season,
        episode: opts?.episode,
        fileIdx: opts?.fileIdx,
      }),
    getStats: (torrentId: number) =>
      safeInvoke<P2pStats>('p2p_get_stats', { torrentId }),
    stopStream: (torrentId: number) =>
      safeInvokeVoid('p2p_stop_stream', { torrentId }),
    clearCache: () => safeInvokeVoid('p2p_clear_cache'),
  },
  downloads: {
    enqueue: (params: {
      profileId: string;
      mediaId: string;
      title: string;
      episodeLabel?: string;
      posterUrl?: string;
      sourceUrl: string;
      headers: Record<string, string>;
      customDir?: string;
    }) => safeInvoke<DownloadItem>('downloads_enqueue', params),
    resume: (downloadId: string) =>
      safeInvokeVoid('downloads_resume', { downloadId }),
    list: (profileId: string) => safeInvoke<DownloadItem[]>('downloads_list', { profileId }, []),
    pauseOrCancel: (downloadId: string, deleteRow: boolean) =>
      safeInvokeVoid('downloads_pause_or_cancel', { downloadId, deleteRow }),
    revealInExplorer: (localPath: string) =>
      safeInvokeVoid('downloads_reveal_in_explorer', { localPath }),
  },
  sync: {
    traktDeviceCode: (customClientId?: string) =>
      safeInvoke<{ device_code: string; user_code: string; verification_url: string; expires_in: number; interval: number }>(
        'sync_trakt_device_code',
        { customClientId }
      ),
    traktPollToken: (deviceCode: string, customClientId?: string, customClientSecret?: string) =>
      safeInvoke<{ access_token: string; refresh_token: string } | null>('sync_trakt_poll_token', {
        deviceCode,
        customClientId,
        customClientSecret,
      }),
    traktScrobble: (params: {
      accessToken: string;
      action: 'start' | 'pause' | 'stop';
      tmdbId: number;
      mediaType: string;
      progressPercent: number;
      season?: number;
      episode?: number;
      customClientId?: string;
    }) => safeInvokeVoid('sync_trakt_scrobble', params),
    simklOAuth: (customClientId?: string) =>
      safeInvoke<{ access_token: string }>('sync_simkl_oauth', { customClientId }),
    exportBackup: (destPath: string) =>
      safeInvoke<string>('backup_export_json', { destPath }),
    inspectBackup: (path: string) =>
      safeInvoke<{ isValid: boolean; errorMessage?: string | null; summary?: BackupSummary | null }>('backup_inspect_json', { path }),
    importBackup: (path: string) =>
      safeInvoke<BackupSummary>('backup_import_json', { path }),
  },
  player: {
    open: (payload: {
      url: string;
      title: string;
      headers: Record<string, string>;
      hardwareDecode: boolean;
      audioPassthrough: boolean;
      startPositionSec?: number;
      fullscreen?: boolean;
      initialVolume?: number;
      initialSpeed?: number;
      initialAspect?: string;
      initialDsp?: string;
      initialAudioDelayMs?: number;
      initialSubDelayMs?: number;
      initialBrightness?: number;
      imaxPicture?: boolean;
      autoCrop?: boolean;
      maxVideoHeight?: number;
      preferredAudioLang?: string;
      preferredSubLang?: string;
      externalSubs?: Array<{
        url: string;
        headers?: Record<string, string>;
        lang?: string;
        label?: string;
      }>;
    }) => safeInvokeVoid('player_open', { payload }),
    setPaused: (paused: boolean) => safeInvokeVoid('player_set_paused', { paused }),
    seek: (seconds: number, exact = false) => safeInvokeVoid('player_seek', { seconds, exact }),
    setVolume: (volume: number) => safeInvokeVoid('player_set_volume', { volume }),
    setSpeed: (speed: number) => safeInvokeVoid('player_set_speed', { speed }),
    setAudioTrack: (trackId: number) => safeInvokeVoid('player_set_audio_track', { trackId }),
    setSubTrack: (trackId: number | null) => safeInvokeVoid('player_set_sub_track', { trackId }),
    addExternalSub: (pathOrUrl: string, headers?: Record<string, string>) =>
      safeInvokeVoid('player_add_external_sub', { pathOrUrl, headers }),
    setDelays: (audioMs: number, subMs: number) => safeInvokeVoid('player_set_delays', { audioMs, subMs }),
    setAspect: (mode: 'fit' | 'fill' | '16:9' | '21:9' | 'imax' | 'stretch') => safeInvokeVoid('player_set_aspect', { mode }),
    setDsp: (preset: string) => safeInvokeVoid('player_set_dsp', { preset }),
    setBrightness: (value: number) => safeInvokeVoid('player_set_brightness', { value }),
    setDecoder: (mode: 'auto' | 'hw' | 'sw') => safeInvokeVoid('player_set_decoder', { mode }),
    setPictureMode: (autoCrop: boolean, imaxPicture: boolean) =>
      safeInvokeVoid('player_set_picture_mode', { autoCrop, imaxPicture }),
    setSubStyle: (style: { sizePx: number; color: string; background: boolean; outline: boolean }) =>
      safeInvokeVoid('player_set_sub_style', { style }),
    syncViewport: (fullscreen: boolean) => safeInvokeVoid('player_sync_viewport', { fullscreen }),
    stopAndHide: () => safeInvokeVoid('player_stop_and_hide'),
    openInExternalPlayer: (playerKind: 'vlc' | 'mpv' | 'mpc_hc', url: string, title: string) =>
      safeInvokeVoid('open_in_external_player', { playerKind, url, title }),
  },
};
