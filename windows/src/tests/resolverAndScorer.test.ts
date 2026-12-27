import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PlayLaunchPayload } from '../screens/MediaDetailsScreen';
import type { P2pStreamHandle, StreamSource } from '../bridge/tauriBridge';
import { bridge } from '../bridge/tauriBridge';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useProfileStore } from '../state/useProfileStore';
import { useLibraryStore } from '../state/useLibraryStore';
import { scoreStreamCandidate } from '../streams/matchScorer';
import {
  deduplicateAndRankOptions,
  evaluateStreamOption,
  extractResolutionHeight,
  isRealImaxEdition,
} from '../streams/streamEngine';
import {
  buildStremioSubtitleAddons,
  createTryStartMutex,
  normalizeAddonBaseUrl,
  normalizeEpisodeLabel,
  selectNextProbeBatch,
  useAutoStreamResolver,
} from '../streams/useAutoStreamResolver';

function makeStream(overrides: Partial<StreamSource> = {}): StreamSource {
  return {
    name: 'Test Server',
    title: 'Dune Part Two 2024 1080p WEB-DL',
    url: 'https://cdn.example/dune.mp4',
    quality: '',
    headers: {},
    subtitles: [],
    isTorrent: false,
    ...overrides,
  };
}

function makePayload(overrides: Partial<PlayLaunchPayload> = {}): PlayLaunchPayload {
  return {
    url: '',
    autoResolve: true,
    title: 'Dune Part Two',
    mediaId: 'tmdb:693134',
    tmdbId: 693134,
    imdbId: 'tt15239678',
    year: 2024,
    genres: ['Science Fiction'],
    mediaType: 'MOVIE',
    headers: {},
    candidates: [],
    ...overrides,
  };
}

