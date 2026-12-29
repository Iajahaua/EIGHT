import { Bookmark, Home, Search, User } from '../components/ByngeIcons';
import type { NavbarLayoutMode } from '../theme/themeTokens';

export type NavTab = 'home' | 'search' | 'library' | 'profile';

const TABS: Array<{ id: NavTab; label: string; Icon: typeof Home }> = [
  { id: 'home', label: 'Home', Icon: Home },
  { id: 'search', label: 'Search', Icon: Search },
  { id: 'library', label: 'Library', Icon: Bookmark },
  { id: 'profile', label: 'Profile', Icon: User },
];

export function FloatingNavbar({
  activeTab,
  onSelectTab,
  mode = 'pill',
  hidden = false,
}: {
  activeTab: NavTab;
  onSelectTab: (tab: NavTab) => void;
  mode?: NavbarLayoutMode;
  hidden?: boolean;
}) {
  if (hidden) return null;

  if (mode === 'rail') {
    return (
      <>
        <nav
          aria-label="Primary rail navigation"
          className="bynge-glass hidden md:flex flex-col items-center gap-3 w-[72px] py-4 rounded-[26px] m-3 shrink-0"
        >
          {TABS.map(({ id, label, Icon }) => {
            const isActive = activeTab === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => onSelectTab(id)}
                className={`bynge-press flex flex-col items-center justify-center gap-1 w-14 h-14 rounded-[18px] transition-colors cursor-pointer ${
                  isActive
                    ? 'bg-[var(--accent-primary)] text-[#05070B]'
                    : 'text-[var(--text-secondary)] hover:text-white hover:bg-white/8'
                }`}
              >
                <Icon size={19} />
                <span className="text-[10px] font-semibold">{label}</span>
              </button>
            );
          })}
        </nav>

        <nav
          aria-label="Floating navigation bar fallback"
          className="bynge-glass bynge-glass-hud flex md:hidden fixed bottom-5 left-1/2 -translate-x-1/2 z-30 items-center gap-1.5 px-2.5 py-1.5 rounded-[30px]"
        >
          {TABS.map(({ id, label, Icon }) => {
            const isActive = activeTab === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => onSelectTab(id)}
                className={`bynge-press flex items-center gap-2 px-4 h-10 rounded-full text-xs font-semibold transition-all cursor-pointer ${
                  isActive
                    ? 'bg-[var(--accent-primary)] text-[#05070B] shadow-md'
                    : 'text-[var(--text-secondary)] hover:text-white hover:bg-white/8'
                }`}
              >
                <Icon size={17} />
                <span>{label}</span>
              </button>
            );
          })}
        </nav>
      </>
    );
  }

  return (
    <nav
      aria-label="Floating navigation bar"
      className="bynge-glass bynge-glass-hud fixed bottom-5 left-1/2 -translate-x-1/2 z-30 flex items-center gap-1.5 px-2.5 py-1.5 rounded-[30px]"
    >
      {TABS.map(({ id, label, Icon }) => {
        const isActive = activeTab === id;
        return (
          <button
            key={id}
            type="button"
            onClick={() => onSelectTab(id)}
            className={`bynge-press flex items-center gap-2 px-4 h-10 rounded-full text-xs font-semibold transition-all cursor-pointer ${
              isActive
                ? 'bg-[var(--accent-primary)] text-[#05070B] shadow-md'
                : 'text-[var(--text-secondary)] hover:text-white hover:bg-white/8'
            }`}
          >
            <Icon size={17} />
            <span>{label}</span>
          </button>
        );
      })}
    </nav>
  );
}
