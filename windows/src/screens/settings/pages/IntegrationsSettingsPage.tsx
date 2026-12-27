import { useEffect, useRef, useState } from 'react';
import { bridge } from '../../../bridge/tauriBridge';
import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { AppSwitch, FilterChip, GlassSurface, PrimaryButton, SecondaryButton } from '../../../components/GlassPrimitives';

export function IntegrationsSettingsPage() {
  const {
    debridEnabled,
    activeDebridProvider,
    debridApiKey,
    traktUsername,
    traktScrobbleEnabled,
    simklScrobbleEnabled,
    customTmdbApiKey,
    customWorkerUrl,
    customSubdlApiKey,
    customTraktClientId,
    customTraktClientSecret,
    customSimklClientId,
    customFreekzToken,
    githubOtaToken,
    updatePref,
  } = usePreferencesStore();

  const [traktCode, setTraktCode] = useState<string | null>(null);
  const [traktUrl, setTraktUrl] = useState<string | null>(null);
  const [traktError, setTraktError] = useState<string | null>(null);
  const [simklStatus, setSimklStatus] = useState<string | null>(null);
  const [simklConnected, setSimklConnected] = useState(false);
  const aliveRef = useRef(true);
  const traktPollIdRef = useRef(0);

  useEffect(() => {
    aliveRef.current = true;
    void bridge.db.getAllPreferences('global').then((prefs) => {
      if (aliveRef.current && prefs.simkl_access_token?.[1]) {
        setSimklConnected(true);
      }
    });
    return () => {
      aliveRef.current = false;
      traktPollIdRef.current += 1;
    };
  }, []);

  const startTraktDeviceAuth = async () => {
    const pollId = ++traktPollIdRef.current;
    setTraktError(null);
    try {
      const codeRes = await bridge.sync.traktDeviceCode(customTraktClientId || undefined);
      if (!aliveRef.current || traktPollIdRef.current !== pollId) return;
      setTraktCode(codeRes.user_code);
      setTraktUrl(codeRes.verification_url);
      const deadline = Date.now() + codeRes.expires_in * 1000;
      const intervalMs = Math.max(2000, codeRes.interval * 1000);
      while (Date.now() < deadline && aliveRef.current && traktPollIdRef.current === pollId) {
        const tok = await bridge.sync.traktPollToken(
          codeRes.device_code,
          customTraktClientId || undefined,
          customTraktClientSecret || undefined
        );
        if (!aliveRef.current || traktPollIdRef.current !== pollId) return;
        if (tok?.access_token) {
          updatePref('traktAccessToken', tok.access_token);
          updatePref('traktUsername', 'Connected');
          setTraktCode(null);
          return;
        }
        await new Promise((r) => setTimeout(r, intervalMs));
      }
      if (aliveRef.current && traktPollIdRef.current === pollId) {
        setTraktError('Trakt device code expired. Please try again.');
        setTraktCode(null);
      }
    } catch (e) {
      if (aliveRef.current && traktPollIdRef.current === pollId) {
        setTraktError(e instanceof Error ? e.message : 'Trakt auth error');
        setTraktCode(null);
      }
    }
  };

  const connectSimkl = async () => {
    setSimklStatus(null);
    try {
      const res = await bridge.sync.simklOAuth(customSimklClientId || undefined);
      if (res.access_token && aliveRef.current) {
        await bridge.db.setPreference('simkl_access_token', 'global', 'STRING', res.access_token);
        setSimklConnected(true);
        setSimklStatus('Simkl connected cleanly.');
      }
    } catch (e) {
      if (aliveRef.current) {
        setSimklStatus(e instanceof Error ? e.message : 'Simkl auth failed');
      }
    }
  };

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Integrations</h2>

      {/* Section 1: Debrid Cloud Services */}
      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
              Section 1 · Debrid Cloud Services
            </div>
            <div className="text-sm font-semibold text-white">Unrestrict Cached Torrents</div>
          </div>
          <AppSwitch
            checked={debridEnabled}
            onChange={(v) => updatePref('debridEnabled', v)}
            label="Enable Debrid"
          />
        </div>

        {debridEnabled && (
          <div className="space-y-3 pt-3 border-t border-white/[0.06]">
            <div className="flex flex-wrap gap-2">
              {(['real_debrid', 'alldebrid', 'torbox'] as const).map((prov) => (
                <FilterChip
                  key={prov}
                  active={activeDebridProvider === prov}
                  onClick={() => updatePref('activeDebridProvider', prov)}
                >
                  {prov.replace('_', '-').toUpperCase()}
                </FilterChip>
              ))}
            </div>
            <input
              type="password"
              value={debridApiKey}
              onChange={(e) => updatePref('debridApiKey', e.target.value)}
              placeholder="Enter Debrid API key"
              className="w-full px-4 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
            />
          </div>
        )}
      </GlassSurface>

      {/* Section 2: Trakt.tv */}
      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
              Section 2 · Trakt.tv Tracking
            </div>
            <div className="text-sm font-semibold text-white">
              {traktUsername ? `Connected (${traktUsername})` : 'Sync Watchlist & Scrobble'}
            </div>
          </div>
          {traktUsername ? (
            <SecondaryButton
              onClick={() => {
                updatePref('traktUsername', '');
                updatePref('traktAccessToken', '');
              }}
            >
              Disconnect
            </SecondaryButton>
          ) : (
            <PrimaryButton onClick={() => void startTraktDeviceAuth()}>Sign in</PrimaryButton>
          )}
        </div>
        {traktCode && (
          <div className="text-xs text-[var(--accent-primary)]">
            Visit {traktUrl} and enter code: <span className="font-bold">{traktCode}</span>
          </div>
        )}
        {traktError && <div className="text-xs text-[#FF453A]">{traktError}</div>}
        <div className="flex items-center justify-between pt-2 border-t border-white/[0.06]">
          <span className="text-xs text-[var(--text-secondary)]">Background Trakt Scrobbling</span>
          <AppSwitch
            checked={traktScrobbleEnabled}
            onChange={(v) => updatePref('traktScrobbleEnabled', v)}
            label="Trakt Scrobbling"
          />
        </div>
      </GlassSurface>

      {/* Section 3: Simkl */}
      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
              Section 3 · Simkl Sync
            </div>
            <div className="text-sm font-semibold text-white">Anime, TV & Movie Scrobbling</div>
          </div>
          {simklConnected ? (
            <SecondaryButton
              onClick={() => {
                void bridge.db.setPreference('simkl_access_token', 'global', 'STRING', '');
                setSimklConnected(false);
                setSimklStatus('Simkl disconnected.');
              }}
            >
              Disconnect
            </SecondaryButton>
          ) : (
            <PrimaryButton onClick={() => void connectSimkl()}>Connect</PrimaryButton>
          )}
        </div>
        {simklStatus && <div className="text-xs text-[var(--text-secondary)]">{simklStatus}</div>}
        <div className="flex items-center justify-between pt-2 border-t border-white/[0.06]">
          <span className="text-xs text-[var(--text-secondary)]">Simkl Scrobbling</span>
          <AppSwitch
            checked={simklScrobbleEnabled}
            onChange={(v) => updatePref('simklScrobbleEnabled', v)}
            label="Simkl Scrobbling"
          />
        </div>
      </GlassSurface>

      {/* Section 4: Optional Custom BYO API Keys */}
      <GlassSurface radius="card" className="p-5 space-y-3">
        <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--accent-primary)] font-semibold">
          Custom API Keys & Overrides (Optional)
        </div>
        <input
          type="password"
          value={customTmdbApiKey}
          onChange={(e) => updatePref('customTmdbApiKey', e.target.value)}
          placeholder="Optional Custom TMDB API Key (defaults to EIGHT Proxy)"
          className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
        />
        <input
          value={customWorkerUrl}
          onChange={(e) => updatePref('customWorkerUrl', e.target.value)}
          placeholder="Optional Self-Hosted TMDB Worker URL override (https://...)"
          className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
        />
        <input
          type="password"
          value={customSubdlApiKey}
          onChange={(e) => updatePref('customSubdlApiKey', e.target.value)}
          placeholder="Optional Custom SubDL API Key"
          className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
        />
        <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
          <input
            value={customTraktClientId}
            onChange={(e) => updatePref('customTraktClientId', e.target.value)}
            placeholder="Custom Trakt Client ID"
            className="px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
          />
          <input
            type="password"
            value={customTraktClientSecret}
            onChange={(e) => updatePref('customTraktClientSecret', e.target.value)}
            placeholder="Custom Trakt Client Secret"
            className="px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
          />
        </div>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
          <input
            value={customSimklClientId}
            onChange={(e) => updatePref('customSimklClientId', e.target.value)}
            placeholder="Custom Simkl Client ID"
            className="px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
          />
          <input
            type="password"
            value={customFreekzToken}
            onChange={(e) => updatePref('customFreekzToken', e.target.value)}
            placeholder="Custom Freekz Key Token"
            className="px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
          />
        </div>
        <input
          type="password"
          value={githubOtaToken}
          onChange={(e) => updatePref('githubOtaToken', e.target.value)}
          placeholder="GitHub OTA Token (for private repo updates)"
          className="w-full px-3 h-10 rounded-[12px] bg-black/40 border border-white/12 text-xs text-white"
        />
      </GlassSurface>
    </div>
  );
}
