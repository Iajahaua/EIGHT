import { render, screen, act, fireEvent, waitFor } from '@testing-library/react';
import {
  sanitizePreferencesForExport,
  validateBackupPayload,
} from '../bridge/backupHelper';
import { bridge } from '../bridge/tauriBridge';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { PlayerScreen } from '../player/PlayerScreen';
import { MediaDetailsScreen } from '../screens/MediaDetailsScreen';
import { PluginsSettingsPage } from '../screens/settings/pages/PluginsSettingsPage';
import { ByngeEmblem } from '../components/ByngeIcons';
import { FloatingNavbar } from '../navigation/FloatingNavbar';
import type { PlayLaunchPayload } from '../screens/MediaDetailsScreen';

describe('Code Review Critical/Important Regression Suite', () => {
  it('C4: strips camelCase API keys/tokens and validates Android savedContent/playbackHistory backup', () => {
    const out = sanitizePreferencesForExport({
      glass_style: 'liquid',
      debridApiKey: 'rd_live_secret',
      customTmdbApiKey: 'tmdb_secret',
      customSubdlApiKey: 'subdl_secret',
      githubOtaToken: 'ghp_secret',
      customTraktClientId: 'trakt_id',
      debridEnabled: true,
    });

    expect(out.glass_style).toBe('liquid');
    expect(out.debridApiKey).toBeUndefined();
    expect(out.customTmdbApiKey).toBeUndefined();
    expect(out.customSubdlApiKey).toBeUndefined();
    expect(out.githubOtaToken).toBeUndefined();
    expect(out.debrid_enabled ?? out.debridEnabled).toBe(true);

    const androidExport = JSON.stringify({
      app: 'Euthopiar',
      version: 3,
      exportedAt: 1734100000,
      preferences: { accent: 'gold' },
      savedContent: [{ mediaId: 'tmdb:550', title: 'Fight Club' }],
      playbackHistory: [{ id: 'default_user::default::tmdb:550', mediaId: 'tmdb:550' }],
    });
    const inspected = validateBackupPayload(androidExport, androidExport.length);
    expect(inspected.isValid).toBe(true);
    expect(inspected.summary?.savedContentCount).toBe(1);
    expect(inspected.summary?.historyCount).toBe(1);

    // Non-object JSON primitives must be rejected
    expect(validateBackupPayload('[1,2,3]', 7).isValid).toBe(false);
    expect(validateBackupPayload('12345', 5).isValid).toBe(false);
  });

  it('C7: hydrates persisted preferences from SQLite cleanly on startup', async () => {
    const spy = vi.spyOn(bridge.db, 'getAllPreferences').mockResolvedValue({
      firstRunCompleted: ['BOOLEAN', 'true'],
      accent: ['STRING', 'cyan'],
      glass_style: ['STRING', 'frosted'],
      debridApiKey: ['STRING', 'rd_saved_999'],
      contentRegionPreset: ['STRING', 'IN'],
    });

    await act(async () => {
      await usePreferencesStore.getState().hydratePreferences();
    });

    const st = usePreferencesStore.getState();
    expect(st.firstRunCompleted).toBe(true);
    expect(st.accent).toBe('cyan');
    expect(st.glassStyle).toBe('frosted');
    expect(st.debridApiKey).toBe('rd_saved_999');
    expect(st.contentRegionPreset).toBe('IN');
    expect(document.documentElement.dataset.accent).toBe('cyan');
    spy.mockRestore();
  });

  it('I1: switching source candidate inside PlayerScreen does not call stopAndHide until unmount', async () => {
    const openSpy = vi.spyOn(bridge.player, 'open').mockResolvedValue(undefined);
    const stopSpy = vi.spyOn(bridge.player, 'stopAndHide').mockResolvedValue(undefined);

    const payload: PlayLaunchPayload = {
      url: 'https://cdn.example/1.mkv',
      title: 'Dune',
      mediaId: 'tmdb:438631',
      mediaType: 'MOVIE',
      headers: { Referer: 'https://ref1.example/' },
      candidates: [
        {
          name: 'Src1',
          title: '1080p',
          url: 'https://cdn.example/1.mkv',
          headers: { Referer: 'https://ref1.example/' },
          subtitles: [],
          isTorrent: false,
        },
        {
          name: 'Src2',
          title: '720p',
          url: 'https://cdn.example/2.mkv',
          headers: { Referer: 'https://ref2.example/' },
          subtitles: [],
          isTorrent: false,
        },
      ],
    };

    const { unmount } = render(<PlayerScreen payload={payload} onExit={() => {}} />);
    expect(openSpy).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: /^Sources/i }));
    const altBtn = await screen.findByText(/Src2/);
    fireEvent.click(altBtn);

    // Switching source should open the new source WITHOUT stopping/hiding backdrop in between
    expect(stopSpy).not.toHaveBeenCalled();
    await waitFor(() => {
      expect(openSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({
          url: 'https://cdn.example/2.mkv',
          headers: { Referer: 'https://ref2.example/' },
        })
      );
    });

    unmount();
    expect(stopSpy).toHaveBeenCalledTimes(1);
    openSpy.mockRestore();
    stopSpy.mockRestore();
  });

  it('v1.0.1 fixes: FloatingNavbar stays fixed with hud blur, ByngeEmblem uses official mark, and all 4 curated Android repos show', () => {
    const { unmount: unmountNav } = render(
      <FloatingNavbar activeTab="home" onSelectTab={() => {}} mode="pill" />
    );
    const nav = screen.getByRole('navigation', { name: 'Floating navigation bar' });
    expect(nav.className).toContain('fixed');
    expect(nav.className).toContain('bynge-glass-hud');
    unmountNav();

    const { unmount: unmountLogo } = render(<ByngeEmblem size={24} />);
    expect(screen.getByAltText('EIGHT emblem')).toBeInTheDocument();
    unmountLogo();

    render(<PluginsSettingsPage />);
    expect(screen.getByText(/BYNGE \/ Euthopiar Official/)).toBeInTheDocument();
    expect(screen.getByText(/All-in-One Nuvio/)).toBeInTheDocument();
    expect(screen.getByText(/Yoru's Nuvio Repo/)).toBeInTheDocument();
    expect(screen.getByText(/Spidey's Regional Repo/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Addons \(2\)/i }));
    expect(screen.getByText(/opensubtitles-v3\.strem\.io/)).toBeInTheDocument();
  });

  it('v1.0.2 fixes: MediaDetailsScreen prioritizes official scrapers, skips anime-only on non-anime, passes extraArgsJson, and streams progressively', async () => {
    const listSpy = vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
      {
        id: 'repo_a:allanime',
        repositoryUrl: 'https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json',
        repoId: 'repo_a',
        name: 'AllAnime',
        description: 'Anime only',
        version: '1.0.0',
        filename: 'allanime.js',
        supportedTypes: ['anime'],
        enabled: true,
        hasSettings: false,
      },
      {
        id: 'repo_b:movy',
        repositoryUrl: 'https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json',
        repoId: 'repo_b',
        name: 'Movy',
        description: 'Official',
        version: '1.7.0',
        filename: 'movy.js',
        supportedTypes: ['movie', 'tv'],
        enabled: true,
        hasSettings: false,
      },
    ]);
    const stremioSpy = vi.spyOn(bridge.catalogs, 'getStremioStreams').mockResolvedValue([]);
    const execSpy = vi.spyOn(bridge.plugins, 'executeStreams').mockResolvedValue([
      {
        name: 'Movy · Delhi',
        title: '1080p HLS',
        url: 'https://movy.test/1080.m3u8',
        quality: '1080p',
        headers: {},
        subtitles: [],
        isTorrent: false,
      },
    ]);
    const cancelSpy = vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);

    render(
      <MediaDetailsScreen
        item={{
          id: 'tmdb:438631',
          tmdbId: 438631,
          title: 'Dune',
          overview: 'Sci-Fi',
          mediaType: 'MOVIE',
          year: 2021,
          genres: ['Science Fiction'],
        }}
        onBack={() => {}}
        onOpenDetails={() => {}}
        onPlay={() => {}}
      />
    );

    fireEvent.click(screen.getByRole('button', { name: /Sources/i }));
    expect(await screen.findByText(/Movy · Delhi/)).toBeInTheDocument();
    // AllAnime skipped for non-anime movie; only Movy executed with full extraArgsJson
    expect(execSpy).toHaveBeenCalledTimes(1);
    expect(execSpy).toHaveBeenCalledWith(
      expect.objectContaining({
        scraperId: 'repo_b:movy',
        extraArgsJson: expect.stringContaining('"title":"Dune"'),
      })
    );

    listSpy.mockRestore();
    stremioSpy.mockRestore();
    execSpy.mockRestore();
    cancelSpy.mockRestore();
  });

  it('v1.1.0 Phase 1 & 2: Play launches autoResolve directly, Mute syncs backend volume, and Episode switch stays in player', async () => {
    const listSpy = vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
      {
        id: 'repo_b:movy',
        repositoryUrl: 'https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json',
        repoId: 'repo_b',
        name: 'Movy',
        description: 'Official',
        version: '1.7.0',
        filename: 'movy.js',
        supportedTypes: ['movie', 'tv'],
        enabled: true,
        hasSettings: false,
      },
    ]);
    const dlListSpy = vi.spyOn(bridge.downloads, 'list').mockResolvedValue([]);
    const onPlay = vi.fn();

    const { unmount: unmountDet } = render(
      <MediaDetailsScreen
        item={{
          id: 'tmdb:438631',
          tmdbId: 438631,
          title: 'Dune',
          overview: 'Sci-Fi',
          mediaType: 'MOVIE',
          year: 2021,
          genres: ['Science Fiction'],
        }}
        onBack={() => {}}
        onOpenDetails={() => {}}
        onPlay={onPlay}
      />
    );

    fireEvent.click(screen.getByRole('button', { name: /^Play$/i }));
    await waitFor(() => {
      expect(onPlay).toHaveBeenCalledWith(
        expect.objectContaining({
          mediaId: 'tmdb:438631',
          autoResolve: true,
        })
      );
    });
    unmountDet();

    const volSpy = vi.spyOn(bridge.player, 'setVolume').mockResolvedValue(undefined);
    const openSpy = vi.spyOn(bridge.player, 'open').mockResolvedValue(undefined);
    const onExit = vi.fn();

    render(
      <PlayerScreen
        payload={{
          url: 'https://cdn.example/ep1.mp4',
          title: 'Dark',
          mediaId: 'tmdb:70523',
          mediaType: 'TV_SERIES',
          seasonNumber: 1,
          episodeNumber: 1,
          episodeTitle: 'Secrets',
          headers: {},
          candidates: [
            {
              name: 'Src1',
              title: '1080p',
              url: 'https://cdn.example/ep1.mp4',
              headers: {},
              subtitles: [],
              isTorrent: false,
            },
          ],
          episodes: [
            { seasonNumber: 1, episodeNumber: 1, title: 'Secrets', overview: '' },
            { seasonNumber: 1, episodeNumber: 2, title: 'Lies', overview: '' },
          ],
        }}
        onExit={onExit}
      />
    );

    fireEvent.click(screen.getByRole('button', { name: 'Toggle mute' }));
    expect(volSpy).toHaveBeenCalledWith(0);

    fireEvent.click(screen.getByRole('button', { name: /Episodes/i }));
    fireEvent.click(await screen.findByText('Lies'));
    expect(onExit).not.toHaveBeenCalled();

    listSpy.mockRestore();
    dlListSpy.mockRestore();
    volSpy.mockRestore();
    openSpy.mockRestore();
  });
});
