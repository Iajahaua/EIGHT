import { useEffect, useState } from 'react';
import { GlassSurface } from './GlassPrimitives';
import { WifiOff, X } from './ByngeIcons';

export function OfflineBanner({
  onJumpToDownloads,
}: {
  onJumpToDownloads?: () => void;
}) {
  const [isOnline, setIsOnline] = useState(() =>
    typeof navigator === 'undefined' ? true : navigator.onLine
  );
  const [dismissed, setDismissed] = useState(false);

  useEffect(() => {
    const onOnline = () => {
      setIsOnline(true);
      setDismissed(false);
    };
    const onOffline = () => {
      setIsOnline(false);
      setDismissed(false);
    };
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  if (isOnline || dismissed) return null;

  return (
    <GlassSurface
      radius="pill"
      className="mb-5 px-4 py-2.5 border border-amber-400/35 bg-amber-500/10 flex items-center justify-between gap-3"
    >
      <div className="flex items-center gap-2.5 text-xs text-amber-200 min-w-0">
        <WifiOff size={15} className="shrink-0 text-amber-300" />
        <span className="truncate font-medium">
          Offline mode — Saved local downloads still play without internet.
        </span>
      </div>
      <div className="flex items-center gap-2 shrink-0">
        {onJumpToDownloads && (
          <button
            type="button"
            onClick={onJumpToDownloads}
            className="px-3 py-1 rounded-full bg-amber-400/20 hover:bg-amber-400/30 text-amber-100 text-xs font-semibold cursor-pointer"
          >
            Jump to Downloads
          </button>
        )}
        <button
          type="button"
          aria-label="Dismiss offline banner"
          onClick={() => setDismissed(true)}
          className="w-6 h-6 rounded-full flex items-center justify-center text-amber-200/75 hover:text-white cursor-pointer"
        >
          <X size={13} />
        </button>
      </div>
    </GlassSurface>
  );
}
