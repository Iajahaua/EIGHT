import { useEffect, useRef, useState } from 'react';
import type { MediaItem, WatchlistEntry } from '../bridge/tauriBridge';
import { AsymmetricAmbientGlow, GlassSurface, PrimaryButton, SecondaryButton } from './GlassPrimitives';
import { Bookmark, Calendar, Check, ChevronLeft, ChevronRight, Info, Play, Star } from './ByngeIcons';

const STATUS_OPTIONS: Array<{ value: WatchlistEntry['status']; label: string }> = [
  { value: 'TO_BE_WATCHED', label: 'To be watched' },
  { value: 'WATCHING', label: 'Watching' },
  { value: 'COMPLETED', label: 'Completed' },
];

export function HeroCarousel({
  items,
  onOpenDetails,
  onPlayNow,
  onToggleWatchlist,
  onSetWatchlistStatus,
  onToggleReminder,
  remindedIds,
  watchlistIds,
  watchlistStatusMap,
}: {
  items: MediaItem[];
  onOpenDetails: (item: MediaItem) => void;
  onPlayNow?: (item: MediaItem) => void;
  onToggleWatchlist: (item: MediaItem) => void;
  onSetWatchlistStatus?: (item: MediaItem, status: WatchlistEntry['status'] | null) => void;
  onToggleReminder?: (item: MediaItem) => void;
  remindedIds?: Set<string>;
  watchlistIds: Set<string>;
  watchlistStatusMap?: Map<string, WatchlistEntry['status']>;
}) {
  const featured = items.slice(0, 8);
  const [index, setIndex] = useState(0);
  const [statusMenuOpen, setStatusMenuOpen] = useState(false);
  const [pausedHover, setPausedHover] = useState(false);
  const [pageHidden, setPageHidden] = useState(
    () => typeof document !== 'undefined' && document.hidden
  );
  const statusMenuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (typeof document === 'undefined') return;
    const onVis = () => setPageHidden(document.hidden);
    document.addEventListener('visibilitychange', onVis);
    return () => document.removeEventListener('visibilitychange', onVis);
  }, []);

  useEffect(() => {
    if (featured.length <= 1 || statusMenuOpen || pausedHover || pageHidden) return;
    const timer = window.setInterval(() => {
      setIndex((prev) => (prev + 1) % featured.length);
    }, 8000);
    return () => window.clearInterval(timer);
  }, [featured.length, pageHidden, pausedHover, statusMenuOpen]);

  useEffect(() => {
    setStatusMenuOpen(false);
  }, [index, items]);

  useEffect(() => {
    if (!statusMenuOpen) return;
    const onDown = (e: MouseEvent) => {
      if (statusMenuRef.current && !statusMenuRef.current.contains(e.target as Node)) {
        setStatusMenuOpen(false);
      }
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setStatusMenuOpen(false);
    };
    window.addEventListener('mousedown', onDown);
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('mousedown', onDown);
      window.removeEventListener('keydown', onKey);
    };
  }, [statusMenuOpen]);

  if (featured.length === 0) return null;
  const activeIdx = index % featured.length;
  const active = featured[activeIdx];
  const saved = watchlistIds.has(active.id);
  const currentStatus = watchlistStatusMap?.get(active.id);
  const currentYear = new Date().getFullYear();
  const isUnreleased = active.year != null && active.year > currentYear;
  const isReminded = remindedIds?.has(active.id) ?? false;

  return (
    <section
      className="relative w-full h-[clamp(360px,56vh,580px)] mb-8 select-none overflow-hidden bg-[var(--bg-surface-1)]"
      onMouseEnter={() => setPausedHover(true)}
      onMouseLeave={() => setPausedHover(false)}
    >
      <AsymmetricAmbientGlow />

      {active.backdropUrl ? (
        <img
          src={active.backdropUrl}
          alt={active.title}
          className="absolute inset-0 w-full h-full object-cover opacity-85 transition-opacity duration-500"
        />
      ) : (
        <div className="absolute inset-0 bg-gradient-to-br from-[#161A24] via-[#0E1117] to-[#07080C]" />
      )}

      <div
        className="absolute inset-0"
        style={{ background: 'var(--scrim-hero)' }}
      />
      <div className="absolute inset-0 bg-gradient-to-r from-[var(--bg-canvas)]/90 via-[var(--bg-canvas)]/42 to-transparent" />

      <div className="relative h-full max-w-[1440px] mx-auto px-8 pb-10 pt-20 flex flex-col justify-end">
        <div className="max-w-[680px] space-y-4">
          <div className="flex flex-wrap items-center gap-2">
            <GlassSurface radius="pill" className="px-3.5 py-1 flex items-center gap-3 text-xs">
              <span className="uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
                {active.mediaType === 'TV_SERIES' ? 'SERIES' : 'MOVIE'}
              </span>
              {active.year && <span className="text-[var(--text-secondary)] tabular-nums">{active.year}</span>}
              {active.rating != null && active.rating > 0 && (
                <span className="inline-flex items-center gap-1 text-[#EAB308] font-bold tabular-nums">
                  <Star size={12} /> {active.rating.toFixed(1)}
                </span>
              )}
            </GlassSurface>
            {isUnreleased && (
              <span className="px-2.5 py-1 rounded-full bg-white/12 border border-white/20 text-[var(--text-primary)] text-[10px] font-semibold tracking-wider uppercase">
                Coming Soon
              </span>
            )}
          </div>

          <h1
            className="text-4xl lg:text-5xl font-bold tracking-tight text-[var(--text-primary)] leading-tight"
            style={{ fontFamily: 'var(--font-display)' }}
          >
            {active.title}
          </h1>

          {active.overview && (
            <p className="text-sm text-[var(--text-secondary)] line-clamp-2 leading-relaxed">
              {active.overview}
            </p>
          )}

          <div className="flex flex-wrap items-center gap-3 pt-1 relative">
            {isUnreleased && onToggleReminder ? (
              <PrimaryButton onClick={() => onToggleReminder(active)}>
                {isReminded ? <Check size={16} /> : <Calendar size={16} />}
                {isReminded ? 'Reminded' : 'Remind Me'}
              </PrimaryButton>
            ) : (
              <PrimaryButton onClick={() => (onPlayNow ? onPlayNow(active) : onOpenDetails(active))}>
                <Play size={16} /> Play
              </PrimaryButton>
            )}

            <div ref={statusMenuRef} className="relative">
              <SecondaryButton
                onClick={() => {
                  if (onSetWatchlistStatus) {
                    setStatusMenuOpen((v) => !v);
                  } else {
                    onToggleWatchlist(active);
                  }
                }}
              >
                <Bookmark size={16} />
                {saved
                  ? currentStatus === 'WATCHING'
                    ? 'Watching'
                    : currentStatus === 'COMPLETED'
                      ? 'Completed'
                      : 'In Library'
                  : 'Add to Library'}
              </SecondaryButton>

              {statusMenuOpen && onSetWatchlistStatus && (
                <div className="absolute bottom-12 left-0 w-48 rounded-[16px] bg-[#0E1117]/95 backdrop-blur-xl border border-white/15 p-1.5 shadow-2xl space-y-1 z-30">
                  {STATUS_OPTIONS.map((opt) => (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => {
                        onSetWatchlistStatus(active, opt.value);
                        setStatusMenuOpen(false);
                      }}
                      className={`w-full px-3 py-2 rounded-[10px] text-left text-xs flex items-center justify-between cursor-pointer ${
                        saved && currentStatus === opt.value
                          ? 'bg-[var(--accent-primary)]/20 text-[var(--accent-primary)] font-semibold'
                          : 'text-white hover:bg-white/10'
                      }`}
                    >
                      <span>{opt.label}</span>
                      {saved && currentStatus === opt.value && <Check size={13} />}
                    </button>
                  ))}
                  {saved && (
                    <button
                      type="button"
                      onClick={() => {
                        onSetWatchlistStatus(active, null);
                        setStatusMenuOpen(false);
                      }}
                      className="w-full px-3 py-2 rounded-[10px] text-left text-xs text-[#EF4444] hover:bg-red-500/15 cursor-pointer"
                    >
                      Remove from Library
                    </button>
                  )}
                </div>
              )}
            </div>

            <SecondaryButton onClick={() => onOpenDetails(active)} className="px-4">
              <Info size={16} /> Details
            </SecondaryButton>
          </div>
        </div>

        {featured.length > 1 && (
          <div className="absolute bottom-8 right-8 flex items-center gap-3">
            <div className="flex items-center gap-1.5">
              {featured.map((s, idx) => (
                <button
                  key={s.id}
                  type="button"
                  aria-label={`Hero slide ${idx + 1}`}
                  onClick={() => setIndex(idx)}
                  className={`h-1.5 rounded-full transition-all cursor-pointer ${
                    idx === activeIdx ? 'w-6 bg-[var(--accent-primary)]' : 'w-2 bg-white/30 hover:bg-white/55'
                  }`}
                />
              ))}
            </div>
            <button
              type="button"
              aria-label="Previous hero slide"
              onClick={() => setIndex((i) => (i - 1 + featured.length) % featured.length)}
              className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer"
            >
              <ChevronLeft size={18} />
            </button>
            <button
              type="button"
              aria-label="Next hero slide"
              onClick={() => setIndex((i) => (i + 1) % featured.length)}
              className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer"
            >
              <ChevronRight size={18} />
            </button>
          </div>
        )}
      </div>
    </section>
  );
}
