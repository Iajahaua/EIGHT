import { useEffect, useState } from 'react';
import { bridge, getAppVersion, type WindowsUpdateInfo } from '../../../bridge/tauriBridge';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { ByngeModal, GlassSurface, PrimaryButton, SecondaryButton } from '../../../components/GlassPrimitives';
import { ReleaseNotesView } from '../../../components/ReleaseNotesView';

export function UpdateSettingsPage() {
  const { githubOtaToken } = usePreferencesStore();
  const [appVer, setAppVer] = useState('2.0.0');
  const [info, setInfo] = useState<WindowsUpdateInfo | null>(null);
  const [checking, setChecking] = useState(false);
  const [installing, setInstalling] = useState(false);
  const [changelogOpen, setChangelogOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void getAppVersion().then(setAppVer);
  }, []);

  const checkNow = async () => {
    setChecking(true);
    setError(null);
    try {
      const ver = await getAppVersion();
      setAppVer(ver);
      const res = await bridge.updater.checkWindowsUpdate(ver, githubOtaToken || undefined);
      setInfo(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to check for updates');
    } finally {
      setChecking(false);
    }
  };

  const installNow = async (url: string) => {
    setInstalling(true);
    setError(null);
    try {
      await bridge.updater.downloadAndLaunchInstaller(url);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to download/launch installer');
    } finally {
      setInstalling(false);
    }
  };

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Windows Updates</h2>
      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="text-sm text-[var(--text-secondary)]">
          Installed Version: <span className="text-white font-semibold font-mono">win-v{appVer}</span>
        </div>
        <PrimaryButton onClick={() => void checkNow()} disabled={checking || installing}>
          {checking ? 'Checking win-v* Releases...' : 'Check for Updates'}
        </PrimaryButton>
        {error && <div className="text-xs text-[#EF4444]">{error}</div>}
        {info && (
          <div className="space-y-3 pt-2 border-t border-white/[0.06]">
            <div className="text-sm font-semibold text-white">
              {info.hasUpdate
                ? `Update Available: win-v${appVer} → ${info.tagName}`
                : 'You are on the latest Windows release.'}
            </div>
            {info.releaseTitle && (
              <div className="text-xs text-[var(--text-secondary)]">{info.releaseTitle}</div>
            )}
            <div className="flex flex-wrap gap-2">
              {info.hasUpdate && info.installerUrl && (
                <PrimaryButton
                  disabled={installing}
                  onClick={() => void installNow(info.installerUrl!)}
                >
                  {installing ? 'Downloading & Launching Installer...' : `Download & Install ${info.tagName}`}
                </PrimaryButton>
              )}
              {info.changelog && (
                <SecondaryButton onClick={() => setChangelogOpen(true)}>
                  What&apos;s New
                </SecondaryButton>
              )}
            </div>
          </div>
        )}
      </GlassSurface>

      <ByngeModal
        open={changelogOpen && Boolean(info)}
        title={info?.tagName ? `Release Notes · ${info.tagName}` : 'Release Notes'}
        onClose={() => setChangelogOpen(false)}
        maxWidthClass="max-w-[560px]"
      >
        <div className="space-y-3">
          {info?.publishedAt && (
            <div className="text-[11px] font-mono text-[var(--text-muted)]">
              Published: {info.publishedAt.slice(0, 10)}
              {info.installerSizeBytes > 0
                ? ` · ${(info.installerSizeBytes / (1024 * 1024)).toFixed(1)} MB`
                : ''}
            </div>
          )}
          <div className="p-3.5 rounded-[12px] bg-black/45 border border-white/10 max-h-72 overflow-y-auto">
            <ReleaseNotesView changelog={info?.changelog || 'No changelog provided.'} />
          </div>
          <div className="flex justify-end">
            <SecondaryButton onClick={() => setChangelogOpen(false)}>Close</SecondaryButton>
          </div>
        </div>
      </ByngeModal>
    </div>
  );
}
