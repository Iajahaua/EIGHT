import { useState } from 'react';
import { GlassSurface, PrimaryButton, SecondaryButton } from './GlassPrimitives';

const STEPS = [
  {
    title: 'Obsidian Library & Discovery',
    body: 'Browse Trending Top 10, Hero features, and Stremio/TMDB catalogs tuned to your region.',
  },
  {
    title: '100% EIGHT Plugins & Debrid',
    body: 'Install Android EIGHT plugin repositories or connect Real-Debrid / AllDebrid / TorBox in Integrations.',
  },
  {
    title: 'Native libmpv Glass Player',
    body: 'Hardware-accelerated 4K HDR, MKV, ASS subtitles, Audio DSP, and smooth mouse/keyboard shortcuts.',
  },
];

export function SpotlightWalkthrough({
  open,
  onDismiss,
}: {
  open: boolean;
  onDismiss: () => void;
}) {
  const [stepIdx, setStepIdx] = useState(0);
  if (!open) return null;
  const current = STEPS[stepIdx];

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 backdrop-blur-md p-6">
      <GlassSurface radius="dialog" className="max-w-[460px] w-full p-7 space-y-5">
        <div className="text-[11px] uppercase tracking-[0.16em] text-[var(--accent-primary)] font-semibold">
          Spotlight Tour · {stepIdx + 1} / {STEPS.length}
        </div>
        <h3 className="text-2xl font-bold text-[var(--text-primary)]">{current.title}</h3>
        <p className="text-sm text-[var(--text-secondary)] leading-relaxed">{current.body}</p>
        <div className="flex items-center justify-between pt-2">
          <SecondaryButton onClick={onDismiss}>Skip</SecondaryButton>
          {stepIdx < STEPS.length - 1 ? (
            <PrimaryButton onClick={() => setStepIdx((s) => s + 1)}>Next</PrimaryButton>
          ) : (
            <PrimaryButton onClick={onDismiss}>Start Watching</PrimaryButton>
          )}
        </div>
      </GlassSurface>
    </div>
  );
}
