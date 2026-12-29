import { useEffect, useState } from 'react';
import { open as openFolderDialog } from '@tauri-apps/plugin-dialog';
import { bridge } from '../../../bridge/tauriBridge';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { useProfileStore } from '../../../state/useProfileStore';
import { AppSwitch, GlassSurface, SecondaryButton } from '../../../components/GlassPrimitives';

export function StorageSettingsPage() {
  const {
    downloadDir,
    p2pEnabled,
    p2pDownloadLimitKbps,
    p2pUploadLimitKbps,
    updatePref,
  } = usePreferencesStore();
  const { activeProfileId } = useProfileStore();
  const [downloadedBytes, setDownloadedBytes] = useState(0);
  const [downloadCount, setDownloadCount] = useState(0);
  const [cacheNotice, setCacheNotice] = useState<string | null>(null);

  useEffect(() => {
    void bridge.downloads.list(activeProfileId).then((items) => {
      setDownloadCount(items.length);
      setDownloadedBytes(items.reduce((sum, x) => sum + x.downloadedBytes, 0));
    });
  }, [activeProfileId]);

  const pickDir = async () => {
    try {
      const selected = await openFolderDialog({ directory: true });
      if (typeof selected === 'string' && selected) {
        updatePref('downloadDir', selected);
      }
    } catch {
      // ignore if cancelled
    }
  };

  const gbUsed = (downloadedBytes / (1024 * 1024 * 1024)).toFixed(2);
  const mbUsed = (downloadedBytes / (1024 * 1024)).toFixed(1);

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Storage &amp; P2P</h2>

      <GlassSurface radius="card" className="p-5 space-y-3 border border-white/12">
        <div className="flex items-center justify-between gap-4">
          <div>
            <div className="text-sm font-semibold text-white">EIGHT Storage Breakdown</div>
            <div className="text-xs text-[var(--text-secondary)] tabular-nums">
              {downloadedBytes >= 1024 * 1024 * 1024 ? `${gbUsed} GB` : `${mbUsed} MB`} across {downloadCount} offline file(s)
            </div>
          </div>
        </div>
        <div className="h-3.5 w-full rounded-full bg-white/[0.06] overflow-hidden border border-white/10">
          <div
            className="h-full bg-gradient-to-r from-[var(--accent-primary)] to-emerald-400"
            style={{ width: `${Math.max(downloadCount > 0 ? 10 : 0, Math.min(100, (downloadedBytes / (10 * 1024 * 1024 * 1024)) * 100))}%` }}
          />
        </div>
      </GlassSurface>

      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="flex items-center justify-between gap-4">
          <div className="min-w-0">
            <div className="text-sm font-semibold text-white">Downloads Folder</div>
            <div className="text-xs text-[var(--text-secondary)] truncate">
              {downloadDir || '%USERPROFILE%\\Videos\\BYNGE'}
            </div>
          </div>
          <SecondaryButton onClick={() => void pickDir()}>Choose Folder</SecondaryButton>
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Built-in P2P BitTorrent Streaming</div>
            <div className="text-xs text-[var(--text-secondary)]">Stream magnet links locally via librqbit</div>
          </div>
          <AppSwitch checked={p2pEnabled} onChange={(v) => updatePref('p2pEnabled', v)} label="Enable P2P" />
        </div>

        <div className="grid grid-cols-2 gap-3 pt-3 border-t border-white/[0.06]">
          <div>
            <label className="text-xs text-[var(--text-secondary)] block mb-1">Max Download (KB/s, 0 = unlimited)</label>
            <input
              type="number"
              min={0}
              value={p2pDownloadLimitKbps}
              onChange={(e) => {
                const v = Number(e.target.value);
                updatePref('p2pDownloadLimitKbps', Number.isFinite(v) ? Math.max(0, Math.round(v)) : 0);
              }}
              className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
            />
          </div>
          <div>
            <label className="text-xs text-[var(--text-secondary)] block mb-1">Max Upload (KB/s)</label>
            <input
              type="number"
              min={0}
              value={p2pUploadLimitKbps}
              onChange={(e) => {
                const v = Number(e.target.value);
                updatePref('p2pUploadLimitKbps', Number.isFinite(v) ? Math.max(0, Math.round(v)) : 0);
              }}
              className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
            />
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3 pt-3 border-t border-white/[0.06]">
          <SecondaryButton
            onClick={() => {
              void bridge.p2p.clearCache().then(() => setCacheNotice('Cleared P2P stream cache.'));
            }}
          >
            Clear P2P Stream Cache
          </SecondaryButton>
          {cacheNotice && <span className="text-xs text-emerald-400">{cacheNotice}</span>}
        </div>
      </GlassSurface>
    </div>
  );
}
