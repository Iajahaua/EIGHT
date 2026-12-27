import { create } from 'zustand';
import {
  bridge,
  type PlaybackHistoryEntry,
  type ReminderEntry,
  type ReminderToggleInput,
  type WatchlistEntry,
} from '../bridge/tauriBridge';

export const PLAYLIST_COLOR_TOKENS = [
  'slate',
  'indigo',
  'violet',
  'rose',
  'amber',
  'emerald',
  'sky',
  'teal',
] as const;

export type PlaylistColorToken = (typeof PLAYLIST_COLOR_TOKENS)[number];

export interface CustomPlaylist {
  id: string;
  profileId: string;
  name: string;
  colorToken?: string;
  updatedAtMs?: number;
  items: Array<{
    mediaId: string;
    title: string;
    posterUrl?: string | null;
    mediaType: string;
    year?: number | null;
  }>;
}

interface LibraryState {
  watchlist: WatchlistEntry[];
  continueWatching: PlaybackHistoryEntry[];
  playlists: CustomPlaylist[];
  reminders: ReminderEntry[];
  upsertWatchlistLocal: (entry: WatchlistEntry) => void;
  removeWatchlistLocal: (mediaId: string, profileId: string) => void;
  upsertHistoryLocal: (entry: PlaybackHistoryEntry) => void;
  dismissHistoryLocal: (entryId: string) => void;
  restoreHistoryLocal: (entryId: string) => void;
  clearHistoryLocal: (profileId: string) => void;
  createPlaylistLocal: (profileId: string, name: string, colorToken?: string) => CustomPlaylist;
  updatePlaylistLocal: (profileId: string, playlistId: string, patch: { name?: string; colorToken?: string }) => void;
  deletePlaylistLocal: (profileId: string, playlistId: string) => void;
  addItemToPlaylistLocal: (
    profileId: string,
    playlistId: string,
    item: CustomPlaylist['items'][number]
  ) => void;
  removeItemFromPlaylistLocal: (profileId: string, playlistId: string, mediaId: string) => void;
  toggleReminderLocal: (input: ReminderToggleInput) => Promise<boolean>;
  refreshRemindersLocal: (profileId: string, customTmdbKey?: string) => Promise<void>;
  hydrateLibrary: (profileId: string) => Promise<void>;
}

let _hydrateSeq = 0;
let _lastHydratedProfileId: string | null = null;

