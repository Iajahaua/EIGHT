import { useEffect, useRef, useState } from 'react';
import eightBrandMark from '../assets/eight_brand_mark.png';
import {
  LockClosedIcon,
  Minus,
  RefreshCw,
  Search,
  Settings,
  Sparkles,
  Square,
  User,
  X,
} from './ByngeIcons';
import { safeWinAction } from '../navigation/Titlebar';

export type TopNavSection = 'home' | 'movies' | 'series' | 'anime' | 'library';

const NAV_ITEMS: Array<{ id: TopNavSection; label: string; shortcut: string }> = [
  { id: 'home', label: 'Home', shortcut: 'Ctrl+1' },
  { id: 'movies', label: 'Movies', shortcut: 'Ctrl+2' },
  { id: 'series', label: 'Series', shortcut: 'Ctrl+3' },
  { id: 'anime', label: 'Anime', shortcut: 'Ctrl+4' },
  { id: 'library', label: 'Library', shortcut: 'Ctrl+5' },
];

export interface TopNavBarProps {
  activeSection: TopNavSection | null;
  onSelectSection: (section: TopNavSection) => void;
  onOpenSearch: () => void;
  searchActive?: boolean;
  profileActive?: boolean;
  scrolled?: boolean;
  overlayHero?: boolean;
  profileName?: string;
  profileAvatarUrl?: string | null;
  profileType?: string;
  profileHasPin?: boolean;
  p2pActive?: boolean;
  onOpenProfileSwitcher?: () => void;
  onOpenProfile?: () => void;
  onOpenUniverse?: () => void;
  onOpenSettings?: () => void;
  onLockProfile?: () => void;
}

