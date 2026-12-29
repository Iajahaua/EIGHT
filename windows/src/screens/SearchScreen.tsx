import { useEffect, useMemo, useRef, useState } from 'react';
import { bridge, type MediaItem, type PluginSearchResult } from '../bridge/tauriBridge';
import { DEFAULT_STREMIO_ADDONS, usePreferencesStore } from '../state/usePreferencesStore';
import { useProfileStore } from '../state/useProfileStore';
import { InPluginSearchModal } from '../components/InPluginSearchModal';
import { FilterChip, GlassSurface, PosterCard, PrimaryButton, SecondaryButton } from '../components/GlassPrimitives';
import { Play, Search, Sliders, Sparkles, Star, X } from '../components/ByngeIcons';

type MediaTypeFilter = 'ALL' | 'MOVIE' | 'TV_SERIES' | 'ANIME';
type SortMode = 'popularity' | 'rating' | 'newest';

const GENRE_TILES: Array<{ id: number; name: string; gradient: string }> = [
  { id: 28, name: 'Action', gradient: 'from-[#2A2226] via-[#1B1820] to-[#0E1117]' },
  { id: 878, name: 'Sci-Fi', gradient: 'from-[#1B2B3A] via-[#131C28] to-[#0E1117]' },
  { id: 18, name: 'Drama', gradient: 'from-[#292234] via-[#191622] to-[#0E1117]' },
  { id: 53, name: 'Thriller', gradient: 'from-[#1D2B2F] via-[#131D22] to-[#0E1117]' },
  { id: 16, name: 'Anime', gradient: 'from-[#2E2036] via-[#1D1624] to-[#0E1117]' },
  { id: 35, name: 'Comedy', gradient: 'from-[#2A291C] via-[#1B1B15] to-[#0E1117]' },
];

const TMDB_GENRES: Array<{ id: number; name: string }> = [
  { id: 0, name: 'All Genres' },
  { id: 28, name: 'Action' },
  { id: 12, name: 'Adventure' },
  { id: 16, name: 'Animation' },
  { id: 35, name: 'Comedy' },
  { id: 80, name: 'Crime' },
  { id: 99, name: 'Documentary' },
  { id: 18, name: 'Drama' },
  { id: 10751, name: 'Family' },
  { id: 14, name: 'Fantasy' },
  { id: 27, name: 'Horror' },
  { id: 9648, name: 'Mystery' },
  { id: 10749, name: 'Romance' },
  { id: 878, name: 'Sci-Fi' },
  { id: 53, name: 'Thriller' },
];

const YEARS: Array<{ value: number; label: string }> = [
  { value: 0, label: 'Any Year' },
  { value: 2026, label: '2026' },
  { value: 2025, label: '2025' },
  { value: 2024, label: '2024' },
  { value: 2023, label: '2023' },
  { value: 2022, label: '2022' },
  { value: 2021, label: '2021' },
  { value: 2020, label: '2020' },
  { value: 2019, label: '2019' },
  { value: 2018, label: '2018' },
  { value: 2015, label: '2015' },
  { value: 2010, label: '2010' },
];

