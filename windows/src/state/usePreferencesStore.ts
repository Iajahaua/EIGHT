import { create } from 'zustand';
import {
  DEFAULT_THEME_CONFIG,
  applyThemeAttributes,
  type ByngeAccent,
  type CardScaleMode,
  type GlassStyle,
  type NavbarLayoutMode,
  type SectionLabelStyle,
  type ThemeConfig,
  type Top10Style,
} from '../theme/themeTokens';
import { bridge } from '../bridge/tauriBridge';

export const DEFAULT_STREMIO_ADDONS = [
  'https://catalog.nuvio.tv/manifest.json',
  'https://opensubtitles-v3.strem.io/manifest.json',
];

export interface PreferencesState extends ThemeConfig {
  hydrated: boolean;
  firstRunCompleted: boolean;
  contentRegionPreset: string;
  contentRegionPresets: string[];
  preferredAudioLanguage: string;
  subdlLanguage: string;
  stremioAddonUrls: string[];
  defaultQuality: string;
  seekIntervalSeconds: number;
  nextEpisodeCountdownSeconds: number;
  introSkipSeconds: number;
  outroSkipSeconds: number;
  autoPlayNextEpisode: boolean;
  autoSkipIntro: boolean;
  smartFailoverEnabled: boolean;
  preferImax: boolean;
  imaxPictureMode: boolean;
  autoCropLetterbox: boolean;
  decoderMode: 'auto' | 'hw' | 'sw';
  hardwareAcceleration: boolean;
  audioPassthrough: boolean;
  subtitleSizePx: number;
  subtitleColor: string;
  subtitleBackgroundEnabled: boolean;
  subtitleOutlineEnabled: boolean;
  p2pEnabled: boolean;
  p2pDownloadLimitKbps: number;
  p2pUploadLimitKbps: number;
  downloadDir: string;
  debridEnabled: boolean;
  activeDebridProvider: 'real_debrid' | 'alldebrid' | 'torbox';
  debridApiKey: string;
  traktUsername: string;
  traktAccessToken: string;
  traktScrobbleEnabled: boolean;
  simklScrobbleEnabled: boolean;
  customTmdbApiKey: string;
  customWorkerUrl: string;
  customSubdlApiKey: string;
  customTraktClientId: string;
  customTraktClientSecret: string;
  customSimklClientId: string;
  customFreekzToken: string;
  githubOtaToken: string;
  externalPlayerKind: 'vlc' | 'mpv' | 'mpc_hc';
  developerModeUnlocked: boolean;
  setAccent: (accent: ByngeAccent) => void;
  setGlassStyle: (glassStyle: GlassStyle) => void;
  setAmoledMode: (amoledMode: boolean) => void;
  setReduceMotion: (reduceMotion: boolean) => void;
  setCardScaleMode: (cardScaleMode: CardScaleMode) => void;
  setTop10Style: (top10Style: Top10Style) => void;
  setSectionLabelStyle: (sectionLabelStyle: SectionLabelStyle) => void;
  setNavbarMode: (navbarMode: NavbarLayoutMode) => void;
  updatePref: <K extends keyof PreferencesState>(key: K, value: PreferencesState[K]) => void;
  hydratePreferences: () => Promise<void>;
}

function syncDom(state: ThemeConfig) {
  applyThemeAttributes({
    accent: state.accent,
    glassStyle: state.glassStyle,
    amoledMode: state.amoledMode,
    reduceMotion: state.reduceMotion,
    cardScaleMode: state.cardScaleMode,
    top10Style: state.top10Style,
    sectionLabelStyle: state.sectionLabelStyle,
    navbarMode: state.navbarMode,
  });
}

const persistTimers = new Map<string, ReturnType<typeof setTimeout>>();

function persistRaw(key: string, val: unknown, debounceMs = 0) {
  const flush = () => {
    const type = typeof val === 'boolean' ? 'BOOLEAN' : typeof val === 'number' ? 'INT' : 'STRING';
    const raw = Array.isArray(val) ? JSON.stringify(val) : String(val);
    void bridge.db.setPreference(key, 'global', type, raw);
  };
  const existing = persistTimers.get(key);
  if (existing) clearTimeout(existing);
  if (debounceMs > 0) {
    persistTimers.set(
      key,
      setTimeout(() => {
        persistTimers.delete(key);
        flush();
      }, debounceMs)
    );
    return;
  }
  persistTimers.delete(key);
  flush();
}

