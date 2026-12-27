import type { MediaItem } from '../bridge/tauriBridge';
import type { SectionLabelStyle, Top10Style } from '../theme/themeTokens';
import { SectionHeader } from './GlassPrimitives';

export function Top10Row({
  title,
  eyebrow,
  items,
  top10Style = 'poster_tinted',
  sectionStyle = 'accent_bar',
  onOpenDetails,
  onQuickAction,
}: {
  title: string;
  eyebrow?: string | null;
  items: MediaItem[];
  top10Style?: Top10Style;
  sectionStyle?: SectionLabelStyle;
  onOpenDetails: (item: MediaItem) => void;
  onQuickAction: (item: MediaItem) => void;
}) {
  if (items.length === 0) return null;

  return (
    <section className="mb-8">
      <SectionHeader
        title={title}
        eyebrow={eyebrow ?? undefined}
        styleMode={sectionStyle}
      />
      <div className="flex items-stretch gap-5 overflow-x-auto pb-3">
        {items.slice(0, 10).map((item, idx) => {
          const rank = idx + 1;
          return (
            <button
              key={item.id}
              type="button"
              data-testid={`top10-card-${rank}`}
              data-top10-style={top10Style}
              onClick={() => onOpenDetails(item)}
              onContextMenu={(e) => {
                e.preventDefault();
                onQuickAction(item);
              }}
              className="bynge-press group relative shrink-0 flex items-end pl-9 cursor-pointer text-left"
            >
              <span
                className={`select-none font-bold leading-none tabular-nums transition-transform group-hover:scale-105 ${
                  top10Style === 'cinema_outline'
                    ? 'text-[108px] text-transparent [-webkit-text-stroke:1.5px_rgba(232,237,246,0.55)]'
                    : 'text-[108px] text-[var(--accent-primary)]/35 drop-shadow-[0_0_24px_rgba(232,237,246,0.3)]'
                } absolute left-0 bottom-4 z-10 pointer-events-none`}
              >
                {rank}
              </span>

              <div className="relative w-[156px] aspect-[2/3] rounded-[16px] overflow-hidden bg-[var(--surface-mid)] border border-[var(--hairline-border)] ml-4">
                {top10Style === 'poster_tinted' && (
                  <div
                    aria-hidden="true"
                    className="absolute inset-0 pointer-events-none bg-gradient-to-br from-[var(--accent-primary)]/12 via-transparent to-black/40"
                  />
                )}
                {item.posterUrl ? (
                  <img
                    src={item.posterUrl}
                    alt={item.title}
                    loading="lazy"
                    decoding="async"
                    className="relative w-full h-full object-cover"
                  />
                ) : (
                  <div className="w-full h-full flex items-center justify-center p-3 text-xs text-center text-[var(--text-secondary)]">
                    {item.title}
                  </div>
                )}
                <div className="absolute inset-x-0 bottom-0 p-2.5 bg-gradient-to-t from-black/90 to-transparent">
                  <div className="text-xs font-semibold text-white truncate">{item.title}</div>
                </div>
              </div>
            </button>
          );
        })}
      </div>
    </section>
  );
}
