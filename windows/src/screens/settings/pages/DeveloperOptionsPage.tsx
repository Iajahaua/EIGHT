import { useState } from 'react';
import { bridge } from '../../../bridge/tauriBridge';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { DEFAULT_THEME_CONFIG } from '../../../theme/themeTokens';
import { GlassSurface, PrimaryButton, SecondaryButton } from '../../../components/GlassPrimitives';

export function DeveloperOptionsPage({
  onReplayWalkthrough,
}: {
  onReplayWalkthrough?: () => void;
}) {
  const { setAccent, setGlassStyle, setAmoledMode, setReduceMotion, updatePref } = usePreferencesStore();
  const [logs, setLogs] = useState<string[]>([]);
  const [pingResult, setPingResult] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const refreshLogs = async () => {
    const [p, l] = await Promise.all([bridge.ping(), bridge.plugins.getLogs()]);
    setPingResult(p);
    setLogs(l);
  };

  const resetAllDefaults = () => {
    setAccent(DEFAULT_THEME_CONFIG.accent);
    setGlassStyle(DEFAULT_THEME_CONFIG.glassStyle);
    setAmoledMode(DEFAULT_THEME_CONFIG.amoledMode);
    setReduceMotion(DEFAULT_THEME_CONFIG.reduceMotion);
    updatePref('defaultQuality', 'auto');
    updatePref('seekIntervalSeconds', 10);
    updatePref('preferImax', false);
    updatePref('autoCropLetterbox', false);
    updatePref('imaxPictureMode', false);
    updatePref('decoderMode', 'auto');
    updatePref('smartFailoverEnabled', false);
    updatePref('subtitleSizePx', 26);
    updatePref('subtitleColor', '#FFFFFF');
    updatePref('subtitleBackgroundEnabled', false);
    updatePref('subtitleOutlineEnabled', true);
    updatePref('contentRegionPreset', 'US');
    updatePref('contentRegionPresets', []);
    setNotice('Reset UI, region, player, and subtitle preferences to factory defaults.');
  };

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Developer Options &amp; Diagnostics</h2>

      {/* 1. Diagnostics */}
      <GlassSurface radius="card" className="p-5 space-y-3">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
          1. Runtime Diagnostics
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <SecondaryButton onClick={() => void refreshLogs()}>Refresh Backend &amp; QuickJS Logs</SecondaryButton>
          {pingResult && <span className="text-xs text-[#34C759]">Backend IPC: {pingResult}</span>}
        </div>
      </GlassSurface>

      {/* 2. Network & DoH */}
      <GlassSurface radius="card" className="p-5 space-y-2 text-xs text-[var(--text-secondary)]">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
          2. Network &amp; DNS-over-HTTPS
        </div>
        <p>DoH Resolver: Active (Cloudflare / Quad9 DoH fallback with localhost bypass &amp; local Axum reverse proxy for custom headers &amp; HLS playlists).</p>
      </GlassSurface>

      {/* 3. QuickJS Plugin Sandbox */}
      <GlassSurface radius="card" className="p-5 space-y-3">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
          3. QuickJS-NG Plugin Sandbox Logs
        </div>
        <pre className="p-4 rounded-[14px] bg-black/55 border border-white/10 text-[11px] font-mono text-[var(--text-secondary)] max-h-60 overflow-y-auto whitespace-pre-wrap">
          {logs.length === 0 ? 'No QuickJS plugin logs recorded yet.' : logs.join('\n')}
        </pre>
      </GlassSurface>

      {/* 4. Cache & Engine Controls */}
      <GlassSurface radius="card" className="p-5 space-y-3">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
          4. Cache &amp; Engine Resets
        </div>
        <div className="flex flex-wrap gap-3">
          <SecondaryButton
            onClick={() => {
              void bridge.p2p.clearCache().then(() => setNotice('Cleared P2P cache.'));
            }}
          >
            Clear P2P Stream Cache
          </SecondaryButton>
          <SecondaryButton
            onClick={() => {
              void bridge.plugins.cancelAll().then(() => setNotice('Cancelled active scraper tasks.'));
            }}
          >
            Abort Active Scrapers
          </SecondaryButton>
        </div>
      </GlassSurface>

      {/* 5. Onboarding & Factory Defaults */}
      <GlassSurface radius="card" className="p-5 space-y-3">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
          5. Walkthrough &amp; Reset
        </div>
        <div className="flex flex-wrap gap-3">
          {onReplayWalkthrough && (
            <SecondaryButton onClick={onReplayWalkthrough}>Replay Spotlight Walkthrough</SecondaryButton>
          )}
          <PrimaryButton onClick={resetAllDefaults}>Reset Preferences to Defaults</PrimaryButton>
        </div>
        {notice && <div className="text-xs text-emerald-400">{notice}</div>}
      </GlassSurface>
    </div>
  );
}
