import { useEffect, useRef } from 'react';
import eightBrandMark from '../assets/eight_brand_mark.png';

export function SplashScreen({ onDone }: { onDone: () => void }) {
  const onDoneRef = useRef(onDone);
  onDoneRef.current = onDone;

  useEffect(() => {
    const t = window.setTimeout(() => onDoneRef.current(), 900);
    return () => window.clearTimeout(t);
  }, []);

  return (
    <div
      onClick={onDone}
      className="fixed inset-0 z-50 bg-[#07080C] flex flex-col items-center justify-center gap-4 cursor-pointer"
    >
      <img
        src={eightBrandMark}
        alt="EIGHT"
        className="w-16 h-16 object-contain animate-pulse select-none"
        draggable={false}
      />
      <div
        className="text-2xl font-bold tracking-[0.28em] text-[#F4F6FA]"
        style={{ fontFamily: 'var(--font-display)' }}
      >
        EIGHT
      </div>
      <div className="text-xs text-[var(--text-tertiary)]">Click anywhere to skip</div>
    </div>
  );
}
