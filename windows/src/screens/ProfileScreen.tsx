import { useState } from 'react';
import { useProfileStore } from '../state/useProfileStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { bridge } from '../bridge/tauriBridge';
import { resolveProfileAvatarUrl } from '../components/TopHeaderBar';
import { ByngeModal, GlassSurface, PrimaryButton, SecondaryButton } from '../components/GlassPrimitives';
import { QuickProfileSwitcher } from '../components/QuickProfileSwitcher';
import { Globe, LockClosedIcon, Plus, Settings, Sparkles, Trash2 } from '../components/ByngeIcons';

const DEFAULT_AVATARS = [
  'default1',
  'default2',
  'default3',
  'default4',
  'default5',
  'default6',
  'default7',
  'default8',
];

async function cropImageToCircularAvatar(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const size = 256;
        const canvas = document.createElement('canvas');
        canvas.width = size;
        canvas.height = size;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          reject(new Error('Canvas not supported'));
          return;
        }
        const minSide = Math.min(img.width, img.height);
        const sx = (img.width - minSide) / 2;
        const sy = (img.height - minSide) / 2;
        ctx.beginPath();
        ctx.arc(size / 2, size / 2, size / 2, 0, Math.PI * 2);
        ctx.closePath();
        ctx.clip();
        ctx.drawImage(img, sx, sy, minSide, minSide, 0, 0, size, size);
        resolve(canvas.toDataURL('image/webp', 0.9));
      };
      img.onerror = () => reject(new Error('Invalid image file'));
      img.src = String(reader.result);
    };
    reader.onerror = () => reject(new Error('Failed reading image file'));
    reader.readAsDataURL(file);
  });
}

