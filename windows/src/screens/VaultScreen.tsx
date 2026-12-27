import { useEffect, useMemo, useState } from 'react';
import { bridge, type DownloadItem, type MediaItem, type WatchlistEntry } from '../bridge/tauriBridge';
import { useLibraryStore, PLAYLIST_COLOR_TOKENS, type CustomPlaylist } from '../state/useLibraryStore';

const FOLDER_SWATCH: Record<string, string> = {
  slate: 'var(--folder-slate, #94A3B8)',
  indigo: 'var(--folder-indigo, #818CF8)',
  violet: 'var(--folder-violet, #A78BFA)',
  rose: 'var(--folder-rose, #FB7185)',
  amber: 'var(--folder-amber, #FBBF24)',
  emerald: 'var(--folder-emerald, #34D399)',
  sky: 'var(--folder-sky, #38BDF8)',
  teal: 'var(--folder-teal, #2DD4BF)',
};
import { useProfileStore } from '../state/useProfileStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';
import {
  FilterChip,
  GlassSurface,
  PosterCard,
  PrimaryButton,
  ProgressBarThin,
  SecondaryButton,
} from '../components/GlassPrimitives';
import {
  ArrowLeft,
  Calendar,
  Check,
  FolderOpen,
  HardDrive,
  Play,
  Plus,
  Trash2,
} from '../components/ByngeIcons';

type VaultTab = 'downloads' | 'saved' | 'playlists';
type SavedFilter = 'all' | 'TO_BE_WATCHED' | 'WATCHING' | 'COMPLETED' | 'history';
type SavedSort = 'recent' | 'rating' | 'year' | 'title';