export function SearchScreen({
  initialResults,
  onOpenDetails,
  onPlayNow,
}: {
  initialResults?: MediaItem[];
  onOpenDetails: (item: MediaItem) => void;
  onPlayNow?: (item: MediaItem) => void;
}) {
  const { cardScaleMode, customTmdbApiKey, stremioAddonUrls } = usePreferencesStore();
  const { profiles, activeProfileId } = useProfileStore();
  const isKids = profiles.find((p) => p.id === activeProfileId)?.profileType === 'KIDS';

  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<MediaTypeFilter>('ALL');
  const [genreId, setGenreId] = useState<number>(0);
  const [year, setYear] = useState<number>(0);
  const [sortBy, setSortBy] = useState<SortMode>('popularity');
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [deepSearchOpen, setDeepSearchOpen] = useState(false);
  const [searchPluginsEnabled, setSearchPluginsEnabled] = useState(false);
  const [pluginResults, setPluginResults] = useState<PluginSearchResult[]>([]);
  const [results, setResults] = useState<MediaItem[]>(initialResults ?? []);
  const [discoverFallback, setDiscoverFallback] = useState<MediaItem[]>([]);
  const [recentQueries, setRecentQueries] = useState<string[]>([]);
  const [clearedRecentBackup, setClearedRecentBackup] = useState<string[] | null>(null);
  const [loading, setLoading] = useState(false);

  const inputRef = useRef<HTMLInputElement>(null);
  const reqSeqRef = useRef(0);
  const undoTimerRef = useRef<number | null>(null);

  useEffect(() => {
    inputRef.current?.focus();
    void bridge.db.getAllPreferences(activeProfileId).then((prefs) => {
      const raw = prefs.recent_searches_json?.[1];
      if (raw) {
        try {
          const parsed = JSON.parse(raw);
          if (Array.isArray(parsed)) setRecentQueries(parsed.map(String).slice(0, 10));
        } catch {
          // ignore
        }
      }
    });
  }, [activeProfileId]);

  const persistRecent = (next: string[]) => {
    setRecentQueries(next);
    void bridge.db.setPreference('recent_searches_json', activeProfileId, 'STRING', JSON.stringify(next));
  };

  useEffect(() => {
    if (initialResults) return;
    const trimmed = query.trim();
    const seq = ++reqSeqRef.current;

    if (!trimmed) {
      setLoading(true);
      const effectiveGenre = isKids && genreId === 0 ? 10751 : genreId;
      const runDiscover = async () => {
        if (filter === 'ALL') {
          const [mov, tv] = await Promise.all([
            bridge.catalogs.discoverMedia({
              mediaFilter: 'MOVIE',
              genreId: effectiveGenre > 0 ? effectiveGenre : undefined,
              year: year > 0 ? year : undefined,
              sortBy,
              page: 1,
              isAnime: false,
              customTmdbKey: customTmdbApiKey || undefined,
            }),
            bridge.catalogs.discoverMedia({
              mediaFilter: 'TV_SERIES',
              genreId: effectiveGenre > 0 ? effectiveGenre : undefined,
              year: year > 0 ? year : undefined,
              sortBy,
              page: 1,
              isAnime: false,
              customTmdbKey: customTmdbApiKey || undefined,
            }),
          ]);
          const interleaved: MediaItem[] = [];
          const seen = new Set<string>();
          const maxLen = Math.max(mov.length, tv.length);
          for (let i = 0; i < maxLen; i++) {
            for (const cand of [mov[i], tv[i]]) {
              if (cand && !seen.has(cand.id)) {
                seen.add(cand.id);
                interleaved.push(cand);
              }
            }
          }
          return interleaved;
        }
        return bridge.catalogs.discoverMedia({
          mediaFilter: filter === 'TV_SERIES' || filter === 'ANIME' ? 'TV_SERIES' : 'MOVIE',
          genreId: effectiveGenre > 0 ? effectiveGenre : undefined,
          year: year > 0 ? year : undefined,
          sortBy,
          page: 1,
          isAnime: filter === 'ANIME',
          customTmdbKey: customTmdbApiKey || undefined,
        });
      };
      void runDiscover()
        .then((res) => {
          if (reqSeqRef.current === seq) {
            setDiscoverFallback(res);
            setResults([]);
          }
        })
        .catch(() => {})
        .finally(() => {
          if (reqSeqRef.current === seq) setLoading(false);
        });
      return;
    }

    const t = window.setTimeout(async () => {
      // Clear stale results immediately when executing a fresh query.
      setResults([]);
      setPluginResults([]);
      setLoading(true);
      try {
        const apiFilter = filter === 'ANIME' ? 'TV_SERIES' : filter;
        const addonList = Array.from(new Set([...stremioAddonUrls, ...DEFAULT_STREMIO_ADDONS]));
        const [res, pluginHits] = await Promise.all([
          bridge.catalogs.searchMedia(trimmed, apiFilter, customTmdbApiKey || undefined),
          searchPluginsEnabled
            ? bridge.plugins.searchMedia(trimmed, addonList).catch(() => [] as PluginSearchResult[])
            : Promise.resolve([] as PluginSearchResult[]),
        ]);
        if (reqSeqRef.current !== seq) return;
        setResults(res);
        setPluginResults(pluginHits);
        setRecentQueries((prev) => {
          const updated = [trimmed, ...prev.filter((q) => q !== trimmed)].slice(0, 10);
          void bridge.db.setPreference('recent_searches_json', activeProfileId, 'STRING', JSON.stringify(updated));
          return updated;
        });
      } catch {
        if (reqSeqRef.current === seq) {
          setResults([]);
          setPluginResults([]);
        }
      } finally {
        if (reqSeqRef.current === seq) setLoading(false);
      }
    }, 320);

    return () => {
      window.clearTimeout(t);
    };
  }, [query, filter, genreId, year, sortBy, customTmdbApiKey, initialResults, activeProfileId, isKids, searchPluginsEnabled, stremioAddonUrls]);

  const activeList = query.trim() || initialResults ? results : discoverFallback;

  const filteredResults = useMemo(() => {
    let list = [...activeList];
    const isTextSearch = Boolean(query.trim() || initialResults);
    if (filter === 'MOVIE' || filter === 'TV_SERIES') {
      list = list.filter((r) => r.mediaType === filter);
    }
    if (isTextSearch && genreId > 0) {
      const genreName = TMDB_GENRES.find((g) => g.id === genreId)?.name.toLowerCase();
      if (genreName) {
        list = list.filter(
          (r) => r.genres.length === 0 || r.genres.some((g) => g.toLowerCase().includes(genreName))
        );
      }
    }
    if (year > 0 && isTextSearch) {
      list = list.filter((r) => r.year === year);
    }
    if (sortBy === 'rating') {
      list.sort((a, b) => (b.rating ?? 0) - (a.rating ?? 0));
    } else if (sortBy === 'newest') {
      list.sort((a, b) => (b.year ?? 0) - (a.year ?? 0));
    }
    return list;
  }, [activeList, filter, genreId, initialResults, query, sortBy, year]);

  const bestMatch = query.trim() && filteredResults.length > 0 ? filteredResults[0] : null;
  const gridItems = bestMatch ? filteredResults.slice(1) : filteredResults;

  return (
    <div className="h-full overflow-y-auto px-8 pt-6 pb-28 space-y-6">
      <div className="max-w-[1360px] mx-auto space-y-4">
        <div className="flex items-center gap-3">
          <GlassSurface radius="pill" className="flex-1 flex items-center gap-3 px-5 h-12">
            <Search size={18} className="text-[var(--text-secondary)] shrink-0" />
            <input
              ref={inputRef}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search movies, series, anime..."
              className="flex-1 bg-transparent text-sm text-[var(--text-primary)] placeholder:text-[var(--text-tertiary)] focus:outline-none"
            />
            {query && (
              <button
                type="button"
                aria-label="Clear search"
                onClick={() => setQuery('')}
                className="text-[var(--text-secondary)] hover:text-white cursor-pointer"
              >
                <X size={16} />
              </button>
            )}
          </GlassSurface>

          <SecondaryButton className="h-12 px-4 text-xs shrink-0" onClick={() => setFiltersOpen((v) => !v)}>
            <Sliders size={14} /> Filters
          </SecondaryButton>

          <SecondaryButton className="h-12 px-4 text-xs shrink-0" onClick={() => setDeepSearchOpen(true)}>
            <Sparkles size={14} /> Deep Search
          </SecondaryButton>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <FilterChip active={filter === 'ALL'} onClick={() => setFilter('ALL')}>
            All
          </FilterChip>
          <FilterChip active={filter === 'MOVIE'} onClick={() => setFilter('MOVIE')}>
            Movies
          </FilterChip>
          <FilterChip active={filter === 'TV_SERIES'} onClick={() => setFilter('TV_SERIES')}>
            Series
          </FilterChip>
          <FilterChip active={filter === 'ANIME'} onClick={() => setFilter('ANIME')}>
            Anime
          </FilterChip>
          <FilterChip active={searchPluginsEnabled} onClick={() => setSearchPluginsEnabled((v) => !v)}>
            Search Addons
          </FilterChip>
        </div>

        {filtersOpen && (
          <GlassSurface radius="card" className="p-4 space-y-3 border border-white/10">
            <div className="flex flex-wrap items-center gap-3">
              <div className="space-y-1">
                <label className="text-[10px] uppercase tracking-[0.14em] text-[var(--text-secondary)] block">
                  Genre
                </label>
                <select
                  aria-label="Genre filter"
                  value={genreId}
                  onChange={(e) => setGenreId(Number(e.target.value))}
                  className="bg-black/45 border border-white/15 rounded-xl px-3 py-1.5 text-xs text-white outline-none"
                >
                  {TMDB_GENRES.filter((g) => !(isKids && g.id === 27)).map((g) => (
                    <option key={g.id} value={g.id} className="bg-[#0B0E14]">
                      {g.name}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1">
                <label className="text-[10px] uppercase tracking-[0.14em] text-[var(--text-secondary)] block">
                  Year
                </label>
                <select
                  aria-label="Year filter"
                  value={year}
                  onChange={(e) => setYear(Number(e.target.value))}
                  className="bg-black/45 border border-white/15 rounded-xl px-3 py-1.5 text-xs text-white outline-none"
                >
                  {YEARS.map((y) => (
                    <option key={y.value} value={y.value} className="bg-[#0B0E14]">
                      {y.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1">
                <label className="text-[10px] uppercase tracking-[0.14em] text-[var(--text-secondary)] block">
                  Sort by
                </label>
                <select
                  aria-label="Sort filter"
                  value={sortBy}
                  onChange={(e) => setSortBy(e.target.value as SortMode)}
                  className="bg-black/45 border border-white/15 rounded-xl px-3 py-1.5 text-xs text-white outline-none"
                >
                  <option value="popularity" className="bg-[#0B0E14]">Most Popular</option>
                  <option value="rating" className="bg-[#0B0E14]">Top Rated</option>
                  <option value="newest" className="bg-[#0B0E14]">Newest First</option>
                </select>
              </div>
            </div>
          </GlassSurface>
        )}

        {recentQueries.length > 0 && !query && (
          <div className="flex flex-wrap items-center gap-2 pt-1">
            <span className="text-xs text-[var(--text-tertiary)]">Recent:</span>
            {recentQueries.map((q) => (
              <span
                key={q}
                className="inline-flex items-center gap-1 pl-3 pr-1.5 py-1 rounded-full text-xs bg-white/8 text-[var(--text-secondary)] hover:text-white"
              >
                <button type="button" onClick={() => setQuery(q)} className="cursor-pointer">
                  {q}
                </button>
                <button
                  type="button"
                  aria-label={`Remove recent query ${q}`}
                  onClick={() => persistRecent(recentQueries.filter((x) => x !== q))}
                  className="w-4 h-4 rounded-full hover:bg-white/15 flex items-center justify-center cursor-pointer"
                >
                  <X size={10} />
                </button>
              </span>
            ))}
            <button
              type="button"
              onClick={() => {
                setClearedRecentBackup(recentQueries);
                persistRecent([]);
                if (undoTimerRef.current) window.clearTimeout(undoTimerRef.current);
                undoTimerRef.current = window.setTimeout(() => setClearedRecentBackup(null), 4000);
              }}
              className="text-[11px] text-[var(--text-tertiary)] hover:text-white ml-1 cursor-pointer"
            >
              Clear
            </button>
          </div>
        )}

        {clearedRecentBackup && (
          <div className="inline-flex items-center gap-3 px-3.5 py-1.5 rounded-full bg-white/10 border border-white/15 text-xs text-white">
            <span>Recent searches cleared</span>
            <button
              type="button"
              onClick={() => {
                if (undoTimerRef.current) window.clearTimeout(undoTimerRef.current);
                persistRecent(clearedRecentBackup);
                setClearedRecentBackup(null);
              }}
              className="text-[var(--accent-primary)] font-semibold hover:underline cursor-pointer"
            >
              Undo
            </button>
          </div>
        )}

        {!query.trim() && (
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-6 gap-2.5 pt-2">
            {GENRE_TILES.map((g) => (
              <button
                key={g.id}
                type="button"
                onClick={() => {
                  setGenreId(g.id);
                  if (g.id === 16) setFilter('ANIME');
                }}
                className={`h-16 rounded-[14px] bg-gradient-to-br ${g.gradient} border ${
                  genreId === g.id ? 'border-white/50' : 'border-white/15 hover:border-white/30'
                } px-3.5 flex items-end pb-2.5 text-left text-xs font-semibold text-white cursor-pointer transition-colors`}
              >
                {g.name}
              </button>
            ))}
          </div>
        )}
      </div>

      {bestMatch && (
        <GlassSurface radius="card" className="relative overflow-hidden p-6 max-w-[1360px] mx-auto border border-white/12">
          {bestMatch.backdropUrl && (
            <img
              src={bestMatch.backdropUrl}
              alt=""
              className="absolute inset-0 w-full h-full object-cover opacity-25 pointer-events-none"
            />
          )}
          <div className="relative flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
            <div className="space-y-1.5 min-w-0">
              <div className="text-[10px] uppercase tracking-[0.16em] text-[var(--accent-primary)] font-bold">
                Best Match
              </div>
              <h2 className="text-2xl font-bold text-white truncate">{bestMatch.title}</h2>
              <div className="flex items-center gap-3 text-xs text-[var(--text-secondary)]">
                <span>{bestMatch.mediaType === 'TV_SERIES' ? 'Series' : 'Movie'}</span>
                {bestMatch.year && <span className="tabular-nums">{bestMatch.year}</span>}
                {bestMatch.rating != null && bestMatch.rating > 0 && (
                  <span className="text-[#F5C518] inline-flex items-center gap-1 font-semibold">
                    <Star size={12} /> {bestMatch.rating.toFixed(1)}
                  </span>
                )}
              </div>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              {onPlayNow && (
                <PrimaryButton onClick={() => onPlayNow(bestMatch)}>
                  <Play size={15} /> Play Now
                </PrimaryButton>
              )}
              <SecondaryButton onClick={() => onOpenDetails(bestMatch)}>Details</SecondaryButton>
            </div>
          </div>
        </GlassSurface>
      )}

      {searchPluginsEnabled && pluginResults.length > 0 && (
        <div className="space-y-2.5">
          <div className="text-xs uppercase tracking-[0.16em] text-[var(--text-secondary)] font-semibold">
            Addon Search Hits ({pluginResults.length})
          </div>
          <div className="flex flex-wrap gap-5">
            {pluginResults.map((hit) => (
              <PosterCard
                key={`${hit.sourceAddon}:${hit.id}`}
                title={hit.title}
                posterUrl={hit.posterUrl}
                year={hit.year}
                rating={hit.rating}
                badge={hit.sourceAddon}
                scale={cardScaleMode}
                onClick={() =>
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
                  })
                }
              />
            ))}
          </div>
        </div>
      )}

      {!query.trim() && !initialResults && discoverFallback.length > 0 && (
        <div className="text-xs uppercase tracking-[0.16em] text-[var(--text-secondary)] font-semibold">
          {filter === 'ANIME' ? 'Trending Anime' : 'Trending & Recommended'}
        </div>
      )}

      {loading ? (
        <div className="text-sm text-[var(--text-secondary)]">Searching catalogs...</div>
      ) : gridItems.length === 0 && !bestMatch ? (
        <div className="text-sm text-[var(--text-tertiary)] pt-8">
          {query ? 'No titles matched your filter.' : 'Type to search TMDB & EIGHT catalogs (Ctrl+K).'}
        </div>
      ) : (
        <div className="flex flex-wrap gap-5">
          {gridItems.map((item) => (
            <PosterCard
              key={item.id}
              title={item.title}
              posterUrl={item.posterUrl}
              year={item.year}
              rating={item.rating}
              badge={item.mediaType === 'TV_SERIES' ? 'TV' : undefined}
              scale={cardScaleMode}
              onClick={() => onOpenDetails(item)}
            />
          ))}
        </div>
      )}

      <InPluginSearchModal
        open={deepSearchOpen}
        initialQuery={query}
        onClose={() => setDeepSearchOpen(false)}
        onOpenDetails={onOpenDetails}
      />
    </div>
  );
}
