import { usePreferencesStore } from '../../../state/usePreferencesStore';
import {
  ACCENT_META,
  type ByngeAccent,
  type CardScaleMode,
  type GlassStyle,
  type NavbarLayoutMode,
  type SectionLabelStyle,
  type Top10Style,
} from '../../../theme/themeTokens';
import { AppSwitch, FilterChip, GlassSurface } from '../../../components/GlassPrimitives';

export function AppearanceSettingsPage({
  onOpenRegions,
}: {
  onOpenRegions?: () => void;
} = {}) {
  const {
    accent,
    glassStyle,
    amoledMode,
    reduceMotion,
    cardScaleMode,
    top10Style,
    sectionLabelStyle,
    navbarMode,
    setAccent,
    setGlassStyle,
    setAmoledMode,
    setReduceMotion,
    setCardScaleMode,
    setTop10Style,
    setSectionLabelStyle,
    setNavbarMode,
  } = usePreferencesStore();

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Appearance</h2>

      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
          Accent Signature
        </div>
        <div className="grid grid-cols-3 gap-3">
          {(['silver', 'gold', 'cyan'] as ByngeAccent[]).map((key) => (
            <button
              key={key}
              type="button"
              onClick={() => setAccent(key)}
              className={`p-3.5 rounded-[16px] border text-left cursor-pointer ${
                accent === key ? 'border-[var(--accent-primary)] bg-white/10' : 'border-white/10 bg-white/[0.03]'
              }`}
            >
              <span className="block w-5 h-5 rounded-full mb-2" style={{ backgroundColor: ACCENT_META[key].hex }} />
              <div className="text-xs font-semibold text-white">{ACCENT_META[key].label}</div>
            </button>
          ))}
        </div>
      </GlassSurface>

      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <div className="text-sm font-semibold text-white">True OLED Black Mode</div>
            <div className="text-xs text-[var(--text-secondary)]">Pure #000000 backdrop canvas</div>
          </div>
          <AppSwitch checked={amoledMode} onChange={setAmoledMode} label="True OLED Black Mode" />
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Reduce Motion</div>
            <div className="text-xs text-[var(--text-secondary)]">Minimize transitions and animations</div>
          </div>
          <AppSwitch checked={reduceMotion} onChange={setReduceMotion} label="Reduce Motion" />
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Glass Material</div>
          <div className="flex gap-2">
            {(['liquid', 'frosted'] as GlassStyle[]).map((g) => (
              <FilterChip key={g} active={glassStyle === g} onClick={() => setGlassStyle(g)}>
                {g === 'liquid' ? 'Liquid Glass' : 'Frosted Glass'}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Desktop Navigation Mode</div>
          <div className="flex gap-2">
            {(['pill', 'rail'] as NavbarLayoutMode[]).map((m) => (
              <FilterChip key={m} active={navbarMode === m} onClick={() => setNavbarMode(m)}>
                {m === 'pill' ? 'Unified Top Bar' : 'Docked Left Rail'}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Poster Card Scale</div>
          <div className="flex gap-2">
            {(['flagship', 'balanced', 'compact'] as CardScaleMode[]).map((s) => (
              <FilterChip key={s} active={cardScaleMode === s} onClick={() => setCardScaleMode(s)}>
                {s.charAt(0).toUpperCase() + s.slice(1)}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Top 10 Numeral Style</div>
          <div className="flex gap-2">
            {(['poster_tinted', 'cinema_outline'] as Top10Style[]).map((t) => (
              <FilterChip key={t} active={top10Style === t} onClick={() => setTop10Style(t)}>
                {t === 'poster_tinted' ? 'Poster-Tinted' : 'Cinema Outline'}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Section Header Style</div>
          <div className="flex gap-2">
            {(['accent_bar', 'eyebrow', 'rule_line'] as SectionLabelStyle[]).map((l) => (
              <FilterChip key={l} active={sectionLabelStyle === l} onClick={() => setSectionLabelStyle(l)}>
                {l.split('_').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ')}
              </FilterChip>
            ))}
          </div>
        </div>
      </GlassSurface>

      {onOpenRegions && (
        <GlassSurface radius="card" className="p-5 flex items-center justify-between gap-4">
          <div>
            <div className="text-sm font-semibold text-white">Content Regions & Languages</div>
            <div className="text-xs text-[var(--text-secondary)]">
              24 regional presets including India (Hindi/Telugu/Tamil/Malayalam/Kannada), K-Drama, Anime & Global
            </div>
          </div>
          <button
            type="button"
            onClick={onOpenRegions}
            className="bynge-glass px-4 h-9 rounded-full text-xs font-semibold text-[var(--accent-primary)] hover:bg-white/10 cursor-pointer shrink-0"
          >
            Configure
          </button>
        </GlassSurface>
      )}
    </div>
  );
}
