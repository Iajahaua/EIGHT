import { formatPlayerTime } from './PlayerGestures';

export function SeekPreviewCard({
  percent,
  seconds,
  label,
}: {
  percent: number;
  seconds: number;
  label?: string;
}) {
  const clamped = Math.max(2, Math.min(98, percent * 100));
  return (
    <div
      data-testid="seek-preview-card"
      className="pointer-events-none absolute -top-11 -translate-x-1/2 px-2.5 py-1 rounded-[10px] bg-[var(--bg-surface-2,#161A24)]/95 border border-white/15 shadow-xl flex flex-col items-center gap-0.5 z-40"
      style={{ left: `calc(3.5rem + (${clamped} / 100) * (100% - 7rem))` }}
    >
      <span className="text-[11px] font-semibold text-[var(--text-primary,#EDF0F5)] tabular-nums font-mono">
        {formatPlayerTime(seconds)}
      </span>
      {label && (
        <span className="text-[9px] text-[var(--text-secondary,#9CA3B2)] whitespace-nowrap">
          {label}
        </span>
      )}
    </div>
  );
}