const SNAKE_TO_CAMEL: Record<string, keyof PreferencesState> = {
  glass_style: 'glassStyle',
  amoled_mode: 'amoledMode',
  reduce_motion: 'reduceMotion',
  card_scale_mode: 'cardScaleMode',
  top_10_style: 'top10Style',
  section_label_style: 'sectionLabelStyle',
  navbar_style: 'navbarMode',
  first_run_completed: 'firstRunCompleted',
  content_region_preset: 'contentRegionPreset',
  default_quality: 'defaultQuality',
  seek_interval_seconds: 'seekIntervalSeconds',
  auto_play_next_episode: 'autoPlayNextEpisode',
  auto_skip_intro: 'autoSkipIntro',
  hardware_acceleration_enabled: 'hardwareAcceleration',
  audio_passthrough_enabled: 'audioPassthrough',
  subtitle_size_sp: 'subtitleSizePx',
  subtitle_color: 'subtitleColor',
  subtitle_background_enabled: 'subtitleBackgroundEnabled',
  subtitle_outline: 'subtitleOutlineEnabled',
  debrid_enabled: 'debridEnabled',
  active_debrid_provider: 'activeDebridProvider',
  trakt_username: 'traktUsername',
  trakt_access_token: 'traktAccessToken',
  trakt_scrobble_enabled: 'traktScrobbleEnabled',
  simkl_scrobble_enabled: 'simklScrobbleEnabled',
};

const PREF_DATA_KEYS: ReadonlySet<string> = new Set([
  'accent',
  'glassStyle',
  'amoledMode',
  'reduceMotion',
  'cardScaleMode',
  'top10Style',
  'sectionLabelStyle',
  'navbarMode',
  'firstRunCompleted',
  'contentRegionPreset',
  'contentRegionPresets',
  'preferredAudioLanguage',
  'subdlLanguage',
  'stremioAddonUrls',
  'defaultQuality',
  'seekIntervalSeconds',
  'nextEpisodeCountdownSeconds',
  'introSkipSeconds',
  'outroSkipSeconds',
  'autoPlayNextEpisode',
  'autoSkipIntro',
  'smartFailoverEnabled',
  'preferImax',
  'imaxPictureMode',
  'autoCropLetterbox',
  'decoderMode',
  'hardwareAcceleration',
  'audioPassthrough',
  'subtitleSizePx',
  'subtitleColor',
  'subtitleBackgroundEnabled',
  'subtitleOutlineEnabled',
  'p2pEnabled',
  'p2pDownloadLimitKbps',
  'p2pUploadLimitKbps',
  'downloadDir',
  'debridEnabled',
  'activeDebridProvider',
  'debridApiKey',
  'traktUsername',
  'traktAccessToken',
  'traktScrobbleEnabled',
  'simklScrobbleEnabled',
  'customTmdbApiKey',
  'customWorkerUrl',
  'customSubdlApiKey',
  'customTraktClientId',
  'customTraktClientSecret',
  'customSimklClientId',
  'customFreekzToken',
  'githubOtaToken',
  'externalPlayerKind',
  'developerModeUnlocked',
]);

