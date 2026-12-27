import { useEffect, useRef, useState } from 'react';
import { bridge, type MediaItem, type PluginScraper, type PluginSearchResult } from '../bridge/tauriBridge';
import { DEFAULT_STREMIO_ADDONS, usePreferencesStore } from '../state/usePreferencesStore';
import { ByngeModal, GlassSurface, PosterCard, SecondaryButton } from './GlassPrimitives';
import { Sparkles } from './ByngeIcons';

export function InPluginSearchModal({
  open,
  initialQuery,
  onClose,
  onOpenDetails,
}: {
  open: boolean;
  initialQuery: string;
  onClose: () => void;
  onOpenDetails: (item: MediaItem) => void;
}) {
  const { cardScaleMode, customTmdbApiKey, stremioAddonUrls } = usePreferencesStore();
  const [query, setQuery] = useState(initialQuery);
  const [plugins, setPlugins] = useState<PluginScraper[]>([]);
  const [addonResults, setAddonResults] = useState<PluginSearchResult[]>([]);
  const [tmdbResults, setTmdbResults] = useState<MediaItem[]>([]);
  const [loading, setLoading] = useState(false);
  const runIdRef = useRef(0);

  useEffect(() => {
    setQuery(initialQuery);
  }, [initialQuery]);

  const runDeepSearch = async (targetQuery?: string) => {
    const clean = (targetQuery ?? query).trim();
    if (!clean) return;
    const myRun = ++runIdRef.current;
    // Always clear stale results on a new query.
    setAddonResults([]);
    setTmdbResults([]);
    setLoading(true);
    try {
      const addonList = Array.from(new Set([...stremioAddonUrls, ...DEFAULT_STREMIO_ADDONS]));
      const [pluginHits, movies, series] = await Promise.all([
        bridge.plugins.searchMedia(clean, addonList).catch(() => [] as PluginSearchResult[]),
        bridge.catalogs.searchMedia(clean, 'MOVIE', customTmdbApiKey || undefined).catch(() => [] as MediaItem[]),
        bridge.catalogs.searchMedia(clean, 'TV_SERIES', customTmdbApiKey || undefined).catch(() => [] as MediaItem[]),
      ]);
      if (runIdRef.current !== myRun) return;
      setAddonResults(pluginHits);
      const seen = new Set<string>();
      const merged: MediaItem[] = [];
      for (const item of [...movies, ...series]) {
        if (seen.has(item.id)) continue;
        seen.add(item.id);
        merged.push(item);
      }
      setTmdbResults(merged);
    } finally {
      if (runIdRef.current === myRun) {
        setLoading(false);
      }
    }
  };

  useEffect(() => {
    if (!open) return;
    void bridge.plugins.list().then((list) => setPlugins(list.filter((p) => p.enabled)));
    if (initialQuery.trim()) {
      void runDeepSearch(initialQuery);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  if (!open) return null;

  return (
    <ByngeModal open={open} title="Cross-Addon & Catalog Search" onClose={onClose} maxWidthClass="max-w-[820px]">
      <div className="space-y-4">
        <div className="flex gap-2">
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') void runDeepSearch();
            }}
            placeholder="Exact movie/series/anime title..."
            className="flex-1 h-10 px-4 rounded-full bg-black/45 border border-white/15 text-xs text-white focus:outline-none focus:border-[var(--border-focus)]"
          />
          <SecondaryButton className="h-10 px-4 text-xs" onClick={() => void runDeepSearch()} disabled={loading}>
            <Sparkles size={13} /> {loading ? 'Searching...' : 'Search'}
          </SecondaryButton>
        </div>

        <GlassSurface radius="m" className="p-3 text-[11px] text-[var(--text-secondary)]">
          Searching <strong className="text-white">{stremioAddonUrls.length || DEFAULT_STREMIO_ADDONS.length}</strong> catalog addons
          {' · '}
          <strong className="text-white">{plugins.length}</strong> active stream providers
          {plugins.length > 0 ? ` (${plugins.slice(0, 6).map((p) => p.name).join(', ')}${plugins.length > 6 ? '...' : ''})` : ''}
        </GlassSurface>

        <div className="max-h-96 overflow-y-auto space-y-5 pt-1">
          {addonResults.length > 0 && (
            <div className="space-y-2.5">
              <div className="text-[11px] font-semibold uppercase tracking-wider text-[var(--text-secondary)]">
                Addon Search Hits ({addonResults.length})
              </div>
              <div className="flex flex-wrap gap-4">
                {addonResults.map((hit) => (
                  <PosterCard
                    key={`${hit.sourceAddon}:${hit.id}`}
                    title={hit.title}
                    posterUrl={hit.posterUrl}
                    year={hit.year}
                    rating={hit.rating}
                    badge={hit.sourceAddon}
                    scale={cardScaleMode}
                    onClick={() => {
                      onClose();
                      onOpenDetails({
                        id: hit.id,
                        tmdbId: hit.tmdbId,
                        imdbId: hit.imdbId,
                        title: hit.title,
                        overview: hit.overview,
                        mediaType: hit.mediaType,
                        posterUrl: hit.posterUrl,
                        backdropUrl: hit.backdropUrl,
                        rating: hit.rating,
                        year: hit.year,
                        genres: [],
                      });
                    }}
                  />
                ))}
              </div>
            </div>
          )}

          {tmdbResults.length > 0 && (
            <div className="space-y-2.5">
              <div className="text-[11px] font-semibold uppercase tracking-wider text-[var(--text-secondary)]">
                TMDB Index ({tmdbResults.length})
              </div>
              <div className="flex flex-wrap gap-4">
                {tmdbResults.map((item) => (
                  <PosterCard
                    key={item.id}
                    title={item.title}
                    posterUrl={item.posterUrl}
                    year={item.year}
                    rating={item.rating}
                    badge={item.mediaType === 'TV_SERIES' ? 'TV' : undefined}
                    scale={cardScaleMode}
                    onClick={() => {
                      onClose();
                      onOpenDetails(item);
                    }}
                  />
                ))}
              </div>
            </div>
          )}

          {!loading && addonResults.length === 0 && tmdbResults.length === 0 && (
            <div className="text-xs text-[var(--text-tertiary)] py-6 w-full text-center">
              Enter a title and press Search to query enabled Stremio search catalogs + TMDB simultaneously.
            </div>
          )}
        </div>
      </div>
    </ByngeModal>
  );
}
