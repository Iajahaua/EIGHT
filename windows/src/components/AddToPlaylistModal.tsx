import { useState } from 'react';
import type { MediaItem } from '../bridge/tauriBridge';
import { useLibraryStore } from '../state/useLibraryStore';
import { useProfileStore } from '../state/useProfileStore';
import { ByngeModal, PrimaryButton, SecondaryButton } from './GlassPrimitives';
import { Check, Plus } from './ByngeIcons';

export function AddToPlaylistModal({
  item,
  open,
  onClose,
}: {
  item: MediaItem | null;
  open: boolean;
  onClose: () => void;
}) {
  const { activeProfileId } = useProfileStore();
  const {
    playlists,
    createPlaylistLocal,
    addItemToPlaylistLocal,
    removeItemFromPlaylistLocal,
  } = useLibraryStore();

  const [newName, setNewName] = useState('');

  if (!open || !item) return null;

  const profilePlaylists = playlists.filter((p) => p.profileId === activeProfileId);

  const handleCreate = () => {
    const clean = newName.trim();
    if (!clean) return;
    const created = createPlaylistLocal(activeProfileId, clean);
    addItemToPlaylistLocal(activeProfileId, created.id, {
      mediaId: item.id,
      title: item.title,
      posterUrl: item.posterUrl,
      mediaType: item.mediaType,
      year: item.year,
    });
    setNewName('');
  };

  return (
    <ByngeModal open={open} title={`Add "${item.title}" to Playlist`} onClose={onClose} maxWidthClass="max-w-[440px]">
      <div className="space-y-4">
        <div className="flex gap-2">
          <input
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                handleCreate();
              }
            }}
            placeholder="Create new playlist..."
            className="flex-1 h-10 px-3 rounded-[12px] bg-black/40 border border-white/15 text-xs text-white focus:outline-none"
          />
          <PrimaryButton className="h-10 px-4 text-xs" onClick={handleCreate}>
            <Plus size={14} /> Create
          </PrimaryButton>
        </div>

        <div className="space-y-2 max-h-60 overflow-y-auto pr-1">
          {profilePlaylists.length === 0 ? (
            <div className="text-xs text-[var(--text-tertiary)] py-4 text-center">
              No custom playlists yet. Create one above!
            </div>
          ) : (
            profilePlaylists.map((pl) => {
              const contains = pl.items.some((x) => x.mediaId === item.id);
              return (
                <button
                  key={pl.id}
                  type="button"
                  onClick={() => {
                    if (contains) {
                      removeItemFromPlaylistLocal(activeProfileId, pl.id, item.id);
                    } else {
                      addItemToPlaylistLocal(activeProfileId, pl.id, {
                        mediaId: item.id,
                        title: item.title,
                        posterUrl: item.posterUrl,
                        mediaType: item.mediaType,
                        year: item.year,
                      });
                    }
                  }}
                  className={`w-full p-3 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                    contains
                      ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                      : 'border-white/10 bg-white/[0.04] text-[var(--text-secondary)] hover:text-white'
                  }`}
                >
                  <div>
                    <div className="font-semibold text-white">{pl.name}</div>
                    <div className="text-[11px] opacity-75">{pl.items.length} item(s)</div>
                  </div>
                  {contains && <Check size={15} className="text-[var(--accent-primary)]" />}
                </button>
              );
            })
          )}
        </div>

        <div className="flex justify-end">
          <SecondaryButton className="h-9 text-xs" onClick={onClose}>
            Done
          </SecondaryButton>
        </div>
      </div>
    </ByngeModal>
  );
}
