import { GlassSurface, PrimaryButton } from '../components/GlassPrimitives';
import { X } from '../components/ByngeIcons';

export function NextEpisodeCountdownOverlay({
  visible,
  secondsRemaining,
  nextEpisodeLabel,
  nextEpisodeTitle,
  thumbnailUrl,
  onPlayNextNow,
  onCancel,
}: {
  visible: boolean;
  secondsRemaining: number;
  nextEpisodeLabel?: string;
  nextEpisodeTitle?: string;
  thumbnailUrl?: string | null;
  onPlayNextNow: () => void;
  onCancel: () => void;
}) {
  if (!visible) return null;

  return (
    <div
      className="absolute bottom-32 right-8 z-30"
      onClick={(e) => e.stopPropagation()}
      onPointerDown={(e) => e.stopPropagation()}
    >
      <GlassSurface radius="card" className="bynge-glass-hud p-4 w-[320px] space-y-3 border border-white/15">
        <div className="flex items-center justify-between gap-2">
          <span className="text-[11px] uppercase tracking-[0.15em] text-[var(--accent-primary)] font-semibold tabular-nums">
            Up next in {secondsRemaining}s
          </span>
          <button
            type="button"
            aria-label="Dismiss up next"
            onClick={onCancel}
            className="w-6 h-6 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
          >
            <X size={13} />
          </button>
        </div>

        <div className="flex items-center gap-3">
          {thumbnailUrl && (
            <div className="w-24 aspect-video rounded-[10px] overflow-hidden bg-black/50 shrink-0 border border-white/10">
              <img src={thumbnailUrl} alt={nextEpisodeTitle ?? 'Next Episode'} className="w-full h-full object-cover" />
            </div>
          )}
          <div className="min-w-0 flex-1">
            {nextEpisodeLabel && (
              <div className="text-[11px] font-bold text-[var(--text-secondary)] tabular-nums">
                {nextEpisodeLabel}
              </div>
            )}
            <div className="text-sm font-semibold text-white truncate">
              {nextEpisodeTitle ?? 'Next Episode'}
            </div>
          </div>
        </div>

        <PrimaryButton className="w-full h-9 text-xs" onClick={onPlayNextNow}>
          Play now
        </PrimaryButton>
      </GlassSurface>
    </div>
  );
}
