export type ByngeAccent = 'silver' | 'gold' | 'cyan';
export type GlassStyle = 'frosted' | 'liquid';
export type CardScaleMode = 'flagship' | 'balanced' | 'compact';
export type Top10Style = 'poster_tinted' | 'cinema_outline';
export type SectionLabelStyle = 'accent_bar' | 'eyebrow' | 'rule_line';
export type NavbarLayoutMode = 'pill' | 'rail';

export interface ThemeConfig {
  accent: ByngeAccent;
  glassStyle: GlassStyle;
  amoledMode: boolean;
  reduceMotion: boolean;
  cardScaleMode: CardScaleMode;
  top10Style: Top10Style;
  sectionLabelStyle: SectionLabelStyle;
  navbarMode: NavbarLayoutMode;
}

export const DEFAULT_THEME_CONFIG: ThemeConfig = {
  accent: 'silver',
  glassStyle: 'liquid',
  amoledMode: false,
  reduceMotion: false,
  cardScaleMode: 'flagship',
  top10Style: 'poster_tinted',
  sectionLabelStyle: 'accent_bar',
  navbarMode: 'pill',
};

export const ACCENT_HEX: Record<ByngeAccent, string> = {
  silver: '#F4F6FA',
  gold: '#E0B451',
  cyan: '#38D9FF',
};

export const ACCENT_META: Record<ByngeAccent, { label: string; subtitle: string; hex: string }> = {
  silver: {
    label: 'Optical White',
    subtitle: 'EIGHT obsidian monochrome signature',
    hex: '#F4F6FA',
  },
  gold: {
    label: 'Cinema Gold',
    subtitle: 'Warm theater brass & editorial highlights',
    hex: '#E0B451',
  },
  cyan: {
    label: 'Optical Cyan',
    subtitle: 'Cool refracted electric accent',
    hex: '#38D9FF',
  },
};

export const THEME_SURFACE_TOKENS = {
  obsidian: {
    background: '#07080C',
    surfaceLow: '#0E1117',
    surfaceMid: '#161A24',
    surfaceHigh: '#1F2432',
  },
  amoled: {
    background: '#000000',
    surfaceLow: '#0A0B0E',
    surfaceMid: '#12141A',
    surfaceHigh: '#1A1D26',
  },
} as const;

export const CARD_SCALE_FACTORS: Record<
  CardScaleMode,
  { verticalWidthPx: number; horizontalWidthPx: number; label: string }
> = {
  flagship: { verticalWidthPx: 176, horizontalWidthPx: 296, label: 'Large (Default)' },
  balanced: { verticalWidthPx: 152, horizontalWidthPx: 256, label: 'Balanced' },
  compact: { verticalWidthPx: 128, horizontalWidthPx: 224, label: 'Compact (Original)' },
};

export function applyThemeAttributes(config: ThemeConfig): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  root.dataset.accent = config.accent;
  root.dataset.glass = config.glassStyle;
  root.dataset.amoled = String(config.amoledMode);
  root.dataset.reduceMotion = String(config.reduceMotion);
  root.dataset.cardScale = config.cardScaleMode;
  root.dataset.top10Style = config.top10Style;
  root.dataset.sectionLabel = config.sectionLabelStyle;
  root.dataset.navbarMode = config.navbarMode;
  root.style.setProperty('--accent-primary', ACCENT_HEX[config.accent]);
}
