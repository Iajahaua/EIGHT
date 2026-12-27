import { useState } from 'react';
import { useProfileStore } from '../state/useProfileStore';
import { ByngeModal } from './GlassPrimitives';
import { LockClosedIcon } from './ByngeIcons';
import { ProfilePinModal } from './ProfilePinModal';
import type { UserProfile } from '../bridge/tauriBridge';

export function QuickProfileSwitcher({
  open,
  onClose,
}: {
  open: boolean;
  onClose: () => void;
}) {
  const { profiles, activeProfileId, setActiveProfile, unlockWithPin } = useProfileStore();
  const [pinTarget, setPinTarget] = useState<UserProfile | null>(null);

  const handleSelect = async (p: UserProfile) => {
    if (p.hasPin || p.pinHash) {
      setPinTarget(p);
      return;
    }
    await setActiveProfile(p.id);
    onClose();
  };

  return (
    <>
      <ByngeModal open={open && !pinTarget} title="Switch Profile" onClose={onClose} maxWidthClass="max-w-[440px]">
        <div className="grid grid-cols-2 gap-3">
          {profiles.map((p) => {
            const active = p.id === activeProfileId;
            return (
              <button
                key={p.id}
                type="button"
                onClick={() => void handleSelect(p)}
                className={`p-4 rounded-[16px] border text-left flex items-center justify-between cursor-pointer ${
                  active
                    ? 'border-[var(--accent-primary)] bg-white/10'
                    : 'border-white/10 bg-white/[0.03] hover:bg-white/[0.07]'
                }`}
              >
                <div>
                  <div className="text-sm font-semibold text-white">{p.name}</div>
                  <div className="text-[11px] text-[var(--text-secondary)]">{p.profileType}</div>
                </div>
                {(p.hasPin || p.pinHash) && <LockClosedIcon size={16} className="text-[var(--text-secondary)]" />}
              </button>
            );
          })}
        </div>
      </ByngeModal>

      {pinTarget && (
        <ProfilePinModal
          open={Boolean(pinTarget)}
          profileId={pinTarget.id}
          profileName={pinTarget.name}
          onClose={() => setPinTarget(null)}
          onVerify={(pin) => unlockWithPin(pinTarget.id, pin)}
          onSuccess={() => {
            void setActiveProfile(pinTarget.id, true);
            setPinTarget(null);
            onClose();
          }}
        />
      )}
    </>
  );
}
