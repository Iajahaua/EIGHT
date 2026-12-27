import { useEffect, useState } from 'react';
import { bridge } from '../bridge/tauriBridge';

export function AmbientBackdropPlayer({
  youtubeKey,
  paused,
  fallbackBackdropUrl,
  title,
}: {
  youtubeKey?: string | null;
  paused: boolean;
  fallbackBackdropUrl?: string | null;
  title: string;
}) {
  const [streamUrl, setStreamUrl] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setStreamUrl(null);
    setFailed(false);
    if (!youtubeKey || paused) return;
    let alive = true;
    const timer = window.setTimeout(() => {
      void bridge.catalogs.getTrailerStream(youtubeKey).then((res) => {
        if (alive && res?.streamUrl && !res.streamUrl.includes('.m3u8')) {
          setStreamUrl(res.streamUrl);
        }
      });
    }, 650);
    return () => {
      alive = false;
      window.clearTimeout(timer);
    };
  }, [youtubeKey, paused]);

  return (
    <>
      {fallbackBackdropUrl && (
        <img
          src={fallbackBackdropUrl}
          alt={title}
          className="absolute inset-0 w-full h-full object-cover opacity-55"
        />
      )}
      {streamUrl && !paused && !failed && (
        <video
          src={streamUrl}
          autoPlay
          muted
          loop
          playsInline
          onError={() => setFailed(true)}
          className="absolute inset-0 w-full h-full object-cover opacity-50 transition-opacity duration-700"
        />
      )}
    </>
  );
}
