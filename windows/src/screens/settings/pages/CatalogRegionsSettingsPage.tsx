import {
  CONTENT_REGION_PRESETS,
  MAX_SELECTED_REGIONS,
  findRegionPreset,
  parseRegionPresetList,
  type RegionGroup,
} from '../../../streams/regionPresets';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { FilterChip, GlassSurface } from '../../../components/GlassPrimitives';

const GROUPS: RegionGroup[] = [
  'Worldwide',
  'India',
  'East & Southeast Asia',
  'Americas & Middle East',
  'Europe & Turkey',
];

const AUDIO_LANGS: Array<{ code: string; label: string }> = [
  { code: '', label: 'Auto (Match Region)' },
  { code: 'hi', label: 'Hindi' },
  { code: 'en', label: 'English' },
  { code: 'ta', label: 'Tamil' },
  { code: 'te', label: 'Telugu' },
  { code: 'ml', label: 'Malayalam' },
  { code: 'kn', label: 'Kannada' },
  { code: 'ja', label: 'Japanese' },
  { code: 'ko', label: 'Korean' },
  { code: 'es', label: 'Spanish' },
];

export function CatalogRegionsSettingsPage() {
  const {
    contentRegionPresets,
    contentRegionPreset,
    preferredAudioLanguage,
    updatePref,
  } = usePreferencesStore();

  const selectedList = parseRegionPresetList(contentRegionPresets, contentRegionPreset);

  const toggleRegion = (id: string) => {
    let next: string[];
    if (selectedList.includes(id)) {
      if (selectedList.length === 1) return;
      next = selectedList.filter((x) => x !== id);
    } else if (id === 'GLOBAL') {
      next = ['GLOBAL'];
    } else {
      const filtered = selectedList.filter((x) => x !== 'GLOBAL');
      next = [...filtered, id].slice(-MAX_SELECTED_REGIONS);
    }
    updatePref('contentRegionPreset', next[0]);
    updatePref('contentRegionPresets', next);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-bold text-white">Catalogs & Regions</h2>
          <p className="text-xs text-[var(--text-secondary)] mt-1">
            Blend up to {MAX_SELECTED_REGIONS} regions (selected:{' '}
            <strong className="text-[var(--accent-primary)]">
              {selectedList.map((id) => findRegionPreset(id).label).join(', ')}
            </strong>
            )
          </p>
        </div>
      </div>

      {GROUPS.map((group) => {
        const items = CONTENT_REGION_PRESETS.filter((r) => r.group === group);
        return (
          <GlassSurface key={group} radius="card" className="p-5 space-y-3">
            <div className="text-xs uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              {group}
            </div>
            <div className="flex flex-wrap gap-2">
              {items.map((r) => (
                <FilterChip
                  key={r.id}
                  active={selectedList.includes(r.id)}
                  onClick={() => toggleRegion(r.id)}
                >
                  {r.label}
                </FilterChip>
              ))}
            </div>
          </GlassSurface>
        );
      })}

      <GlassSurface radius="card" className="p-5 space-y-3">
        <div className="text-xs uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
          Preferred Auto-Play Audio Track
        </div>
        <div className="flex flex-wrap gap-2">
          {AUDIO_LANGS.map((l) => (
            <FilterChip
              key={l.code || 'auto'}
              active={preferredAudioLanguage === l.code}
              onClick={() => updatePref('preferredAudioLanguage', l.code)}
            >
              {l.label}
            </FilterChip>
          ))}
        </div>
      </GlassSurface>
    </div>
  );
}
