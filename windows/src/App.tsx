import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react';
import { AppShell } from './navigation/AppShell';
import type { NavTab } from './navigation/FloatingNavbar';
import type { TopNavSection } from './components/TopNavBar';
import { resolveProfileAvatarUrl } from './components/TopHeaderBar';
import { DEFAULT_THEME_CONFIG, applyThemeAttributes } from './theme/themeTokens';
import { usePreferencesStore } from './state/usePreferencesStore';
import { useProfileStore } from './state/useProfileStore';
import { useLibraryStore } from './state/useLibraryStore';
import { usePlayerStore } from './state/usePlayerStore';
import { bridge, isTauriRuntime, type MediaItem } from './bridge/tauriBridge';
import { SplashScreen } from './screens/SplashScreen';
import { OnboardingScreen } from './screens/OnboardingScreen';
import { HomeScreen } from './screens/HomeScreen';
import type { PlayLaunchPayload } from './screens/MediaDetailsScreen';
import { SpotlightWalkthrough } from './components/SpotlightWalkthrough';
import { ProfilePinModal } from './components/ProfilePinModal';
import { QuickProfileSwitcher } from './components/QuickProfileSwitcher';
import { extractNumericTmdbId } from './streams/useAutoStreamResolver';

const SearchScreen = lazy(() => import('./screens/SearchScreen').then((m) => ({ default: m.SearchScreen })));
const VaultScreen = lazy(() => import('./screens/VaultScreen').then((m) => ({ default: m.VaultScreen })));
const ProfileScreen = lazy(() => import('./screens/ProfileScreen').then((m) => ({ default: m.ProfileScreen })));
const UniverseTrackerScreen = lazy(() =>
  import('./screens/UniverseTrackerScreen').then((m) => ({ default: m.UniverseTrackerScreen }))
);
const MediaDetailsScreen = lazy(() =>
  import('./screens/MediaDetailsScreen').then((m) => ({ default: m.MediaDetailsScreen }))
);
const SettingsRootScreen = lazy(() =>
  import('./screens/settings/SettingsRootScreen').then((m) => ({ default: m.SettingsRootScreen }))
);
import type { SettingsSectionId } from './screens/settings/SettingsRootScreen';
const PlayerScreen = lazy(() => import('./player/PlayerScreen').then((m) => ({ default: m.PlayerScreen })));

type RouteState =
  | { kind: 'tab'; tab: NavTab }
  | { kind: 'details'; item: MediaItem }
  | { kind: 'settings'; section?: SettingsSectionId }
  | { kind: 'universe' }
  | { kind: 'player'; payload: PlayLaunchPayload };