export const useLibraryStore = create<LibraryState>((set, get) => ({
  watchlist: [],
  continueWatching: [],
  playlists: [],
  reminders: [],

  upsertWatchlistLocal: (entry) => {
    const next = [
      entry,
      ...get().watchlist.filter(
        (w) => !(w.mediaId === entry.mediaId && w.profileId === entry.profileId)
      ),
    ];
    set({ watchlist: next });
    void bridge.db.upsertWatchlist(entry);
  },

  removeWatchlistLocal: (mediaId, profileId) => {
    set({
      watchlist: get().watchlist.filter(
        (w) => !(w.mediaId === mediaId && w.profileId === profileId)
      ),
    });
    void bridge.db.removeWatchlist(mediaId, profileId);
  },

  upsertHistoryLocal: (entry) => {
    const next = [entry, ...get().continueWatching.filter((h) => h.id !== entry.id)];
    set({ continueWatching: next });
    void bridge.db.upsertHistory(entry);
  },

  dismissHistoryLocal: (entryId) => {
    const target = get().continueWatching.find((h) => h.id === entryId);
    if (!target) return;
    const updated: PlaybackHistoryEntry = { ...target, isDismissedFromContinueWatching: true };
    set({
      continueWatching: get().continueWatching.map((h) => (h.id === entryId ? updated : h)),
    });
    void bridge.db.upsertHistory(updated);
  },

  restoreHistoryLocal: (entryId) => {
    const target = get().continueWatching.find((h) => h.id === entryId);
    if (!target) return;
    const updated: PlaybackHistoryEntry = { ...target, isDismissedFromContinueWatching: false };
    set({
      continueWatching: get().continueWatching.map((h) => (h.id === entryId ? updated : h)),
    });
    void bridge.db.upsertHistory(updated);
  },

  clearHistoryLocal: (profileId) => {
    const affected = get().continueWatching.filter((h) => h.profileId === profileId && !h.isDismissedFromContinueWatching);
    set({
      continueWatching: get().continueWatching.map((h) =>
        h.profileId === profileId ? { ...h, isDismissedFromContinueWatching: true } : h
      ),
    });
    for (const item of affected) {
      void bridge.db.upsertHistory({ ...item, isDismissedFromContinueWatching: true });
    }
  },

  createPlaylistLocal: (profileId, name, colorToken = 'slate') => {
    const now = Date.now();
    const id = `pl_${now}_${Math.random().toString(36).slice(2, 6)}`;
    const created: CustomPlaylist = { id, profileId, name, colorToken, updatedAtMs: now, items: [] };
    const others = get().playlists.filter((p) => p.profileId !== profileId);
    const profileOnly = get().playlists.filter((p) => p.profileId === profileId);
    const updatedProfile = [...profileOnly, created];
    set({ playlists: [...others, ...updatedProfile] });
    void bridge.db.upsertPlaylist({
      id,
      profileId,
      name,
      description: null,
      colorToken,
      createdAtMs: now,
      updatedAtMs: now,
    });
    return created;
  },

  updatePlaylistLocal: (profileId, playlistId, patch) => {
    const now = Date.now();
    let updatedTarget: CustomPlaylist | null = null;
    const next = get().playlists.map((p) => {
      if (p.profileId !== profileId || p.id !== playlistId) return p;
      updatedTarget = {
        ...p,
        name: patch.name !== undefined ? patch.name : p.name,
        colorToken: patch.colorToken !== undefined ? patch.colorToken : p.colorToken,
        updatedAtMs: now,
      };
      return updatedTarget;
    });
    set({ playlists: next });
    if (updatedTarget) {
      const t = updatedTarget as CustomPlaylist;
      void bridge.db.upsertPlaylist({
        id: t.id,
        profileId,
        name: t.name,
        description: null,
        colorToken: t.colorToken ?? 'slate',
        createdAtMs: now,
        updatedAtMs: now,
      });
    }
  },

  deletePlaylistLocal: (profileId, playlistId) => {
    const updated = get().playlists.filter((p) => !(p.profileId === profileId && p.id === playlistId));
    set({ playlists: updated });
    void bridge.db.deletePlaylist(playlistId, profileId);
  },

  addItemToPlaylistLocal: (profileId, playlistId, item) => {
    const now = Date.now();
    const target = get().playlists.find((p) => p.profileId === profileId && p.id === playlistId);
    if (!target || target.items.some((x) => x.mediaId === item.mediaId)) return;
    const positionOrder = target.items.length;
    const updated = get().playlists.map((p) => {
      if (p.profileId !== profileId || p.id !== playlistId) return p;
      return { ...p, items: [...p.items, item] };
    });
    set({ playlists: updated });
    void bridge.db.addPlaylistItem({
      playlistId,
      mediaId: item.mediaId,
      title: item.title,
      posterUrl: item.posterUrl ?? null,
      mediaType: item.mediaType,
      year: item.year ?? null,
      positionOrder,
      addedAtMs: now,
    });
  },

  removeItemFromPlaylistLocal: (profileId, playlistId, mediaId) => {
    const updated = get().playlists.map((p) => {
      if (p.profileId !== profileId || p.id !== playlistId) return p;
      return { ...p, items: p.items.filter((x) => x.mediaId !== mediaId) };
    });
    set({ playlists: updated });
    void bridge.db.removePlaylistItem(playlistId, mediaId);
  },

  toggleReminderLocal: async (input) => {
    const key = `${input.profileId.trim()}::${input.mediaType.trim().toUpperCase()}::${input.mediaId.trim()}`;
    const existing = get().reminders.some((r) => r.id === key);
    const now = Date.now();
    if (existing) {
      set({ reminders: get().reminders.filter((r) => r.id !== key) });
    } else {
      set({
        reminders: [
          {
            id: key,
            profileId: input.profileId,
            mediaId: input.mediaId,
            tmdbId: input.tmdbId,
            mediaType: input.mediaType.toUpperCase(),
            title: input.title,
            posterUrl: input.posterUrl,
            backdropUrl: input.backdropUrl,
            releaseDateIso: input.releaseDateIso,
            nextEpisodeLabel: input.nextEpisodeLabel,
            createdAtMs: now,
            lastCheckedMs: 0,
            bucket: input.releaseDateIso ? 'UPCOMING' : 'TBA',
          },
          ...get().reminders,
        ],
      });
    }
    try {
      const active = await bridge.reminders.toggle(input);
      const refreshed = await bridge.reminders.list(input.profileId);
      set({ reminders: refreshed });
      return active;
    } catch {
      return !existing;
    }
  },

  refreshRemindersLocal: async (profileId, customTmdbKey) => {
    try {
      const refreshed = await bridge.reminders.refreshDates(profileId, customTmdbKey);
      set({ reminders: refreshed });
    } catch {
      // keep existing reminders on network failure
    }
  },

  hydrateLibrary: async (profileId) => {
    const seq = ++_hydrateSeq;
    const hasOtherProfileData =
      get().watchlist.some((w) => w.profileId !== profileId) ||
      get().continueWatching.some((h) => h.profileId !== profileId) ||
      get().playlists.some((p) => p.profileId !== profileId) ||
      get().reminders.some((r) => r.profileId !== profileId);
    if (_lastHydratedProfileId !== profileId || hasOtherProfileData) {
      _lastHydratedProfileId = profileId;
      set({ watchlist: [], continueWatching: [], playlists: [], reminders: [] });
    }
    let watchlist: WatchlistEntry[];
    let continueWatching: PlaybackHistoryEntry[];
    let sqlPlaylists: Awaited<ReturnType<typeof bridge.db.getPlaylists>>;
    let reminders: ReminderEntry[];
    let prefs: Record<string, [string, string]>;
    try {
      [watchlist, continueWatching, sqlPlaylists, reminders, prefs] = await Promise.all([
        bridge.db.getWatchlist(profileId),
        bridge.db.getContinueWatching(profileId),
        bridge.db.getPlaylists(profileId),
        bridge.reminders.list(profileId).catch(() => [] as ReminderEntry[]),
        bridge.db.getAllPreferences(profileId),
      ]);
    } catch {
      return;
    }
    if (seq !== _hydrateSeq) return;
    let playlists: CustomPlaylist[] = sqlPlaylists.map((pl) => ({
      id: pl.id,
      profileId: pl.profileId,
      name: pl.name,
      colorToken: pl.colorToken ?? 'slate',
      updatedAtMs: pl.updatedAtMs,
      items: pl.items.map((it) => ({
        mediaId: it.mediaId,
        title: it.title,
        posterUrl: it.posterUrl,
        mediaType: it.mediaType,
        year: it.year,
      })),
    }));
    if (playlists.length === 0) {
      const rawPl = prefs.playlists_json?.[1];
      if (rawPl) {
        try {
          const parsed = JSON.parse(rawPl);
          if (Array.isArray(parsed)) {
            playlists = parsed.filter((p) => !p?.profileId || p.profileId === profileId);
            const migrationTasks: Array<Promise<void>> = [];
            for (const pl of playlists) {
              const now = Date.now();
              migrationTasks.push(
                bridge.db.upsertPlaylist({
                  id: pl.id,
                  profileId,
                  name: pl.name,
                  description: null,
                  createdAtMs: now,
                  updatedAtMs: now,
                })
              );
              for (let idx = 0; idx < pl.items.length; idx++) {
                const it = pl.items[idx];
                migrationTasks.push(
                  bridge.db.addPlaylistItem({
                    playlistId: pl.id,
                    mediaId: it.mediaId,
                    title: it.title,
                    posterUrl: it.posterUrl ?? null,
                    mediaType: it.mediaType,
                    year: it.year ?? null,
                    positionOrder: idx,
                    addedAtMs: now,
                  })
                );
              }
            }
            if (migrationTasks.length > 0) {
              await Promise.all(migrationTasks);
            }
            await bridge.db.setPreference('playlists_json', profileId, 'STRING', '');
          }
        } catch {
          // ignore invalid playlist JSON or retry migration next load
        }
      }
    }
    if (seq !== _hydrateSeq) return;
    set({ watchlist, continueWatching, playlists, reminders });
  },
}));
