import { useProfileStore } from '../state/useProfileStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { findRegionPreset, parseRegionPresetList } from '../streams/regionPresets';
import eightBrandMark from '../assets/eight_brand_mark.png';
import { Globe, Settings, Sparkles } from './ByngeIcons';

export function resolveProfileAvatarUrl(avatarId?: string | null): string | null {
  const raw = (avatarId ?? 'default1').trim();
  const id = raw.startsWith('custom:') ? raw.slice(7) : raw;
  if (id.startsWith('data:') || id.startsWith('http') || id.startsWith('file://') || id.startsWith('asset://')) {
    return id;
  }
  if (/^default[1-8]$/.test(id)) {
    return `./avatars/${id}.webp`;
  }
  return './avatars/default1.webp';
}

export function TopHeaderBar({
  hasUpdate = false,
  onOpenSettings,
  onOpenUniverse,
  onOpenProfile,
  onOpenUpdate,
}: {
  hasUpdate?: boolean;
  onOpenSettings: () => void;
  onOpenUniverse?: () => void;
  onOpenProfile?: () => void;
  onOpenUpdate?: () => void;
}) {
  const { profiles, activeProfileId } = useProfileStore();
  const { contentRegionPresets, contentRegionPreset } = usePreferencesStore();
  const activeProfile = profiles.find((p) => p.id === activeProfileId) ?? profiles[0];
  const presets = parseRegionPresetList(contentRegionPresets, contentRegionPreset);
  const regionMeta = findRegionPreset(presets[0] ?? 'GLOBAL');
  const avatarSrc = resolveProfileAvatarUrl(activeProfile?.avatarId);

  return (
    <header className="flex items-center justify-between gap-4 mb-5">
      <div className="flex items-center gap-3 min-w-0">
        <img src={eightBrandMark} alt="EIGHT" className="w-7 h-7 object-contain shrink-0" draggable={false} />
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <span
              className="text-base font-bold tracking-[0.06em] text-[#F4F6FA]"
              style={{ fontFamily: 'var(--font-display)' }}
            >
              EIGHT
            </span>
            <span className="text-[10px] uppercase tracking-[0.18em] text-[var(--text-secondary)] font-semibold">
              Discover
            </span>
            <span className="hidden sm:inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-white/[0.06] border border-white/10 text-[10px] font-medium text-[var(--text-secondary)]">
              <Globe size={10} className="text-[var(--accent-primary)]" />
              {regionMeta.label}
              {presets.length > 1 ? ` +${presets.length - 1}` : ''}
            </span>
          </div>
          {activeProfile && (
            <div className="text-[11px] text-[var(--text-secondary)] truncate">
              For {activeProfile.name}
              {activeProfile.profileType === 'KIDS' ? ' · Kids Safe Mode' : ''}
            </div>
          )}
        </div>
      </div>

      <div className="flex items-center gap-2 shrink-0">
        {hasUpdate && onOpenUpdate && (
          <button
            type="button"
            onClick={onOpenUpdate}
            className="bynge-glass px-3 h-9 rounded-full text-xs font-semibold text-amber-300 border border-amber-400/35 hover:bg-amber-500/15 cursor-pointer flex items-center gap-1.5"
          >
            <span className="w-2 h-2 rounded-full bg-amber-400 animate-pulse" />
            Update Ready
          </button>
        )}

        {onOpenUniverse && (
          <button
            type="button"
            onClick={onOpenUniverse}
            className="bynge-glass px-3 h-9 rounded-full text-xs font-medium text-[var(--text-secondary)] hover:text-white flex items-center gap-1.5 cursor-pointer"
            title="Cinematic Universes Tracker"
          >
            <Sparkles size={13} className="text-[var(--accent-primary)]" />
            <span className="hidden md:inline">Universes</span>
          </button>
        )}

        <button
          type="button"
          onClick={onOpenSettings}
          aria-label="Open settings"
          className="bynge-glass px-3.5 h-9 rounded-full text-xs font-medium text-[var(--text-secondary)] hover:text-white flex items-center gap-1.5 cursor-pointer"
        >
          <Settings size={14} />
          <span className="hidden sm:inline">Settings</span>
        </button>

        {onOpenProfile && (
          <button
            type="button"
            onClick={onOpenProfile}
            aria-label={`Profile ${activeProfile?.name ?? 'Switch'}`}
            className="bynge-press w-9 h-9 rounded-full overflow-hidden border border-white/20 bg-white/10 flex items-center justify-center cursor-pointer"
          >
            {avatarSrc ? (
              <img src={avatarSrc} alt={activeProfile?.name ?? 'Profile'} className="w-full h-full object-cover" />
            ) : (
              <span className="text-xs font-bold text-white">{(activeProfile?.name ?? 'M')[0]}</span>
            )}
          </button>
        )}
      </div>
    </header>
  );
}
