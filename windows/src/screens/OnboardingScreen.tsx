import { useState } from 'react';
import { AppSwitch, FilterChip, GlassSurface, PrimaryButton, SecondaryButton } from '../components/GlassPrimitives';
import { ACCENT_META, type ByngeAccent, type GlassStyle } from '../theme/themeTokens';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useProfileStore } from '../state/useProfileStore';
import { CONTENT_REGION_PRESETS, findRegionPreset } from '../streams/regionPresets';
import { bridge } from '../bridge/tauriBridge';
import eightBrandMark from '../assets/eight_brand_mark.png';

const OFFICIAL_REPO =
  'https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json';

export function OnboardingScreen({ onComplete }: { onComplete: () => void }) {
  const {
    accent,
    glassStyle,
    contentRegionPreset,
    preferImax,
    setAccent,
    setGlassStyle,
    updatePref,
  } = usePreferencesStore();
  const { profiles, activeProfileId, hydrateProfiles } = useProfileStore();
  const activeProfile = profiles.find((p) => p.id === activeProfileId);

  const [step, setStep] = useState(0);
  const [profileName, setProfileName] = useState(activeProfile?.name ?? 'Master');
  const [selectedAvatar, setSelectedAvatar] = useState(activeProfile?.avatarId ?? 'default1');
  const [repoUrl, setRepoUrl] = useState(OFFICIAL_REPO);
  const [installingRepo, setInstallingRepo] = useState(false);
  const [repoMessage, setRepoMessage] = useState<string | null>(null);

  const handleSyncCurated = async () => {
    setInstallingRepo(true);
    try {
      const scrapers = await bridge.plugins.syncCuratedRepos(true);
      setRepoMessage(`Synced ${scrapers.length} providers across 4 Android curated repos.`);
    } catch (e) {
      setRepoMessage(e instanceof Error ? e.message : 'Failed to sync curated repositories');
    } finally {
      setInstallingRepo(false);
    }
  };

  const handleInstallRepo = async () => {
    setInstallingRepo(true);
    try {
      const scrapers = await bridge.plugins.installRepo(repoUrl.trim());
      setRepoMessage(`Installed ${scrapers.length} scrapers from manifest.`);
    } catch (e) {
      setRepoMessage(e instanceof Error ? e.message : 'Failed to install repository');
    } finally {
      setInstallingRepo(false);
    }
  };

  const finish = async () => {
    if (activeProfile && profileName.trim()) {
      await bridge.profiles
        .update({
          profileId: activeProfile.id,
          name: profileName.trim(),
          avatarId: selectedAvatar,
          pinAction: 'keep',
        })
        .then(() => hydrateProfiles())
        .catch(() => {});
    }
    updatePref('firstRunCompleted', true);
    onComplete();
  };

  return (
    <div className="h-full flex items-center justify-center p-8 overflow-y-auto">
      <GlassSurface radius="dialog" className="max-w-[580px] w-full p-8 space-y-6">
        <div className="flex items-center gap-2.5 text-[11px] uppercase tracking-[0.16em] text-[var(--accent-primary)] font-semibold">
          <img
            src={eightBrandMark}
            alt="EIGHT"
            className="w-5 h-5 object-contain mix-blend-screen"
          />
          <span>Welcome to EIGHT Desktop · Step {step + 1} of 3</span>
        </div>

        {step === 0 && (
          <div className="space-y-5">
            <h1 className="text-2xl font-bold text-[var(--text-primary)]">
              Choose Your Glass & Accent
            </h1>
            <div className="grid grid-cols-3 gap-3">
              {(['silver', 'gold', 'cyan'] as ByngeAccent[]).map((key) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => setAccent(key)}
                  className={`p-3 rounded-[16px] border text-left cursor-pointer ${
                    accent === key
                      ? 'border-[var(--accent-primary)] bg-white/10'
                      : 'border-white/10 bg-white/[0.03]'
                  }`}
                >
                  <span
                    className="block w-5 h-5 rounded-full mb-2"
                    style={{ backgroundColor: ACCENT_META[key].hex }}
                  />
                  <div className="text-xs font-semibold text-white">{ACCENT_META[key].label}</div>
                </button>
              ))}
            </div>
            <div className="grid grid-cols-2 gap-3">
              {(['liquid', 'frosted'] as GlassStyle[]).map((style) => (
                <button
                  key={style}
                  type="button"
                  onClick={() => setGlassStyle(style)}
                  className={`p-3 rounded-[16px] border text-left cursor-pointer ${
                    glassStyle === style
                      ? 'border-[var(--accent-primary)] bg-white/10'
                      : 'border-white/10 bg-white/[0.03]'
                  }`}
                >
                  <div className="text-xs font-semibold capitalize text-white">{style} Glass</div>
                  <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">
                    {style === 'liquid' ? 'Optical rim & specular refraction' : 'Calibrated 24px blur'}
                  </div>
                </button>
              ))}
            </div>
          </div>
        )}

        {step === 1 && (
          <div className="space-y-4">
            <h1 className="text-2xl font-bold text-[var(--text-primary)]">
              Profile Studio & Region
            </h1>
            <input
              value={profileName}
              onChange={(e) => setProfileName(e.target.value)}
              placeholder="Your profile display name"
              className="w-full px-4 h-11 rounded-[14px] bg-black/40 border border-white/12 text-sm text-white"
            />
            <div className="grid grid-cols-8 gap-2">
              {['default1', 'default2', 'default3', 'default4', 'default5', 'default6', 'default7', 'default8'].map((av) => (
                <button
                  key={av}
                  type="button"
                  onClick={() => setSelectedAvatar(av)}
                  className={`rounded-full overflow-hidden border-2 aspect-square cursor-pointer ${
                    selectedAvatar === av ? 'border-[var(--accent-primary)] scale-105' : 'border-transparent opacity-70'
                  }`}
                >
                  <img src={`./avatars/${av}.webp`} alt={av} className="w-full h-full object-cover" />
                </button>
              ))}
            </div>

            <div className="space-y-2 pt-2">
              <div className="text-xs font-semibold text-white">Content & Audio Region</div>
              <div className="flex flex-wrap gap-1.5 max-h-40 overflow-y-auto pr-1">
                {CONTENT_REGION_PRESETS.map((r) => (
                  <FilterChip
                    key={r.id}
                    active={findRegionPreset(contentRegionPreset).id === r.id}
                    onClick={() => {
                      updatePref('contentRegionPreset', r.id);
                      updatePref('contentRegionPresets', [r.id]);
                    }}
                  >
                    {r.label}
                  </FilterChip>
                ))}
              </div>
            </div>

            <div className="flex items-center justify-between pt-1">
              <span className="text-xs text-[var(--text-secondary)]">Prefer IMAX & Open-Matte Releases</span>
              <AppSwitch checked={preferImax} onChange={(v) => updatePref('preferImax', v)} label="Prefer IMAX" />
            </div>
          </div>
        )}

        {step === 2 && (
          <div className="space-y-4">
            <h1 className="text-2xl font-bold text-[var(--text-primary)]">
              Providers & P2P Setup
            </h1>
            <p className="text-xs text-[var(--text-secondary)]">
              Sync all 4 curated Android `.js` provider repositories (100+ providers) or add a custom manifest.
            </p>
            <PrimaryButton onClick={() => void handleSyncCurated()} disabled={installingRepo} className="text-xs h-10 px-4">
              {installingRepo ? 'Syncing...' : 'Sync All 4 Android Repos'}
            </PrimaryButton>
            <input
              value={repoUrl}
              onChange={(e) => setRepoUrl(e.target.value)}
              className="w-full px-4 h-11 rounded-[14px] bg-black/40 border border-white/12 text-xs text-white focus:outline-none focus:border-[var(--accent-primary)]"
              placeholder="https://.../manifest.json"
            />
            <div className="flex items-center gap-3">
              <SecondaryButton onClick={() => void handleInstallRepo()} disabled={installingRepo}>
                {installingRepo ? 'Installing...' : 'Install Custom Manifest'}
              </SecondaryButton>
              {repoMessage && <span className="text-xs text-[var(--accent-primary)]">{repoMessage}</span>}
            </div>
          </div>
        )}

        <div className="flex items-center justify-between pt-2">
          {step > 0 ? (
            <SecondaryButton onClick={() => setStep((s) => s - 1)}>Back</SecondaryButton>
          ) : (
            <SecondaryButton onClick={() => void finish()}>Skip Setup</SecondaryButton>
          )}
          {step < 2 ? (
            <PrimaryButton onClick={() => setStep((s) => s + 1)}>Continue</PrimaryButton>
          ) : (
            <PrimaryButton onClick={() => void finish()}>Finish & Launch</PrimaryButton>
          )}
        </div>
      </GlassSurface>
    </div>
  );
}
