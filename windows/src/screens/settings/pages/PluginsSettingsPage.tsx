import { useEffect, useMemo, useState } from 'react';
import { bridge, type PluginScraper } from '../../../bridge/tauriBridge';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import {
  AppSwitch,
  ByngeModal,
  FilterChip,
  GlassSurface,
  PrimaryButton,
  SecondaryButton,
} from '../../../components/GlassPrimitives';
import { FolderOpen, Play, RefreshCw, Search, Trash2 } from '../../../components/ByngeIcons';

type PluginsHubTab = 'repositories' | 'addons' | 'scrapers';

export const CURATED_PLUGIN_REPOS: Array<{ name: string; description: string; url: string }> = [
  {
    name: 'BYNGE / Euthopiar Official',
    description: 'Core Movy & community high-speed streaming providers',
    url: 'https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json',
  },
  {
    name: 'All-in-One Nuvio',
    description: '60+ multi-region movie, series & anime providers',
    url: 'https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json',
  },
  {
    name: "Yoru's Nuvio Repo",
    description: 'High-bitrate direct HTTP & MKV/HLS scrapers',
    url: 'https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json',
  },
  {
    name: "Spidey's Regional Repo",
    description: 'Indian & regional cinema/series providers',
    url: 'https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json',
  },
];

const STREMIO_PRESETS: Array<{ name: string; url: string }> = [
  { name: 'Torrentio', url: 'https://torrentio.strem.fun/manifest.json' },
  { name: 'OpenSubtitles v3', url: 'https://opensubtitles-v3.strem.io/manifest.json' },
  { name: 'Cyberflix Catalog', url: 'https://cyberflix.elfhosted.com/manifest.json' },
  { name: 'MediaFusion ElfHosted', url: 'https://mediafusion.elfhosted.com/manifest.json' },
];

