import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  bridge,
  getAppVersion,
  type CatalogRow,
  type MediaItem,
  type PlaybackHistoryEntry,
  type WatchlistEntry,
  type WindowsUpdateInfo,
} from '../bridge/tauriBridge';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useLibraryStore } from '../state/useLibraryStore';
import { useProfileStore } from '../state/useProfileStore';
import { parseRegionPresetList } from '../streams/regionPresets';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';
import type { Top10Style } from '../theme/themeTokens';
import { HeroCarousel } from '../components/HeroCarousel';
import { Top10Row } from '../components/Top10Row';
import { ContinueWatchingRow } from '../components/ContinueWatchingRow';
import { ContentRow } from '../components/ContentRow';
import { MediaQuickActionsSheet } from '../components/MediaQuickActionsSheet';
import { HomeUpdateBanner } from '../components/HomeUpdateBanner';
import { OfflineBanner } from '../components/OfflineBanner';
import { GlassSurface, SecondaryButton } from '../components/GlassPrimitives';

export type HomeFilterTab = 'all' | 'movies' | 'tv' | 'anime' | 'trending';

export function HomeScreen({
  initialRows,
  top10StyleOverride,
  categoryOverride,
  onOpenDetails,
  onPlayNow,
  onResumeHistory,
  onOpenDownloads,
}: {
  initialRows?: CatalogRow[];
  top10StyleOverride?: Top10Style;
  categoryOverride?: HomeFilterTab;
  onOpenDetails: (item: MediaItem) => void;
  onPlayNow?: (item: MediaItem) => void;
  onResumeHistory?: (entry: PlaybackHistoryEntry) => void;
  onOpenSettings: () => void;
  onOpenUniverse?: () => void;
  onOpenProfile?: () => void;
  onOpenDownloads?: () => void;
}) {
  const {
    cardScaleMode,
    top10Style,
    sectionLabelStyle,
    customTmdbApiKey,
    contentRegionPresets,
    contentRegionPreset,
    stremioAddonUrls,
  } = usePreferencesStore();
  const { profiles, activeProfileId } = useProfileStore();
  const {
    watchlist,
    continueWatching,
    reminders,
    upsertWatchlistLocal,
    removeWatchlistLocal,
    dismissHistoryLocal,
    restoreHistoryLocal,
    clearHistoryLocal,
    toggleReminderLocal,
  } = useLibraryStore();

  const activeTab: HomeFilterTab = categoryOverride ?? 'all';
  const [rows, setRows] = useState<CatalogRow[]>(initialRows ?? []);
  const [loading, setLoading] = useState(!initialRows);
  const [progressiveBatch, setProgressiveBatch] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [hasMoreRails, setHasMoreRails] = useState(!initialRows);
  const [quickItem, setQuickItem] = useState<MediaItem | null>(null);
  const [hiddenItemIds, setHiddenItemIds] = useState<Set<string>>(() => new Set());
  const [updateInfo, setUpdateInfo] = useState<WindowsUpdateInfo | null>(null);
  const [bannerDismissed, setBannerDismissed] = useState(false);
  const [undoEntry, setUndoEntry] = useState<PlaybackHistoryEntry | null>(null);

  const loadMoreSentinelRef = useRef<HTMLDivElement>(null);
  const undoTimerRef = useRef<number | null>(null);
  const feedSeqRef = useRef(0);

  const activeProfile = profiles.find((p) => p.id === activeProfileId);
  const isKidsMode = activeProfile?.profileType === 'KIDS';
  const effectiveTop10Style = top10StyleOverride ?? top10Style;
  const presetsCsv = useMemo(
    () => parseRegionPresetList(contentRegionPresets, contentRegionPreset).join(','),
    [contentRegionPresets, contentRegionPreset]
  );

  // Deduplicate core rows across Trending & Popular (skip when initialRows fixture is passed in tests)
  const dedupeCatalogRows = useCallback((rawRows: CatalogRow[]): CatalogRow[] => {
    const top10Ids = new Set<string>();
    for (const r of rawRows) {
      if (r.isTop10) {
        for (const it of r.items) top10Ids.add(it.id);
      }
    }
    return rawRows.map((r) => {
      if (r.isTop10 || r.id.startsWith('prog_')) return r;
      const filtered = r.items.filter((it) => !top10Ids.has(it.id));
      return filtered.length >= 6 ? { ...r, items: filtered } : r;
    });
  }, []);

  useEffect(() => {
    feedSeqRef.current += 1;
    if (initialRows) {
      setRows(initialRows);
      setHasMoreRails(false);
      setLoadingMore(false);
      return;
    }
    let alive = true;
    const mySeq = feedSeqRef.current;
    setLoading(true);
    setLoadingMore(false);
    setProgressiveBatch(0);
    setHasMoreRails(activeTab !== 'anime');

    bridge.catalogs
      .getHomeFeed(presetsCsv, customTmdbApiKey || undefined, activeTab, stremioAddonUrls)
      .then((res) => {
        if (alive && feedSeqRef.current === mySeq) {
          setRows(dedupeCatalogRows(res));
        }
      })
      .finally(() => {
        if (alive && feedSeqRef.current === mySeq) setLoading(false);
      });

    return () => {
      alive = false;
      feedSeqRef.current += 1;
    };
  }, [initialRows, presetsCsv, customTmdbApiKey, activeTab, stremioAddonUrls, dedupeCatalogRows]);

  useEffect(() => {
    if (initialRows) return;
    let alive = true;
    const token = usePreferencesStore.getState().githubOtaToken;
    void getAppVersion().then((ver) => {
      void bridge.updater.checkWindowsUpdate(ver, token || undefined).then((u) => {
        if (alive) setUpdateInfo(u);
      });
    });
    return () => {
      alive = false;
    };
  }, [initialRows]);

  const loadNextProgressiveBatch = useCallback(async () => {
    if (initialRows || loading || loadingMore || !hasMoreRails || progressiveBatch >= 10) return;
    const mySeq = feedSeqRef.current;
    setLoadingMore(true);
    try {
      const more = await bridge.catalogs.getHomeProgressiveRails(
        presetsCsv,
        progressiveBatch,
        activeTab,
        customTmdbApiKey || undefined
      );
      if (feedSeqRef.current !== mySeq) return;
      if (more.length === 0) {
        setHasMoreRails(false);
      } else {
        setRows((prev) => {
          const existingIds = new Set(prev.map((r) => r.id));
          return [...prev, ...more.filter((r) => !existingIds.has(r.id))];
        });
        setProgressiveBatch((b) => b + 1);
      }
    } finally {
      if (feedSeqRef.current === mySeq) {
        setLoadingMore(false);
      }
    }
  }, [initialRows, loading, loadingMore, hasMoreRails, progressiveBatch, presetsCsv, activeTab, customTmdbApiKey]);

  useEffect(() => {
    const el = loadMoreSentinelRef.current;
    if (!el || initialRows || !hasMoreRails || typeof IntersectionObserver === 'undefined') return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          void loadNextProgressiveBatch();
        }
      },
      { rootMargin: '260px' }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [initialRows, hasMoreRails, loadNextProgressiveBatch]);

  useEffect(() => {
    return () => {
      if (undoTimerRef.current) window.clearTimeout(undoTimerRef.current);
    };
  }, []);

  const profileWatchlist = useMemo(
    () => watchlist.filter((w) => w.profileId === activeProfileId),
    [watchlist, activeProfileId]
  );

  const watchlistIds = useMemo(
    () => new Set(profileWatchlist.map((w) => w.mediaId)),
    [profileWatchlist]
  );

  const watchlistStatusMap = useMemo(() => {
    const m = new Map<string, WatchlistEntry['status']>();
    for (const w of profileWatchlist) m.set(w.mediaId, w.status);
    return m;
  }, [profileWatchlist]);

  const setWatchlistStatus = (item: MediaItem, status: WatchlistEntry['status'] | null) => {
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

  const toggleWatchlist = (item: MediaItem) => {
    if (watchlistIds.has(item.id)) {
      removeWatchlistLocal(item.id, activeProfileId);
    } else {
      setWatchlistStatus(item, 'TO_BE_WATCHED');
    }
  };

  const myListItems: MediaItem[] = useMemo(() => {
    return profileWatchlist
      .filter((w) => {
        if (activeTab === 'movies') return w.mediaType === 'MOVIE';
        if (activeTab === 'tv') return w.mediaType === 'TV_SERIES';
        return true;
      })
      .slice(0, 18)
      .map((w) => ({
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
      }));
  }, [activeTab, profileWatchlist]);

  const remindedIds = useMemo(
    () => new Set(reminders.filter((r) => r.profileId === activeProfileId).map((r) => r.mediaId)),
    [reminders, activeProfileId]
  );

  const handleToggleReminder = useCallback(
    (item: MediaItem) => {
      void toggleReminderLocal({
        profileId: activeProfileId,
        mediaId: item.id,
        tmdbId: extractNumericTmdbId(item.id, item.tmdbId),
        mediaType: item.mediaType,
        title: item.title,
        posterUrl: item.posterUrl,
        backdropUrl: item.backdropUrl,
        releaseDateIso: item.year ? `${item.year}-01-01` : undefined,
      });
    },
    [activeProfileId, toggleReminderLocal]
  );

  const filteredRows = useMemo(() => {
    let base = rows;
    if (isKidsMode && !initialRows) {
      const blockedRe = /\b(horror|crime|thriller|erotic|adult|gore|slasher)\b/i;
      base = base
        .filter((r) => !blockedRe.test(r.id) && !blockedRe.test(r.title))
        .map((r) => ({
          ...r,
          items: r.items.filter(
            (it) => !it.genres.some((g) => blockedRe.test(g))
          ),
        }))
        .filter((r) => r.items.length > 0);
    }
    if (hiddenItemIds.size === 0) return base;
    return base.map((r) => ({ ...r, items: r.items.filter((x) => !hiddenItemIds.has(x.id)) }));
  }, [hiddenItemIds, initialRows, isKidsMode, rows]);

  const heroItems = filteredRows.find((r) => r.items.length > 0)?.items ?? [];

  const handleDismissCw = (entry: PlaybackHistoryEntry) => {
    dismissHistoryLocal(entry.id);
    setUndoEntry(entry);
    if (undoTimerRef.current) window.clearTimeout(undoTimerRef.current);
    undoTimerRef.current = window.setTimeout(() => setUndoEntry(null), 5000);
  };

  return (
    <div className="h-full overflow-y-auto pb-28">
      <HeroCarousel
        items={heroItems}
        onOpenDetails={onOpenDetails}
        onPlayNow={onPlayNow}
        onToggleWatchlist={toggleWatchlist}
        onSetWatchlistStatus={setWatchlistStatus}
        onToggleReminder={handleToggleReminder}
        remindedIds={remindedIds}
        watchlistIds={watchlistIds}
        watchlistStatusMap={watchlistStatusMap}
      />

      <div className="max-w-[1440px] mx-auto px-8">
        <OfflineBanner onJumpToDownloads={onOpenDownloads} />

        {!bannerDismissed && updateInfo && (
          <HomeUpdateBanner
            update={updateInfo}
            onInstall={(url) => void bridge.updater.downloadAndLaunchInstaller(url)}
            onDismiss={() => setBannerDismissed(true)}
          />
        )}

      {undoEntry && (
        <div className="fixed bottom-24 left-1/2 -translate-x-1/2 z-40">
          <GlassSurface radius="pill" className="bynge-glass-hud px-4 py-2 text-xs text-white flex items-center gap-3">
            <span>Removed &ldquo;{undoEntry.title}&rdquo; from Continue Watching</span>
            <button
              type="button"
              onClick={() => {
                restoreHistoryLocal(undoEntry.id);
                setUndoEntry(null);
              }}
              className="text-[var(--accent-primary)] font-bold hover:underline cursor-pointer"
            >
              Undo
            </button>
          </GlassSurface>
        </div>
      )}

      <ContinueWatchingRow
        entries={continueWatching.filter((e) => e.profileId === activeProfileId)}
        cardScale={cardScaleMode}
        sectionStyle={sectionLabelStyle}
        onResume={(entry) => {
          if (onResumeHistory) {
            onResumeHistory(entry);
            return;
          }
          onOpenDetails({
            id: entry.mediaId,
            tmdbId: extractNumericTmdbId(entry.mediaId),
            title: entry.title,
            overview: '',
            mediaType: entry.mediaType ?? 'MOVIE',
            posterUrl: entry.posterUrl,
            backdropUrl: entry.backdropUrl,
            genres: [],
          });
        }}
        onDismissEntry={handleDismissCw}
        onClearAll={() => clearHistoryLocal(activeProfileId)}
      />

      {myListItems.length > 0 && (
        <ContentRow
          title="My List"
          eyebrow="IN YOUR LIBRARY"
          items={myListItems}
          cardScale={cardScaleMode}
          sectionStyle={sectionLabelStyle}
          onOpenDetails={onOpenDetails}
          onQuickAction={(it) => setQuickItem(it)}
        />
      )}

      {loading && filteredRows.length === 0 && (
        <div className="grid grid-cols-2 sm:grid-cols-4 md:grid-cols-6 gap-4 mt-4">
          {Array.from({ length: 12 }).map((_, i) => (
            <div key={i} className="aspect-[2/3] rounded-[12px] bynge-glass animate-pulse" />
          ))}
        </div>
      )}

      {!loading && filteredRows.length === 0 && (
        <div className="mt-16 rounded-[18px] bg-[#0E1117] border border-white/[0.08] p-10 text-center max-w-[520px] mx-auto space-y-4">
          <div
            className="text-xl font-bold text-[#EDF0F5]"
            style={{ fontFamily: 'var(--font-display)' }}
          >
            No catalog loaded
          </div>
          <p className="text-sm text-[#9CA3B2] leading-relaxed">
            Connect to the internet or launch inside the EIGHT desktop app to browse live TMDB catalogs and stream rails.
          </p>
          <div className="pt-1 flex justify-center gap-3">
            <button
              type="button"
              onClick={() => {
                setLoading(true);
                setHasMoreRails(activeTab !== 'anime');
                void bridge.catalogs
                  .getHomeFeed(presetsCsv, customTmdbApiKey || undefined, activeTab, stremioAddonUrls)
                  .then((res) => setRows(dedupeCatalogRows(res)))
                  .finally(() => setLoading(false));
              }}
              className="px-5 h-10 rounded-[10px] bg-[#F4F6FA] text-[#07080C] text-xs font-semibold hover:opacity-90 cursor-pointer"
            >
              Retry
            </button>
          </div>
        </div>
      )}

      {filteredRows.map((row) =>
        row.isTop10 ? (
          <Top10Row
            key={row.id}
            title={row.title}
            items={row.items}
            top10Style={effectiveTop10Style}
            sectionStyle={sectionLabelStyle}
            onOpenDetails={onOpenDetails}
            onQuickAction={(it) => setQuickItem(it)}
          />
        ) : (
          <ContentRow
            key={row.id}
            title={row.title}
            eyebrow={row.eyebrow}
            items={row.items}
            cardScale={cardScaleMode}
            sectionStyle={sectionLabelStyle}
            onOpenDetails={onOpenDetails}
            onQuickAction={(it) => setQuickItem(it)}
          />
        )
      )}

      {hasMoreRails && !initialRows && (
        <div ref={loadMoreSentinelRef} className="pt-4 pb-8 flex justify-center">
          <SecondaryButton
            onClick={() => void loadNextProgressiveBatch()}
            disabled={loadingMore}
            className="text-xs"
          >
            {loadingMore ? 'Loading more collections...' : 'Load More Collections'}
          </SecondaryButton>
        </div>
      )}
      </div>

      <MediaQuickActionsSheet
        item={quickItem}
        inWatchlist={quickItem ? watchlistIds.has(quickItem.id) : false}
        watchlistStatus={quickItem ? watchlistStatusMap.get(quickItem.id) : undefined}
        onClose={() => setQuickItem(null)}
        onOpenDetails={onOpenDetails}
        onPlayNow={onPlayNow}
        onToggleWatchlist={toggleWatchlist}
        onSetWatchlistStatus={setWatchlistStatus}
        onNotInterested={(it) =>
          setHiddenItemIds((prev) => new Set([...prev, it.id]))
        }
      />
    </div>
  );
}
