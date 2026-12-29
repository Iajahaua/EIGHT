import { useMemo, useState } from 'react';
import { usePreferencesStore } from '../../state/usePreferencesStore';
import { ArrowLeft, Search } from '../../components/ByngeIcons';
import { GlassSurface } from '../../components/GlassPrimitives';
import { AppearanceSettingsPage } from './pages/AppearanceSettingsPage';
import { PlaybackSettingsPage } from './pages/PlaybackSettingsPage';
import { PluginsSettingsPage } from './pages/PluginsSettingsPage';
import { CatalogRegionsSettingsPage } from './pages/CatalogRegionsSettingsPage';
import { IntegrationsSettingsPage } from './pages/IntegrationsSettingsPage';
import { StorageSettingsPage } from './pages/StorageSettingsPage';
import { BackupSettingsPage } from './pages/BackupSettingsPage';
import { UpdateSettingsPage } from './pages/UpdateSettingsPage';
import { DeveloperOptionsPage } from './pages/DeveloperOptionsPage';
import { AboutSettingsPage } from './pages/AboutSettingsPage';

export type SettingsSectionId =
  | 'appearance'
  | 'playback'
  | 'plugins'
  | 'regions'
  | 'integrations'
  | 'storage'
  | 'backup'
  | 'updates'
  | 'developer'
  | 'about';

const SECTIONS: Array<{ id: SettingsSectionId; label: string; keywords: string }> = [
  { id: 'appearance', label: 'Appearance', keywords: 'theme accent glass oled amoled silver gold cyan top10 card scale navbar' },
  { id: 'playback', label: 'Playback', keywords: 'mpv hardware acceleration quality seek subtitles passthrough vlc external' },
  { id: 'plugins', label: 'Plugins', keywords: 'manifest repo javascript scrapers extensions' },
  { id: 'regions', label: 'Catalogs & Regions', keywords: 'tmdb region country anime' },
  { id: 'integrations', label: 'Integrations', keywords: 'debrid real-debrid alldebrid torbox trakt simkl subdl api key token' },
  { id: 'storage', label: 'Storage & P2P', keywords: 'downloads folder p2p torrent bandwidth cache' },
  { id: 'backup', label: 'Backup & Restore', keywords: 'export import json backup restore' },
  { id: 'updates', label: 'Updates', keywords: 'ota release exe installer' },
  { id: 'developer', label: 'Developer Options', keywords: 'logs console quickjs debug doh' },
  { id: 'about', label: 'About', keywords: 'version license smartscreen' },
];

export function SettingsRootScreen({
  initialSection = 'appearance',
  onBack,
  onReplayWalkthrough,
}: {
  initialSection?: SettingsSectionId;
  onBack: () => void;
  onReplayWalkthrough?: () => void;
}) {
  const developerModeUnlocked = usePreferencesStore((s) => s.developerModeUnlocked);
  const updatePref = usePreferencesStore((s) => s.updatePref);
  const [activeId, setActiveId] = useState<SettingsSectionId>(initialSection);
  const [query, setQuery] = useState('');

  const filtered = useMemo(() => {
    const base = developerModeUnlocked
      ? SECTIONS
      : SECTIONS.filter((s) => s.id !== 'developer');
    const q = query.trim().toLowerCase();
    if (!q) return base;
    return base.filter(
      (s) => s.label.toLowerCase().includes(q) || s.keywords.includes(q)
    );
  }, [developerModeUnlocked, query]);

  return (
    <div className="h-full flex flex-col md:flex-row overflow-hidden">
      {/* Left Sidebar */}
      <aside className="w-full md:w-[290px] shrink-0 border-b md:border-b-0 md:border-r border-white/[0.07] p-5 flex flex-col gap-4 overflow-y-auto">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={onBack}
            aria-label="Back from settings"
            className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-white cursor-pointer"
          >
            <ArrowLeft size={16} />
          </button>
          <h1 className="text-xl font-bold text-white">Settings</h1>
        </div>

        <GlassSurface radius="pill" className="flex items-center gap-2 px-3.5 h-10">
          <Search size={15} className="text-[var(--text-secondary)]" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search settings..."
            className="flex-1 bg-transparent text-xs text-white focus:outline-none"
          />
        </GlassSurface>

        <nav className="space-y-1">
          {filtered.map((s) => (
            <button
              key={s.id}
              type="button"
              onClick={() => setActiveId(s.id)}
              className={`w-full px-3.5 h-10 rounded-[14px] text-left text-xs font-semibold transition-colors cursor-pointer ${
                activeId === s.id
                  ? 'bg-[var(--accent-primary)] text-[#05070B]'
                  : 'text-[var(--text-secondary)] hover:text-white hover:bg-white/[0.06]'
              }`}
            >
              {s.label}
            </button>
          ))}
        </nav>
      </aside>

      {/* Detail Pane — full-bleed scroll container so scrollbar sits at right window edge */}
      <div className="flex-1 overflow-y-auto px-8 pt-7 pb-28">
        <div className="max-w-[900px] mx-auto">
        {activeId === 'appearance' && (
          <AppearanceSettingsPage onOpenRegions={() => setActiveId('regions')} />
        )}
        {activeId === 'playback' && <PlaybackSettingsPage />}
        {activeId === 'plugins' && <PluginsSettingsPage />}
        {activeId === 'regions' && <CatalogRegionsSettingsPage />}
        {activeId === 'integrations' && <IntegrationsSettingsPage />}
        {activeId === 'storage' && <StorageSettingsPage />}
        {activeId === 'backup' && <BackupSettingsPage />}
        {activeId === 'updates' && <UpdateSettingsPage />}
        {activeId === 'developer' && (
          <DeveloperOptionsPage onReplayWalkthrough={onReplayWalkthrough} />
        )}
        {activeId === 'about' && (
          <AboutSettingsPage
            onUnlockDev={() => {
              updatePref('developerModeUnlocked', true);
              setActiveId('developer');
            }}
          />
        )}
        </div>
      </div>
    </div>
  );
}