export function PluginsSettingsPage() {
  const { stremioAddonUrls, updatePref } = usePreferencesStore();
  const [tab, setTab] = useState<PluginsHubTab>('repositories');
  const [repoUrl, setRepoUrl] = useState('');
  const [addonInput, setAddonInput] = useState('');
  const [scraperQuery, setScraperQuery] = useState('');
  const [plugins, setPlugins] = useState<PluginScraper[]>([]);
  const [busy, setBusy] = useState(false);
  const [testingId, setTestingId] = useState<string | null>(null);
  const [testResult, setTestResult] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);
  const [selected, setSelected] = useState<PluginScraper | null>(null);
  const [settingKey, setSettingKey] = useState('');
  const [settingVal, setSettingVal] = useState('');

  const reload = async () => {
    const list = await bridge.plugins.list();
    setPlugins(list);
  };

  useEffect(() => {
    void reload();
  }, []);

  const syncAllCurated = async () => {
    setBusy(true);
    setStatus(null);
    try {
      const total = await bridge.plugins.syncCuratedRepos(true);
      setPlugins(total);
      setStatus(`Synced ${total.length} providers across ${CURATED_PLUGIN_REPOS.length} curated repositories.`);
    } catch (err) {
      setStatus(err instanceof Error ? err.message : 'Curated sync failed');
    } finally {
      setBusy(false);
    }
  };

  const installRepo = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!repoUrl.trim()) return;
    setBusy(true);
    setStatus(null);
    try {
      const added = await bridge.plugins.installRepo(repoUrl.trim());
      setStatus(`Synced ${added.length} plugins from custom manifest.`);
      setRepoUrl('');
      await reload();
    } catch (err) {
      setStatus(err instanceof Error ? err.message : 'Repo install failed');
    } finally {
      setBusy(false);
    }
  };

  const installSingleRepo = async (url: string, label: string) => {
    setBusy(true);
    setStatus(null);
    try {
      const added = await bridge.plugins.installRepo(url);
      setStatus(`Synced ${added.length} plugins from ${label}.`);
      await reload();
    } catch (err) {
      setStatus(err instanceof Error ? err.message : `Failed syncing ${label}`);
    } finally {
      setBusy(false);
    }
  };

  const deleteRepo = async (url: string, label: string) => {
    setBusy(true);
    setStatus(null);
    try {
      await bridge.plugins.deleteRepo(url);
      await reload();
      setStatus(`Removed scrapers from ${label}.`);
    } catch (err) {
      setStatus(err instanceof Error ? err.message : `Failed deleting ${label}`);
    } finally {
      setBusy(false);
    }
  };

  const handleLocalJsImport = async (file: File) => {
    setBusy(true);
    setStatus(null);
    try {
      const code = await file.text();
      const baseName = file.name.replace(/\.js$/i, '');
      const added = await bridge.plugins.importLocalJs(baseName, file.name, code);
      setStatus(`Imported local JS plugin "${added.name}".`);
      await reload();
    } catch (err) {
      setStatus(err instanceof Error ? err.message : 'Local JS import failed');
    } finally {
      setBusy(false);
    }
  };

  const runTestProbe = async (scraper: PluginScraper) => {
    setTestingId(scraper.id);
    setTestResult(null);
    try {
      const res = await bridge.plugins.testScraper(scraper.id);
      if (res.ok) {
        setTestResult(`${scraper.name}: PASS (${res.streamCount} streams in ${res.latencyMs}ms${res.sampleName ? ` · ${res.sampleName}` : ''})`);
      } else {
        setTestResult(`${scraper.name}: ${res.error ?? 'Returned 0 streams'} (${res.latencyMs}ms)`);
      }
    } catch (err) {
      setTestResult(err instanceof Error ? err.message : 'Test failed');
    } finally {
      setTestingId(null);
    }
  };

  const countsByRepo = useMemo(() => {
    const map = new Map<string, number>();
    for (const p of plugins) {
      const key = p.repositoryUrl.trim().toLowerCase();
      map.set(key, (map.get(key) ?? 0) + 1);
    }
    return map;
  }, [plugins]);

  const curatedUrlsLower = useMemo(
    () => new Set(CURATED_PLUGIN_REPOS.map((r) => r.url.toLowerCase())),
    []
  );

  const customRepos = useMemo(() => {
    const urls = new Set<string>();
    for (const p of plugins) {
      if (!curatedUrlsLower.has(p.repositoryUrl.trim().toLowerCase())) {
        urls.add(p.repositoryUrl);
      }
    }
    return [...urls];
  }, [curatedUrlsLower, plugins]);

  const filteredPlugins = useMemo(() => {
    const q = scraperQuery.trim().toLowerCase();
    if (!q) return plugins;
    return plugins.filter(
      (p) => p.name.toLowerCase().includes(q) || p.description.toLowerCase().includes(q)
    );
  }, [plugins, scraperQuery]);

  const enabledCount = plugins.filter((p) => p.enabled).length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-bold text-white">Plugins &amp; Repositories</h2>
          <div className="text-xs text-[var(--text-secondary)] mt-1 tabular-nums">
            {plugins.length} installed · {enabledCount} active · {stremioAddonUrls.length} addons
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <label className="bynge-glass h-10 px-4 rounded-full text-xs font-medium text-white flex items-center gap-1.5 cursor-pointer hover:bg-white/10">
            <FolderOpen size={14} /> Import Local .js
            <input
              type="file"
              accept=".js,text/javascript,application/javascript"
              className="hidden"
              onChange={(e) => {
                const f = e.target.files?.[0];
                e.target.value = '';
                if (f) void handleLocalJsImport(f);
              }}
            />
          </label>
          <PrimaryButton type="button" disabled={busy} onClick={() => void syncAllCurated()} className="h-10 px-4 text-xs">
            <RefreshCw size={14} className={busy ? 'animate-spin' : ''} />
            {busy ? 'Syncing Repos...' : 'Sync All Curated Repos'}
          </PrimaryButton>
        </div>
      </div>

      <div className="flex flex-wrap gap-2">
        <FilterChip active={tab === 'repositories'} onClick={() => setTab('repositories')}>
          Repositories ({CURATED_PLUGIN_REPOS.length + customRepos.length})
        </FilterChip>
        <FilterChip active={tab === 'addons'} onClick={() => setTab('addons')}>
          Addons ({stremioAddonUrls.length})
        </FilterChip>
        <FilterChip active={tab === 'scrapers'} onClick={() => setTab('scrapers')}>
          Scrapers ({plugins.length})
        </FilterChip>
      </div>

      {status && <div className="text-xs text-[var(--accent-primary)]">{status}</div>}
      {testResult && (
        <GlassSurface radius="m" className="p-3 text-xs text-white border border-[var(--accent-primary)]/35">
          {testResult}
        </GlassSurface>
      )}

      {tab === 'repositories' && (
        <div className="space-y-4">
          <GlassSurface radius="card" className="p-5 space-y-3">
            <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
              Add Custom Plugin Manifest URL
            </div>
            <form onSubmit={installRepo} className="flex gap-3">
              <input
                value={repoUrl}
                onChange={(e) => setRepoUrl(e.target.value)}
                placeholder="https://raw.githubusercontent.com/.../manifest.json"
                className="flex-1 px-4 h-10 rounded-full bg-black/40 border border-white/12 text-xs text-white focus:outline-none"
              />
              <SecondaryButton type="submit" disabled={busy} className="h-10 px-5 text-xs">
                Sync Custom URL
              </SecondaryButton>
            </form>
          </GlassSurface>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {CURATED_PLUGIN_REPOS.map((repo) => {
              const count = countsByRepo.get(repo.url.toLowerCase()) ?? 0;
              return (
                <GlassSurface key={repo.url} radius="m" className="p-4 flex flex-col justify-between gap-3">
                  <div className="space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-white">{repo.name}</span>
                      <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-white/10 text-[var(--accent-primary)] tabular-nums">
                        {count} plugins
                      </span>
                    </div>
                    <div className="text-xs text-[var(--text-secondary)]">{repo.description}</div>
                    <div className="text-[10px] text-[var(--text-tertiary)] truncate">{repo.url}</div>
                  </div>
                  <div className="flex items-center gap-2">
                    <SecondaryButton
                      type="button"
                      disabled={busy}
                      onClick={() => void installSingleRepo(repo.url, repo.name)}
                      className="h-9 text-xs px-4"
                    >
                      {count > 0 ? 'Refresh Repo' : 'Install Repo'}
                    </SecondaryButton>
                    {count > 0 && (
                      <button
                        type="button"
                        aria-label={`Delete ${repo.name}`}
                        onClick={() => void deleteRepo(repo.url, repo.name)}
                        className="w-9 h-9 rounded-full bg-white/5 hover:bg-red-500/20 text-[#FF453A] flex items-center justify-center cursor-pointer"
                      >
                        <Trash2 size={14} />
                      </button>
                    )}
                  </div>
                </GlassSurface>
              );
            })}

            {customRepos.map((url) => {
              const count = countsByRepo.get(url.toLowerCase()) ?? 0;
              return (
                <GlassSurface key={url} radius="m" className="p-4 flex flex-col justify-between gap-3 border border-sky-400/25">
                  <div className="space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-white">Custom Repository</span>
                      <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-white/10 text-[var(--accent-primary)] tabular-nums">
                        {count} plugins
                      </span>
                    </div>
                    <div className="text-[11px] text-[var(--text-secondary)] truncate">{url}</div>
                  </div>
                  <div className="flex items-center gap-2">
                    {url !== 'local://custom' && (
                      <SecondaryButton
                        type="button"
                        disabled={busy}
                        onClick={() => void installSingleRepo(url, 'Custom Repo')}
                        className="h-9 text-xs px-4"
                      >
                        Refresh Repo
                      </SecondaryButton>
                    )}
                    <button
                      type="button"
                      aria-label={`Delete custom repo ${url}`}
                      onClick={() => void deleteRepo(url, 'Custom Repo')}
                      className="w-9 h-9 rounded-full bg-white/5 hover:bg-red-500/20 text-[#FF453A] flex items-center justify-center cursor-pointer"
                    >
                      <Trash2 size={14} />
                    </button>
                  </div>
                </GlassSurface>
              );
            })}
          </div>
        </div>
      )}

      {tab === 'addons' && (
        <div className="space-y-4">
          <GlassSurface radius="card" className="p-5 space-y-3">
            <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
              Quick Presets (One-Click Add)
            </div>
            <div className="flex flex-wrap gap-2">
              {STREMIO_PRESETS.map((preset) => {
                const added = stremioAddonUrls.includes(preset.url);
                return (
                  <FilterChip
                    key={preset.url}
                    active={added}
                    onClick={() => {
                      if (!added) updatePref('stremioAddonUrls', [...stremioAddonUrls, preset.url]);
                    }}
                  >
                    {added ? `✓ ${preset.name}` : `+ ${preset.name}`}
                  </FilterChip>
                );
              })}
            </div>
          </GlassSurface>

          <GlassSurface radius="card" className="p-5 space-y-3">
            <div className="text-xs uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
              Stremio Addon Manifest URLs
            </div>
            <div className="flex gap-3">
              <input
                value={addonInput}
                onChange={(e) => setAddonInput(e.target.value)}
                placeholder="https://.../manifest.json"
                className="flex-1 px-4 h-10 rounded-full bg-black/40 border border-white/12 text-xs text-white focus:outline-none"
              />
              <PrimaryButton
                type="button"
                className="h-10 px-4 text-xs"
                onClick={() => {
                  const clean = addonInput.trim();
                  if (!clean || stremioAddonUrls.includes(clean)) return;
                  updatePref('stremioAddonUrls', [...stremioAddonUrls, clean]);
                  setAddonInput('');
                }}
              >
                Add Addon
              </PrimaryButton>
            </div>
            {stremioAddonUrls.map((url) => (
              <div key={url} className="flex items-center justify-between text-xs text-white/80 bg-white/[0.04] px-3 py-2 rounded-[10px]">
                <span className="truncate">{url}</span>
                <button
                  type="button"
                  onClick={() => updatePref('stremioAddonUrls', stremioAddonUrls.filter((u) => u !== url))}
                  className="text-[#FF453A] cursor-pointer"
                  aria-label="Remove addon"
                >
                  <Trash2 size={14} />
                </button>
              </div>
            ))}
          </GlassSurface>
        </div>
      )}

      {tab === 'scrapers' && (
        <div className="space-y-3">
          <GlassSurface radius="pill" className="flex items-center gap-2.5 px-4 h-10 max-w-[420px]">
            <Search size={15} className="text-[var(--text-secondary)] shrink-0" />
            <input
              value={scraperQuery}
              onChange={(e) => setScraperQuery(e.target.value)}
              placeholder="Filter installed scrapers..."
              className="flex-1 bg-transparent text-xs text-white focus:outline-none"
            />
          </GlassSurface>

          {filteredPlugins.length === 0 ? (
            <div className="text-sm text-[var(--text-tertiary)]">
              No scrapers match yet. Click &ldquo;Sync All Curated Repos&rdquo; above to pull all 4 Android repos.
            </div>
          ) : (
            <div className="space-y-2.5">
              {filteredPlugins.map((p) => (
                <GlassSurface key={p.id} radius="m" className="p-4 flex items-center justify-between gap-4">
                  <button
                    type="button"
                    onClick={() => setSelected(p)}
                    className="min-w-0 text-left flex-1 cursor-pointer"
                  >
                    <div className="text-sm font-semibold text-white">
                      {p.name} <span className="text-xs text-[var(--text-secondary)]">v{p.version}</span>
                    </div>
                    <div className="text-xs text-[var(--text-secondary)] truncate">{p.description}</div>
                  </button>
                  <SecondaryButton
                    type="button"
                    disabled={testingId === p.id}
                    onClick={() => void runTestProbe(p)}
                    className="h-8 px-3 text-[11px] shrink-0"
                  >
                    <Play size={11} /> {testingId === p.id ? 'Testing...' : 'Test'}
                  </SecondaryButton>
                  <AppSwitch
                    checked={p.enabled}
                    onChange={async (next) => {
                      await bridge.plugins.setEnabled(p.id, next);
                      await reload();
                    }}
                    label={`Toggle ${p.name}`}
                  />
                </GlassSurface>
              ))}
            </div>
          )}
        </div>
      )}

      <ByngeModal open={Boolean(selected)} title={selected?.name ?? 'Plugin Settings'} onClose={() => setSelected(null)}>
        {selected && (
          <div className="space-y-3">
            <div className="text-xs text-[var(--text-secondary)]">
              ID: {selected.id} · Types: {selected.supportedTypes.join(', ')}
            </div>
            <SecondaryButton
              type="button"
              className="w-full h-9 text-xs"
              disabled={testingId === selected.id}
              onClick={() => void runTestProbe(selected)}
            >
              <Play size={13} /> {testingId === selected.id ? 'Probing Fight Club (tmdb:550)...' : 'Test Plugin (Fight Club)'}
            </SecondaryButton>
            <input
              value={settingKey}
              onChange={(e) => setSettingKey(e.target.value)}
              placeholder="Setting key"
              className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
            />
            <input
              value={settingVal}
              onChange={(e) => setSettingVal(e.target.value)}
              placeholder="Setting value"
              className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
            />
            <PrimaryButton
              className="w-full"
              onClick={async () => {
                if (!settingKey.trim()) return;
                await bridge.plugins.setSetting(selected.id, settingKey.trim(), settingVal);
                setSettingKey('');
                setSettingVal('');
                setSelected(null);
              }}
            >
              Save Plugin Setting
            </PrimaryButton>
          </div>
        )}
      </ByngeModal>
    </div>
  );
}
