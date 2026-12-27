import { useEffect, useRef } from 'react';
import { ByngeEmblem } from '../components/ByngeIcons';

export function SplashScreen({ onDone }: { onDone: () => void }) {
  const onDoneRef = useRef(onDone);
  onDoneRef.current = onDone;

  useEffect(() => {
    const t = window.setTimeout(() => onDoneRef.current(), 950);
    return () => window.clearTimeout(t);
  }, []);

  return (
    <div
      onClick={onDone}
      className="fixed inset-0 z-50 bg-[#000000] flex flex-col items-center justify-center gap-4 cursor-pointer"
    >
      <div className="animate-pulse">
        <ByngeEmblem size={64} />
      </div>
      <div className="text-2xl font-bold tracking-[0.28em] text-[#E8EDF6]">BYNGE</div>
      <div className="text-xs text-[var(--text-tertiary)]">Click anywhere to skip</div>
    </div>
  );
}
