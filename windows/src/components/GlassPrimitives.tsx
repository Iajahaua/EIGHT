import { useEffect, useState, type ButtonHTMLAttributes, type HTMLAttributes, type ReactNode } from 'react';
import type { CardScaleMode, SectionLabelStyle } from '../theme/themeTokens';
import { CARD_SCALE_FACTORS } from '../theme/themeTokens';

interface GlassSurfaceProps extends HTMLAttributes<HTMLDivElement> {
  children: ReactNode;
  radius?: 's' | 'm' | 'card' | 'l' | 'pill' | 'dialog';
}

const RADIUS_CLASS: Record<NonNullable<GlassSurfaceProps['radius']>, string> = {
  s: 'rounded-[10px]',
  m: 'rounded-[16px]',
  card: 'rounded-[20px]',
  l: 'rounded-[24px]',
  pill: 'rounded-[30px]',
  dialog: 'rounded-[28px]',
};

export function GlassSurface({
  children,
  radius = 'card',
  className = '',
  ...props
}: GlassSurfaceProps) {
  return (
    <div className={`bynge-glass ${RADIUS_CLASS[radius]} ${className}`} {...props}>
      {children}
    </div>
  );
}

export function PrimaryButton({
  children,
  className = '',
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      className={`bynge-press bynge-accent-ring inline-flex items-center justify-center gap-2 rounded-full bg-[var(--accent-primary)] text-[#05070B] font-semibold text-sm px-5 h-10 hover:brightness-105 disabled:opacity-45 cursor-pointer ${className}`}
      {...props}
    >
      {children}
    </button>
  );
}

export function SecondaryButton({
  children,
  className = '',
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      className={`bynge-glass bynge-press bynge-accent-ring inline-flex items-center justify-center gap-2 rounded-full text-[var(--text-primary)] font-medium text-sm px-5 h-10 hover:bg-white/10 disabled:opacity-45 cursor-pointer ${className}`}
      {...props}
    >
      {children}
    </button>
  );
}

