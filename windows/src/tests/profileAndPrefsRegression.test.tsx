import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';
import { vi } from 'vitest';
import { bridge } from '../bridge/tauriBridge';
import { useProfileStore } from '../state/useProfileStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useLibraryStore } from '../state/useLibraryStore';
import { ProfilePinModal } from '../components/ProfilePinModal';
import { DeveloperOptionsPage } from '../screens/settings/pages/DeveloperOptionsPage';
import { UniverseTrackerScreen } from '../screens/UniverseTrackerScreen';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';

describe('Task 10: Profile, Preferences, Library, Universe & Exact-ID regressions', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
    useProfileStore.setState({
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
    });
    useLibraryStore.setState({
      watchlist: [],
      continueWatching: [],
      playlists: [],
    });
  });

  it('locks on initial cold load into PIN profile, but does NOT re-lock when editing name/avatar or creating another profile', async () => {
    useProfileStore.getState().setProfiles([
      {
        id: 'master',
        name: 'Master',
        profileType: 'ADMIN',
        avatarId: 'default1',
        hasPin: true,
        isActive: true,
      },
    ]);
    expect(useProfileStore.getState().isLocked).toBe(true);

    vi.spyOn(bridge.profiles, 'verifyPin').mockResolvedValue(true);
    const ok = await useProfileStore.getState().unlockWithPin('master', '1234');
    expect(ok).toBe(true);
    expect(useProfileStore.getState().isLocked).toBe(false);

    // Edit name/avatar (pinAction: 'keep') and create another profile
    useProfileStore.getState().setProfiles([
      {
        id: 'master',
        name: 'Master Renamed',
        profileType: 'ADMIN',
        avatarId: 'default3',
        hasPin: true,
        isActive: true,
      },
      {
        id: 'kids',
        name: 'Kids',
        profileType: 'KIDS',
        avatarId: 'default2',
        hasPin: false,
        isActive: false,
      },
    ]);
    expect(useProfileStore.getState().isLocked).toBe(false);
    expect(useProfileStore.getState().profiles[0].name).toBe('Master Renamed');

    // Explicit lock button locks again
    useProfileStore.getState().lockActiveProfile();
    expect(useProfileStore.getState().isLocked).toBe(true);

    // Switching to a different PIN-protected profile locks
    useProfileStore.getState().setProfiles([
      {
        id: 'master',
        name: 'Master Renamed',
        profileType: 'ADMIN',
        avatarId: 'default3',
        hasPin: true,
        isActive: false,
      },
      {
        id: 'guest',
        name: 'Guest',
        profileType: 'STANDARD',
        avatarId: 'default4',
        hasPin: true,
        isActive: true,
      },
    ]);
    expect(useProfileStore.getState().activeProfileId).toBe('guest');
    expect(useProfileStore.getState().isLocked).toBe(true);
  });

  it('persists ProfilePinModal cooldown across close and reopen keyed by profileId', async () => {
    const onVerify = vi.fn().mockResolvedValue(false);
    const onClose = vi.fn();
    const { rerender } = render(
      <ProfilePinModal
        open={true}
        profileId="profile_pin_test"
        profileName="Master"
        onClose={onClose}
        onVerify={onVerify}
        onSuccess={() => {}}
      />
    );

    const input = screen.getByPlaceholderText('4–6 digit PIN');
    for (let i = 0; i < 5; i++) {
      fireEvent.change(input, { target: { value: '9999' } });
      fireEvent.click(screen.getByRole('button', { name: 'Unlock' }));
      await waitFor(() => {
        expect(onVerify).toHaveBeenCalledTimes(i + 1);
      });
    }
    await waitFor(() => {
      expect(screen.getByText(/Locked for 30s/i)).toBeInTheDocument();
    });

    // Close and reopen modal
    rerender(
      <ProfilePinModal
        open={false}
        profileId="profile_pin_test"
        profileName="Master"
        onClose={onClose}
        onVerify={onVerify}
        onSuccess={() => {}}
      />
    );
    rerender(
      <ProfilePinModal
        open={true}
        profileId="profile_pin_test"
        profileName="Master"
        onClose={onClose}
        onVerify={onVerify}
        onSuccess={() => {}}
      />
    );

    fireEvent.change(screen.getByPlaceholderText('4–6 digit PIN'), { target: { value: '1234' } });
    fireEvent.click(screen.getByRole('button', { name: 'Unlock' }));

    await waitFor(() => {
      expect(screen.getByText(/Too many attempts\. Wait/i)).toBeInTheDocument();
    });
    expect(onVerify).toHaveBeenCalledTimes(5);
  });

  it('Factory Reset writes canonical snake_case theme keys and resets amoledMode to Obsidian default (false)', () => {
    const setPrefSpy = vi.spyOn(bridge.db, 'setPreference').mockResolvedValue(undefined);
    usePreferencesStore.setState({
      accent: 'cyan',
      glassStyle: 'frosted',
      amoledMode: true,
      reduceMotion: true,
    });

    render(<DeveloperOptionsPage />);
    fireEvent.click(screen.getByRole('button', { name: 'Reset Preferences to Defaults' }));

    const state = usePreferencesStore.getState();
    expect(state.accent).toBe('silver');
    expect(state.glassStyle).toBe('liquid');
    expect(state.amoledMode).toBe(false);
    expect(state.reduceMotion).toBe(false);
    expect(document.documentElement.dataset.amoled).toBe('false');

    expect(setPrefSpy).toHaveBeenCalledWith('glass_style', 'global', 'STRING', 'liquid');
    expect(setPrefSpy).toHaveBeenCalledWith('amoled_mode', 'global', 'BOOLEAN', 'false');
    expect(setPrefSpy).toHaveBeenCalledWith('reduce_motion', 'global', 'BOOLEAN', 'false');

    const keys = setPrefSpy.mock.calls.map((c) => c[0]);
    expect(keys).not.toContain('glassStyle');
    expect(keys).not.toContain('amoledMode');
    expect(keys).not.toContain('reduceMotion');
  });

  it('hydratePreferences refuses to overwrite Zustand action functions or hydrated flag', async () => {
    const origSetAccent = usePreferencesStore.getState().setAccent;
    const origUpdatePref = usePreferencesStore.getState().updatePref;
    const origHydrate = usePreferencesStore.getState().hydratePreferences;

    vi.spyOn(bridge.db, 'getAllPreferences').mockResolvedValue({
      setAccent: ['STRING', 'corrupted'],
      updatePref: ['STRING', 'corrupted'],
      hydratePreferences: ['STRING', 'corrupted'],
      hydrated: ['BOOLEAN', 'false'],
      defaultQuality: ['STRING', '4K'],
    });

    await usePreferencesStore.getState().hydratePreferences();
    const after = usePreferencesStore.getState();
    expect(after.setAccent).toBe(origSetAccent);
    expect(after.updatePref).toBe(origUpdatePref);
    expect(after.hydratePreferences).toBe(origHydrate);
    expect(after.hydrated).toBe(true);
    expect(after.defaultQuality).toBe('4K');
  });

  it('extractNumericTmdbId parses only explicit tmdb ids or pure digits', () => {
    expect(extractNumericTmdbId('imdb:tt0137523', undefined)).toBeNull();
    expect(extractNumericTmdbId('tt0137523', undefined)).toBeNull();
    expect(extractNumericTmdbId('tmdb:550', undefined)).toBe(550);
    expect(extractNumericTmdbId('550', undefined)).toBe(550);
    expect(extractNumericTmdbId('imdb:tt0137523', 550)).toBe(550);
    expect(extractNumericTmdbId('tmdb:550', -1)).toBe(550);
    expect(extractNumericTmdbId('tmdb:0', undefined)).toBeNull();
  });

  it('isolates UniverseTrackerScreen progress per activeProfileId and exposes Prestige TV chip', async () => {
    const getPrefsSpy = vi
      .spyOn(bridge.db, 'getAllPreferences')
      .mockImplementation(async (profileId): Promise<Record<string, [string, string]>> => {
        if (profileId === 'profile_a') {
          return { universe_completed_ids: ['STRING', JSON.stringify(['bb-1'])] };
        }
        return {};
      });
    const setPrefSpy = vi.spyOn(bridge.db, 'setPreference').mockResolvedValue(undefined);

    useProfileStore.setState({ activeProfileId: 'profile_a' });
    render(<UniverseTrackerScreen onBack={() => {}} />);

    await waitFor(() => {
      expect(screen.getByText(/1 completed/i)).toBeInTheDocument();
    });
    expect(getPrefsSpy).toHaveBeenCalledWith('profile_a');

    fireEvent.click(screen.getByRole('button', { name: 'Prestige TV' }));
    expect(screen.getByText('Breaking Bad & Better Call Saul')).toBeInTheDocument();

    fireEvent.click(screen.getAllByRole('button', { name: /Mark Breaking Bad watched/i })[0]);
    // Toggle writes scoped to profile_a (not global)
    expect(setPrefSpy).toHaveBeenCalledWith(
      'universe_completed_ids',
      'profile_a',
      'STRING',
      expect.any(String)
    );

    // Switch profile -> progress resets and fetches profile_b
    act(() => {
      useProfileStore.setState({ activeProfileId: 'profile_b' });
    });
    await waitFor(() => {
      expect(getPrefsSpy).toHaveBeenCalledWith('profile_b');
      expect(screen.getByText(/0 completed/i)).toBeInTheDocument();
    });
  }, 15_000);

  it('clears stale profile library state on switch, clears legacy playlists_json after migration, and assigns sequential positionOrder', async () => {
    useLibraryStore.setState({
      watchlist: [
        {
          mediaId: 'tmdb:1',
          profileId: 'profile_a',
          title: 'Old Profile Movie',
          mediaType: 'MOVIE',
          status: 'TO_BE_WATCHED',
          addedTimestamp: 1,
        },
      ],
      continueWatching: [],
      playlists: [],
    });

    let resolveGetWatchlist!: (val: []) => void;
    vi.spyOn(bridge.db, 'getWatchlist').mockImplementation(
      () =>
        new Promise((res) => {
          resolveGetWatchlist = res;
        })
    );
    vi.spyOn(bridge.db, 'getContinueWatching').mockResolvedValue([]);
    vi.spyOn(bridge.db, 'getPlaylists').mockResolvedValue([]);
    vi.spyOn(bridge.db, 'getAllPreferences').mockResolvedValue({
      playlists_json: [
        'STRING',
        JSON.stringify([
          {
            id: 'legacy_pl',
            profileId: 'profile_b',
            name: 'Legacy',
            items: [{ mediaId: 'tmdb:550', title: 'Fight Club', mediaType: 'MOVIE' }],
          },
        ]),
      ],
    });
    const upsertPlSpy = vi.spyOn(bridge.db, 'upsertPlaylist').mockResolvedValue(undefined);
    const addItemSpy = vi.spyOn(bridge.db, 'addPlaylistItem').mockResolvedValue(undefined);
    const setPrefSpy = vi.spyOn(bridge.db, 'setPreference').mockResolvedValue(undefined);

    const hydratePromise = useLibraryStore.getState().hydrateLibrary('profile_b');
    // Immediately cleared before awaiting IPC
    expect(useLibraryStore.getState().watchlist).toHaveLength(0);

    resolveGetWatchlist([]);
    await hydratePromise;

    expect(upsertPlSpy).toHaveBeenCalledTimes(1);
    expect(addItemSpy).toHaveBeenCalledWith(expect.objectContaining({ mediaId: 'tmdb:550', positionOrder: 0 }));
    expect(setPrefSpy).toHaveBeenCalledWith('playlists_json', 'profile_b', 'STRING', '');

    // Adding a second item sends positionOrder: 1 (not hardcoded 0)
    useLibraryStore.getState().addItemToPlaylistLocal('profile_b', 'legacy_pl', {
      mediaId: 'tmdb:680',
      title: 'Pulp Fiction',
      mediaType: 'MOVIE',
    });
    expect(addItemSpy).toHaveBeenLastCalledWith(
      expect.objectContaining({ mediaId: 'tmdb:680', positionOrder: 1 })
    );
  });
});
