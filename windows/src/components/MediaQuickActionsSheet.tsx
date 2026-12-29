import { useState } from 'react';
import type { MediaItem, WatchlistEntry } from '../bridge/tauriBridge';
import { Bookmark, Check, Copy, EyeOff, Info, Play } from './ByngeIcons';
import { ByngeModal, PrimaryButton, SecondaryButton } from './GlassPrimitives';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';

export function MediaQuickActionsSheet({
  item,
  inWatchlist,
  watchlistStatus,
  onClose,
  onOpenDetails,
  onPlayNow,
  onToggleWatchlist,
  onSetWatchlistStatus,
  onNotInterested,
}: {
  item: MediaItem | null;
  inWatchlist: boolean;
  watchlistStatus?: WatchlistEntry['status'];
  onClose: () => void;
  onOpenDetails: (item: MediaItem) => void;
  onPlayNow?: (item: MediaItem) => void;
  onToggleWatchlist: (item: MediaItem) => void;
  onSetWatchlistStatus?: (item: MediaItem, status: WatchlistEntry['status'] | null) => void;
  onNotInterested?: (item: MediaItem) => void;
}) {
  const [copied, setCopied] = useState(false);

  if (!item) return null;

  return (
    <ByngeModal open={Boolean(item)} title={item.title} onClose={onClose} maxWidthClass="max-w-[400px]">
      {item.overview && (
        <p className="text-xs text-[var(--text-secondary)] line-clamp-3">{item.overview}</p>
      )}
      <div className="flex flex-col gap-2.5 pt-1">
        <PrimaryButton
          className="w-full"
          onClick={() => {
            if (onPlayNow) {
              onPlayNow(item);
            } else {
              onOpenDetails(item);
            }
            onClose();
          }}
        >
          <Play size={16} /> Find Streams & Play
        </PrimaryButton>

        {onSetWatchlistStatus ? (
          <div className="grid grid-cols-3 gap-1.5">
            {(
              [
                ['TO_BE_WATCHED', 'To Watch'],
                ['WATCHING', 'Watching'],
                ['COMPLETED', 'Completed'],
              ] as Array<[WatchlistEntry['status'], string]>
            ).map(([st, lbl]) => {
              const active = inWatchlist && watchlistStatus === st;
              return (
                <button
                  key={st}
                  type="button"
                  onClick={() => {
                    onSetWatchlistStatus(item, active ? null : st);
                    onClose();
                  }}
                  className={`h-9 px-2 rounded-xl border text-[11px] font-semibold flex items-center justify-center gap-1 cursor-pointer ${
                    active
                      ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/18 text-[var(--accent-primary)]'
                      : 'border-white/12 bg-white/[0.04] text-[var(--text-secondary)] hover:text-white'
                  }`}
                >
                  {active && <Check size={12} />} {lbl}
                </button>
              );
            })}
          </div>
        ) : (
          <SecondaryButton
            className="w-full"
            onClick={() => {
              onToggleWatchlist(item);
              onClose();
            }}
          >
            <Bookmark size={16} /> {inWatchlist ? 'Remove from Library' : 'Add to Library'}
          </SecondaryButton>
        )}

        <SecondaryButton
          className="w-full"
          onClick={() => {
            onOpenDetails(item);
            onClose();
          }}
        >
          <Info size={16} /> View Full Details
        </SecondaryButton>

        <div className="grid grid-cols-2 gap-2">
          <SecondaryButton
            className="h-9 text-xs"
            onClick={() => {
              if (navigator.clipboard) {
                const numericTmdb = extractNumericTmdbId(item.id, item.tmdbId);
                const shareUrl = numericTmdb
                  ? `https://www.themoviedb.org/${item.mediaType === 'TV_SERIES' ? 'tv' : 'movie'}/${numericTmdb}`
                  : item.imdbId
                    ? `https://www.imdb.com/title/${item.imdbId}`
                    : '';
                void navigator.clipboard.writeText(
                  shareUrl
                    ? `${item.title} (${item.year ?? ''}) — ${shareUrl}`
                    : `${item.title} (${item.year ?? ''})`
                );
              }
              setCopied(true);
              window.setTimeout(() => setCopied(false), 1800);
            }}
          >
            <Copy size={13} /> {copied ? 'Copied!' : 'Copy Share Link'}
          </SecondaryButton>

          {onNotInterested && (
            <SecondaryButton
              className="h-9 text-xs"
              onClick={() => {
                onNotInterested(item);
                onClose();
              }}
            >
              <EyeOff size={13} /> Not Interested
            </SecondaryButton>
          )}
        </div>
      </div>
    </ByngeModal>
  );
}