export function TopNavBar({
  activeSection,
  onSelectSection,
  onOpenSearch,
  searchActive = false,
  profileActive = false,
  scrolled = false,
  overlayHero = false,
  profileName = 'Master',
  profileAvatarUrl,
  profileType,
  profileHasPin = false,
  p2pActive = false,
  onOpenProfileSwitcher,
  onOpenProfile,
  onOpenUniverse,
  onOpenSettings,
  onLockProfile,
}: TopNavBarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const [avatarFailed, setAvatarFailed] = useState(false);
  const menuContainerRef = useRef<HTMLDivElement>(null);
  const avatarButtonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    setAvatarFailed(false);
  }, [profileAvatarUrl]);

  useEffect(() => {
    if (!menuOpen) return;
    const onMouseDown = (e: MouseEvent) => {
      if (
        menuContainerRef.current &&
        e.target instanceof Node &&
        !menuContainerRef.current.contains(e.target)
      ) {
        setMenuOpen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.stopPropagation();
        setMenuOpen(false);
        avatarButtonRef.current?.focus();
      }
    };
    document.addEventListener('mousedown', onMouseDown);
    window.addEventListener('keydown', onKeyDown, true);
    return () => {
      document.removeEventListener('mousedown', onMouseDown);
      window.removeEventListener('keydown', onKeyDown, true);
    };
  }, [menuOpen]);

  const showImage = Boolean(profileAvatarUrl) && !avatarFailed;
  const initial = (profileName.trim()[0] ?? 'M').toUpperCase();

  const runMenuAction = (fn?: () => void) => {
    setMenuOpen(false);
    fn?.();
  };

  return (
    <header
      data-testid="top-nav-bar"
      data-scrolled={scrolled ? 'true' : 'false'}
      className="absolute top-0 inset-x-0 z-40 h-[52px] shrink-0 flex items-center px-4 sm:px-5 border-b transition-[background-color,border-color,backdrop-filter] duration-200"
      style={{
        background: scrolled
          ? 'color-mix(in srgb, var(--bg-canvas, var(--bg-app, #07080C)) 82%, transparent)'
          : overlayHero
            ? 'linear-gradient(to bottom, rgba(7, 8, 12, 0.72) 0%, rgba(7, 8, 12, 0.24) 68%, transparent 100%)'
            : 'transparent',
        borderBottomColor: scrolled
          ? 'var(--border-hairline, var(--hairline-border, rgba(255, 255, 255, 0.08)))'
          : 'transparent',
        backdropFilter: scrolled ? 'blur(18px)' : 'none',
        WebkitBackdropFilter: scrolled ? 'blur(18px)' : 'none',
      }}
    >
      {/* Left cluster: Brand mark + wordmark + horizontal navigation links */}
      <div className="flex items-center gap-6 lg:gap-8 shrink-0">
        <button
          type="button"
          aria-label="EIGHT Home"
          onClick={() => onSelectSection('home')}
          className="h-9 inline-flex items-center gap-2.5 shrink-0 cursor-pointer rounded-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))]"
        >
          <img
            src={eightBrandMark}
            alt="EIGHT"
            width={22}
            height={22}
            className="w-[22px] h-[22px] object-contain mix-blend-screen shrink-0 select-none"
            draggable={false}
          />
          <span
            className="text-[15px] font-extrabold tracking-[0.04em] leading-none text-[var(--text-primary)] select-none"
            style={{ fontFamily: "var(--font-display, 'Poppins', var(--font-sans))" }}
          >
            EIGHT
          </span>
        </button>

        <nav aria-label="Primary navigation" className="flex items-center gap-4 lg:gap-6">
          {NAV_ITEMS.map(({ id, label, shortcut }) => {
            const isActive = activeSection === id;
            return (
              <button
                key={id}
                type="button"
                title={`${label} (${shortcut})`}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => onSelectSection(id)}
                className={`relative h-9 px-0.5 inline-flex items-center text-[13.5px] leading-none whitespace-nowrap shrink-0 cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))] focus-visible:rounded-sm ${
                  isActive
                    ? 'text-[var(--text-primary)] font-semibold'
                    : 'text-[var(--text-secondary)] font-medium hover:text-[var(--text-primary)]'
                }`}
              >
                {label}
                {isActive && (
                  <span
                    aria-hidden="true"
                    data-testid={`nav-underline-${id}`}
                    className="absolute left-0 right-0 bottom-0 h-[2px] rounded-full bg-[var(--accent-primary)]"
                  />
                )}
              </button>
            );
          })}
        </nav>
      </div>

      {/* Flexible frameless drag region */}
      <div data-tauri-drag-region className="flex-1 h-full min-w-[16px]" />

      {/* Right cluster: Search pill + Avatar menu + Window controls (NO Notification Bell) */}
      <div className="flex items-center gap-2.5 shrink-0">
        <button
          type="button"
          aria-label="Search"
          onClick={onOpenSearch}
          className={`h-8 min-w-[168px] lg:min-w-[216px] px-3.5 rounded-full inline-flex items-center justify-between gap-3 cursor-pointer border transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))] ${
            searchActive
              ? 'bg-white/[0.10] border-[var(--border-focus,rgba(244,246,250,0.45))] text-[var(--text-primary)]'
              : 'bg-white/[0.05] hover:bg-white/[0.09] border-[var(--border-hairline,var(--hairline-border,rgba(255,255,255,0.08)))] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
          }`}
        >
          <span className="inline-flex items-center gap-2">
            <Search size={14} className="shrink-0 opacity-85" />
            <span className="text-[12.5px] font-medium leading-none">Search</span>
          </span>
          <kbd
            className="text-[11px] font-medium leading-none tracking-wide text-[var(--text-muted,var(--text-tertiary))] tabular-nums"
            style={{ fontFamily: "var(--font-mono, var(--font-tech, var(--font-sans)))" }}
          >
            Ctrl+K
          </kbd>
        </button>

        <div ref={menuContainerRef} className="relative flex items-center">
          <button
            ref={avatarButtonRef}
            type="button"
            aria-label="Open profile menu"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
            onClick={() => setMenuOpen((prev) => !prev)}
            className={`relative w-8 h-8 rounded-full flex items-center justify-center cursor-pointer transition-all focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))] ${
              profileActive || menuOpen
                ? 'ring-2 ring-[var(--border-focus,rgba(244,246,250,0.45))]'
                : 'ring-1 ring-[var(--border-hairline,rgba(255,255,255,0.16))] hover:ring-[var(--border-focus,rgba(244,246,250,0.45))]'
            }`}
          >
            <span className="w-full h-full rounded-full overflow-hidden bg-[var(--bg-surface-2,#161A24)] flex items-center justify-center">
              {showImage ? (
                <img
                  src={profileAvatarUrl ?? ''}
                  alt={profileName}
                  className="w-full h-full object-cover"
                  onError={() => setAvatarFailed(true)}
                />
              ) : (
                <span className="text-xs font-bold text-[var(--text-primary)]">{initial}</span>
              )}
            </span>
            {p2pActive && (
              <span
                title="P2P Active"
                aria-label="P2P Active"
                className="absolute -bottom-0.5 -right-0.5 w-2.5 h-2.5 rounded-full bg-[var(--semantic-ready,var(--status-success,#22C55E))] ring-2 ring-[var(--bg-canvas,var(--bg-app,#07080C))]"
              />
            )}
          </button>

          {menuOpen && (
            <div
              role="menu"
              aria-label="Profile menu"
              className="absolute right-0 top-[calc(100%+10px)] w-56 rounded-[16px] p-1.5 z-50 border border-[var(--border-hairline,var(--hairline-border,rgba(255,255,255,0.08)))] shadow-[0_16px_40px_rgba(0,0,0,0.6)]"
              style={{
                backgroundColor: 'color-mix(in srgb, var(--bg-surface-1, #0E1117) 94%, transparent)',
                backdropFilter: 'blur(18px)',
                WebkitBackdropFilter: 'blur(18px)',
              }}
            >
              <div className="px-3 py-2 flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-full overflow-hidden bg-[var(--bg-surface-2,#161A24)] border border-[var(--border-hairline,rgba(255,255,255,0.1))] flex items-center justify-center shrink-0">
                  {showImage ? (
                    <img src={profileAvatarUrl ?? ''} alt="" className="w-full h-full object-cover" />
                  ) : (
                    <span className="text-xs font-bold text-[var(--text-primary)]">{initial}</span>
                  )}
                </div>
                <div className="min-w-0">
                  <div className="text-[13px] font-semibold text-[var(--text-primary)] truncate">
                    {profileName}
                  </div>
                  <div className="text-[11px] text-[var(--text-secondary)] truncate">
                    {profileType === 'KIDS' ? 'Kids Safe Mode' : profileType === 'ADMIN' ? 'Admin' : 'Profile'}
                  </div>
                </div>
              </div>

              <div className="my-1 h-px bg-[var(--border-hairline,var(--hairline-border,rgba(255,255,255,0.08)))]" />

              {onOpenProfileSwitcher && (
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => runMenuAction(onOpenProfileSwitcher)}
                  className="w-full h-9 px-3 rounded-[10px] flex items-center gap-2.5 text-[13px] font-medium text-[var(--text-primary)] hover:bg-white/[0.08] cursor-pointer transition-colors"
                >
                  <RefreshCw size={14} className="text-[var(--text-secondary)] shrink-0" />
                  <span>Switch Profile</span>
                </button>
              )}

              {onOpenProfile && (
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => runMenuAction(onOpenProfile)}
                  className="w-full h-9 px-3 rounded-[10px] flex items-center gap-2.5 text-[13px] font-medium text-[var(--text-primary)] hover:bg-white/[0.08] cursor-pointer transition-colors"
                >
                  <User size={14} className="text-[var(--text-secondary)] shrink-0" />
                  <span>Profile</span>
                </button>
              )}

              {onOpenUniverse && (
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => runMenuAction(onOpenUniverse)}
                  className="w-full h-9 px-3 rounded-[10px] flex items-center gap-2.5 text-[13px] font-medium text-[var(--text-primary)] hover:bg-white/[0.08] cursor-pointer transition-colors"
                >
                  <Sparkles size={14} className="text-[var(--text-secondary)] shrink-0" />
                  <span>Universe Tracker</span>
                </button>
              )}

              {onOpenSettings && (
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => runMenuAction(onOpenSettings)}
                  className="w-full h-9 px-3 rounded-[10px] flex items-center gap-2.5 text-[13px] font-medium text-[var(--text-primary)] hover:bg-white/[0.08] cursor-pointer transition-colors"
                >
                  <Settings size={14} className="text-[var(--text-secondary)] shrink-0" />
                  <span>Settings</span>
                </button>
              )}

              {profileHasPin && onLockProfile && (
                <>
                  <div className="my-1 h-px bg-[var(--border-hairline,var(--hairline-border,rgba(255,255,255,0.08)))]" />
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => runMenuAction(onLockProfile)}
                    className="w-full h-9 px-3 rounded-[10px] flex items-center gap-2.5 text-[13px] font-medium text-[var(--text-primary)] hover:bg-white/[0.08] cursor-pointer transition-colors"
                  >
                    <LockClosedIcon size={14} className="text-[var(--text-secondary)] shrink-0" />
                    <span>Lock Profile</span>
                  </button>
                </>
              )}
            </div>
          )}
        </div>

        <span
          aria-hidden="true"
          className="w-px h-4 bg-[var(--border-hairline,var(--hairline-border,rgba(255,255,255,0.08)))] mx-0.5"
        />

        <div className="flex items-center gap-0.5 -mr-1.5">
          <button
            type="button"
            aria-label="Minimize window"
            onClick={() => safeWinAction((w) => w.minimize())}
            className="w-9 h-9 rounded-[8px] flex items-center justify-center text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-white/10 cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))]"
          >
            <Minus size={14} />
          </button>
          <button
            type="button"
            aria-label="Maximize window"
            onClick={() => safeWinAction((w) => w.toggleMaximize())}
            className="w-9 h-9 rounded-[8px] flex items-center justify-center text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-white/10 cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))]"
          >
            <Square size={11} />
          </button>
          <button
            type="button"
            aria-label="Close window"
            onClick={() => safeWinAction((w) => w.close())}
            className="w-9 h-9 rounded-[8px] flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-[var(--semantic-danger,var(--status-error,#EF4444))]/85 cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--border-focus,rgba(244,246,250,0.45))]"
          >
            <X size={14} />
          </button>
        </div>
      </div>
    </header>
  );
}
