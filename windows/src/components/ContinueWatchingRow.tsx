import type { PlaybackHistoryEntry } from '../bridge/tauriBridge';
import type { CardScaleMode, SectionLabelStyle } from '../theme/themeTokens';
import { CARD_SCALE_FACTORS } from '../theme/themeTokens';
import { ProgressBarThin, SectionHeader } from './GlassPrimitives';
import { X } from './ByngeIcons';

export function ContinueWatchingRow({
  entries,
  cardScale,
  sectionStyle,
  onResume,
  onDismissEntry,
  onClearAll,
}: {
  entries: PlaybackHistoryEntry[];
  cardScale: CardScaleMode;
  sectionStyle: SectionLabelStyle;
  onResume: (entry: PlaybackHistoryEntry) => void;
  onDismissEntry?: (entry: PlaybackHistoryEntry) => void;
  onClearAll?: () => void;
}) {
  const visible = entries.filter((e) => !e.isDismissedFromContinueWatching);
  if (visible.length === 0) return null;

  return (
    <section className="mb-8">
      <SectionHeader
        title="Continue Watching"
        eyebrow="RESUME"
        styleMode={sectionStyle}
        rightSlot={
          onClearAll && (
            <button
              type="button"
              onClick={onClearAll}
              className="text-xs text-[var(--text-secondary)] hover:text-white cursor-pointer"
            >
              Clear All
            </button>
          )
        }
      />
      <div className="flex items-start gap-4 overflow-x-auto pb-2">
        {visible.map((entry) => {
          const progress =
            entry.durationMs > 0 ? Math.min(1, entry.currentPositionMs / entry.durationMs) : 0;
          const isNewEpRadar =
            entry.mediaType === 'TV_SERIES' &&
            entry.isCompleted &&
            entry.seasonNumber != null &&
            entry.episodeNumber != null;
          const sub =
            isNewEpRadar
              ? `New · S${entry.seasonNumber} E${(entry.episodeNumber ?? 0) + 1}`
              : entry.seasonNumber != null && entry.episodeNumber != null
                ? `S${entry.seasonNumber} E${entry.episodeNumber}${entry.episodeTitle ? ` · ${entry.episodeTitle}` : ''}`
                : 'Resume playback';
          const width = CARD_SCALE_FACTORS[cardScale].verticalWidthPx;
          return (
            <div key={entry.id} className="relative group shrink-0" style={{ width }}>
              <button
                type="button"
                onClick={() => onResume(entry)}
                className="bynge-press bynge-accent-ring w-full text-left flex flex-col gap-2 cursor-pointer"
              >
                <div className="relative w-full aspect-[2/3] rounded-[12px] overflow-hidden bg-[var(--bg-surface-2)] border border-[var(--border-hairline)]">
                  {entry.posterUrl ?? entry.backdropUrl ? (
                    <img
                      src={entry.posterUrl ?? entry.backdropUrl ?? ''}
                      alt={entry.title}
                      loading="lazy"
                      decoding="async"
                      className="w-full h-full object-cover"
                    />
                  ) : (
                    <div className="w-full h-full flex items-center justify-center text-xs text-[var(--text-muted)] px-3 text-center">
                      {entry.title}
                    </div>
                  )}
                  <div className="absolute inset-0 bg-gradient-to-t from-black/75 via-transparent to-transparent opacity-0 group-hover:opacity-100 group-focus-within:opacity-100 transition-opacity duration-150" />
                  {isNewEpRadar && (
                    <span className="pointer-events-none absolute top-2 left-2 px-2 py-0.5 rounded-md bg-[var(--semantic-ready)] text-[#07080C] text-[10px] font-bold">
                      New · S{entry.seasonNumber} E{(entry.episodeNumber ?? 0) + 1}
                    </span>
                  )}
                  {!isNewEpRadar && (
                    <div className="absolute bottom-0 inset-x-0">
                      <ProgressBarThin progress={progress} className="h-[2px] rounded-none" />
                    </div>
                  )}
                </div>
                <div className="px-0.5">
                  <div className="text-[13px] font-medium text-[var(--text-primary)] truncate">
                    {entry.title}
                  </div>
                  <div className="text-[11px] text-[var(--text-secondary)] truncate tabular-nums">
                    {sub}
                  </div>
                </div>
              </button>
              {onDismissEntry && (
                <button
                  type="button"
                  aria-label={`Remove ${entry.title} from continue watching`}
                  onClick={(e) => {
                    e.stopPropagation();
                    onDismissEntry(entry);
                  }}
                  className="opacity-0 group-hover:opacity-100 group-focus-within:opacity-100 focus:opacity-100 transition-opacity absolute top-2 right-2 w-7 h-7 rounded-full bg-black/75 border border-white/20 text-white hover:bg-red-500/80 flex items-center justify-center cursor-pointer"
                >
                  <X size={13} />
                </button>
              )}
            </div>
          );
        })}
      </div>
    </section>
  );
}
