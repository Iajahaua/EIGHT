import { create } from 'zustand';
import { bridge, normalizeAvatarId, type UserProfile } from '../bridge/tauriBridge';

interface ProfileState {
  profiles: UserProfile[];
  activeProfileId: string;
  isLocked: boolean;
  hasHydratedProfiles: boolean;
  setProfiles: (profiles: UserProfile[]) => void;
  setActiveProfile: (profileId: string, unlocked?: boolean) => Promise<void>;
  lockActiveProfile: () => void;
  unlockWithPin: (profileId: string, pin: string) => Promise<boolean>;
  hydrateProfiles: () => Promise<void>;
}

export const useProfileStore = create<ProfileState>((set, get) => ({
  profiles: [
    {
      id: 'default_user',
      name: 'Master',
      profileType: 'ADMIN',
      avatarId: 'default1',
      hasPin: false,
      isActive: true,
    },
  ],
  activeProfileId: 'default_user',
  isLocked: false,
  hasHydratedProfiles: false,

  setProfiles: (profiles) => {
    const normalized = profiles.map((p) => ({
      ...p,
      avatarId: normalizeAvatarId(p.avatarId),
      hasPin: p.hasPin ?? Boolean(p.pinHash),
    }));
    const active = normalized.find((p) => p.isActive) ?? normalized[0];
    const prev = get();
    const nextActiveId = active?.id ?? 'default_user';
    const activeHasPin = Boolean(active?.hasPin || active?.pinHash);
    const nextLocked =
      !prev.hasHydratedProfiles || nextActiveId !== prev.activeProfileId
        ? activeHasPin
        : activeHasPin
          ? prev.isLocked
          : false;
    set({
      profiles: normalized,
      activeProfileId: nextActiveId,
      isLocked: nextLocked,
      hasHydratedProfiles: true,
    });
  },

  setActiveProfile: async (profileId, unlocked = false) => {
    await bridge.profiles.switchProfile(profileId);
    const updated = get().profiles.map((p) => ({ ...p, isActive: p.id === profileId }));
    const target = updated.find((p) => p.id === profileId);
    set({
      profiles: updated,
      activeProfileId: profileId,
      isLocked: unlocked ? false : Boolean(target?.hasPin || target?.pinHash),
      hasHydratedProfiles: true,
    });
  },

  lockActiveProfile: () => {
    const state = get();
    const active = state.profiles.find((p) => p.id === state.activeProfileId);
    if (active?.hasPin || active?.pinHash) {
      set({ isLocked: true });
    }
  },

  unlockWithPin: async (profileId, pin) => {
    const ok = await bridge.profiles.verifyPin(profileId, pin);
    if (ok) {
      set({ isLocked: false });
    }
    return ok;
  },

  hydrateProfiles: async () => {
    const list = await bridge.profiles.list();
    if (list.length > 0) {
      get().setProfiles(list);
    }
  },
}));
