import { getCurrentWindow } from '@tauri-apps/api/window';
import eightBrandMark from '../assets/eight_brand_mark.png';
import { Minus, Square, X } from '../components/ByngeIcons';

export function safeWinAction(fn: (win: ReturnType<typeof getCurrentWindow>) => Promise<void>) {
  try {
    fn(getCurrentWindow()).catch(() => {});
  } catch {
    // Non-Tauri unit test / browser preview environment
  }
}

export function Titlebar({
  profileName,
  p2pActive,
  transparent = false,
}: {
  profileName?: string;
  p2pActive?: boolean;
  transparent?: boolean;
}) {
  return (
    <header
      className={`h-9 shrink-0 flex items-center justify-between px-4 z-40 border-b ${
        transparent
          ? 'bg-black/35 border-transparent'
          : 'bg-[var(--bg-canvas,var(--bg-app))] border-[var(--border-hairline,var(--hairline-border))]'
      }`}
    >
      <div
        data-tauri-drag-region
        className="flex-1 h-full flex items-center gap-2 text-xs font-semibold tracking-wider text-[var(--text-primary)] select-none"
      >
        <img
          src={eightBrandMark}
          alt="EIGHT"
          width={18}
          height={18}
          className="w-[18px] h-[18px] object-contain mix-blend-screen shrink-0 pointer-events-none"
          draggable={false}
        />
        <span
          className="font-extrabold tracking-[0.04em]"
          style={{ fontFamily: "var(--font-display, 'Poppins', var(--font-sans))" }}
        >
          EIGHT
        </span>
        {profileName && (
          <span className="ml-2 px-2 py-0.5 rounded-full text-[10px] font-medium bg-white/[0.08] text-[var(--text-secondary)]">
            {profileName}
          </span>
        )}
        {p2pActive && (
          <span className="px-2 py-0.5 rounded-full text-[10px] font-medium bg-[var(--semantic-ready,var(--status-success,#22C55E))]/20 text-[var(--semantic-ready,var(--status-success,#22C55E))]">
            P2P
          </span>
        )}
      </div>

      <div className="flex items-center gap-0.5 -mr-1.5">
        <button
          type="button"
          aria-label="Minimize window"
          onClick={() => safeWinAction((w) => w.minimize())}
          className="w-9 h-8 rounded-[8px] flex items-center justify-center text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-white/10 cursor-pointer transition-colors"
        >
          <Minus size={14} />
        </button>
        <button
          type="button"
          aria-label="Maximize window"
          onClick={() => safeWinAction((w) => w.toggleMaximize())}
          className="w-9 h-8 rounded-[8px] flex items-center justify-center text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-white/10 cursor-pointer transition-colors"
        >
          <Square size={11} />
        </button>
        <button
          type="button"
          aria-label="Close window"
          onClick={() => safeWinAction((w) => w.close())}
          className="w-9 h-8 rounded-[8px] flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-[var(--semantic-danger,var(--status-error,#EF4444))]/85 cursor-pointer transition-colors"
        >
          <X size={14} />
        </button>
      </div>
    </header>
  );
}