function formatBytes(bytes: number): string {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.round(bytes / 1024)} KB`;
}

export function VaultScreen({
  onOpenDetails,
  onPlayOffline,
}: {
  onOpenDetails: (item: MediaItem) => void;
  onPlayOffline: (dl: DownloadItem) => void;
}) {
  const { cardScaleMode, customTmdbApiKey } = usePreferencesStore();
  const { activeProfileId } = useProfileStore();
  const {
    watchlist,
    continueWatching,
    playlists,
    reminders,
    createPlaylistLocal,
    updatePlaylistLocal,
    deletePlaylistLocal,
    removeWatchlistLocal,
    removeItemFromPlaylistLocal,
    toggleReminderLocal,
    refreshRemindersLocal,
  } = useLibraryStore();

  const [tab, setTab] = useState<VaultTab>('saved');
  const [savedFilter, setSavedFilter] = useState<SavedFilter>('all');
  const [savedSort, setSavedSort] = useState<SavedSort>('recent');
  const [offlineOnly, setOfflineOnly] = useState(false);
  const [selectMode, setSelectMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set());
  const [calendarOpen, setCalendarOpen] = useState(false);

  const [downloads, setDownloads] = useState<DownloadItem[]>([]);
  const [dlError, setDlError] = useState<string | null>(null);
  const [expandedSeries, setExpandedSeries] = useState<Set<string>>(() => new Set());
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [newPlaylistColor, setNewPlaylistColor] = useState<string>('slate');
  const [activePlaylistId, setActivePlaylistId] = useState<string | null>(null);

  const hasActiveDownloads = useMemo(
    () => downloads.some((d) => d.status === 'DOWNLOADING' || d.status === 'QUEUED'),
    [downloads]
  );

  useEffect(() => {
    setActivePlaylistId(null);
    setSelectedIds(new Set());
    setSelectMode(false);
  }, [activeProfileId]);

  useEffect(() => {
    let alive = true;
    const refresh = () =>
      bridge.downloads
        .list(activeProfileId)
        .then((list) => {
          if (alive) setDownloads(list);
        })
        .catch(() => {});
    void refresh();
    if (tab !== 'downloads' || !hasActiveDownloads) return;
    const timer = window.setInterval(() => {
      void refresh();
    }, 1000);
    return () => {
      alive = false;
      window.clearInterval(timer);
    };
  }, [tab, activeProfileId, hasActiveDownloads]);

  const profileWatchlist = useMemo(
    () => watchlist.filter((w) => w.profileId === activeProfileId),
    [watchlist, activeProfileId]
  );
  const profileHistory = useMemo(
    () => continueWatching.filter((h) => h.profileId === activeProfileId),
    [continueWatching, activeProfileId]
  );
  const profilePlaylists = useMemo(
    () => playlists.filter((p) => p.profileId === activeProfileId),
    [playlists, activeProfileId]
  );

  const offlineMediaIds = useMemo(
    () => new Set(downloads.filter((d) => d.status === 'COMPLETED').map((d) => d.mediaId)),
    [downloads]
  );

  // 3 System Playlists + Custom Playlists
  const systemPlaylists: CustomPlaylist[] = useMemo(() => {
    const mapEntry = (w: WatchlistEntry) => ({
      mediaId: w.mediaId,
      title: w.title,
      posterUrl: w.posterUrl,
      mediaType: w.mediaType,
      year: w.year,
    });
    return [
      {
        id: 'sys_watching',
        profileId: activeProfileId,
        name: 'Watching Now',
        items: profileWatchlist.filter((w) => w.status === 'WATCHING').map(mapEntry),
      },
      {
        id: 'sys_completed',
        profileId: activeProfileId,
        name: 'Completed',
        items: profileWatchlist.filter((w) => w.status === 'COMPLETED').map(mapEntry),
      },
      {
        id: 'sys_to_watch',
        profileId: activeProfileId,
        name: 'Up Next Queue',
        items: profileWatchlist.filter((w) => w.status === 'TO_BE_WATCHED').map(mapEntry),
      },
    ];
  }, [activeProfileId, profileWatchlist]);

  const allPlaylists = [...systemPlaylists, ...profilePlaylists];
  const openPlaylist = allPlaylists.find((p) => p.id === activePlaylistId) ?? null;

  const filteredSaved = useMemo(() => {
    let list = profileWatchlist.filter((w) => {
      if (savedFilter !== 'all' && savedFilter !== 'history' && w.status !== savedFilter) return false;
      if (offlineOnly && !offlineMediaIds.has(w.mediaId)) return false;
      return true;
    });
    list = [...list].sort((a, b) => {
      if (savedSort === 'rating') return (b.rating ?? 0) - (a.rating ?? 0);
      if (savedSort === 'year') return (b.year ?? 0) - (a.year ?? 0);
      if (savedSort === 'title') return a.title.localeCompare(b.title);
      return b.addedTimestamp - a.addedTimestamp;
    });
    return list;
  }, [offlineMediaIds, offlineOnly, profileWatchlist, savedFilter, savedSort]);

  // Storage bar stats
  const totalDownloadedBytes = downloads.reduce((acc, d) => acc + d.downloadedBytes, 0);
  const completedCount = downloads.filter((d) => d.status === 'COMPLETED').length;
  const activeCount = downloads.filter((d) => d.status === 'DOWNLOADING' || d.status === 'QUEUED').length;

  // Group series downloads
  const groupedDownloads = useMemo(() => {
    const seriesMap = new Map<string, DownloadItem[]>();
    const singles: DownloadItem[] = [];
    for (const dl of downloads) {
      if (dl.episodeLabel) {
        const arr = seriesMap.get(dl.mediaId) ?? [];
        arr.push(dl);
        seriesMap.set(dl.mediaId, arr);
      } else {
        singles.push(dl);
      }
    }
    return { seriesStacks: [...seriesMap.entries()], singles };
  }, [downloads]);

  const renderDownloadCard = (dl: DownloadItem) => {
    const frac = dl.totalBytes > 0 ? Math.min(1, dl.downloadedBytes / dl.totalBytes) : 0;
    return (
      <GlassSurface key={dl.id} radius="m" className="p-4 space-y-2.5">
        <div className="flex items-center justify-between gap-4">
          <div className="min-w-0">
            <div className="text-sm font-semibold text-white truncate">
              {dl.title} {dl.episodeLabel ? `· ${dl.episodeLabel}` : ''}
            </div>
            <div className="text-xs text-[var(--text-secondary)] tabular-nums">
              {dl.status} · {(frac * 100).toFixed(0)}% ({formatBytes(dl.downloadedBytes)}
              {dl.totalBytes > 0 ? ` / ${formatBytes(dl.totalBytes)}` : ''})
            </div>
            {dl.errorMessage && <div className="text-[11px] text-[#FF453A]">{dl.errorMessage}</div>}
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {dl.status === 'COMPLETED' && (
              <PrimaryButton className="h-8 px-3 text-xs" onClick={() => onPlayOffline(dl)}>
                <Play size={13} /> Play
              </PrimaryButton>
            )}
            {(dl.status === 'DOWNLOADING' || dl.status === 'QUEUED') && (
              <button
                type="button"
                onClick={() => {
                  setDlError(null);
                  void bridge.downloads
                    .pauseOrCancel(dl.id, false)
                    .then(() => bridge.downloads.list(activeProfileId).then(setDownloads))
                    .catch((e) => setDlError(e instanceof Error ? e.message : 'Pause failed'));
                }}
                className="bynge-glass px-3 h-8 rounded-full text-xs text-white cursor-pointer"
              >
                Pause
              </button>
            )}
            {(dl.status === 'PAUSED' || dl.status === 'FAILED') && (
              <button
                type="button"
                onClick={() => {
                  void bridge.downloads
                    .resume(dl.id)
                    .then(() => bridge.downloads.list(activeProfileId).then(setDownloads))
                    .catch((e) => setDlError(e instanceof Error ? e.message : 'Resume failed'));
                }}
                className="bynge-glass px-3 h-8 rounded-full text-xs text-[var(--accent-primary)] cursor-pointer"
              >
                {dl.status === 'FAILED' ? 'Retry' : 'Resume'}
              </button>
            )}
            <button
              type="button"
              aria-label="Open folder"
              onClick={() => {
                setDlError(null);
                void bridge.downloads
                  .revealInExplorer(dl.localPath)
                  .catch((e) => setDlError(e instanceof Error ? e.message : 'Could not open folder'));
              }}
              className="bynge-glass w-8 h-8 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white cursor-pointer"
            >
              <FolderOpen size={14} />
            </button>
            <button
              type="button"
              aria-label="Delete download"
              onClick={() => {
                setDlError(null);
                void bridge.downloads
                  .pauseOrCancel(dl.id, true)
                  .then(() => setDownloads((prev) => prev.filter((item) => item.id !== dl.id)))
                  .catch((e) => setDlError(e instanceof Error ? e.message : 'Delete failed'));
              }}
              className="bynge-glass w-8 h-8 rounded-full flex items-center justify-center text-[#FF453A] cursor-pointer"
            >
              <Trash2 size={14} />
            </button>
          </div>
        </div>
        <ProgressBarThin progress={frac} />
      </GlassSurface>
    );
  };

  return (
    <div className="h-full overflow-y-auto px-7 pt-6 pb-28 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="space-y-3">
          <h1 className="text-3xl font-bold text-[var(--text-primary)]">Library</h1>
          <div className="flex flex-wrap gap-2">
            <FilterChip active={tab === 'downloads'} onClick={() => setTab('downloads')}>
              Downloads
            </FilterChip>
            <FilterChip active={tab === 'saved'} onClick={() => setTab('saved')}>
              Saved
            </FilterChip>
            <FilterChip
              active={tab === 'playlists'}
              onClick={() => {
                setTab('playlists');
                setActivePlaylistId(null);
              }}
            >
              Playlists
            </FilterChip>
          </div>
        </div>

        <SecondaryButton
          className="h-9 px-4 text-xs"
          onClick={() => {
            const next = !calendarOpen;
            setCalendarOpen(next);
            if (next) {
              void refreshRemindersLocal(activeProfileId, customTmdbApiKey || undefined);
            }
          }}
        >
          <Calendar size={14} /> {calendarOpen ? 'Close Upcoming' : `Upcoming (${reminders.length})`}
        </SecondaryButton>
      </div>

      {/* 2x2 Live-Count Quick Tiles (100% real DB counts, no fake Recommend) */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 max-w-[920px]">
        <button
          type="button"
          onClick={() => {
            setTab('saved');
            setSavedFilter('history');
          }}
          className="p-4 rounded-[16px] bg-[var(--bg-surface-1,#0E1117)] border border-white/10 hover:border-white/25 text-left cursor-pointer"
        >
          <div className="text-[11px] uppercase tracking-wider text-[var(--text-secondary)]">History</div>
          <div className="text-2xl font-bold text-white font-mono tabular-nums mt-1">{profileHistory.length}</div>
        </button>
        <button
          type="button"
          onClick={() => {
            setTab('saved');
            setSavedFilter('COMPLETED');
          }}
          className="p-4 rounded-[16px] bg-[var(--bg-surface-1,#0E1117)] border border-white/10 hover:border-white/25 text-left cursor-pointer"
        >
          <div className="text-[11px] uppercase tracking-wider text-[var(--text-secondary)]">Completed</div>
          <div className="text-2xl font-bold text-white font-mono tabular-nums mt-1">
            {profileWatchlist.filter((w) => w.status === 'COMPLETED').length}
          </div>
        </button>
        <button
          type="button"
          onClick={() => setTab('downloads')}
          className="p-4 rounded-[16px] bg-[var(--bg-surface-1,#0E1117)] border border-white/10 hover:border-white/25 text-left cursor-pointer"
        >
          <div className="text-[11px] uppercase tracking-wider text-[var(--text-secondary)]">Downloads</div>
          <div className="text-2xl font-bold text-white font-mono tabular-nums mt-1">{downloads.length}</div>
        </button>
        <button
          type="button"
          onClick={() => {
            setTab('saved');
            setSavedFilter('all');
          }}
          className="p-4 rounded-[16px] bg-[var(--bg-surface-1,#0E1117)] border border-white/10 hover:border-white/25 text-left cursor-pointer"
        >
          <div className="text-[11px] uppercase tracking-wider text-[var(--text-secondary)]">Watchlist</div>
          <div className="text-2xl font-bold text-white font-mono tabular-nums mt-1">{profileWatchlist.length}</div>
        </button>
      </div>

      {calendarOpen && (
        <GlassSurface radius="card" className="p-5 space-y-3 max-w-[920px] border border-white/15">
          <div className="flex items-center justify-between gap-3">
            <div className="text-xs uppercase tracking-[0.16em] text-white font-semibold">
              Upcoming & Reminders
            </div>
            <button
              type="button"
              onClick={() => void refreshRemindersLocal(activeProfileId, customTmdbApiKey || undefined)}
              className="text-[11px] text-[var(--text-secondary)] hover:text-white cursor-pointer"
            >
              Refresh Dates
            </button>
          </div>
          {reminders.filter((r) => r.profileId === activeProfileId).length === 0 ? (
            <div className="text-xs text-[var(--text-tertiary)]">
              Tap Remind Me on unreleased titles to track live TMDB release dates & next episodes here.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              {reminders
                .filter((r) => r.profileId === activeProfileId)
                .map((rem) => (
                  <div
                    key={rem.id}
                    className="p-3 rounded-[12px] bg-white/[0.04] border border-white/10 flex items-center justify-between gap-3"
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-semibold text-white truncate">{rem.title}</div>
                      <div className="text-[11px] text-[var(--text-secondary)] font-mono tabular-nums">
                        {rem.bucket.replace('_', ' ')}
                        {rem.releaseDateIso ? ` · ${rem.releaseDateIso}` : ' · Date TBA'}
                        {rem.nextEpisodeLabel ? ` · ${rem.nextEpisodeLabel}` : ''}
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <button
                        type="button"
                        onClick={() =>
                          void toggleReminderLocal({
                            profileId: activeProfileId,
                            mediaId: rem.mediaId,
                            tmdbId: rem.tmdbId,
                            mediaType: rem.mediaType,
                            title: rem.title,
                            posterUrl: rem.posterUrl,
                            backdropUrl: rem.backdropUrl,
                            releaseDateIso: rem.releaseDateIso,
                            nextEpisodeLabel: rem.nextEpisodeLabel,
                          })
                        }
                        className="px-2.5 h-7 rounded-full bg-white/10 text-[10px] text-[var(--text-secondary)] hover:text-white cursor-pointer"
                      >
                        Remove
                      </button>
                      <PrimaryButton
                        className="h-7 px-3 text-[11px]"
                        onClick={() =>
                          onOpenDetails({
                            id: rem.mediaId,
                            tmdbId: rem.tmdbId ?? extractNumericTmdbId(rem.mediaId),
                            title: rem.title,
                            overview: '',
                            mediaType: rem.mediaType,
                            posterUrl: rem.posterUrl,
                            backdropUrl: rem.backdropUrl,
                            genres: [],
                          })
                        }
                      >
                        Open
                      </PrimaryButton>
                    </div>
                  </div>
                ))}
            </div>
          )}
        </GlassSurface>
      )}

      {/* TAB 1: DOWNLOADS */}
      {tab === 'downloads' && (
        <div className="space-y-4 max-w-[860px]">
          <GlassSurface radius="card" className="p-5 space-y-3 border border-white/12">
            <div className="flex items-center justify-between gap-4">
              <div className="flex items-center gap-2.5">
                <HardDrive size={18} className="text-[var(--accent-primary)]" />
                <div>
                  <div className="text-sm font-semibold text-white">Offline Vault Storage</div>
                  <div className="text-xs text-[var(--text-secondary)] tabular-nums">
                    {formatBytes(totalDownloadedBytes)} stored · {completedCount} completed · {activeCount} active
                  </div>
                </div>
              </div>
              {completedCount > 0 && (
                <SecondaryButton
                  className="h-8 px-3 text-xs"
                  onClick={() => {
                    setDlError(null);
                    const completed = downloads.filter((x) => x.status === 'COMPLETED');
                    void Promise.all(completed.map((d) => bridge.downloads.pauseOrCancel(d.id, true)))
                      .then(() => bridge.downloads.list(activeProfileId).then(setDownloads))
                      .catch((e) => setDlError(e instanceof Error ? e.message : 'Clear completed failed'));
                  }}
                >
                  Clear Completed
                </SecondaryButton>
              )}
            </div>
            {/* 64px Dual-Tone Storage Visual Bar */}
            <div className="h-4 w-full rounded-full bg-white/[0.06] overflow-hidden flex border border-white/10">
              <div
                className="h-full bg-gradient-to-r from-[var(--accent-primary)] to-sky-400 transition-all"
                style={{
                  width: `${Math.max(downloads.length > 0 ? 12 : 0, Math.min(100, (totalDownloadedBytes / (10 * 1024 * 1024 * 1024)) * 100))}%`,
                }}
              />
            </div>
          </GlassSurface>

          {dlError && <div className="text-xs text-[#FF453A]">{dlError}</div>}

          {downloads.length === 0 ? (
            <div className="text-sm text-[var(--text-tertiary)] pt-2">
              No active or offline downloads. Click Sources or Batch Download on any title.
            </div>
          ) : (
            <div className="space-y-3">
              {groupedDownloads.seriesStacks.map(([mediaId, eps]) => {
                const open = expandedSeries.has(mediaId);
                return (
                  <div key={mediaId} className="space-y-2">
                    <button
                      type="button"
                      onClick={() => {
                        setExpandedSeries((prev) => {
                          const next = new Set(prev);
                          if (next.has(mediaId)) next.delete(mediaId);
                          else next.add(mediaId);
                          return next;
                        });
                      }}
                      className="w-full p-4 rounded-[16px] bg-white/[0.05] border border-white/12 flex items-center justify-between text-left cursor-pointer hover:border-[var(--accent-primary)]/40"
                    >
                      <div>
                        <div className="text-sm font-semibold text-white">{eps[0].title}</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {eps.length} episode(s) · {formatBytes(eps.reduce((a, e) => a + e.downloadedBytes, 0))}
                        </div>
                      </div>
                      <span className="px-3 py-1 rounded-full bg-white/10 text-xs font-semibold text-white">
                        {open ? 'Hide' : 'Expand'}
                      </span>
                    </button>
                    {open && <div className="pl-4 space-y-2">{eps.map(renderDownloadCard)}</div>}
                  </div>
                );
              })}

              {groupedDownloads.singles.map(renderDownloadCard)}
            </div>
          )}
        </div>
      )}

      {/* TAB 2: SAVED (Watchlist + Status Filters + History + Batch Select) */}
      {tab === 'saved' && (
        <div className="space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-1.5">
              {(
                [
                  ['all', 'All Saved'],
                  ['TO_BE_WATCHED', 'To Watch'],
                  ['WATCHING', 'Watching'],
                  ['COMPLETED', 'Completed'],
                  ['history', 'History'],
                ] as Array<[SavedFilter, string]>
              ).map(([k, lbl]) => (
                <FilterChip
                  key={k}
                  active={savedFilter === k}
                  onClick={() => {
                    setSavedFilter(k);
                    setSelectMode(false);
                    setSelectedIds(new Set());
                  }}
                >
                  {lbl}
                </FilterChip>
              ))}
              <FilterChip active={offlineOnly} onClick={() => setOfflineOnly((v) => !v)}>
                Offline Only
              </FilterChip>
            </div>

            <div className="flex items-center gap-2">
              <select
                aria-label="Sort saved items"
                value={savedSort}
                onChange={(e) => setSavedSort(e.target.value as SavedSort)}
                className="bg-white/8 border border-white/15 rounded-xl px-3 py-1.5 text-xs text-white outline-none"
              >
                <option value="recent" className="bg-[#0B0E14]">Recent</option>
                <option value="rating" className="bg-[#0B0E14]">Rating</option>
                <option value="year" className="bg-[#0B0E14]">Year</option>
                <option value="title" className="bg-[#0B0E14]">Title</option>
              </select>

              {savedFilter !== 'history' && profileWatchlist.length > 0 && (
                <SecondaryButton
                  className="h-8 px-3 text-xs"
                  onClick={() => {
                    setSelectMode((v) => !v);
                    setSelectedIds(new Set());
                  }}
                >
                  {selectMode ? 'Done' : 'Select'}
                </SecondaryButton>
              )}
            </div>
          </div>

          {selectMode && selectedIds.size > 0 && (
            <GlassSurface radius="pill" className="px-4 py-2 flex items-center justify-between max-w-[520px]">
              <span className="text-xs text-white font-semibold">{selectedIds.size} selected</span>
              <button
                type="button"
                onClick={() => {
                  for (const id of selectedIds) removeWatchlistLocal(id, activeProfileId);
                  setSelectedIds(new Set());
                  setSelectMode(false);
                }}
                className="px-3 py-1 rounded-full bg-red-500/20 text-red-300 text-xs font-semibold cursor-pointer"
              >
                Remove Selected
              </button>
            </GlassSurface>
          )}

          {savedFilter === 'history' ? (
            <div className="space-y-3 max-w-[820px]">
              {profileHistory.length === 0 ? (
                <div className="text-sm text-[var(--text-tertiary)]">No playback history yet.</div>
              ) : (
                profileHistory.map((h) => (
                  <GlassSurface key={h.id} radius="m" className="p-4 flex items-center justify-between gap-4">
                    <div className="min-w-0">
                      <div className="text-sm font-semibold text-white truncate">{h.title}</div>
                      <div className="text-xs text-[var(--text-secondary)]">
                        {h.seasonNumber != null ? `S${h.seasonNumber} E${h.episodeNumber} · ` : ''}
                        {Math.round(h.currentPositionMs / 60000)}m watched
                      </div>
                    </div>
                    <PrimaryButton
                      className="h-8 px-4 text-xs"
                      onClick={() =>
                        onOpenDetails({
                          id: h.mediaId,
                          tmdbId: extractNumericTmdbId(h.mediaId),
                          title: h.title,
                          overview: '',
                          mediaType: h.mediaType ?? 'MOVIE',
                          posterUrl: h.posterUrl,
                          backdropUrl: h.backdropUrl,
                          genres: [],
                        })
                      }
                    >
                      Open
                    </PrimaryButton>
                  </GlassSurface>
                ))
              )}
            </div>
          ) : (
            <div className="flex flex-wrap gap-5">
              {filteredSaved.length === 0 ? (
                <div className="text-sm text-[var(--text-tertiary)]">
                  Your saved vault is empty. Right-click or open any title to save it.
                </div>
              ) : (
                filteredSaved.map((w) => {
                  const isSel = selectedIds.has(w.mediaId);
                  return (
                    <div key={w.mediaId} className="relative">
                      <PosterCard
                        title={w.title}
                        posterUrl={w.posterUrl}
                        year={w.year}
                        rating={w.rating}
                        badge={w.status === 'WATCHING' ? 'WATCHING' : w.status === 'COMPLETED' ? 'DONE' : undefined}
                        scale={cardScaleMode}
                        onClick={() => {
                          if (selectMode) {
                            setSelectedIds((prev) => {
                              const next = new Set(prev);
                              if (next.has(w.mediaId)) next.delete(w.mediaId);
                              else next.add(w.mediaId);
                              return next;
                            });
                          } else {
                            onOpenDetails({
                              id: w.mediaId,
                              tmdbId: extractNumericTmdbId(w.mediaId),
                              title: w.title,
                              overview: '',
                              mediaType: w.mediaType,
                              posterUrl: w.posterUrl,
                              backdropUrl: w.backdropUrl,
                              rating: w.rating,
                              year: w.year,
                              genres: [],
                            });
                          }
                        }}
                      />
                      {selectMode && (
                        <div
                          className={`pointer-events-none absolute top-2 right-2 w-6 h-6 rounded-full border flex items-center justify-center ${
                            isSel
                              ? 'bg-[var(--accent-primary)] border-[var(--accent-primary)] text-[#05070B]'
                              : 'bg-black/60 border-white/40 text-transparent'
                          }`}
                        >
                          <Check size={12} />
                        </div>
                      )}
                    </div>
                  );
                })
              )}
            </div>
          )}
        </div>
      )}

      {/* TAB 3: PLAYLISTS (System Playlists + PlaylistMosaic + Detail View) */}
      {tab === 'playlists' && (
        <div className="space-y-5 max-w-[920px]">
          {openPlaylist ? (
            <div className="space-y-4">
              <div className="flex items-center justify-between gap-4">
                <div className="flex items-center gap-3">
                  <button
                    type="button"
                    onClick={() => setActivePlaylistId(null)}
                    className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-white cursor-pointer"
                  >
                    <ArrowLeft size={16} />
                  </button>
                  <div>
                    <h2 className="text-xl font-bold text-white">{openPlaylist.name}</h2>
                    <div className="text-xs text-[var(--text-secondary)]">
                      {openPlaylist.items.length} item(s)
                    </div>
                  </div>
                </div>
                {!openPlaylist.id.startsWith('sys_') && (
                  <div className="flex items-center gap-2">
                    <div className="flex items-center gap-1">
                      {PLAYLIST_COLOR_TOKENS.map((tok) => (
                        <button
                          key={tok}
                          type="button"
                          aria-label={`Set folder color ${tok}`}
                          onClick={() => updatePlaylistLocal(activeProfileId, openPlaylist.id, { colorToken: tok })}
                          className={`w-4 h-4 rounded-full cursor-pointer ${
                            (openPlaylist.colorToken ?? 'slate') === tok ? 'ring-2 ring-white' : 'opacity-60 hover:opacity-100'
                          }`}
                          style={{ backgroundColor: FOLDER_SWATCH[tok] }}
                        />
                      ))}
                    </div>
                    <SecondaryButton
                      className="h-8 px-3 text-xs text-[#FF453A]"
                      onClick={() => {
                        deletePlaylistLocal(activeProfileId, openPlaylist.id);
                        setActivePlaylistId(null);
                      }}
                    >
                      <Trash2 size={13} /> Delete Folder
                    </SecondaryButton>
                  </div>
                )}
              </div>

              <div className="flex flex-wrap gap-5">
                {openPlaylist.items.length === 0 ? (
                  <div className="text-sm text-[var(--text-tertiary)]">
                    No items in this playlist yet. Use &ldquo;Add to Playlist&rdquo; on any Details screen.
                  </div>
                ) : (
                  openPlaylist.items.map((it) => (
                    <div key={it.mediaId} className="relative group">
                      <PosterCard
                        title={it.title}
                        posterUrl={it.posterUrl}
                        year={it.year}
                        scale={cardScaleMode}
                        onClick={() =>
                          onOpenDetails({
                            id: it.mediaId,
                            tmdbId: extractNumericTmdbId(it.mediaId),
                            title: it.title,
                            overview: '',
                            mediaType: it.mediaType,
                            posterUrl: it.posterUrl,
                            year: it.year,
                            genres: [],
                          })
                        }
                      />
                      {!openPlaylist.id.startsWith('sys_') && (
                        <button
                          type="button"
                          aria-label={`Remove ${it.title}`}
                          onClick={() => removeItemFromPlaylistLocal(activeProfileId, openPlaylist.id, it.mediaId)}
                          className="opacity-0 group-hover:opacity-100 transition-opacity absolute top-2 right-2 w-7 h-7 rounded-full bg-black/80 text-[#FF453A] flex items-center justify-center cursor-pointer"
                        >
                          <Trash2 size={12} />
                        </button>
                      )}
                    </div>
                  ))
                )}
              </div>
            </div>
          ) : (
            <>
              <form
                className="flex flex-wrap items-center gap-3 max-w-[760px]"
                onSubmit={(e) => {
                  e.preventDefault();
                  if (!newPlaylistName.trim()) return;
                  createPlaylistLocal(activeProfileId, newPlaylistName.trim(), newPlaylistColor);
                  setNewPlaylistName('');
                }}
              >
                <input
                  value={newPlaylistName}
                  onChange={(e) => setNewPlaylistName(e.target.value)}
                  placeholder="New folder name..."
                  className="flex-1 min-w-[200px] px-4 h-10 rounded-full bg-white/[0.06] border border-white/12 text-xs text-white focus:outline-none focus:border-[var(--border-focus)]"
                />
                <div className="flex items-center gap-1.5" role="group" aria-label="Folder color">
                  {PLAYLIST_COLOR_TOKENS.map((tok) => (
                    <button
                      key={tok}
                      type="button"
                      aria-label={`Color ${tok}`}
                      onClick={() => setNewPlaylistColor(tok)}
                      className={`w-5 h-5 rounded-full cursor-pointer transition-transform ${
                        newPlaylistColor === tok ? 'ring-2 ring-white scale-110' : 'opacity-70 hover:opacity-100'
                      }`}
                      style={{ backgroundColor: FOLDER_SWATCH[tok] }}
                    />
                  ))}
                </div>
                <PrimaryButton type="submit" className="h-10 px-5 text-xs">
                  <Plus size={14} /> New Folder
                </PrimaryButton>
              </form>

              <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-4">
                {allPlaylists.map((pl) => {
                  const posters = pl.items.slice(0, 4).map((x) => x.posterUrl);
                  const swatch = FOLDER_SWATCH[pl.colorToken ?? 'slate'] ?? FOLDER_SWATCH.slate;
                  return (
                    <button
                      key={pl.id}
                      type="button"
                      onClick={() => setActivePlaylistId(pl.id)}
                      className="bynge-press bynge-glass rounded-[18px] p-4 text-left space-y-3 hover:border-white/30 cursor-pointer"
                    >
                      {/* 2x2 PlaylistMosaic */}
                      <div className="grid grid-cols-2 gap-1 h-28 rounded-[12px] overflow-hidden bg-black/40 border border-white/10">
                        {[0, 1, 2, 3].map((slot) => (
                          <div key={slot} className="bg-white/[0.05] overflow-hidden">
                            {posters[slot] && (
                              <img src={posters[slot]!} alt="" loading="lazy" decoding="async" className="w-full h-full object-cover" />
                            )}
                          </div>
                        ))}
                      </div>
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2 min-w-0">
                          <span className="w-2.5 h-2.5 rounded-full shrink-0" style={{ backgroundColor: swatch }} />
                          <div className="text-sm font-semibold text-white truncate">{pl.name}</div>
                        </div>
                        <span className="text-[11px] text-[var(--text-secondary)] font-mono font-semibold tabular-nums shrink-0">
                          {pl.items.length}
                        </span>
                      </div>
                    </button>
                  );
                })}
              </div>
            </>
          )}
        </div>
      )}
    </div>
  );
}
