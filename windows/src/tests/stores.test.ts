import { buildHistoryId, normalizeAvatarId } from '../bridge/tauriBridge';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useProfileStore } from '../state/useProfileStore';
import { useLibraryStore } from '../state/useLibraryStore';

describe('Task 3: Stores, History ID builder, Profiles, and Library state', () => {
  it('builds canonical Android-compatible playback history IDs', () => {
    expect(buildHistoryId('Netflix', 'tmdb:123', 1, 4, 'default_user')).toBe(
      'default_user::netflix::tmdb:123_s1_e4'
    );
    expect(buildHistoryId(null, 'tmdb:999')).toBe('default_user::default::tmdb:999');
  });

  it('normalizes legacy avatar IDs to default1..default8 while keeping custom paths', () => {
    expect(normalizeAvatarId('default5')).toBe('default5');
    expect(normalizeAvatarId('avatar_old')).toBe('default1');
    expect(normalizeAvatarId('custom:C:/avatar.png')).toBe('custom:C:/avatar.png');
  });

  it('updates preferences store and syncs theme tokens', () => {
    const store = usePreferencesStore.getState();
    store.setAccent('cyan');
    store.setGlassStyle('frosted');
    expect(usePreferencesStore.getState().accent).toBe('cyan');
    expect(document.documentElement.dataset.accent).toBe('cyan');
    expect(document.documentElement.dataset.glass).toBe('frosted');
  });

  it('manages profile lock and library watchlist mutations optimistically', () => {
    useProfileStore.getState().setProfiles([
      {
        id: 'default_user',
        name: 'Master',
        profileType: 'ADMIN',
        avatarId: 'default1',
        hasPin: true,
      },
    ]);
    expect(useProfileStore.getState().activeProfileId).toBe('default_user');

    useLibraryStore.getState().upsertWatchlistLocal({
      mediaId: 'tmdb:550',
      profileId: 'default_user',
      title: 'Fight Club',
      mediaType: 'MOVIE',
      status: 'TO_BE_WATCHED',
      addedTimestamp: 1000,
    });
    expect(useLibraryStore.getState().watchlist).toHaveLength(1);
    useLibraryStore.getState().removeWatchlistLocal('tmdb:550', 'default_user');
    expect(useLibraryStore.getState().watchlist).toHaveLength(0);
  });
});
