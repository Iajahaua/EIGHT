import { usePlayerStore } from '../state/usePlayerStore';
import { usePreferencesStore } from '../state/usePreferencesStore';

export function StatsOsd({ visible }: { visible: boolean }) {
  const activeServerName = usePlayerStore((s) => s.activeServerName);
  const activeResolutionLabel = usePlayerStore((s) => s.activeResolutionLabel);
  const isImaxStream = usePlayerStore((s) => s.isImaxStream);
  const isOfflinePlayback = usePlayerStore((s) => s.isOfflinePlayback);
  const isP2pActive = usePlayerStore((s) => s.isP2pActive);
  const p2pStats = usePlayerStore((s) => s.p2pStats);
  const speed = usePlayerStore((s) => s.speed);
  const volume = usePlayerStore((s) => s.volume);
  const tracks = usePlayerStore((s) => s.tracks);
  const activeAudioId = usePlayerStore((s) => s.activeAudioId);
  const activeSubId = usePlayerStore((s) => s.activeSubId);
  const decoderMode = usePreferencesStore((s) => s.decoderMode);

  if (!visible) return null;

  const audioTrack = tracks.find((t) => t.trackType === 'audio' && t.id === activeAudioId);
  const subTrack = tracks.find((t) => t.trackType === 'sub' && t.id === activeSubId);

  return (
    <div
      data-testid="player-stats-osd"
      className="pointer-events-none absolute top-20 left-6 z-40 rounded-[14px] bg-[var(--bg-canvas,#07080C)]/90 border border-white/12 px-4 py-3 text-[11px] font-mono tabular-nums text-[var(--text-secondary,#9CA3B2)] space-y-1 shadow-2xl min-w-[230px]"
    >
      <div className="text-[10px] font-semibold uppercase tracking-widest text-[var(--text-primary,#EDF0F5)] pb-1 border-b border-white/10">
        Stream Stats
      </div>
      <div className="flex justify-between gap-4">
        <span>Source</span>
        <span className="text-white truncate max-w-[140px]">
          {isOfflinePlayback ? 'Offline Local' : activeServerName || 'Auto'}
        </span>
      </div>
      <div className="flex justify-between gap-4">
        <span>Edition</span>
        <span className="text-white">
          {activeResolutionLabel || 'Auto'}
          {isImaxStream ? ' · IMAX' : ''}
        </span>
      </div>
      <div className="flex justify-between gap-4">
        <span>Decoder</span>
        <span className="text-white">{decoderMode.toUpperCase()}</span>
      </div>
      <div className="flex justify-between gap-4">
        <span>Speed / Vol</span>
        <span className="text-white">
          {speed.toFixed(2)}x · {Math.round(volume)}%
        </span>
      </div>
      <div className="flex justify-between gap-4">
        <span>Audio</span>
        <span className="text-white truncate max-w-[140px]">
          {audioTrack?.lang?.toUpperCase() || audioTrack?.title || 'Default'}
        </span>
      </div>
      <div className="flex justify-between gap-4">
        <span>Subtitles</span>
        <span className="text-white truncate max-w-[140px]">
          {activeSubId == null ? 'Off' : subTrack?.lang?.toUpperCase() || subTrack?.title || `#${activeSubId}`}
        </span>
      </div>
      {isP2pActive && p2pStats && (
        <div className="flex justify-between gap-4 pt-1 border-t border-white/10">
          <span>P2P Swarm</span>
          <span className="text-emerald-300">
            {p2pStats.livePeers}p · {Math.round(p2pStats.downloadKbps)} KB/s
          </span>
        </div>
      )}
    </div>
  );
}
