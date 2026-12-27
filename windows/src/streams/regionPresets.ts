export type RegionGroup =
  | 'Worldwide'
  | 'India'
  | 'East & Southeast Asia'
  | 'Americas & Middle East'
  | 'Europe & Turkey';

export interface ContentRegionPresetMeta {
  id: string;
  label: string;
  regionCode: string;
  group: RegionGroup;
  isIndianRegion: boolean;
  audioLangs: string[];
  originalLang?: string;
}

export const CONTENT_REGION_PRESETS: ContentRegionPresetMeta[] = [
  { id: 'GLOBAL', label: 'Global (Worldwide)', regionCode: 'US', group: 'Worldwide', isIndianRegion: false, audioLangs: ['en'] },
  // India (7)
  { id: 'INDIA_ALL', label: 'Pan-India (All)', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['hi', 'en', 'ta', 'te', 'ml', 'kn', 'pa', 'bn', 'mr'] },
  { id: 'NORTH_INDIA_HINDI', label: 'North India (Hindi / Punjabi)', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['hi', 'pa', 'en'], originalLang: 'hi' },
  { id: 'SOUTH_INDIA_ALL', label: 'South India (All)', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['ta', 'te', 'ml', 'kn', 'hi', 'en'] },
  { id: 'SOUTH_INDIA_TELUGU', label: 'Telugu Cinema', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['te', 'hi', 'en'], originalLang: 'te' },
  { id: 'SOUTH_INDIA_TAMIL', label: 'Tamil Cinema', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['ta', 'hi', 'en'], originalLang: 'ta' },
  { id: 'SOUTH_INDIA_MALAYALAM', label: 'Malayalam Cinema', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['ml', 'hi', 'en'], originalLang: 'ml' },
  { id: 'SOUTH_INDIA_KANNADA', label: 'Kannada Cinema', regionCode: 'IN', group: 'India', isIndianRegion: true, audioLangs: ['kn', 'hi', 'en'], originalLang: 'kn' },
  // East & Southeast Asia (5)
  { id: 'KR', label: 'South Korea (K-Drama)', regionCode: 'KR', group: 'East & Southeast Asia', isIndianRegion: false, audioLangs: ['ko', 'en'], originalLang: 'ko' },
  { id: 'JP', label: 'Japan (Anime & Cinema)', regionCode: 'JP', group: 'East & Southeast Asia', isIndianRegion: false, audioLangs: ['ja', 'en'], originalLang: 'ja' },
  { id: 'CN', label: 'Chinese Cinema', regionCode: 'CN', group: 'East & Southeast Asia', isIndianRegion: false, audioLangs: ['zh', 'en'], originalLang: 'zh' },
  { id: 'TH', label: 'Thailand', regionCode: 'TH', group: 'East & Southeast Asia', isIndianRegion: false, audioLangs: ['th', 'en'], originalLang: 'th' },
  { id: 'ID', label: 'Indonesia', regionCode: 'ID', group: 'East & Southeast Asia', isIndianRegion: false, audioLangs: ['id', 'en'], originalLang: 'id' },
  // Americas & Middle East (4)
  { id: 'US', label: 'United States', regionCode: 'US', group: 'Americas & Middle East', isIndianRegion: false, audioLangs: ['en'], originalLang: 'en' },
  { id: 'MX', label: 'Latin America (Spanish)', regionCode: 'MX', group: 'Americas & Middle East', isIndianRegion: false, audioLangs: ['es', 'en'], originalLang: 'es' },
  { id: 'BR', label: 'Brazil (Portuguese)', regionCode: 'BR', group: 'Americas & Middle East', isIndianRegion: false, audioLangs: ['pt', 'en'], originalLang: 'pt' },
  { id: 'EG', label: 'Arabic & MENA', regionCode: 'EG', group: 'Americas & Middle East', isIndianRegion: false, audioLangs: ['ar', 'en'], originalLang: 'ar' },
  // Europe & Turkey (7)
  { id: 'GB', label: 'United Kingdom', regionCode: 'GB', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['en'], originalLang: 'en' },
  { id: 'ES', label: 'Spain', regionCode: 'ES', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['es', 'en'], originalLang: 'es' },
  { id: 'FR', label: 'France', regionCode: 'FR', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['fr', 'en'], originalLang: 'fr' },
  { id: 'DE', label: 'Germany', regionCode: 'DE', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['de', 'en'], originalLang: 'de' },
  { id: 'IT', label: 'Italy', regionCode: 'IT', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['it', 'en'], originalLang: 'it' },
  { id: 'SE', label: 'Nordic (Scandinavia)', regionCode: 'SE', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['sv', 'no', 'da', 'en'], originalLang: 'sv' },
  { id: 'TR', label: 'Turkey', regionCode: 'TR', group: 'Europe & Turkey', isIndianRegion: false, audioLangs: ['tr', 'en'], originalLang: 'tr' },
];

