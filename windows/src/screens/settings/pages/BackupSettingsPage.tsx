import { useState } from 'react';
import { open as openFileDialog, save as saveFileDialog } from '@tauri-apps/plugin-dialog';
import { bridge, type BackupSummary } from '../../../bridge/tauriBridge';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { useProfileStore } from '../../../state/useProfileStore';
import { useLibraryStore } from '../../../state/useLibraryStore';
import { ByngeModal, GlassSurface, PrimaryButton, SecondaryButton } from '../../../components/GlassPrimitives';

export function BackupSettingsPage() {
  const [message, setMessage] = useState<string | null>(null);
  const [pendingImport, setPendingImport] = useState<{ path: string; summary: BackupSummary | null } | null>(null);
  const [importing, setImporting] = useState(false);

  const exportJson = async () => {
    try {
      const target = await saveFileDialog({
        defaultPath: 'eight-backup-v4.eight',
        filters: [{ name: 'EIGHT JSON Backup', extensions: ['eight', 'bynge', 'json'] }],
      });
      if (target) {
        await bridge.sync.exportBackup(target);
        setMessage(`Exported Android-compatible v4 backup to ${target}`);
      }
    } catch (e) {
      setMessage(e instanceof Error ? e.message : 'Export failed');
    }
  };

  const pickImportJson = async () => {
    try {
      const file = await openFileDialog({
        filters: [{ name: 'EIGHT JSON Backup', extensions: ['eight', 'bynge', 'json'] }],
      });
      if (typeof file === 'string' && file) {
        const check = await bridge.sync.inspectBackup(file);
        if (!check.isValid) {
          setMessage(check.errorMessage ?? 'Invalid backup file');
          return;
        }
        setPendingImport({ path: file, summary: check.summary ?? null });
      }
    } catch (e) {
      setMessage(e instanceof Error ? e.message : 'Import inspection failed');
    }
  };

  const confirmImport = async () => {
    if (!pendingImport) return;
    setImporting(true);
    try {
      await bridge.sync.importBackup(pendingImport.path);
      await usePreferencesStore.getState().hydratePreferences();
      await useProfileStore.getState().hydrateProfiles();
      await useLibraryStore.getState().hydrateLibrary(useProfileStore.getState().activeProfileId);
      setPendingImport(null);
      setMessage('Configuration restored cleanly! Preferences and Library synced.');
    } catch (e) {
      setMessage(e instanceof Error ? e.message : 'Import failed');
    } finally {
      setImporting(false);
    }
  };

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Backup & Restore</h2>
      <GlassSurface radius="card" className="p-5 space-y-4">
        <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
          Exports and imports plain UTF-8 JSON (Backup v4, up to 15 MB) compatible with EIGHT Android.
          Legacy <code className="font-mono">.bynge</code> / v1–v3 backups are also supported. Sensitive
          OAuth tokens, PIN hashes, and API keys are stripped automatically for portability.
        </p>
        <div className="flex flex-wrap gap-3">
          <PrimaryButton onClick={() => void exportJson()}>Export Backup (.eight)</PrimaryButton>
          <SecondaryButton onClick={() => void pickImportJson()}>Import Backup</SecondaryButton>
        </div>
        {message && <div className="text-xs text-[var(--accent-primary)]">{message}</div>}
      </GlassSurface>

      <ByngeModal
        open={Boolean(pendingImport)}
        title="Confirm Backup Restore"
        onClose={() => {
          if (!importing) setPendingImport(null);
        }}
      >
        <div className="space-y-3 text-xs text-[var(--text-secondary)]">
          <p className="text-[var(--text-primary)]">
            Restore settings, profiles, and library entries from this backup?
          </p>
          {pendingImport?.summary && (
            <div className="grid grid-cols-2 gap-2 p-3 rounded-[12px] bg-white/[0.04] border border-white/10 font-mono tabular-nums">
              <div>Profiles: <span className="text-white">{pendingImport.summary.profilesCount}</span></div>
              <div>Saved items: <span className="text-white">{pendingImport.summary.savedContentCount}</span></div>
              <div>History rows: <span className="text-white">{pendingImport.summary.historyCount}</span></div>
              <div>Preferences: <span className="text-white">{pendingImport.summary.preferencesCount}</span></div>
            </div>
          )}
          <div className="text-[11px] text-[var(--text-muted)]">
            Cloud scrobble &amp; Debrid toggles reset to off until you re-enter keys/sign in.
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <SecondaryButton onClick={() => setPendingImport(null)} disabled={importing}>
              Cancel
            </SecondaryButton>
            <PrimaryButton onClick={() => void confirmImport()} disabled={importing}>
              {importing ? 'Restoring...' : 'Restore Backup'}
            </PrimaryButton>
          </div>
        </div>
      </ByngeModal>
    </div>
  );
}