export function AppSwitch({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
  label?: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex items-center w-11 h-6 rounded-full transition-colors cursor-pointer ${
        checked ? 'bg-[var(--accent-primary)]' : 'bg-white/15 border border-white/15'
      }`}
    >
      <span
        className={`inline-block w-[18px] h-[18px] rounded-full transition-transform ${
          checked ? 'translate-x-[23px] bg-[#05070B]' : 'translate-x-[3px] bg-[var(--text-primary)]'
        }`}
      />
    </button>
  );
}

export function FilterChip({
  active,
  children,
  onClick,
}: {
  active: boolean;
  children: ReactNode;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`bynge-press px-4 h-9 rounded-full text-xs font-semibold tracking-wide transition-colors cursor-pointer ${
        active
          ? 'bg-[var(--accent-primary)] text-[#05070B]'
          : 'bynge-glass text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
      }`}
    >
      {children}
    </button>
  );
}

export function SectionHeader({
  title,
  eyebrow,
  styleMode = 'accent_bar',
  rightSlot,
}: {
  title: string;
  eyebrow?: string;
  styleMode?: SectionLabelStyle;
  rightSlot?: ReactNode;
}) {
  return (
    <div className="flex items-center justify-between gap-4 mb-3">
      <div className="flex items-center gap-3 min-w-0 flex-1">
        {styleMode === 'accent_bar' && (
          <span className="w-[3px] h-5 rounded-full bg-[var(--accent-primary)] shrink-0" />
        )}
        <div className="min-w-0 flex-1">
          {styleMode === 'eyebrow' && eyebrow && (
            <div className="text-[10px] uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold mb-0.5">
              {eyebrow}
            </div>
          )}
          <div className="flex items-center gap-3">
            <h2 className="text-lg font-semibold text-[var(--text-primary)] tracking-tight truncate">
              {title}
            </h2>
            {styleMode === 'rule_line' && (
              <div className="h-px flex-1 bg-gradient-to-r from-white/15 to-transparent" />
            )}
          </div>
        </div>
      </div>
      {rightSlot}
    </div>
  );
}

export function ProgressBarThin({
  progress,
  className = '',
}: {
  progress: number;
  className?: string;
}) {
  const clamped = Math.max(0, Math.min(1, progress));
  return (
    <div className={`w-full h-1 bg-white/15 rounded-full overflow-hidden ${className}`}>
      <div
        className="h-full bg-[var(--accent-primary)] transition-all"
        style={{ width: `${Math.round(clamped * 100)}%` }}
      />
    </div>
  );
}

export function AsymmetricAmbientGlow({ colorHex }: { colorHex?: string }) {
  const color = colorHex || 'rgba(232, 237, 246, 0.14)';
  return (
    <div
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 overflow-hidden"
    >
      <div
        className="absolute -top-28 -left-24 w-[520px] h-[360px] rounded-full opacity-55"
        style={{ background: `radial-gradient(ellipse at center, ${color} 0%, transparent 70%)` }}
      />
      <div
        className="absolute top-12 right-0 w-[420px] h-[280px] rounded-full opacity-18"
        style={{ background: 'radial-gradient(ellipse at center, var(--accent-primary) 0%, transparent 72%)' }}
      />
    </div>
  );
}

export function PosterCard({
  title,
  posterUrl,
  year,
  rating,
  badge,
  progress,
  scale = 'flagship',
  onClick,
  onContextMenu,
}: {
  title: string;
  posterUrl?: string | null;
  year?: number | null;
  rating?: number | null;
  badge?: string;
  progress?: number;
  scale?: CardScaleMode;
  onClick: () => void;
  onContextMenu?: (e: React.MouseEvent) => void;
}) {
  const width = CARD_SCALE_FACTORS[scale].verticalWidthPx;
  const [imgFailed, setImgFailed] = useState(false);
  useEffect(() => {
    setImgFailed(false);
  }, [posterUrl]);
  return (
    <button
      type="button"
      onClick={onClick}
      onContextMenu={onContextMenu}
      style={{ width }}
      className="bynge-press bynge-accent-ring group shrink-0 text-left flex flex-col gap-2 cursor-pointer"
    >
      <div className="relative w-full aspect-[2/3] rounded-[16px] overflow-hidden bg-[var(--surface-mid)] border border-[var(--hairline-border)]">
        {posterUrl && !imgFailed ? (
          <img
            src={posterUrl}
            alt={title}
            loading="lazy"
            decoding="async"
            onError={() => setImgFailed(true)}
            className="w-full h-full object-cover"
          />
        ) : (
          <div className="w-full h-full flex items-center justify-center text-xs text-[var(--text-tertiary)] px-3 text-center">
            {title}
          </div>
        )}
        <div className="absolute inset-0 bg-gradient-to-t from-black/75 via-transparent to-transparent opacity-0 group-hover:opacity-100 transition-opacity duration-150" />
        {badge && (
          <span className="absolute top-2 left-2 px-2 py-0.5 rounded-full text-[10px] font-semibold bg-black/80 text-[var(--accent-primary)] border border-white/15">
            {badge}
          </span>
        )}
        {rating != null && rating > 0 && (
          <span className="absolute top-2 right-2 px-1.5 py-0.5 rounded-md text-[10px] font-bold bg-black/75 text-[#F5C518] tabular-nums">
            {rating.toFixed(1)}
          </span>
        )}
        {progress != null && progress > 0 && (
          <div className="absolute bottom-0 inset-x-0 p-2">
            <ProgressBarThin progress={progress} />
          </div>
        )}
      </div>
      <div className="px-0.5">
        <div className="text-sm font-medium text-[var(--text-primary)] truncate">{title}</div>
        {year != null && (
          <div className="text-xs text-[var(--text-secondary)] tabular-nums">{year}</div>
        )}
      </div>
    </button>
  );
}

export function BackdropCard({
  title,
  subtitle,
  backdropUrl,
  progress,
  scale = 'flagship',
  onClick,
  onContextMenu,
}: {
  title: string;
  subtitle?: string | null;
  backdropUrl?: string | null;
  progress?: number;
  scale?: CardScaleMode;
  onClick: () => void;
  onContextMenu?: (e: React.MouseEvent) => void;
}) {
  const width = CARD_SCALE_FACTORS[scale].horizontalWidthPx;
  const [imgFailed, setImgFailed] = useState(false);
  useEffect(() => {
    setImgFailed(false);
  }, [backdropUrl]);
  return (
    <button
      type="button"
      onClick={onClick}
      onContextMenu={onContextMenu}
      style={{ width }}
      className="bynge-press bynge-accent-ring group shrink-0 text-left flex flex-col gap-2 cursor-pointer"
    >
      <div className="relative w-full aspect-video rounded-[16px] overflow-hidden bg-[var(--surface-mid)] border border-[var(--hairline-border)]">
        {backdropUrl && !imgFailed ? (
          <img
            src={backdropUrl}
            alt={title}
            loading="lazy"
            decoding="async"
            onError={() => setImgFailed(true)}
            className="w-full h-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
          />
        ) : (
          <div className="w-full h-full flex items-center justify-center text-xs text-[var(--text-tertiary)]">
            {title}
          </div>
        )}
        <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-black/10 to-transparent" />
        {progress != null && (
          <div className="absolute bottom-0 inset-x-0 p-2.5">
            <ProgressBarThin progress={progress} />
          </div>
        )}
      </div>
      <div className="px-0.5">
        <div className="text-sm font-medium text-[var(--text-primary)] truncate">{title}</div>
        {subtitle && (
          <div className="text-xs text-[var(--text-secondary)] truncate">{subtitle}</div>
        )}
      </div>
    </button>
  );
}

export function ByngeModal({
  open,
  title,
  onClose,
  children,
  maxWidthClass = 'max-w-[440px]',
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
  maxWidthClass?: string;
}) {
  useEffect(() => {
    if (!open) return;
    const prevFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.stopPropagation();
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('keydown', onKeyDown);
      prevFocus?.focus?.();
    };
  }, [onClose, open]);

  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4"
      onClick={onClose}
    >
      <GlassSurface
        radius="dialog"
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className={`bynge-glass-hud w-full ${maxWidthClass} p-6 space-y-4`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between">
          <h3 className="text-lg font-semibold text-[var(--text-primary)]">{title}</h3>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="w-8 h-8 rounded-full flex items-center justify-center text-[var(--text-secondary)] hover:text-white hover:bg-white/10 cursor-pointer"
          >
            ✕
          </button>
        </div>
        {children}
      </GlassSurface>
    </div>
  );
}
