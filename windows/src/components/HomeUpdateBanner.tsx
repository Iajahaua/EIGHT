import { useState } from 'react';
import type { WindowsUpdateInfo } from '../bridge/tauriBridge';
import { Download, Info, X } from './ByngeIcons';
import { ByngeModal, GlassSurface, PrimaryButton, SecondaryButton } from './GlassPrimitives';
import { ReleaseNotesView } from './ReleaseNotesView';

export function HomeUpdateBanner({
  update,
  onInstall,
  onDismiss,
}: {
  update: WindowsUpdateInfo | null;
  onInstall: (url: string) => void;
  onDismiss: () => void;
}) {
  const [notesOpen, setNotesOpen] = useState(false);

  if (!update || !update.hasUpdate) return null;

  const sizeLabel =
    update.installerSizeBytes > 0
      ? `${(update.installerSizeBytes / (1024 * 1024)).toFixed(1)} MB`
      : null;

  return (
    <>
      <GlassSurface
        radius="m"
        className="mb-6 p-4 flex flex-wrap items-center justify-between gap-4 border border-white/15"
      >
        <div className="min-w-0 flex-1 space-y-0.5">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="px-2 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider bg-[var(--accent-primary)] text-[var(--accent-ink,#07080C)]">
              Update Available
            </span>
            <span className="text-sm font-semibold text-[var(--text-primary)] font-mono tabular-nums">
              EIGHT Desktop {update.tagName || `win-v${update.versionName}`}
            </span>
            {sizeLabel && (
              <span className="text-[11px] text-[var(--text-muted)] font-mono tabular-nums">
                {sizeLabel}
              </span>
            )}
          </div>
          <div className="text-xs text-[var(--text-secondary)] truncate">
            {update.releaseTitle || 'New features, stability improvements, and security updates.'}
          </div>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          {update.changelog && (
            <SecondaryButton className="h-8 px-3.5 text-xs" onClick={() => setNotesOpen(true)}>
              <Info size={13} /> What&apos;s New
            </SecondaryButton>
          )}
          {update.installerUrl && (
            <PrimaryButton className="h-8 px-4 text-xs" onClick={() => onInstall(update.installerUrl!)}>
              <Download size={14} /> Update Now
            </PrimaryButton>
          )}
          <button
            type="button"
            onClick={onDismiss}
            aria-label="Dismiss update banner"
            className="w-8 h-8 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
          >
            <X size={14} />
          </button>
        </div>
      </GlassSurface>

      <ByngeModal
        open={notesOpen}
        title={`What's New in ${update.tagName || `win-v${update.versionName}`}`}
        onClose={() => setNotesOpen(false)}
        maxWidthClass="max-w-[560px]"
      >
        <div className="space-y-4">
          <div className="flex flex-wrap items-center gap-3 text-[11px] font-mono text-[var(--text-muted)]">
            {update.publishedAt && <span>Released: {update.publishedAt.slice(0, 10)}</span>}
            {sizeLabel && <span>Size: {sizeLabel}</span>}
          </div>
          <div className="max-h-72 overflow-y-auto pr-1">
            <ReleaseNotesView changelog={update.changelog} />
          </div>
          <div className="flex justify-end gap-2 pt-2 border-t border-white/[0.08]">
            <SecondaryButton onClick={() => setNotesOpen(false)}>Later</SecondaryButton>
            {update.installerUrl && (
              <PrimaryButton
                onClick={() => {
                  setNotesOpen(false);
                  onInstall(update.installerUrl!);
                }}
              >
                <Download size={14} /> Download &amp; Install
              </PrimaryButton>
            )}
          </div>
        </div>
      </ByngeModal>
    </>
  );
}
