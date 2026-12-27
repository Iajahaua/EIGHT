import { useEffect, useState } from 'react';
import type { SkipInterval } from '../bridge/tauriBridge';
import { GlassSurface } from '../components/GlassPrimitives';
import { FastForward, X } from '../components/ByngeIcons';

export function SkipIntroOverlay({
  positionSec,
  intervals,
  onSkipTo,
}: {
  positionSec: number;
  intervals: SkipInterval[];
  onSkipTo: (targetSec: number, kind: string) => void;
}) {
  const [dismissedKey, setDismissedKey] = useState<string | null>(null);
  const [countdown, setCountdown] = useState<number>(6);

  const active = intervals.find(
    (iv) => positionSec >= iv.startSec && positionSec < iv.endSec - 1
  );
  const activeKey = active ? `${active.kind}:${active.startSec}` : null;

  useEffect(() => {
    if (!activeKey || activeKey === dismissedKey) return;
    setCountdown(6);
    const intervalId = window.setInterval(() => {
      setCountdown((c) => {
        if (c <= 1) {
          setDismissedKey(activeKey);
          return 0;
        }
        return c - 1;
      });
    }, 1000);
    return () => window.clearInterval(intervalId);
  }, [activeKey, dismissedKey]);

  if (!active || activeKey === dismissedKey) return null;

  const label = active.kind === 'ed' ? 'Skip Outro' : 'Skip Intro';

  return (
    <div
      className="absolute bottom-32 right-8 z-30 flex items-center gap-2"
      onClick={(e) => e.stopPropagation()}
      onPointerDown={(e) => e.stopPropagation()}
    >
      <GlassSurface
        radius="pill"
        className="bynge-glass-hud px-4 py-2 border border-[var(--accent-primary)]/45 flex items-center gap-2.5"
      >
        <button
          type="button"
          onClick={() => {
            setDismissedKey(activeKey);
            onSkipTo(active.endSec, active.kind);
          }}
          className="flex items-center gap-2 text-xs font-semibold text-white hover:text-[var(--accent-primary)] cursor-pointer"
        >
          <FastForward size={14} className="text-[var(--accent-primary)]" />
          <span>{label}</span>
          <span className="text-[10px] text-[var(--text-secondary)] tabular-nums">{countdown}s</span>
        </button>
        <button
          type="button"
          aria-label="Dismiss skip"
          onClick={() => setDismissedKey(activeKey)}
          className="w-5 h-5 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
        >
          <X size={12} />
        </button>
      </GlassSurface>
    </div>
  );
}
