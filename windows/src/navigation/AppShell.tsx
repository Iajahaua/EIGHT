import { useEffect, useRef, useState, type ReactNode } from 'react';
import { Titlebar } from './Titlebar';
import type { NavTab } from './FloatingNavbar';
import { TopNavBar, type TopNavSection } from '../components/TopNavBar';
import type { NavbarLayoutMode } from '../theme/themeTokens';

function isEditableElement(el: EventTarget | Element | null): boolean {
  if (!(el instanceof HTMLElement)) return false;
  const tag = el.tagName;
  if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
  if (el.isContentEditable) return true;
  return el.getAttribute('contenteditable') === 'true';
}

export function AppShell({
  activeTab,
  onNavigateTab,
  activeTopSection,
  onNavigateSection,
  hideNavbar = false,
  overlayHero = false,
  isPlayerActive = false,
  isFullscreen = false,
  isLocked = false,
  profileName,
  profileAvatarUrl,
  profileType,
  profileHasPin = false,
  p2pActive,
  onOpenProfileSwitcher,
  onOpenSettings,
  onOpenUniverse,
  onLockProfile,
  onNavigateBack,
  children,
}: {
  activeTab: NavTab;
  onNavigateTab: (tab: NavTab) => void;
  activeTopSection?: TopNavSection | null;
  onNavigateSection?: (section: TopNavSection) => void;
  navbarMode?: NavbarLayoutMode;
  hideNavbar?: boolean;
  overlayHero?: boolean;
  isPlayerActive?: boolean;
  isFullscreen?: boolean;
  isLocked?: boolean;
  profileName?: string;
  profileAvatarUrl?: string | null;
  profileType?: string;
  profileHasPin?: boolean;
  p2pActive?: boolean;
  onOpenProfileSwitcher?: () => void;
  onOpenSettings?: () => void;
  onOpenUniverse?: () => void;
  onLockProfile?: () => void;
  onNavigateBack?: () => void;
  children: ReactNode;
}) {
  const mainRef = useRef<HTMLElement>(null);
  const [scrolled, setScrolled] = useState(false);

  const showTopNav = !hideNavbar && !isPlayerActive;
  const showCompactTitlebar = !(isPlayerActive && isFullscreen) && !showTopNav;

  const resolvedSection: TopNavSection | null =
    activeTopSection !== undefined
      ? activeTopSection
      : activeTab === 'library'
        ? 'library'
        : activeTab === 'home'
          ? 'home'
          : null;

  useEffect(() => {
    document.documentElement.dataset.playerActive = String(isPlayerActive);
    return () => {
      document.documentElement.dataset.playerActive = 'false';
    };
  }, [isPlayerActive]);

  useEffect(() => {
    setScrolled(false);
  }, [activeTab, activeTopSection, isPlayerActive, hideNavbar]);

  useEffect(() => {
    const mainEl = mainRef.current;
    if (!mainEl || !showTopNav) return;

    const handleScrollCapture = (e: Event) => {
      const target = e.target;
      if (!(target instanceof HTMLElement) || !mainEl.contains(target)) return;
      // Ignore horizontal carousels and tiny inner scrollable popovers
      if (target.scrollHeight <= target.clientHeight || target.clientHeight < 180) return;
      setScrolled(target.scrollTop > 12);
    };

    const handleWindowScroll = () => {
      setScrolled(window.scrollY > 12);
    };

    mainEl.addEventListener('scroll', handleScrollCapture, { capture: true, passive: true });
    window.addEventListener('scroll', handleWindowScroll, { passive: true });
    return () => {
      mainEl.removeEventListener('scroll', handleScrollCapture, { capture: true });
      window.removeEventListener('scroll', handleWindowScroll);
    };
  }, [showTopNav]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (isPlayerActive || isLocked || hideNavbar) return;

      if (e.ctrlKey && !e.altKey && !e.metaKey && e.key >= '1' && e.key <= '5') {
        e.preventDefault();
        const sections: TopNavSection[] = ['home', 'movies', 'series', 'anime', 'library'];
        const target = sections[Number(e.key) - 1];
        if (onNavigateSection) {
          onNavigateSection(target);
        } else {
          onNavigateTab(target === 'library' ? 'library' : 'home');
        }
      } else if (e.ctrlKey && !e.altKey && !e.metaKey && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        onNavigateTab('search');
      } else if (
        e.key === '/' &&
        !e.ctrlKey &&
        !e.altKey &&
        !e.metaKey &&
        !isEditableElement(e.target) &&
        !isEditableElement(document.activeElement)
      ) {
        e.preventDefault();
        onNavigateTab('search');
      } else if (e.altKey && e.key === 'ArrowLeft' && onNavigateBack) {
        e.preventDefault();
        onNavigateBack();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [hideNavbar, isLocked, isPlayerActive, onNavigateBack, onNavigateSection, onNavigateTab]);

  const handleSelectSection = (section: TopNavSection) => {
    if (onNavigateSection) {
      onNavigateSection(section);
    } else {
      onNavigateTab(section === 'library' ? 'library' : 'home');
    }
  };

  return (
    <div
      className={`relative flex flex-col w-screen h-screen overflow-hidden ${
        isPlayerActive ? 'bg-transparent' : 'bg-[var(--bg-canvas,var(--bg-app))]'
      }`}
    >
      {showCompactTitlebar && (
        <Titlebar
          profileName={profileName}
          p2pActive={p2pActive}
          transparent={isPlayerActive}
        />
      )}

      {showTopNav && (
        <TopNavBar
          activeSection={resolvedSection}
          onSelectSection={handleSelectSection}
          onOpenSearch={() => onNavigateTab('search')}
          searchActive={activeTab === 'search'}
          profileActive={activeTab === 'profile'}
          scrolled={scrolled}
          overlayHero={overlayHero}
          profileName={profileName}
          profileAvatarUrl={profileAvatarUrl}
          profileType={profileType}
          profileHasPin={profileHasPin}
          p2pActive={p2pActive}
          onOpenProfileSwitcher={onOpenProfileSwitcher}
          onOpenProfile={() => onNavigateTab('profile')}
          onOpenUniverse={onOpenUniverse}
          onOpenSettings={onOpenSettings}
          onLockProfile={onLockProfile}
        />
      )}

      <main
        ref={mainRef}
        className={`relative flex-1 min-w-0 min-h-0 overflow-hidden ${
          showTopNav && !overlayHero ? 'pt-[52px]' : ''
        }`}
      >
        {children}
      </main>
    </div>
  );
}
