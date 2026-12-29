import { useEffect, useState } from 'react';
import { getAppVersion } from '../../../bridge/tauriBridge';
import { ByngeModal, GlassSurface, SecondaryButton } from '../../../components/GlassPrimitives';

export function AboutSettingsPage({
  onUnlockDev,
}: {
  onUnlockDev?: () => void;
}) {
  const [version, setVersion] = useState('2.0.0');
  const [taps, setTaps] = useState(0);
  const [modalKind, setModalKind] = useState<'licenses' | 'privacy' | 'smartscreen' | null>(null);

  useEffect(() => {
    void getAppVersion().then((v) => {
      if (v) setVersion(v);
    });
  }, []);

  const handleVersionTap = () => {
    const next = taps + 1;
    setTaps(next);
    if (next >= 7 && onUnlockDev) {
      onUnlockDev();
    }
  };

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">About EIGHT Windows</h2>
      <GlassSurface radius="card" className="p-6 space-y-4 text-xs text-[var(--text-secondary)] leading-relaxed">
        <button
          type="button"
          onClick={handleVersionTap}
          className="text-left cursor-pointer group"
        >
          <div className="text-base font-bold text-white group-hover:text-[var(--accent-primary)] transition-colors">
            EIGHT Desktop · win-v{version}
          </div>
          <div className="text-[11px] text-[var(--text-tertiary)]">
            {taps >= 7
              ? 'Developer mode active — open Developer Options from sidebar.'
              : taps >= 3
                ? `${7 - taps} more tap(s) for Developer Options`
                : 'Tap version 7 times for Developer Diagnostics'}
          </div>
        </button>

        <p>
          Obsidian Monochrome Desktop Edition engineered for full Android parity with Tauri v2, WebView2, libmpv (<code className="font-mono text-[11px] text-white/80">mpv-2.dll</code>), QuickJS-NG (<code className="font-mono text-[11px] text-white/80">rquickjs</code>), DoH DNS, and <code className="font-mono text-[11px] text-white/80">librqbit</code>.
        </p>

        <div className="flex flex-wrap gap-2 pt-1">
          <SecondaryButton className="h-9 text-xs" onClick={() => setModalKind('smartscreen')}>
            SmartScreen Guide
          </SecondaryButton>
          <SecondaryButton className="h-9 text-xs" onClick={() => setModalKind('licenses')}>
            Open Source Licenses
          </SecondaryButton>
          <SecondaryButton className="h-9 text-xs" onClick={() => setModalKind('privacy')}>
            Privacy Policy
          </SecondaryButton>
        </div>
      </GlassSurface>

      <ByngeModal
        open={modalKind !== null}
        title={
          modalKind === 'smartscreen'
            ? 'Windows SmartScreen Guide'
            : modalKind === 'licenses'
              ? 'Open Source Components'
              : 'Privacy Policy'
        }
        onClose={() => setModalKind(null)}
      >
        {modalKind === 'smartscreen' && (
          <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
            Unsigned open-source GitHub releases may trigger a Windows Defender SmartScreen prompt on first launch. Click <strong>More info</strong> and then <strong>Run anyway</strong> to install EIGHT Desktop.
          </p>
        )}
        {modalKind === 'licenses' && (
          <ul className="text-xs text-[var(--text-secondary)] space-y-1.5 list-disc pl-4">
            <li>Tauri v2 &amp; WebView2 (MIT / Apache-2.0)</li>
            <li>libmpv (LGPL-2.1+ / GPL-2.0+)</li>
            <li>QuickJS-NG / rquickjs (MIT)</li>
            <li>librqbit BitTorrent Engine (Apache-2.0)</li>
            <li>React, Zustand, TailwindCSS, Lucide Icons (MIT / ISC)</li>
          </ul>
        )}
        {modalKind === 'privacy' && (
          <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
            EIGHT stores all watchlist items, playback history, profiles, and API tokens strictly inside your local SQLite database (<code className="font-mono text-[11px] text-white/80">%APPDATA%\com.eight.desktop</code>). No analytics or telemetry servers are contacted.
          </p>
        )}
      </ByngeModal>
    </div>
  );
}
