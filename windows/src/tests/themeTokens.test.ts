import {
  ACCENT_HEX,
  THEME_SURFACE_TOKENS,
  applyThemeAttributes,
  type ThemeConfig,
} from '../theme/themeTokens';

describe('EIGHT Obsidian & Glass theme tokens (1:1 Android parity)', () => {
  it('matches exact EIGHT Monochrome Blade hex palette for accents and obsidian/amoled surfaces', () => {
    expect(ACCENT_HEX.silver).toBe('#F4F6FA');
    expect(ACCENT_HEX.gold).toBe('#E0B451');
    expect(ACCENT_HEX.cyan).toBe('#38D9FF');

    expect(THEME_SURFACE_TOKENS.obsidian.background).toBe('#07080C');
    expect(THEME_SURFACE_TOKENS.obsidian.surfaceLow).toBe('#0E1117');
    expect(THEME_SURFACE_TOKENS.obsidian.surfaceMid).toBe('#161A24');
    expect(THEME_SURFACE_TOKENS.obsidian.surfaceHigh).toBe('#1F2432');

    expect(THEME_SURFACE_TOKENS.amoled.background).toBe('#000000');
    expect(THEME_SURFACE_TOKENS.amoled.surfaceHigh).toBe('#1A1D26');
  });

  it('applies dataset attributes and CSS accent variable onto document root', () => {
    const config: ThemeConfig = {
      accent: 'gold',
      glassStyle: 'frosted',
      amoledMode: false,
      reduceMotion: true,
      cardScaleMode: 'balanced',
      top10Style: 'cinema_outline',
      sectionLabelStyle: 'eyebrow',
      navbarMode: 'rail',
    };

    applyThemeAttributes(config);

    const root = document.documentElement;
    expect(root.dataset.accent).toBe('gold');
    expect(root.dataset.glass).toBe('frosted');
    expect(root.dataset.amoled).toBe('false');
    expect(root.dataset.reduceMotion).toBe('true');
    expect(root.style.getPropertyValue('--accent-primary')).toBe('#E0B451');
  });
});