export function App() {
  const {
    hydrated,
    firstRunCompleted,
    navbarMode,
    accent,
    glassStyle,
    amoledMode,
    reduceMotion,
    cardScaleMode,
    top10Style,
    sectionLabelStyle,
    hydratePreferences,
  } = usePreferencesStore();
  const { profiles, activeProfileId, isLocked, unlockWithPin } = useProfileStore();
  const { hydrateLibrary } = useLibraryStore();
  const isFullscreen = usePlayerStore((s) => s.isFullscreen);
  const isP2pActive = usePlayerStore((s) => s.isP2pActive);

  const [splashDone, setSplashDone] = useState(!isTauriRuntime());
  const [walkthroughOpen, setWalkthroughOpen] = useState(false);
  const [bootSwitcherOpen, setBootSwitcherOpen] = useState(false);
  const [route, setRoute] = useState<RouteState>({ kind: 'tab', tab: 'home' });
  const [homeCategory, setHomeCategory] = useState<'all' | 'movies' | 'tv' | 'anime'>('all');
  const backStackRef = useRef<RouteState[]>([]);

  const navigateTo = useCallback((next: RouteState) => {
    setRoute((curr) => {
      if (next.kind === 'tab') {
        backStackRef.current = [];
      } else {
        backStackRef.current = [...backStackRef.current.slice(-20), curr];
      }
      return next;
    });
  }, []);

  const goBack = useCallback((fallback: RouteState = { kind: 'tab', tab: 'home' }) => {
    const st = backStackRef.current;
    if (st.length === 0) {
      setRoute(fallback);
      return;
    }
    const prev = st[st.length - 1];
    backStackRef.current = st.slice(0, -1);
    setRoute(prev);
  }, []);

  useEffect(() => {
    if (isTauriRuntime()) {
      void bridge.windowReady();
    }
    void hydratePreferences();
    void useProfileStore.getState().hydrateProfiles();
  }, [hydratePreferences]);

  useEffect(() => {
    applyThemeAttributes({
      ...DEFAULT_THEME_CONFIG,
      accent,
      glassStyle,
      amoledMode,
      reduceMotion,
      cardScaleMode,
      top10Style,
      sectionLabelStyle,
      navbarMode,
    });
  }, [accent, glassStyle, amoledMode, reduceMotion, cardScaleMode, top10Style, sectionLabelStyle, navbarMode]);

  useEffect(() => {
    void hydrateLibrary(activeProfileId);
  }, [activeProfileId, hydrateLibrary]);

  // Mirror Android PluginRepositoryService.triggerBackgroundCuratedSync on boot
  useEffect(() => {
    if (!isTauriRuntime() || !hydrated || !firstRunCompleted) return;
    void bridge.plugins.syncCuratedRepos(false);
  }, [hydrated, firstRunCompleted]);

  const activeProfile = profiles.find((p) => p.id === activeProfileId);
  const activeProfileName = activeProfile?.name ?? 'Master';
  const activeProfileAvatarUrl = resolveProfileAvatarUrl(activeProfile?.avatarId);
  const activeProfileHasPin = Boolean(activeProfile?.hasPin || activeProfile?.pinHash);
  const activeTab: NavTab = route.kind === 'tab' ? route.tab : 'home';
  const activeTopSection: TopNavSection | null =
    route.kind === 'tab'
      ? route.tab === 'library'
        ? 'library'
        : route.tab === 'home'
          ? homeCategory === 'movies'
            ? 'movies'
            : homeCategory === 'tv'
              ? 'series'
              : homeCategory === 'anime'
                ? 'anime'
                : 'home'
          : null
      : null;
  const isPlayerActive = route.kind === 'player';

  const handleNavigateSection = useCallback(
    (section: TopNavSection) => {
      if (section === 'library') {
        navigateTo({ kind: 'tab', tab: 'library' });
        return;
      }
      setHomeCategory(
        section === 'movies'
          ? 'movies'
          : section === 'series'
            ? 'tv'
            : section === 'anime'
              ? 'anime'
              : 'all'
      );
      navigateTo({ kind: 'tab', tab: 'home' });
    },
    [navigateTo]
  );

  const handleSplashDone = useCallback(() => setSplashDone(true), []);

  if (!splashDone || (isTauriRuntime() && !hydrated)) {
    return <SplashScreen onDone={handleSplashDone} />;
  }

  if (isTauriRuntime() && !firstRunCompleted) {
    return (
      <AppShell
        activeTab="home"
        onNavigateTab={() => {}}
        hideNavbar={true}
        isLocked={isLocked || bootSwitcherOpen}
        profileName={activeProfileName}
      >
        <OnboardingScreen
          onComplete={() => {
            setWalkthroughOpen(true);
            setRoute({ kind: 'tab', tab: 'home' });
          }}
        />
      </AppShell>
    );
  }

  return (
    <AppShell
      activeTab={activeTab}
      activeTopSection={activeTopSection}
      onNavigateTab={(tab) => navigateTo({ kind: 'tab', tab })}
      onNavigateSection={handleNavigateSection}
      navbarMode={navbarMode}
      hideNavbar={route.kind !== 'tab'}
      overlayHero={route.kind === 'tab' && route.tab === 'home'}
      isPlayerActive={isPlayerActive}
      isFullscreen={isFullscreen}
      isLocked={isLocked || bootSwitcherOpen}
      profileName={activeProfileName}
      profileAvatarUrl={activeProfileAvatarUrl}
      profileType={activeProfile?.profileType}
      profileHasPin={activeProfileHasPin}
      p2pActive={isP2pActive}
      onOpenProfileSwitcher={() => setBootSwitcherOpen(true)}
      onOpenSettings={() => navigateTo({ kind: 'settings' })}
      onOpenUniverse={() => navigateTo({ kind: 'universe' })}
      onLockProfile={() => useProfileStore.getState().lockActiveProfile()}
      onNavigateBack={() => goBack({ kind: 'tab', tab: 'home' })}
    >
      {route.kind === 'tab' && route.tab === 'home' && (
        <HomeScreen
          categoryOverride={homeCategory}
          onOpenDetails={(item) => navigateTo({ kind: 'details', item })}
          onPlayNow={(item) =>
            navigateTo({
              kind: 'player',
              payload: {
                url: '',
                autoResolve: true,
                title: item.title,
                mediaId: item.id,
                tmdbId: extractNumericTmdbId(item.id, item.tmdbId),
                imdbId: item.imdbId,
                year: item.year,
                genres: item.genres,
                mediaType: item.mediaType,
                posterUrl: item.posterUrl,
                backdropUrl: item.backdropUrl,
                seasonNumber: item.mediaType === 'TV_SERIES' ? 1 : undefined,
                episodeNumber: item.mediaType === 'TV_SERIES' ? 1 : undefined,
                headers: {},
                candidates: [],
              },
            })
          }
          onResumeHistory={(entry) => {
            const advanceNextEp =
              entry.mediaType === 'TV_SERIES' &&
              entry.isCompleted &&
              entry.seasonNumber != null &&
              entry.episodeNumber != null;
            const targetEpisodeNumber = advanceNextEp
              ? (entry.episodeNumber ?? 0) + 1
              : entry.episodeNumber ?? undefined;
            const extractedTmdb = extractNumericTmdbId(entry.mediaId);
            navigateTo({
              kind: 'player',
              payload: {
                url: '',
                autoResolve: true,
                title: entry.title,
                mediaId: entry.mediaId,
                tmdbId: extractedTmdb,
                mediaType: entry.mediaType ?? 'MOVIE',
                posterUrl: entry.posterUrl,
                backdropUrl: entry.backdropUrl,
                seasonNumber: entry.seasonNumber ?? undefined,
                episodeNumber: targetEpisodeNumber,
                episodeTitle: advanceNextEp ? undefined : entry.episodeTitle ?? undefined,
                startPositionSec:
                  !advanceNextEp && !entry.isCompleted && entry.currentPositionMs > 5000
                    ? Math.round(entry.currentPositionMs / 1000)
                    : undefined,
                headers: {},
                candidates: [],
              },
            });
          }}
          onOpenSettings={() => navigateTo({ kind: 'settings' })}
          onOpenUniverse={() => navigateTo({ kind: 'universe' })}
          onOpenProfile={() => navigateTo({ kind: 'tab', tab: 'profile' })}
          onOpenDownloads={() => navigateTo({ kind: 'tab', tab: 'library' })}
        />
      )}
      <Suspense fallback={<div className="h-full flex items-center justify-center text-xs text-[var(--text-secondary)]">Loading...</div>}>
        {route.kind === 'tab' && route.tab === 'search' && (
          <SearchScreen
            onOpenDetails={(item) => navigateTo({ kind: 'details', item })}
            onPlayNow={(item) =>
              navigateTo({
                kind: 'player',
                payload: {
                  url: '',
                  autoResolve: true,
                  title: item.title,
                  mediaId: item.id,
                  tmdbId: extractNumericTmdbId(item.id, item.tmdbId),
                  imdbId: item.imdbId,
                  year: item.year,
                  genres: item.genres,
                  mediaType: item.mediaType,
                  posterUrl: item.posterUrl,
                  backdropUrl: item.backdropUrl,
                  seasonNumber: item.mediaType === 'TV_SERIES' ? 1 : undefined,
                  episodeNumber: item.mediaType === 'TV_SERIES' ? 1 : undefined,
                  headers: {},
                  candidates: [],
                },
              })
            }
          />
        )}
        {route.kind === 'tab' && route.tab === 'library' && (
          <VaultScreen
            onOpenDetails={(item) => navigateTo({ kind: 'details', item })}
            onPlayOffline={(dl) => {
              const epMatch = dl.episodeLabel?.match(/^S(\d+)E(\d+)$/i);
              const extractedTmdb = extractNumericTmdbId(dl.mediaId);
              navigateTo({
                kind: 'player',
                payload: {
                  url: dl.localPath,
                  title: dl.title,
                  mediaId: dl.mediaId,
                  tmdbId: extractedTmdb,
                  mediaType: epMatch ? 'TV_SERIES' : 'MOVIE',
                  seasonNumber: epMatch ? Number(epMatch[1]) : undefined,
                  episodeNumber: epMatch ? Number(epMatch[2]) : undefined,
                  posterUrl: dl.posterUrl,
                  isOffline: true,
                  headers: {},
                  candidates: [],
                },
              });
            }}
          />
        )}
        {route.kind === 'tab' && route.tab === 'profile' && (
          <ProfileScreen
            onOpenSettings={() => navigateTo({ kind: 'settings' })}
            onOpenUniverse={() => navigateTo({ kind: 'universe' })}
          />
        )}
        {route.kind === 'details' && (
          <MediaDetailsScreen
            item={route.item}
            onBack={() => goBack({ kind: 'tab', tab: 'home' })}
            onOpenDetails={(next) => navigateTo({ kind: 'details', item: next })}
            onPlay={(payload) => navigateTo({ kind: 'player', payload })}
            onOpenPlugins={() => navigateTo({ kind: 'settings', section: 'plugins' })}
          />
        )}
        {route.kind === 'settings' && (
          <SettingsRootScreen
            initialSection={route.section}
            onBack={() => goBack({ kind: 'tab', tab: 'home' })}
            onReplayWalkthrough={() => {
              navigateTo({ kind: 'tab', tab: 'home' });
              setWalkthroughOpen(true);
            }}
          />
        )}
        {route.kind === 'universe' && (
          <UniverseTrackerScreen
            onBack={() => goBack({ kind: 'tab', tab: 'profile' })}
            onOpenDetails={(item) => navigateTo({ kind: 'details', item })}
          />
        )}
        {route.kind === 'player' && (
          <PlayerScreen
            payload={route.payload}
            onOpenPlugins={() => navigateTo({ kind: 'settings', section: 'plugins' })}
            onExit={() => {
              const fallbackDetails: RouteState = {
                kind: 'details',
                item: {
                  id: route.payload.mediaId,
                  tmdbId: extractNumericTmdbId(route.payload.mediaId, route.payload.tmdbId),
                  imdbId: route.payload.imdbId,
                  title: route.payload.title,
                  overview: '',
                  mediaType: route.payload.mediaType,
                  posterUrl: route.payload.posterUrl,
                  backdropUrl: route.payload.backdropUrl,
                  year: route.payload.year,
                  genres: route.payload.genres ?? [],
                },
              };
              goBack(fallbackDetails);
            }}
          />
        )}
      </Suspense>

      <SpotlightWalkthrough open={walkthroughOpen} onDismiss={() => setWalkthroughOpen(false)} />

      <ProfilePinModal
        open={isLocked && !bootSwitcherOpen}
        profileId={activeProfileId}
        profileName={activeProfileName}
        allowCancel={false}
        onSwitchProfile={() => setBootSwitcherOpen(true)}
        onClose={() => {}}
        onVerify={(pin) => unlockWithPin(activeProfileId, pin)}
        onSuccess={() => {}}
      />

      <QuickProfileSwitcher
        open={bootSwitcherOpen}
        onClose={() => setBootSwitcherOpen(false)}
      />
    </AppShell>
  );
}
