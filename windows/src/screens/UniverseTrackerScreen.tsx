import { useEffect, useMemo, useState } from 'react';
import { bridge, type MediaItem } from '../bridge/tauriBridge';
import { useProfileStore } from '../state/useProfileStore';
import universeData from '../data/universe_catalog.json';
import { ArrowLeft, Check, Search } from '../components/ByngeIcons';
import { FilterChip, GlassSurface, ProgressBarThin } from '../components/GlassPrimitives';

interface UniverseEntry {
  id: string;
  title: string;
  seasonLabel?: string;
  displayDate?: string;
  year: number;
  format: string;
  continuity: string;
  phase: string;
  tmdbId?: number;
  mediaType?: string;
  note?: string;
}

interface UniverseFranchise {
  id: string;
  name: string;
  shortName: string;
  region: string;
  span: string;
  tagline: string;
  description: string;
  entries: UniverseEntry[];
}

const UNIVERSES = universeData as UniverseFranchise[];

export function UniverseTrackerScreen({
  onBack,
  onOpenDetails,
}: {
  onBack: () => void;
  onOpenDetails?: (item: MediaItem) => void;
}) {
  const activeProfileId = useProfileStore((s) => s.activeProfileId);
  const [completedIds, setCompletedIds] = useState<Set<string>>(new Set());
  const [regionFilter, setRegionFilter] = useState<'all' | 'Global' | 'Indian' | 'Prestige TV'>('all');
  const [continuityFilter, setContinuityFilter] = useState<string>('all');
  const [selectedUniverseId, setSelectedUniverseId] = useState<string>(UNIVERSES[0]?.id ?? 'mcu');
  const [query, setQuery] = useState('');

  useEffect(() => {
    let alive = true;
    setCompletedIds(new Set());
    void bridge.db
      .getAllPreferences(activeProfileId)
      .then((prefs) => {
        if (!alive) return;
        const raw = prefs.universe_completed_ids?.[1];
        if (raw) {
          try {
            const parsed = JSON.parse(raw);
            if (Array.isArray(parsed)) setCompletedIds(new Set(parsed.map(String)));
          } catch {
            // ignore
          }
        }
      })
      .catch(() => {});
    return () => {
      alive = false;
    };
  }, [activeProfileId]);

  const toggle = (id: string) => {
    const next = new Set(completedIds);
    if (next.has(id)) next.delete(id);
    else next.add(id);
    setCompletedIds(next);
    void bridge.db.setPreference('universe_completed_ids', activeProfileId, 'STRING', JSON.stringify([...next]));
  };

  const visibleUniverses = useMemo(() => {
    return UNIVERSES.filter((u) => regionFilter === 'all' || u.region === regionFilter);
  }, [regionFilter]);

  const activeUniverse =
    visibleUniverses.find((u) => u.id === selectedUniverseId) ?? visibleUniverses[0] ?? UNIVERSES[0];

  const groupedPhases = useMemo(() => {
    if (!activeUniverse) return [];
    const q = query.trim().toLowerCase();
    const map = new Map<string, UniverseEntry[]>();
    for (const e of activeUniverse.entries) {
      if (continuityFilter !== 'all' && e.continuity !== continuityFilter) continue;
      if (q && !e.title.toLowerCase().includes(q) && !e.phase.toLowerCase().includes(q)) continue;
      const list = map.get(e.phase) ?? [];
      list.push(e);
      map.set(e.phase, list);
    }
    return [...map.entries()];
  }, [activeUniverse, continuityFilter, query]);

  const totalEntriesCount = UNIVERSES.reduce((a, u) => a + u.entries.length, 0);

  return (
    <div className="h-full overflow-y-auto px-8 pt-6 pb-28">
      <div className="max-w-[1280px] mx-auto space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={onBack}
            className="bynge-glass w-10 h-10 rounded-full flex items-center justify-center text-white cursor-pointer"
            aria-label="Back from Universe Tracker"
          >
            <ArrowLeft size={18} />
          </button>
          <div>
            <h1 className="text-2xl font-bold text-[var(--text-primary)]">Cinematic Universes Tracker</h1>
            <div className="text-xs text-[var(--text-secondary)]">
              {UNIVERSES.length} franchises · {totalEntriesCount} canon entries · {completedIds.size} completed
            </div>
          </div>
        </div>

        <div className="flex items-center gap-2">
          {(['all', 'Global', 'Indian', 'Prestige TV'] as const).map((r) => (
            <FilterChip key={r} active={regionFilter === r} onClick={() => setRegionFilter(r)}>
              {r === 'all' ? 'All Regions' : r}
            </FilterChip>
          ))}
        </div>
      </div>

      {/* Horizontal Franchise Selector Deck */}
      <div className="flex items-stretch gap-3 overflow-x-auto pb-2 snap-x">
        {visibleUniverses.map((u) => {
          const done = u.entries.filter((e) => completedIds.has(e.id)).length;
          const active = activeUniverse?.id === u.id;
          return (
            <button
              key={u.id}
              type="button"
              onClick={() => {
                setSelectedUniverseId(u.id);
                setContinuityFilter('all');
              }}
              className={`w-56 shrink-0 p-4 rounded-[18px] border text-left space-y-2 cursor-pointer transition-all ${
                active
                  ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/14'
                  : 'border-white/10 bg-white/[0.03] hover:bg-white/[0.06]'
              }`}
            >
              <div className="flex items-center justify-between gap-2">
                <span className="text-[10px] uppercase tracking-wider px-2 py-0.5 rounded bg-white/10 text-[var(--text-secondary)]">
                  {u.region}
                </span>
                <span className="text-[11px] font-bold text-[var(--accent-primary)] tabular-nums">
                  {done}/{u.entries.length}
                </span>
              </div>
              <div className="text-sm font-semibold text-white truncate">{u.shortName}</div>
              <div className="text-[11px] text-[var(--text-secondary)]">{u.span}</div>
              <ProgressBarThin progress={done / Math.max(1, u.entries.length)} />
            </button>
          );
        })}
      </div>

      {activeUniverse && (
        <GlassSurface radius="card" className="p-6 space-y-5">
          <div className="space-y-1.5">
            <h2 className="text-xl font-bold text-white">{activeUniverse.name}</h2>
            <p className="text-xs text-[var(--text-secondary)]">{activeUniverse.description}</p>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap gap-1.5">
              {['all', 'mainline', 'legacy', 'alternate', 'upcoming', 'bonus'].map((c) => (
                <FilterChip key={c} active={continuityFilter === c} onClick={() => setContinuityFilter(c)}>
                  {c === 'all' ? 'All Continuity' : c.charAt(0).toUpperCase() + c.slice(1)}
                </FilterChip>
              ))}
            </div>

            <div className="flex items-center gap-2 px-3 h-9 rounded-full bg-black/40 border border-white/12">
              <Search size={13} className="text-[var(--text-secondary)]" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Filter entries..."
                className="bg-transparent text-xs text-white focus:outline-none w-40"
              />
            </div>
          </div>

          <div className="space-y-6">
            {groupedPhases.map(([phaseName, items]) => (
              <div key={phaseName} className="space-y-2.5">
                <div className="text-xs uppercase tracking-[0.16em] text-[var(--accent-primary)] font-semibold">
                  {phaseName} ({items.length})
                </div>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
                  {items.map((entry) => {
                    const done = completedIds.has(entry.id);
                    const openEntry = () => {
                      if (!onOpenDetails || !entry.tmdbId) return;
                      onOpenDetails({
                        id: `tmdb:${entry.tmdbId}`,
                        tmdbId: entry.tmdbId,
                        title: entry.title,
                        overview: entry.note ?? '',
                        mediaType: entry.mediaType === 'tv' ? 'TV_SERIES' : 'MOVIE',
                        year: entry.year,
                        genres: [],
                      });
                    };
                    return (
                      <div
                        key={entry.id}
                        className={`p-3 rounded-[14px] border flex items-center justify-between gap-3 ${
                          done
                            ? 'border-[var(--accent-primary)]/45 bg-[var(--accent-primary)]/10 text-white'
                            : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
                        }`}
                      >
                        <button
                          type="button"
                          onClick={openEntry}
                          className={`min-w-0 flex-1 text-left ${entry.tmdbId && onOpenDetails ? 'cursor-pointer hover:underline' : 'cursor-default'}`}
                        >
                          <div className="text-xs font-semibold text-white truncate">
                            {entry.title}
                            {entry.seasonLabel ? ` · ${entry.seasonLabel}` : ''}
                          </div>
                          <div className="text-[11px] opacity-75 tabular-nums flex items-center gap-2">
                            <span>{entry.displayDate ?? entry.year}</span>
                            <span>·</span>
                            <span className="uppercase">{entry.format}</span>
                            <span>·</span>
                            <span>{entry.continuity}</span>
                          </div>
                        </button>
                        <button
                          type="button"
                          aria-label={`Mark ${entry.title} ${done ? 'incomplete' : 'watched'}`}
                          onClick={() => toggle(entry.id)}
                          className={`w-8 h-8 rounded-full border flex items-center justify-center shrink-0 cursor-pointer ${
                            done
                              ? 'bg-[var(--accent-primary)] border-[var(--accent-primary)] text-[#05070B]'
                              : 'bg-white/5 border-white/20 text-white/60 hover:text-white'
                          }`}
                        >
                          <Check size={14} />
                        </button>
                      </div>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>
        </GlassSurface>
      )}
      </div>
    </div>
  );
}
