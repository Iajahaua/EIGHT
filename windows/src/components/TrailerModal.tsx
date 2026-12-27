import { useEffect, useState } from 'react';
import { open as openShellUrl } from '@tauri-apps/plugin-shell';
import { bridge, isTauriRuntime, type TrailerStreamResult } from '../bridge/tauriBridge';
import { ByngeModal, SecondaryButton } from './GlassPrimitives';
import { ExternalLink, Volume2, VolumeX } from './ByngeIcons';

export function TrailerModal({
  youtubeKey,
  title,
  onClose,
}: {
  youtubeKey: string | null;
  title: string;
  onClose: () => void;
}) {
  const [stream, setStream] = useState<TrailerStreamResult | null>(null);
  const [loading, setLoading] = useState(false);
  const [videoFailed, setVideoFailed] = useState(false);
  const [muted, setMuted] = useState(false);

  useEffect(() => {
    if (!youtubeKey) {
      setStream(null);
      setVideoFailed(false);
      return;
    }
    let alive = true;
    setLoading(true);
    setVideoFailed(false);
    void bridge.catalogs
      .getTrailerStream(youtubeKey)
      .then((res) => {
        if (alive) setStream(res);
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [youtubeKey]);

  if (!youtubeKey) return null;

  const watchUrl = `https://www.youtube.com/watch?v=${encodeURIComponent(youtubeKey)}`;

  return (
    <ByngeModal open={Boolean(youtubeKey)} title={`${title} — Trailer`} onClose={onClose} maxWidthClass="max-w-[820px]">
      <div className="space-y-3">
        <div className="w-full aspect-video rounded-[16px] overflow-hidden bg-black border border-white/10 relative">
          {loading ? (
            <div className="w-full h-full flex items-center justify-center text-xs text-[var(--text-secondary)]">
              Loading native trailer stream...
            </div>
          ) : stream && !videoFailed ? (
            <>
              <video
                src={stream.streamUrl}
                controls
                autoPlay
                muted={muted}
                playsInline
                onError={() => setVideoFailed(true)}
                className="w-full h-full object-contain bg-black"
              />
              <div className="absolute top-3 right-3 flex items-center gap-2">
                <span className="px-2 py-0.5 rounded-md bg-black/75 border border-white/15 text-[10px] font-bold text-white">
                  {stream.qualityLabel}
                </span>
                <button
                  type="button"
                  aria-label={muted ? 'Unmute trailer' : 'Mute trailer'}
                  onClick={() => setMuted((m) => !m)}
                  className="w-8 h-8 rounded-full bg-black/75 border border-white/15 text-white flex items-center justify-center cursor-pointer"
                >
                  {muted ? <VolumeX size={14} /> : <Volume2 size={14} />}
                </button>
              </div>
            </>
          ) : (
            <iframe
              src={`https://www.youtube-nocookie.com/embed/${youtubeKey}?autoplay=1&rel=0`}
              title={`${title} Trailer`}
              className="w-full h-full border-0"
              allow="autoplay; encrypted-media; picture-in-picture"
              allowFullScreen
            />
          )}
        </div>

        <div className="flex items-center justify-between gap-3">
          <span className="text-[11px] text-[var(--text-tertiary)]">
            {stream && !videoFailed
              ? 'Playing direct YouTube InnerTube native stream'
              : 'Embedded fallback active — open externally if restricted'}
          </span>
          <SecondaryButton
            type="button"
            className="h-8 px-3 text-xs"
            onClick={() => {
              if (isTauriRuntime()) {
                void openShellUrl(watchUrl).catch(() => window.open(watchUrl, '_blank', 'noreferrer'));
              } else {
                window.open(watchUrl, '_blank', 'noreferrer');
              }
            }}
          >
            <ExternalLink size={13} /> Open on YouTube
          </SecondaryButton>
        </div>
      </div>
    </ByngeModal>
  );
}
