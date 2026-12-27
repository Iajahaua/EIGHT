import type { MediaItem } from '../bridge/tauriBridge';
import type { CardScaleMode, SectionLabelStyle } from '../theme/themeTokens';
import { PosterCard, SectionHeader } from './GlassPrimitives';

export function ContentRow({
  title,
  eyebrow,
  items,
  cardScale,
  sectionStyle,
  onOpenDetails,
  onQuickAction,
}: {
  title: string;
  eyebrow?: string | null;
  items: MediaItem[];
  cardScale: CardScaleMode;
  sectionStyle: SectionLabelStyle;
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
      <div className="flex items-start gap-4 overflow-x-auto pb-2">
        {items.map((item) => (
          <PosterCard
            key={item.id}
            title={item.title}
            posterUrl={item.posterUrl}
            year={item.year}
            rating={item.rating}
            badge={item.mediaType === 'TV_SERIES' ? 'TV' : undefined}
            scale={cardScale}
            onClick={() => onOpenDetails(item)}
            onContextMenu={(e) => {
              e.preventDefault();
              onQuickAction(item);
            }}
          />
        ))}
      </div>
    </section>
  );
}
