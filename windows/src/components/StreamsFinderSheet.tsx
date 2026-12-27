import type { StreamSource } from '../bridge/tauriBridge';
import { Download, Play, X } from './ByngeIcons';
import { GlassSurface } from './GlassPrimitives';

function qualityScore(q?: string | null): number {
  const lower = (q ?? '').toLowerCase();
  if (lower.includes('4k') || lower.includes('2160')) return 400;
  if (lower.includes('1080') || lower.includes('fhd')) return 300;
  if (lower.includes('720') || lower.includes('hd')) return 200;
  if (lower.includes('480') || lower.includes('sd')) return 100;
  return 50;
}

export function rankAndSortStreams(streams: StreamSource[]): StreamSource[] {
  return [...streams].sort((a, b) => {
    const qDiff = qualityScore(b.quality) - qualityScore(a.quality);
    if (qDiff !== 0) return qDiff;
    const seedDiff = (b.seeders ?? 0) - (a.seeders ?? 0);
    if (seedDiff !== 0) return seedDiff;
    return a.name.localeCompare(b.name);
  });
}

function getSourceBadge(s: StreamSource): { label: string; colorClass: string } {
  const pid = (s.providerId ?? '').toLowerCase();
  const safeUrl = s.url ?? '';
  if (pid.includes('debrid') || pid === 'torbox') {
    return { label: 'DEBRID', colorClass: 'bg-[#E0B451]/20 text-[#E0B451] border-[#E0B451]/35' };
  }
  if (s.isTorrent || safeUrl.startsWith('magnet:') || Boolean(s.infoHash)) {
    return { label: 'TORRENT P2P', colorClass: 'bg-[#38D9FF]/20 text-[#38D9FF] border-[#38D9FF]/35' };
  }
  return { label: 'DIRECT', colorClass: 'bg-[#34C759]/20 text-[#34C759] border-[#34C759]/35' };
}

export function StreamsFinderSheet({
  open,
  title,
  loading,
  progress,
  streams,
  preserveOrder = false,
  onClose,
  onSelectStream,
  onDownloadStream,
}: {
  open: boolean;
  title: string;
  loading: boolean;
  progress?: { done: number; total: number } | null;
  streams: StreamSource[];
  preserveOrder?: boolean;
  onClose: () => void;
  onSelectStream: (stream: StreamSource) => void;
  onDownloadStream: (stream: StreamSource) => void;
}) {
  if (!open) return null;
  const sorted = preserveOrder ? streams : rankAndSortStreams(streams);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-6"
      onClick={onClose}
    >
      <GlassSurface
        radius="dialog"
        role="dialog"
        aria-modal="true"
        aria-label={`Available sources for ${title}`}
        className="bynge-glass-hud w-full max-w-[680px] max-h-[82vh] flex flex-col overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between px-6 py-4 border-b border-white/[0.08]">
          <div>
            <div className="text-[11px] uppercase tracking-[0.16em] text-[var(--accent-primary)] font-semibold">
              Available Sources
            </div>
            <h3 className="text-lg font-semibold text-[var(--text-primary)] truncate">{title}</h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close streams sheet"
            className="w-8 h-8 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
          >
            <X size={16} />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-5 space-y-3">
          {loading && (
            <div className="text-xs text-[var(--text-secondary)] py-2 flex items-center justify-between gap-3">
              <span>
                {progress && progress.total > 0
                  ? `Scanning providers (${progress.done}/${progress.total}) · ${sorted.length} source(s) found`
                  : 'Querying installed EIGHT `.js` plugins, Stremio addons, and Debrid caches...'}
              </span>
              {progress && progress.total > 0 && (
                <span className="tabular-nums text-[var(--accent-primary)] font-semibold">
                  {Math.round((progress.done / progress.total) * 100)}%
                </span>
              )}
            </div>
          )}

          {!loading && sorted.length === 0 && (
            <div className="text-sm text-[var(--text-tertiary)] py-8 text-center">
              No streams found from active providers. Enable/install a plugin repo in Settings → Plugins.
            </div>
          )}

          {sorted.map((stream, i) => {
            const badge = getSourceBadge(stream);
            const urlLower = (stream.url ?? '').trim().toLowerCase();
            const isDirectDownloadable =
              !stream.isTorrent &&
              !stream.infoHash &&
              urlLower.startsWith('http') &&
              !urlLower.includes('.m3u8') &&
              !urlLower.includes('.mpd');
            return (
              <div
                key={`${stream.name}-${stream.url}-${i}`}
                className="flex items-center justify-between gap-4 p-4 rounded-[16px] bg-white/[0.04] border border-white/[0.08] hover:border-[var(--accent-primary)]/45 transition-colors"
              >
                <div className="min-w-0 flex-1 space-y-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <span className="text-sm font-semibold text-white">{stream.name}</span>
                    {stream.quality && (
                      <span className="px-2 py-0.5 rounded-md text-[10px] font-bold bg-white/15 text-[var(--accent-primary)]">
                        {stream.quality}
                      </span>
                    )}
                    <span
                      className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border ${badge.colorClass}`}
                    >
                      {badge.label}
                    </span>
                    {stream.seeders != null && (
                      <span className="text-[11px] text-[var(--text-secondary)] tabular-nums">
                        {stream.seeders} seeders
                      </span>
                    )}
                    {stream.size && (
                      <span className="text-[11px] text-[var(--text-secondary)] tabular-nums">
                        {stream.size}
                      </span>
                    )}
                  </div>
                  <div className="text-xs text-[var(--text-secondary)] truncate">{stream.title}</div>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  {isDirectDownloadable && (
                    <button
                      type="button"
                      aria-label={`Download ${stream.title}`}
                      onClick={() => onDownloadStream(stream)}
                      className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white cursor-pointer"
                    >
                      <Download size={15} />
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => onSelectStream(stream)}
                    className="bynge-press px-4 h-9 rounded-full bg-[var(--accent-primary)] text-[#05070B] text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
                  >
                    <Play size={14} /> Play
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      </GlassSurface>
    </div>
  );
}