export const MAX_SELECTED_REGIONS = 4;

const ALIAS_MAP: Record<string, string> = {
  IN: 'INDIA_ALL',
  INDIA: 'INDIA_ALL',
  ALL: 'GLOBAL',
  SOUTH_INDIA: 'SOUTH_INDIA_ALL',
};

export function findRegionPreset(idOrCode: string): ContentRegionPresetMeta {
  const upper = idOrCode.trim().toUpperCase();
  const mapped = ALIAS_MAP[upper] ?? upper;
  return (
    CONTENT_REGION_PRESETS.find((p) => p.id === mapped || p.regionCode === mapped) ??
    CONTENT_REGION_PRESETS[0]
  );
}

export function inferCountryCodeFromTimezoneAndLocale(): string {
  try {
    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone ?? '';
    if (tz === 'Asia/Kolkata' || tz === 'Asia/Calcutta') return 'IN';
    if (tz === 'Asia/Tokyo') return 'JP';
    if (tz === 'Asia/Seoul') return 'KR';
    if (tz === 'Europe/London') return 'GB';
    if (tz === 'Europe/Paris') return 'FR';
    if (tz === 'Europe/Berlin') return 'DE';
    if (tz === 'Europe/Madrid') return 'ES';
    if (tz === 'Europe/Rome') return 'IT';
    if (tz === 'Europe/Istanbul') return 'TR';
    if (tz === 'America/Sao_Paulo') return 'BR';
    if (tz === 'America/Mexico_City') return 'MX';
  } catch {
    // ignore Intl fallback
  }
  const navLang = typeof navigator !== 'undefined' ? navigator.language || '' : '';
  const parts = navLang.split('-');
  if (parts.length > 1 && parts[1].length === 2) {
    return parts[1].toUpperCase();
  }
  return 'US';
}

export function defaultRegionsForLocale(): string[] {
  const cc = inferCountryCodeFromTimezoneAndLocale();
  if (cc === 'IN') return ['INDIA_ALL', 'GLOBAL'];
  const hit = CONTENT_REGION_PRESETS.find((p) => p.regionCode === cc && p.id !== 'GLOBAL');
  return hit ? [hit.id, 'GLOBAL'] : ['GLOBAL'];
}

export function parseRegionPresetList(rawList?: string[] | null, singleFallback?: string): string[] {
  const list = rawList && rawList.length > 0 ? rawList : singleFallback ? [singleFallback] : [];
  if (list.length === 0) return defaultRegionsForLocale();
  const normalized = Array.from(new Set(list.map((x) => findRegionPreset(x).id))).slice(0, MAX_SELECTED_REGIONS);
  return normalized.length > 0 ? normalized : defaultRegionsForLocale();
}

export function preferredAudioLanguages(presetIds: string[], manualPreferredLang?: string): string[] {
  const effectiveIds =
    presetIds.length === 0
      ? defaultRegionsForLocale()
      : presetIds;

  const out: string[] = [];
  const pushUnique = (code: string) => {
    const clean = code.trim().toLowerCase();
    if (clean && !out.includes(clean)) out.push(clean);
  };

  if (manualPreferredLang?.trim()) {
    pushUnique(manualPreferredLang);
  }

  for (const id of effectiveIds) {
    const preset = findRegionPreset(id);
    for (const lang of preset.audioLangs) {
      pushUnique(lang);
    }
  }
  pushUnique('en');
  return out;
}

export function isIndianRegionContext(presetIds: string[]): boolean {
  const cc = inferCountryCodeFromTimezoneAndLocale();
  if (cc === 'IN') return true;
  return presetIds.some((id) => findRegionPreset(id).isIndianRegion);
}

export function regionUsesForeignDubLang(presetIds: string[], langTag: string): boolean {
  const codes = new Set(presetIds.map((id) => findRegionPreset(id).id));
  if (langTag === 'es') return codes.has('ES') || codes.has('MX');
  if (langTag === 'fr') return codes.has('FR');
  if (langTag === 'de') return codes.has('DE');
  if (langTag === 'it') return codes.has('IT');
  if (langTag === 'pt') return codes.has('BR');
  return false;
}