export const usePreferencesStore = create<PreferencesState>((set, get) => ({
  ...DEFAULT_THEME_CONFIG,
  hydrated: false,
  firstRunCompleted: false,
  contentRegionPreset: 'US',
  contentRegionPresets: [],
  preferredAudioLanguage: '',
  subdlLanguage: 'en',
  stremioAddonUrls: DEFAULT_STREMIO_ADDONS,
  defaultQuality: 'auto',
  seekIntervalSeconds: 10,
  nextEpisodeCountdownSeconds: 10,
  introSkipSeconds: 85,
  outroSkipSeconds: 90,
  autoPlayNextEpisode: true,
  autoSkipIntro: false,
  smartFailoverEnabled: false,
  preferImax: false,
  imaxPictureMode: false,
  autoCropLetterbox: false,
  decoderMode: 'auto',
  hardwareAcceleration: true,
  audioPassthrough: false,
  subtitleSizePx: 26,
  subtitleColor: '#FFFFFF',
  subtitleBackgroundEnabled: false,
  subtitleOutlineEnabled: true,
  p2pEnabled: false,
  p2pDownloadLimitKbps: 0,
  p2pUploadLimitKbps: 512,
  downloadDir: '',
  debridEnabled: false,
  activeDebridProvider: 'real_debrid',
  debridApiKey: '',
  traktUsername: '',
  traktAccessToken: '',
  traktScrobbleEnabled: true,
  simklScrobbleEnabled: true,
  customTmdbApiKey: '',
  customWorkerUrl: '',
  customSubdlApiKey: '',
  customTraktClientId: '',
  customTraktClientSecret: '',
  customSimklClientId: '',
  customFreekzToken: '',
  githubOtaToken: '',
  externalPlayerKind: 'vlc',
  developerModeUnlocked: false,

  setAccent: (accent) => {
    set({ accent });
    syncDom(get());
    persistRaw('accent', accent);
  },
  setGlassStyle: (glassStyle) => {
    set({ glassStyle });
    syncDom(get());
    persistRaw('glass_style', glassStyle);
  },
  setAmoledMode: (amoledMode) => {
    set({ amoledMode });
    syncDom(get());
    persistRaw('amoled_mode', amoledMode);
  },
  setReduceMotion: (reduceMotion) => {
    set({ reduceMotion });
    syncDom(get());
    persistRaw('reduce_motion', reduceMotion);
  },
  setCardScaleMode: (cardScaleMode) => {
    set({ cardScaleMode });
    syncDom(get());
    persistRaw('card_scale_mode', cardScaleMode);
  },
  setTop10Style: (top10Style) => {
    set({ top10Style });
    syncDom(get());
    persistRaw('top_10_style', top10Style);
  },
  setSectionLabelStyle: (sectionLabelStyle) => {
    set({ sectionLabelStyle });
    syncDom(get());
    persistRaw('section_label_style', sectionLabelStyle);
  },
  setNavbarMode: (navbarMode) => {
    set({ navbarMode });
    syncDom(get());
    persistRaw('navbar_style', navbarMode);
  },
  updatePref: (key, value) => {
    set({ [key]: value } as Partial<PreferencesState>);
    const k = String(key);
    const shouldDebounce =
      typeof value === 'string' &&
      (k.startsWith('custom') || k.endsWith('ApiKey') || k.endsWith('Token') || k === 'downloadDir');
    persistRaw(k, value, shouldDebounce ? 400 : 0);
  },
  hydratePreferences: async () => {
    const patch: Record<string, unknown> = { hydrated: true };
    try {
      const rawMap = await bridge.db.getAllPreferences('global');

      // Process snake_case first, then camelCase so latest frontend writes override older backup keys cleanly
      const ordered = Object.entries(rawMap).sort(([a], [b]) => {
        const aSnake = a.includes('_') ? 0 : 1;
        const bSnake = b.includes('_') ? 0 : 1;
        return aSnake - bSnake;
      });

      for (const [k, [vtype, vraw]] of ordered) {
        const targetKey = (SNAKE_TO_CAMEL[k] ?? k) as string;
        if (!PREF_DATA_KEYS.has(targetKey)) continue;
        if (targetKey === 'stremioAddonUrls' || targetKey === 'contentRegionPresets') {
          try {
            const parsed = JSON.parse(vraw);
            if (Array.isArray(parsed)) patch[targetKey] = parsed.map(String);
          } catch {
            // ignore malformed array
          }
          continue;
        }
        if (vtype === 'BOOLEAN') {
          patch[targetKey] = vraw === 'true';
        } else if (vtype === 'INT' || vtype === 'LONG') {
          const num = Number(vraw);
          if (!Number.isNaN(num)) patch[targetKey] = num;
        } else {
          patch[targetKey] = vraw;
        }
      }
    } catch {
      // Never lock on splash if DB read fails
    }

    set(patch as Partial<PreferencesState>);
    syncDom(get());
  },
}));