export function ProfileScreen({
  onOpenSettings,
  onOpenUniverse,
}: {
  onOpenSettings: () => void;
  onOpenUniverse: () => void;
}) {
  const { profiles, activeProfileId, hydrateProfiles } = useProfileStore();
  const { traktUsername } = usePreferencesStore();
  const [switcherOpen, setSwitcherOpen] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [editOpen, setEditOpen] = useState(false);

  const [newName, setNewName] = useState('');
  const [newType, setNewType] = useState<'STANDARD' | 'KIDS' | 'ADMIN'>('STANDARD');
  const [newAvatar, setNewAvatar] = useState('default1');
  const [newPin, setNewPin] = useState('');
  const [createError, setCreateError] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);

  const [editName, setEditName] = useState('');
  const [editAvatar, setEditAvatar] = useState('default1');
  const [editPinMode, setEditPinMode] = useState<'keep' | 'set' | 'clear'>('keep');
  const [editCurrentPin, setEditCurrentPin] = useState('');
  const [editPin, setEditPin] = useState('');
  const [editError, setEditError] = useState<string | null>(null);
  const [savingEdit, setSavingEdit] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const active = profiles.find((p) => p.id === activeProfileId) ?? profiles[0];

  const openEditModal = () => {
    if (!active) return;
    setEditName(active.name);
    setEditAvatar(active.avatarId || 'default1');
    setEditPinMode('keep');
    setEditCurrentPin('');
    setEditPin('');
    setEditError(null);
    setConfirmDelete(false);
    setEditOpen(true);
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanName = newName.trim();
    const cleanPin = newPin.trim();
    if (!cleanName || creating) return;
    if (cleanPin && !/^\d{4,6}$/.test(cleanPin)) {
      setCreateError('PIN must be 4 to 6 numeric digits (or leave empty).');
      return;
    }
    setCreating(true);
    setCreateError(null);
    try {
      await bridge.profiles.create(cleanName, newType, newAvatar, cleanPin || undefined);
      await hydrateProfiles();
      setNewName('');
      setNewPin('');
      setNewAvatar('default1');
      setCreateOpen(false);
    } catch (err) {
      setCreateError(err instanceof Error ? err.message : 'Failed to create profile');
    } finally {
      setCreating(false);
    }
  };

  const handleSaveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!active || savingEdit) return;
    const cleanName = editName.trim();
    if (!cleanName) {
      setEditError('Profile name cannot be empty.');
      return;
    }
    if (editPinMode === 'set' && !/^\d{4,6}$/.test(editPin.trim())) {
      setEditError('PIN must be 4 to 6 numeric digits.');
      return;
    }
    const needsCurrentPin = Boolean(active.hasPin || active.pinHash) && editPinMode !== 'keep';
    if (needsCurrentPin && !/^\d{4,6}$/.test(editCurrentPin.trim())) {
      setEditError('Enter your current 4-6 digit PIN to change or remove the lock.');
      return;
    }
    setSavingEdit(true);
    setEditError(null);
    try {
      await bridge.profiles.update({
        profileId: active.id,
        name: cleanName,
        avatarId: editAvatar,
        pinAction: editPinMode,
        newPin: editPinMode === 'set' ? editPin.trim() : undefined,
        currentPin: needsCurrentPin ? editCurrentPin.trim() : undefined,
      });
      await hydrateProfiles();
      setEditOpen(false);
    } catch (err) {
      setEditError(err instanceof Error ? err.message : 'Failed updating profile');
    } finally {
      setSavingEdit(false);
    }
  };

  const handleDeleteProfile = async () => {
    if (!active || active.id === 'default_user') return;
    setSavingEdit(true);
    setEditError(null);
    try {
      await bridge.profiles.deleteProfile(active.id);
      await hydrateProfiles();
      setEditOpen(false);
    } catch (err) {
      setEditError(err instanceof Error ? err.message : 'Failed deleting profile');
    } finally {
      setSavingEdit(false);
    }
  };

  const activeAvatarSrc = resolveProfileAvatarUrl(active?.avatarId);

  return (
    <div className="h-full overflow-y-auto px-8 pt-6 pb-28">
      <div className="max-w-[1200px] mx-auto space-y-7">
      <div className="flex items-center justify-between">
        <h1 className="text-3xl font-bold text-[var(--text-primary)]">Profile & Hubs</h1>
        <SecondaryButton onClick={onOpenSettings}>
          <Settings size={16} /> App Settings
        </SecondaryButton>
      </div>

      <GlassSurface radius="card" className="p-6 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-4">
          <div className="w-16 h-16 rounded-full overflow-hidden bg-[var(--accent-primary)]/15 border border-[var(--accent-primary)]/40 flex items-center justify-center text-[var(--accent-primary)]">
            {activeAvatarSrc ? (
              <img src={activeAvatarSrc} alt={active?.name ?? 'Avatar'} className="w-full h-full object-cover" />
            ) : (
              <span className="text-xl font-bold">{(active?.name ?? 'M')[0]}</span>
            )}
          </div>
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-xl font-semibold text-white">{active?.name ?? 'Master'}</h2>
              {(active?.hasPin || active?.pinHash) && (
                <LockClosedIcon size={15} className="text-[var(--accent-primary)]" />
              )}
            </div>
            <div className="text-xs text-[var(--text-secondary)]">
              {active?.profileType ?? 'ADMIN'} Profile ·{' '}
              {traktUsername ? `Trakt: @${traktUsername}` : 'Local Library Profile'}
            </div>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <SecondaryButton onClick={openEditModal}>Edit Profile & PIN</SecondaryButton>
          <SecondaryButton onClick={() => setSwitcherOpen(true)}>Switch Profile</SecondaryButton>
          <PrimaryButton onClick={() => setCreateOpen(true)}>
            <Plus size={16} /> New Profile
          </PrimaryButton>
        </div>
      </GlassSurface>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <button
          type="button"
          onClick={onOpenUniverse}
          className="bynge-glass bynge-press rounded-[20px] p-6 text-left space-y-2 hover:border-[var(--accent-primary)]/45 cursor-pointer"
        >
          <div className="flex items-center gap-2 text-[var(--accent-primary)] font-semibold text-sm">
            <Sparkles size={18} /> Universe Watch-Order Tracker
          </div>
          <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
            Follow all 12 MCU, Star Wars, DC, YRF Spy, Maddock & Anime timelines (243 entries) with synced progress.
          </p>
        </button>

        <button
          type="button"
          onClick={onOpenSettings}
          className="bynge-glass bynge-press rounded-[20px] p-6 text-left space-y-2 hover:border-[var(--accent-primary)]/45 cursor-pointer"
        >
          <div className="flex items-center gap-2 text-[var(--accent-primary)] font-semibold text-sm">
            <Globe size={18} /> Plugins, Debrid & Sync Hub
          </div>
          <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
            Configure EIGHT .js repositories, Real-Debrid/AllDebrid/TorBox, Trakt/Simkl, and JSON backups.
          </p>
        </button>
      </div>

      </div>
      <QuickProfileSwitcher open={switcherOpen} onClose={() => setSwitcherOpen(false)} />

      {/* Create Profile Modal */}
      <ByngeModal open={createOpen} title="Create Profile" onClose={() => setCreateOpen(false)}>
        <form onSubmit={handleCreate} className="space-y-4">
          <div className="grid grid-cols-4 gap-2.5">
            {DEFAULT_AVATARS.map((av) => (
              <button
                key={av}
                type="button"
                onClick={() => setNewAvatar(av)}
                className={`p-1 rounded-full border-2 overflow-hidden aspect-square cursor-pointer ${
                  newAvatar === av ? 'border-[var(--accent-primary)] scale-105' : 'border-transparent opacity-70 hover:opacity-100'
                }`}
              >
                <img src={`./avatars/${av}.webp`} alt={av} className="w-full h-full object-cover rounded-full" />
              </button>
            ))}
          </div>

          <input
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="Profile name"
            className="w-full px-4 h-11 rounded-[14px] bg-black/40 border border-white/12 text-sm text-white"
            required
          />
          <select
            value={newType}
            onChange={(e) => setNewType(e.target.value as 'STANDARD' | 'KIDS' | 'ADMIN')}
            className="w-full px-4 h-11 rounded-[14px] bg-[#0D111A] border border-white/12 text-sm text-white"
          >
            <option value="STANDARD" className="bg-[#0D111A]">Standard</option>
            <option value="KIDS" className="bg-[#0D111A]">Kids Safe Mode</option>
            <option value="ADMIN" className="bg-[#0D111A]">Master (Admin)</option>
          </select>
          <input
            type="password"
            inputMode="numeric"
            maxLength={6}
            value={newPin}
            onChange={(e) => setNewPin(e.target.value.replace(/\D/g, ''))}
            placeholder="Optional 4-6 digit numeric PIN"
            className="w-full px-4 h-11 rounded-[14px] bg-black/40 border border-white/12 text-sm text-white"
          />
          {createError && <div className="text-xs text-[#FF453A]">{createError}</div>}
          <div className="flex justify-end gap-2">
            <SecondaryButton type="button" onClick={() => setCreateOpen(false)}>
              Cancel
            </SecondaryButton>
            <PrimaryButton type="submit" disabled={creating}>
              {creating ? 'Creating...' : 'Create'}
            </PrimaryButton>
          </div>
        </form>
      </ByngeModal>

      {/* Edit Profile & PIN Modal */}
      <ByngeModal open={editOpen} title={`Edit Profile · ${active?.name ?? ''}`} onClose={() => setEditOpen(false)}>
        <form onSubmit={handleSaveEdit} className="space-y-4">
          <div className="space-y-2">
            <div className="text-xs text-[var(--text-secondary)] font-semibold">Avatar</div>
            <div className="grid grid-cols-4 gap-2.5">
              {DEFAULT_AVATARS.map((av) => (
                <button
                  key={av}
                  type="button"
                  onClick={() => setEditAvatar(av)}
                  className={`p-1 rounded-full border-2 overflow-hidden aspect-square cursor-pointer ${
                    editAvatar === av ? 'border-[var(--accent-primary)] scale-105' : 'border-transparent opacity-70 hover:opacity-100'
                  }`}
                >
                  <img src={`./avatars/${av}.webp`} alt={av} className="w-full h-full object-cover rounded-full" />
                </button>
              ))}
            </div>
            <label className="block pt-1">
              <span className="text-xs text-[var(--accent-primary)] hover:underline cursor-pointer">
                Upload custom avatar image (auto-cropped circularly)...
              </span>
              <input
                type="file"
                accept="image/*"
                className="hidden"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  e.target.value = '';
                  if (!file) return;
                  void cropImageToCircularAvatar(file)
                    .then((url) => setEditAvatar(url))
                    .catch((err) => setEditError(err instanceof Error ? err.message : 'Image error'));
                }}
              />
            </label>
          </div>

          <input
            value={editName}
            onChange={(e) => setEditName(e.target.value)}
            placeholder="Profile name"
            className="w-full px-4 h-11 rounded-[14px] bg-black/40 border border-white/12 text-sm text-white"
            required
          />

          <div className="space-y-2">
            <div className="text-xs text-[var(--text-secondary)] font-semibold">PIN Lock</div>
            <select
              value={editPinMode}
              onChange={(e) => setEditPinMode(e.target.value as 'keep' | 'set' | 'clear')}
              className="w-full px-4 h-10 rounded-[12px] bg-[#0D111A] border border-white/12 text-xs text-white"
            >
              <option value="keep" className="bg-[#0D111A]">Keep current PIN settings</option>
              <option value="set" className="bg-[#0D111A]">Set / Change PIN</option>
              <option value="clear" className="bg-[#0D111A]">Remove PIN</option>
            </select>
            {Boolean(active?.hasPin || active?.pinHash) && editPinMode !== 'keep' && (
              <input
                type="password"
                inputMode="numeric"
                maxLength={6}
                value={editCurrentPin}
                onChange={(e) => setEditCurrentPin(e.target.value.replace(/\D/g, ''))}
                placeholder="Enter current 4-6 digit PIN"
                className="w-full px-4 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
              />
            )}
            {editPinMode === 'set' && (
              <input
                type="password"
                inputMode="numeric"
                maxLength={6}
                value={editPin}
                onChange={(e) => setEditPin(e.target.value.replace(/\D/g, ''))}
                placeholder="Enter new 4-6 digit numeric PIN"
                className="w-full px-4 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
              />
            )}
          </div>

          {editError && <div className="text-xs text-[#FF453A]">{editError}</div>}

          <div className="flex items-center justify-between gap-2 pt-2">
            {active && active.id !== 'default_user' ? (
              confirmDelete ? (
                <div className="flex items-center gap-1.5">
                  <SecondaryButton
                    type="button"
                    disabled={savingEdit}
                    onClick={() => void handleDeleteProfile()}
                    className="text-xs bg-red-500/20 text-[#FF453A] border-red-400/40"
                  >
                    <Trash2 size={13} /> Confirm Delete
                  </SecondaryButton>
                  <SecondaryButton
                    type="button"
                    onClick={() => setConfirmDelete(false)}
                    className="text-xs"
                  >
                    Keep
                  </SecondaryButton>
                </div>
              ) : (
                <SecondaryButton
                  type="button"
                  onClick={() => setConfirmDelete(true)}
                  className="text-xs text-[#FF453A]"
                >
                  <Trash2 size={13} /> Delete
                </SecondaryButton>
              )
            ) : (
              <span />
            )}
            <div className="flex gap-2">
              <SecondaryButton type="button" onClick={() => setEditOpen(false)}>
                Cancel
              </SecondaryButton>
              <PrimaryButton type="submit" disabled={savingEdit}>
                {savingEdit ? 'Saving...' : 'Save Changes'}
              </PrimaryButton>
            </div>
          </div>
        </form>
      </ByngeModal>
    </div>
  );
}
