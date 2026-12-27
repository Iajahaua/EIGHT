import { useState, type ReactNode } from 'react';
import type { EpisodeItem } from '../bridge/tauriBridge';
import { useLibraryStore } from '../state/useLibraryStore';
import { useProfileStore } from '../state/useProfileStore';
import { GlassSurface, ProgressBarThin } from '../components/GlassPrimitives';
import { Check, X } from '../components/ByngeIcons';

export function PlayerSidePanel({
  open,
  title,
  onClose,
  children,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  if (!open) return null;

  return (
    <aside
      onClick={(e) => e.stopPropagation()}
      onPointerDown={(e) => e.stopPropagation()}
      onDoubleClick={(e) => e.stopPropagation()}
      onWheel={(e) => e.stopPropagation()}
      className="absolute top-16 right-4 bottom-24 z-40 w-[370px] max-w-[90vw]"
    >
      <GlassSurface radius="card" className="bynge-glass-hud h-full flex flex-col overflow-hidden">
        <div className="flex items-center justify-between px-5 py-4 border-b border-white/[0.08]">
          <h3 className="text-sm font-semibold text-white">{title}</h3>
          <button
            type="button"
            aria-label={`Close ${title}`}
            onClick={onClose}
            className="w-7 h-7 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
          >
            <X size={15} />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto p-4">{children}</div>
      </GlassSurface>
    </aside>
  );
}

export function EpisodeSelectorPanel({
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
  const [filter, setFilter] = useState('');
  const { continueWatching } = useLibraryStore();
  const { activeProfileId } = useProfileStore();

  const displayedSeason = episodes[0]?.seasonNumber ?? activeSeasonNumber ?? 1;
  const seasonList = seasons && seasons.length > 0 ? seasons : [displayedSeason];

  const list = episodes.filter(
    (e) =>
      e.title.toLowerCase().includes(filter.toLowerCase()) ||
      String(e.episodeNumber).includes(filter)
  );

  return (
    <PlayerSidePanel
      open={open}
      title={seriesTitle ? `${seriesTitle} · S${displayedSeason}` : 'Episodes'}
      onClose={onClose}
    >
      <div className="space-y-3">
        {seasonList.length > 1 && onChangeSeason && (
          <div className="flex gap-1.5 overflow-x-auto pb-1">
            {seasonList.map((s) => (
              <button
                key={s}
                type="button"
                onClick={() => onChangeSeason(s)}
                className={`px-3 h-7 rounded-full text-[11px] font-semibold shrink-0 cursor-pointer ${
                  s === displayedSeason
                    ? 'bg-[var(--accent-primary)] text-[#05070B]'
                    : 'bg-white/8 text-[var(--text-secondary)] hover:text-white'
                }`}
              >
                Season {s}
              </button>
            ))}
          </div>
        )}

        <input
          value={filter}
          onChange={(e) => setFilter(e.target.value)}
          placeholder="Filter episode..."
          className="w-full px-3 h-9 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white focus:outline-none"
        />

        {list.length === 0 ? (
          <div className="text-xs text-[var(--text-tertiary)] pt-4">No episodes loaded.</div>
        ) : (
          list.map((ep) => {
            const active =
              ep.seasonNumber === activeSeasonNumber && ep.episodeNumber === activeEpisodeNumber;
            const hist = continueWatching.find(
              (h) =>
                h.mediaId === mediaId &&
                h.profileId === activeProfileId &&
                h.seasonNumber === ep.seasonNumber &&
                h.episodeNumber === ep.episodeNumber
            );
            const prog =
              hist && hist.durationMs > 0
                ? Math.min(1, hist.currentPositionMs / hist.durationMs)
                : 0;
            const watched = Boolean(hist?.isCompleted || prog > 0.9);

            return (
              <button
                key={`${ep.seasonNumber}-${ep.episodeNumber}`}
                type="button"
                onClick={() => onSelectEpisode(ep)}
                className={`w-full rounded-[14px] border overflow-hidden text-left transition-colors cursor-pointer ${
                  active
                    ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                    : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)] hover:text-white hover:bg-white/[0.06]'
                }`}
              >
                <div className="flex gap-2.5 p-2.5">
                  <div className="relative w-24 aspect-video rounded-[10px] overflow-hidden bg-black/50 shrink-0">
                    {ep.stillUrl && (
                      <img src={ep.stillUrl} alt={ep.title} loading="lazy" decoding="async" className="w-full h-full object-cover" />
                    )}
                    <span className="absolute top-1 left-1 px-1.5 py-0.5 rounded bg-black/75 text-[10px] font-bold text-white tabular-nums">
                      {active ? 'PLAYING' : `E${ep.episodeNumber}`}
                    </span>
                    {watched && (
                      <span className="absolute top-1 right-1 w-4 h-4 rounded-full bg-[#34C759] text-black flex items-center justify-center">
                        <Check size={10} />
                      </span>
                    )}
                    {prog > 0 && (
                      <div className="absolute bottom-0 inset-x-0">
                        <ProgressBarThin progress={prog} />
                      </div>
                    )}
                  </div>
                  <div className="min-w-0 flex-1 space-y-0.5">
                    <div className="text-[11px] font-bold text-[var(--accent-primary)] tabular-nums">
                      S{ep.seasonNumber} E{ep.episodeNumber}
                      {ep.runtimeMinutes ? ` · ${ep.runtimeMinutes}m` : ''}
                    </div>
                    <div className="text-xs font-semibold text-white truncate">{ep.title}</div>
                    {ep.overview && (
                      <div className="text-[10px] text-[var(--text-secondary)] line-clamp-2">
                        {ep.overview}
                      </div>
                    )}
                  </div>
                </div>
              </button>
            );
          })
        )}
      </div>
    </PlayerSidePanel>
  );
}
