import { useState } from 'react';
import type { EpisodeItem } from '../bridge/tauriBridge';
import { useLibraryStore } from '../state/useLibraryStore';
import { useProfileStore } from '../state/useProfileStore';
import { ProgressBarThin } from '../components/GlassPrimitives';
import { Check, X } from '../components/ByngeIcons';

export function EpisodesDrawer({
  open,
  seriesTitle,
  mediaId,
  episodes,
  seasons,
  activeSeasonNumber,
  activeEpisodeNumber,
  onChangeSeason,
  onSelectEpisode,
  onClose,
}: {
  open: boolean;
  seriesTitle?: string;
  mediaId: string;
  episodes: EpisodeItem[];
  seasons?: number[];
  activeSeasonNumber?: number;
  activeEpisodeNumber?: number;
  onChangeSeason?: (season: number) => void;
  onSelectEpisode: (ep: EpisodeItem) => void;
  onClose: () => void;
}) {
  const [layout, setLayout] = useState<'grid' | 'list'>('grid');
  const { continueWatching } = useLibraryStore();
  const { activeProfileId } = useProfileStore();

  if (!open) return null;

  const displayedSeason = episodes[0]?.seasonNumber ?? activeSeasonNumber ?? 1;
  const seasonList = seasons && seasons.length > 0 ? seasons : [displayedSeason];

  return (
    <section
      data-testid="desktop-episodes-drawer"
      onClick={(e) => e.stopPropagation()}
      onPointerDown={(e) => e.stopPropagation()}
      onDoubleClick={(e) => e.stopPropagation()}
      onWheel={(e) => e.stopPropagation()}
      className="bynge-glass-hud absolute left-6 right-6 bottom-24 z-40 rounded-[20px] p-4 max-h-[42vh] flex flex-col gap-3 shadow-2xl"
    >
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <h3 className="text-sm font-semibold text-white truncate">
            {seriesTitle ? `${seriesTitle} · Episodes` : 'Episodes'}
          </h3>
          {seasonList.length > 1 && onChangeSeason && (
            <select
              aria-label="Select season"
              value={displayedSeason}
              onChange={(e) => onChangeSeason(Number(e.target.value))}
              className="h-8 px-3 rounded-full bg-white/10 border border-white/15 text-xs text-white focus:outline-none cursor-pointer"
            >
              {seasonList.map((s) => (
                <option key={s} value={s} className="bg-[#0E1117] text-white">
                  Season {s}
                </option>
              ))}
            </select>
          )}
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setLayout(layout === 'grid' ? 'list' : 'grid')}
            className="h-7 px-3 rounded-full bg-white/10 hover:bg-white/15 text-[11px] font-medium text-white cursor-pointer"
          >
            {layout === 'grid' ? 'List View' : 'Strip View'}
          </button>
          <button
            type="button"
            aria-label="Close episodes drawer"
            onClick={onClose}
            className="w-7 h-7 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
          >
            <X size={15} />
          </button>
        </div>
      </div>

      {episodes.length === 0 ? (
        <div className="text-xs text-[var(--text-tertiary)] py-6 text-center">No episodes loaded.</div>
      ) : layout === 'grid' ? (
        <div className="flex gap-3 overflow-x-auto pb-1">
          {episodes.map((ep) => {
            const active =
              ep.seasonNumber === activeSeasonNumber && ep.episodeNumber === activeEpisodeNumber;
            const hist = continueWatching.find(
              (h) =>
                h.mediaId === mediaId &&
                h.profileId === activeProfileId &&
                h.seasonNumber === ep.seasonNumber &&
                h.episodeNumber === ep.episodeNumber
            );
            const prog = hist && hist.durationMs > 0 ? Math.min(1, hist.currentPositionMs / hist.durationMs) : 0;
            const watched = Boolean(hist?.isCompleted || prog > 0.9);
            return (
              <button
                key={`${ep.seasonNumber}-${ep.episodeNumber}`}
                type="button"
                onClick={() => onSelectEpisode(ep)}
                className={`w-52 shrink-0 rounded-[14px] overflow-hidden border text-left transition-colors cursor-pointer ${
                  active
                    ? 'border-[var(--accent-primary)] bg-white/10'
                    : 'border-white/10 bg-white/[0.03] hover:bg-white/[0.07]'
                }`}
              >
                <div className="relative aspect-video bg-black/50">
                  {ep.stillUrl && (
                    <img src={ep.stillUrl} alt={ep.title} loading="lazy" decoding="async" className="w-full h-full object-cover" />
                  )}
                  <span className="absolute top-2 left-2 px-1.5 py-0.5 rounded bg-black/80 text-[10px] font-mono font-bold text-white tabular-nums">
                    {active ? 'PLAYING' : `E${ep.episodeNumber}`}
                  </span>
                  {watched && (
                    <span className="absolute top-2 right-2 w-4 h-4 rounded-full bg-[#22C55E] text-black flex items-center justify-center">
                      <Check size={10} />
                    </span>
                  )}
                  {prog > 0 && (
                    <div className="absolute bottom-0 inset-x-0">
                      <ProgressBarThin progress={prog} />
                    </div>
                  )}
                </div>
                <div className="p-2.5 space-y-0.5">
                  <div className="text-xs font-semibold text-white truncate">{ep.title}</div>
                  <div className="text-[10px] text-[var(--text-secondary)] font-mono tabular-nums">
                    S{ep.seasonNumber}·E{ep.episodeNumber}
                    {ep.runtimeMinutes ? ` · ${ep.runtimeMinutes}m` : ''}
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      ) : (
        <div className="overflow-y-auto space-y-1.5 pr-1">
          {episodes.map((ep) => {
            const active =
              ep.seasonNumber === activeSeasonNumber && ep.episodeNumber === activeEpisodeNumber;
            return (
              <button
                key={`${ep.seasonNumber}-${ep.episodeNumber}`}
                type="button"
                onClick={() => onSelectEpisode(ep)}
                className={`w-full px-3 py-2 rounded-[12px] border flex items-center justify-between gap-3 text-left cursor-pointer ${
                  active
                    ? 'border-[var(--accent-primary)] bg-white/10 text-white'
                    : 'border-white/8 bg-white/[0.02] text-[var(--text-secondary)] hover:text-white hover:bg-white/[0.06]'
                }`}
              >
                <span className="text-xs font-medium truncate">
                  <span className="font-mono tabular-nums mr-2 text-white/80">E{ep.episodeNumber}</span>
                  {ep.title}
                </span>
                {ep.runtimeMinutes && (
                  <span className="text-[10px] font-mono tabular-nums shrink-0">{ep.runtimeMinutes}m</span>
                )}
              </button>
            );
          })}
        </div>
      )}
    </section>
  );
}