describe('Task 8: matchScorer, streamEngine, and useAutoStreamResolver', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    useProfileStore.setState({ activeProfileId: 'profile-1' });
    useLibraryStore.setState({ continueWatching: [] });
    usePreferencesStore.setState({
      stremioAddonUrls: [
        'https://catalog.nuvio.tv/manifest.json',
        'https://opensubtitles-v3.strem.io/manifest.json',
      ],
      defaultQuality: '1080p',
      contentRegionPreset: 'US',
      contentRegionPresets: ['GLOBAL'],
      preferredAudioLanguage: '',
      preferImax: false,
      debridEnabled: false,
      debridApiKey: '',
      p2pEnabled: false,
      customTmdbApiKey: '',
      customFreekzToken: '',
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  describe('cached debrid detection', () => {
    it.each([
      '[RD+] Torrentio 1080p',
      '[TB+] Comet 4K',
      '[AD+] MediaFusion',
      '[PM+] Jackettio',
      'RD+ 1080p WEB-DL',
      'TB+ - 4K HDR',
      'Torrentio-AD+-4K',
      'Stream PM+',
      'RD+',
      '[cached] Dune 2024',
      'Dune 2024 CACHED 1080p',
    ])('detects %s as cached debrid', (name) => {
      const opt = evaluateStreamOption(makeStream({ name, title: 'Dune Part Two 2024' }), 0.9, false);
      expect(opt.isCachedDebrid).toBe(true);
    });

    it.each([
      'Stream RD-1080p',
      'uncached torrent',
      '[uncached] Dune 2024',
      'aard+ test',
      'rd+123 stream',
      'rd++ stream',
    ])('does not falsely detect %s as cached debrid', (name) => {
      const opt = evaluateStreamOption(makeStream({ name, title: 'Dune Part Two 2024' }), 0.9, false);
      expect(opt.isCachedDebrid).toBe(false);
    });
  });

  describe('word-bounded resolution parsing', () => {
    it.each([
      { title: 'Dune 2024 HDR', name: 'Server' },
      { title: 'Dune 2024 HDRip', name: 'Server' },
      { title: 'Shadow and Bone S01E01', name: 'Server' },
      { title: 'Wednesday S01E01', name: 'Server' },
      { title: 'Episode 1', name: 'Server' },
      { title: '20 USD Documentary', name: 'Server' },
      { title: 'Audio Stream 2kbps', name: 'Server' },
    ])('does not falsely detect resolution for $title', ({ name, title }) => {
      expect(extractResolutionHeight(makeStream({ name, title, quality: '' }))).toBe(0);
    });

    it.each([
      { title: 'Dune 2024 2160p HDR', expected: 2160 },
      { title: 'Dune 2024 4K UHD', expected: 2160 },
      { title: 'Dune 2024 3840x1600', expected: 2160 },
      { title: 'Dune 2024 1440p', expected: 1440 },
      { title: 'Dune 2024 2K', expected: 1440 },
      { title: 'Dune 2024 1080p FHD', expected: 1080 },
      { title: 'Dune 2024 720p HD', expected: 720 },
      { title: 'Dune 2024 720x480', expected: 480 },
      { title: 'Dune 2024 480p SD', expected: 480 },
      { title: 'Dune 2024 360p', expected: 360 },
      { title: 'Movie_2024_1080p_WEB.mkv', expected: 1080 },
      { title: 'Movie_4K_HDR', expected: 2160 },
    ])('detects $expected for $title', ({ title, expected }) => {
      expect(extractResolutionHeight(makeStream({ name: 'Stream', title, quality: '' }))).toBe(expected);
    });
  });

  describe('GENERIC_CDN_RE and generic label year conflict rejection', () => {
    it.each(['war2', 'year2024', 'server2'])('does not treat %s as a generic CDN bypass', (label) => {
      const res = scoreStreamCandidate(label, label, {
        titles: ['Dune Part Two'],
        year: 2024,
        mediaType: 'MOVIE',
      });
      expect(res.accepted).toBe(false);
    });

    it('still accepts explicit HubCloud and Cloudflare R2 labels when year matches or is absent', () => {
      expect(
        scoreStreamCandidate('HubCloud 1080p', 'Cloudflare R2 Direct', {
          titles: ['Dune Part Two'],
          year: 2024,
          mediaType: 'MOVIE',
        }).accepted
      ).toBe(true);

      expect(
        scoreStreamCandidate('Server 2', '1080p Direct', {
          titles: ['Dune Part Two'],
          year: 2024,
          mediaType: 'MOVIE',
        }).accepted
      ).toBe(true);
    });

    it('rejects generic server labels when a conflicting year is explicitly present', () => {
      expect(
        scoreStreamCandidate('HubCloud', 'HubCloud 2019 1080p', {
          titles: ['Dune Part Two'],
          year: 2024,
          mediaType: 'MOVIE',
        }).accepted
      ).toBe(false);

      expect(
        scoreStreamCandidate('R2 Direct', '2021 1080p S01E01', {
          titles: ['Some Show'],
          year: 2024,
          mediaType: 'TV_SERIES',
          season: 1,
          episode: 1,
        }).accepted
      ).toBe(false);
    });
  });

  describe('isRealImaxEdition', () => {
    it.each([
      'Dune.2021.2160p.IMAX.WEB-DL',
      'Dune IMAX Enhanced 4K',
      'Dune.IMAX.Enhanced.1080p',
      'Dune IMAX-Enhanced',
      'Dune IMAX_Enhanced',
      'Dune Open Matte 1080p',
      'Dune.Open.Matte.2160p',
      'Dune Open_Matte',
      'Dune Open-Matte',
      'OpenMatte Edition',
    ])('returns true for %s', (text) => {
      expect(isRealImaxEdition(text)).toBe(true);
    });

    it.each([
      'Dune.2021.2160p.HDR.WEB-DL',
      'Dune.2021.2160p.DV.HEVC',
      'Climax 2018 1080p WEB-DL',
      'Maxim 2024 1080p',
    ])('returns false for %s', (text) => {
      expect(isRealImaxEdition(text)).toBe(false);
    });
  });

  describe('deduplicateAndRankOptions immutability', () => {
    it('does not mutate input StreamSource objects when merging duplicates', () => {
      const first: StreamSource = Object.freeze({
        name: 'Torrentio',
        title: 'Dune Part Two 2024 1080p',
        url: 'magnet:?xt=urn:btih:abcdef123456',
        infoHash: 'abcdef123456',
        quality: '1080p',
        seeders: 10,
        size: undefined,
        headers: Object.freeze({}),
        subtitles: Object.freeze([]) as unknown as StreamSource['subtitles'],
        isTorrent: true,
      });
      const second: StreamSource = Object.freeze({
        name: 'Comet [RD+]',
        title: 'Dune Part Two 2024 1080p IMAX',
        url: 'magnet:?xt=urn:btih:abcdef123456',
        infoHash: 'ABCDEF123456',
        quality: '1080p',
        seeders: 95,
        size: '8.4 GB',
        headers: Object.freeze({}),
        subtitles: Object.freeze([]) as unknown as StreamSource['subtitles'],
        isTorrent: true,
      });

      const ranked = deduplicateAndRankOptions([first, second], {
        hints: { titles: ['Dune Part Two'], year: 2024, mediaType: 'MOVIE' },
        hasDebrid: true,
        preferredHeight: 1080,
        activePresetIds: ['GLOBAL'],
      });

      expect(ranked).toHaveLength(1);
      expect(ranked[0].stream.seeders).toBe(95);
      expect(ranked[0].stream.size).toBe('8.4 GB');
      expect(ranked[0].sizeGb).toBeCloseTo(8.4, 2);
      expect(ranked[0].isCachedDebrid).toBe(true);
      expect(ranked[0].techTags).toContain('IMAX');
      expect(ranked[0].stream).not.toBe(first);
      expect(first.seeders).toBe(10);
      expect(first.size).toBeUndefined();
    });
  });

  describe('pure resolver helpers', () => {
    it('returns 0 probes when probedUrls.size >= 8 (no negative slice storm)', () => {
      const candidates = Array.from({ length: 12 }, (_, i) => ({
        stream: makeStream({ url: `https://cdn.example/s${i}.mp4` }),
      }));
      const probedAtLimit = new Set(candidates.slice(0, 8).map((c) => c.stream.url));
      const probedOverLimit = new Set(candidates.slice(0, 10).map((c) => c.stream.url));

      expect(selectNextProbeBatch(candidates, probedAtLimit, 8, 4)).toHaveLength(0);
      expect(selectNextProbeBatch(candidates, probedOverLimit, 8, 4)).toHaveLength(0);

      const probedSeven = new Set(candidates.slice(0, 7).map((c) => c.stream.url));
      expect(selectNextProbeBatch(candidates, probedSeven, 8, 4)).toHaveLength(1);
    });

    it('canonically deduplicates OpenSubtitles URLs and omits it if removed by user', () => {
      expect(normalizeAddonBaseUrl('https://opensubtitles-v3.strem.io/manifest.json/')).toBe(
        'https://opensubtitles-v3.strem.io'
      );
      expect(
        buildStremioSubtitleAddons([
          'https://opensubtitles-v3.strem.io/manifest.json',
          'https://opensubtitles-v3.strem.io/',
          'https://opensubtitles-v3.strem.io',
          'https://catalog.nuvio.tv/manifest.json',
        ])
      ).toEqual([
        'https://opensubtitles-v3.strem.io',
        'https://catalog.nuvio.tv',
      ]);

      expect(buildStremioSubtitleAddons(['https://custom.addon.example/manifest.json'])).toEqual([
        'https://custom.addon.example',
      ]);
      expect(buildStremioSubtitleAddons([])).toEqual([]);
    });

    it('normalizes episode labels case- and zero-padding-insensitively', () => {
      expect(normalizeEpisodeLabel('S01E01')).toBe('S1E1');
      expect(normalizeEpisodeLabel('s1e01')).toBe('S1E1');
      expect(normalizeEpisodeLabel('s02 e09')).toBe('S2E9');
      expect(normalizeEpisodeLabel('S1E1')).toBe('S1E1');
      expect(normalizeEpisodeLabel('')).toBeUndefined();
      expect(normalizeEpisodeLabel(null)).toBeUndefined();
    });

    it('serializes concurrent tryStartMutex calls and coalesces pending force reruns', async () => {
      const mutex = createTryStartMutex();
      let active = 0;
      let maxActive = 0;
      const seenForces: boolean[] = [];

      const runTask = async (effectiveForce: boolean) => {
        active += 1;
        maxActive = Math.max(maxActive, active);
        seenForces.push(effectiveForce);
        await new Promise((r) => setTimeout(r, 15));
        active -= 1;
      };

      const calls = [
        mutex.run(false, runTask),
        mutex.run(false, runTask),
        mutex.run(true, runTask),
        mutex.run(false, runTask),
      ];
      await Promise.all(calls);

      expect(maxActive).toBe(1);
      expect(seenForces).toEqual([false, true]);
    });
  });

  describe('useAutoStreamResolver integration', () => {
    it('prevents duplicate onStartStream and stops losing P2P torrent handles under concurrency', async () => {
      vi.useFakeTimers();
      usePreferencesStore.setState({
        p2pEnabled: true,
        stremioAddonUrls: [],
      });

      const onStartStream = vi.fn();
      const onHotUpgrade = vi.fn();

      vi.spyOn(bridge.downloads, 'list').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
        {
          id: 'repo:p1',
          repoId: 'repo',
          name: 'Plugin 1',
          description: 'Plugin 1',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'p1.js',
          supportedTypes: ['movie'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
        {
          id: 'repo:p2',
          repoId: 'repo',
          name: 'Plugin 2',
          description: 'Plugin 2',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'p2.js',
          supportedTypes: ['movie'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
      ]);
      vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);
      vi.spyOn(bridge.net, 'probeStream').mockResolvedValue({
        latencyMs: 50,
        probedSpeedBps: 2_000_000,
        healthCategory: 'EXCELLENT',
      } as never);

      let nextTorrentId = 100;
      let resolveFirstStart!: (v: P2pStreamHandle) => void;
      const startStreamSpy = vi.spyOn(bridge.p2p, 'startStream').mockImplementation(() => {
        const id = ++nextTorrentId;
        if (id === 101) {
          return new Promise<P2pStreamHandle>((resolve) => {
            resolveFirstStart = resolve;
          });
        }
        return Promise.resolve<P2pStreamHandle>({
          torrentId: id,
          infoHash: '222222222222',
          fileIdx: 0,
          fileName: 'dune.mkv',
          totalBytes: 1_000_000,
          localStreamUrl: `http://127.0.0.1:9999/torrent/${id}`,
        });
      });
      const stopStreamSpy = vi.spyOn(bridge.p2p, 'stopStream').mockResolvedValue(undefined);

      vi.spyOn(bridge.plugins, 'executeStreams').mockImplementation(async ({ scraperId }) => [
        {
          name: `${scraperId} [RD+]`,
          title: 'Dune Part Two 2024 1080p',
          url: `magnet:?xt=urn:btih:${scraperId === 'repo:p1' ? '111111111111' : '222222222222'}`,
          infoHash: scraperId === 'repo:p1' ? '111111111111' : '222222222222',
          quality: '1080p',
          seeders: 100,
          headers: {},
          subtitles: [],
          isTorrent: true,
        },
      ]);

      const { unmount } = renderHook(() =>
        useAutoStreamResolver({
          payload: makePayload(),
          episodeKey: 'tmdb:693134:0:0:0',
          onStartStream,
          onHotUpgrade,
        })
      );

      // Advance past speed race timer while first p2p.startStream is still pending
      await act(async () => {
        await vi.advanceTimersByTimeAsync(1600);
      });

      expect(startStreamSpy).toHaveBeenCalledTimes(1);
      expect(onStartStream).toHaveBeenCalledTimes(0);

      // Unmount before the pending p2p.startStream resolves — handle must be stopped, onStartStream never called
      unmount();
      await act(async () => {
        resolveFirstStart({
          torrentId: 101,
          infoHash: '111111111111',
          fileIdx: 0,
          fileName: 'dune.mkv',
          totalBytes: 1_000_000,
          localStreamUrl: 'http://127.0.0.1:9999/torrent/101',
        });
        await Promise.resolve();
      });

      expect(stopStreamSpy).toHaveBeenCalledWith(101);
      expect(onStartStream).toHaveBeenCalledTimes(0);
    });

    it('fetches Stremio subtitles asynchronously on manual pick without OpenSubtitles force-injection', async () => {
      usePreferencesStore.setState({
        stremioAddonUrls: ['https://custom.subs.example/manifest.json'],
      });
      const subSpy = vi.spyOn(bridge.catalogs, 'getStremioSubtitles').mockResolvedValue([
        { url: 'https://subs.example/en.srt', lang: 'en', label: 'English' },
      ]);
      const onStartStream = vi.fn();

      const { result } = renderHook(() =>
        useAutoStreamResolver({
          payload: makePayload({
            autoResolve: false,
            url: 'https://cdn.example/manual.mp4',
            candidates: [makeStream({ url: 'https://cdn.example/manual.mp4' })],
          }),
          episodeKey: 'manual:693134',
          onStartStream,
          onHotUpgrade: vi.fn(),
        })
      );

      expect(onStartStream).toHaveBeenCalledTimes(1);
      expect(subSpy).toHaveBeenCalledTimes(1);
      expect(subSpy).toHaveBeenCalledWith('https://custom.subs.example', 'movie', 'tt15239678');

      await waitFor(() => {
        expect(result.current.stremioSubtitles).toEqual([
          { url: 'https://subs.example/en.srt', lang: 'en', label: 'English' },
        ]);
      });
    });

    it('matches offline episodeLabel case- and zero-padding-insensitively and fetches subtitles', async () => {
      vi.spyOn(bridge.downloads, 'list').mockResolvedValue([
        {
          id: 'dl-1',
          mediaId: 'tmdb:1399',
          episodeLabel: 's01e01',
          status: 'COMPLETED',
          localPath: 'C:/videos/ep1.mp4',
        } as never,
      ]);
      const subSpy = vi.spyOn(bridge.catalogs, 'getStremioSubtitles').mockResolvedValue([
        { url: 'https://subs.example/ep1.srt', lang: 'en', label: 'English' },
      ]);
      vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);
      const onStartStream = vi.fn();

      const { result } = renderHook(() =>
        useAutoStreamResolver({
          payload: makePayload({
            mediaId: 'tmdb:1399',
            tmdbId: 1399,
            imdbId: 'tt0944947',
            mediaType: 'TV_SERIES',
            seasonNumber: 1,
            episodeNumber: 1,
          }),
          episodeKey: 'tmdb:1399:1:1:0',
          onStartStream,
          onHotUpgrade: vi.fn(),
        })
      );

      await waitFor(() => {
        expect(onStartStream).toHaveBeenCalledWith(
          expect.objectContaining({
            url: 'C:/videos/ep1.mp4',
            isOffline: true,
          })
        );
      });
      expect(subSpy).toHaveBeenCalledTimes(2);
      expect(subSpy).toHaveBeenCalledWith('https://opensubtitles-v3.strem.io', 'series', 'tt0944947:1:1');
      await waitFor(() => {
        expect(result.current.stremioSubtitles).toHaveLength(1);
      });
    });

    it('fetches season 2 episodes even when payload.episodes contains season 1 episodes', async () => {
      vi.spyOn(bridge.downloads, 'list').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
        {
          id: 'repo:p1',
          repoId: 'repo',
          name: 'Plugin 1',
          description: 'Plugin 1',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'p1.js',
          supportedTypes: ['tv'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
      ]);
      vi.spyOn(bridge.plugins, 'executeStreams').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);
      vi.spyOn(bridge.catalogs, 'getStremioStreams').mockResolvedValue([]);
      vi.spyOn(bridge.catalogs, 'getStremioSubtitles').mockResolvedValue([]);
      const getEpisodesSpy = vi.spyOn(bridge.catalogs, 'getEpisodes').mockResolvedValue([
        { seasonNumber: 2, episodeNumber: 1, title: 'S2 Ep1', overview: '' },
      ]);

      const { result } = renderHook(() =>
        useAutoStreamResolver({
          payload: makePayload({
            mediaId: 'tmdb:1399',
            tmdbId: 1399,
            imdbId: 'tt0944947',
            genres: ['Drama'],
            mediaType: 'TV_SERIES',
            seasonNumber: 2,
            episodeNumber: 1,
            episodes: [{ seasonNumber: 1, episodeNumber: 1, title: 'S1 Ep1', overview: '' }],
          }),
          episodeKey: 'tmdb:1399:2:1:0',
          onStartStream: vi.fn(),
          onHotUpgrade: vi.fn(),
        })
      );

      await waitFor(() => {
        expect(getEpisodesSpy).toHaveBeenCalledWith(1399, 2, undefined);
      });
      await waitFor(() => {
        expect(result.current.episodes).toEqual([
          { seasonNumber: 2, episodeNumber: 1, title: 'S2 Ep1', overview: '' },
        ]);
      });
    });

    it('resets episodes back to payload.episodes when returning to a cached season', async () => {
      vi.spyOn(bridge.downloads, 'list').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
        {
          id: 'repo:p1',
          repoId: 'repo',
          name: 'Plugin 1',
          description: 'Plugin 1',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'p1.js',
          supportedTypes: ['tv'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
      ]);
      vi.spyOn(bridge.plugins, 'executeStreams').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);
      vi.spyOn(bridge.catalogs, 'getStremioStreams').mockResolvedValue([]);
      vi.spyOn(bridge.catalogs, 'getStremioSubtitles').mockResolvedValue([]);
      vi.spyOn(bridge.catalogs, 'getEpisodes').mockResolvedValue([
        { seasonNumber: 2, episodeNumber: 1, title: 'S2 Ep1', overview: '' },
      ]);

      const s1Episodes = [{ seasonNumber: 1, episodeNumber: 1, title: 'S1 Ep1', overview: '' }];
      const { result, rerender } = renderHook(
        ({ season, epKey }: { season: number; epKey: string }) =>
          useAutoStreamResolver({
            payload: makePayload({
              mediaId: 'tmdb:1399',
              tmdbId: 1399,
              imdbId: 'tt0944947',
              genres: ['Drama'],
              mediaType: 'TV_SERIES',
              seasonNumber: season,
              episodeNumber: 1,
              episodes: s1Episodes,
            }),
            episodeKey: epKey,
            onStartStream: vi.fn(),
            onHotUpgrade: vi.fn(),
          }),
        { initialProps: { season: 2, epKey: 'tmdb:1399:2:1:0' } }
      );

      await waitFor(() => {
        expect(result.current.episodes).toEqual([
          { seasonNumber: 2, episodeNumber: 1, title: 'S2 Ep1', overview: '' },
        ]);
      });

      rerender({ season: 1, epKey: 'tmdb:1399:1:1:0' });
      await waitFor(() => {
        expect(result.current.episodes).toEqual(s1Episodes);
      });
    });

    it('evaluates hot-upgrade when a higher-scoring stream arrives in the trailing 350ms rerank window', async () => {
      usePreferencesStore.setState({
        stremioAddonUrls: [],
        debridEnabled: true,
        debridApiKey: 'test-key',
      });
      vi.spyOn(bridge.downloads, 'list').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
        {
          id: 'nuvio:fast',
          repoId: 'repo',
          name: 'Fast 720p',
          description: 'Tier 0',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'fast.js',
          supportedTypes: ['movie'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
        {
          id: 'torrentio:late',
          repoId: 'repo',
          name: 'Torrentio 1080p',
          description: 'Tier 1',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'late.js',
          supportedTypes: ['movie'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
      ]);
      vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);
      vi.spyOn(bridge.net, 'probeStream').mockResolvedValue({
        latencyMs: 40,
        probedSpeedBps: 5_000_000,
        healthCategory: 'EXCELLENT',
      } as never);

      vi.spyOn(bridge.plugins, 'executeStreams').mockImplementation(async ({ scraperId }) => {
        if (scraperId === 'nuvio:fast') {
          return [
            makeStream({
              name: 'Nuvio [RD+]',
              title: 'Dune Part Two 2024 720p WEB-DL',
              url: 'https://cdn.example/720.mp4',
              quality: '720p',
            }),
          ];
        }
        await new Promise((r) => setTimeout(r, 150));
        return [
          makeStream({
            name: 'Torrentio [RD+]',
            title: 'Dune Part Two 2024 1080p IMAX',
            url: 'https://cdn.example/1080-imax.mp4',
            quality: '1080p',
          }),
        ];
      });

      const onStartStream = vi.fn();
      const onHotUpgrade = vi.fn();

      renderHook(() =>
        useAutoStreamResolver({
          payload: makePayload(),
          episodeKey: 'tmdb:693134:trailing-upgrade',
          onStartStream,
          onHotUpgrade,
        })
      );

      await waitFor(() => {
        expect(onStartStream).toHaveBeenCalledWith(
          expect.objectContaining({ url: 'https://cdn.example/720.mp4' })
        );
      });
      await waitFor(() => {
        expect(onHotUpgrade).toHaveBeenCalledWith(
          expect.objectContaining({ url: 'https://cdn.example/1080-imax.mp4' })
        );
      });
    });

    it('fires 15s watchdog when scrapers hang and clears timers cleanly on unmount', async () => {
      vi.useFakeTimers();
      usePreferencesStore.setState({ stremioAddonUrls: [] });

      vi.spyOn(bridge.downloads, 'list').mockResolvedValue([]);
      vi.spyOn(bridge.plugins, 'list').mockResolvedValue([
        {
          id: 'repo:hang',
          repoId: 'repo',
          name: 'Hang Plugin',
          description: 'Hang Plugin',
          repositoryUrl: 'https://github.com/thearcreactorguy/plugins',
          filename: 'hang.js',
          supportedTypes: ['movie'],
          enabled: true,
          hasSettings: false,
          version: '1.0',
        },
      ]);
      vi.spyOn(bridge.plugins, 'executeStreams').mockImplementation(() => new Promise(() => {}));
      const cancelAllSpy = vi.spyOn(bridge.plugins, 'cancelAll').mockResolvedValue(undefined);

      const { result, unmount } = renderHook(() =>
        useAutoStreamResolver({
          payload: makePayload(),
          episodeKey: 'tmdb:693134:watchdog',
          onStartStream: vi.fn(),
          onHotUpgrade: vi.fn(),
        })
      );

      await act(async () => {
        await Promise.resolve();
      });
      expect(result.current.isSearchingStreams).toBe(true);

      await act(async () => {
        await vi.advanceTimersByTimeAsync(15_100);
      });

      expect(cancelAllSpy).toHaveBeenCalled();
      expect(result.current.isSearchingStreams).toBe(false);
      expect(result.current.error).toMatch(/No playable streams found/i);

      // Verify cleanup clears timers without throwing
      unmount();
    });
  });
});
