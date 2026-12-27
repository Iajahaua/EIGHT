import { usePreferencesStore } from '../../../state/usePreferencesStore';
import { AppSwitch, FilterChip, GlassSurface } from '../../../components/GlassPrimitives';

export function PlaybackSettingsPage() {
  const {
    defaultQuality,
    seekIntervalSeconds,
    hardwareAcceleration,
    decoderMode,
    audioPassthrough,
    autoPlayNextEpisode,
    nextEpisodeCountdownSeconds,
    autoSkipIntro,
    smartFailoverEnabled,
    preferImax,
    imaxPictureMode,
    autoCropLetterbox,
    subdlLanguage,
    subtitleSizePx,
    subtitleColor,
    subtitleBackgroundEnabled,
    subtitleOutlineEnabled,
    externalPlayerKind,
    updatePref,
  } = usePreferencesStore();

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold text-white">Playback &amp; IMAX (libmpv)</h2>

      <GlassSurface radius="card" className="p-5 space-y-5">
        <div className="space-y-2">
          <div className="text-sm font-semibold text-white">Preferred Auto-Play Resolution</div>
          <div className="flex flex-wrap gap-2">
            {['Auto', '4K', '1440p', '1080p', '720p', '480p'].map((q) => (
              <FilterChip
                key={q}
                active={defaultQuality.toLowerCase() === q.toLowerCase()}
                onClick={() => updatePref('defaultQuality', q)}
              >
                {q}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Seek Step Interval ({seekIntervalSeconds}s)</div>
          <div className="flex gap-2">
            {[5, 10, 15, 30].map((sec) => (
              <FilterChip
                key={sec}
                active={seekIntervalSeconds === sec}
                onClick={() => updatePref('seekIntervalSeconds', sec)}
              >
                {sec}s
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">Video Decoder Mode</div>
          <div className="flex flex-wrap gap-2">
            {(
              [
                ['auto', 'Auto'],
                ['hw', 'Hardware (D3D11/NVDEC)'],
                ['sw', 'Software CPU'],
              ] as const
            ).map(([m, label]) => (
              <FilterChip
                key={m}
                active={decoderMode === m}
                onClick={() => {
                  updatePref('decoderMode', m);
                  updatePref('hardwareAcceleration', m !== 'sw');
                }}
              >
                {label}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Hardware Video Decoding</div>
            <div className="text-xs text-[var(--text-secondary)]">Use GPU acceleration inside libmpv</div>
          </div>
          <AppSwitch
            checked={hardwareAcceleration}
            onChange={(v) => {
              updatePref('hardwareAcceleration', v);
              updatePref('decoderMode', v ? 'hw' : 'sw');
            }}
            label="Hardware Video Decoding"
          />
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">SPDIF / HDMI Audio Passthrough</div>
            <div className="text-xs text-[var(--text-secondary)]">AC3 / EAC3 / DTS / TrueHD bitstream</div>
          </div>
          <AppSwitch
            checked={audioPassthrough}
            onChange={(v) => updatePref('audioPassthrough', v)}
            label="Audio Passthrough"
          />
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Auto-Play Next Episode</div>
            <div className="text-xs text-[var(--text-secondary)]">
              Show {nextEpisodeCountdownSeconds}s countdown before ending credits
            </div>
          </div>
          <AppSwitch
            checked={autoPlayNextEpisode}
            onChange={(v) => updatePref('autoPlayNextEpisode', v)}
            label="Auto-Play Next Episode"
          />
        </div>

        {autoPlayNextEpisode && (
          <div className="space-y-2">
            <div className="text-xs text-[var(--text-secondary)]">Up Next Countdown Duration</div>
            <div className="flex gap-2">
              {[5, 10, 15, 20].map((sec) => (
                <FilterChip
                  key={sec}
                  active={nextEpisodeCountdownSeconds === sec}
                  onClick={() => updatePref('nextEpisodeCountdownSeconds', sec)}
                >
                  {sec}s
                </FilterChip>
              ))}
            </div>
          </div>
        )}

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Auto-Skip Intro</div>
            <div className="text-xs text-[var(--text-secondary)]">Automatically jump over AniSkip intro segments</div>
          </div>
          <AppSwitch
            checked={autoSkipIntro}
            onChange={(v) => updatePref('autoSkipIntro', v)}
            label="Auto-Skip Intro"
          />
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Smart Source Failover</div>
            <div className="text-xs text-[var(--text-secondary)]">Automatically rotate to backup stream on error or stall</div>
          </div>
          <AppSwitch
            checked={smartFailoverEnabled}
            onChange={(v) => updatePref('smartFailoverEnabled', v)}
            label="Smart Source Failover"
          />
        </div>
      </GlassSurface>

      {/* IMAX Enhanced Suite */}
      <GlassSurface radius="card" className="p-5 space-y-4 border border-amber-400/25">
        <div className="text-xs uppercase tracking-[0.16em] text-amber-300 font-semibold">
          IMAX Enhanced Suite
        </div>

        <div className="flex items-center justify-between">
          <div>
            <div className="text-sm font-semibold text-white">Prefer IMAX &amp; Open-Matte Releases</div>
            <div className="text-xs text-[var(--text-secondary)]">
              Boosts IMAX / IMAX Enhanced candidates in automatic stream selection
            </div>
          </div>
          <AppSwitch
            checked={preferImax}
            onChange={(v) => updatePref('preferImax', v)}
            label="Prefer IMAX Releases"
          />
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">Original Framing Only (No Crop / Stretch)</div>
            <div className="text-xs text-[var(--text-secondary)]">
              Real IMAX &amp; Open Matte releases keep native aspect ratio without artificial cropping
            </div>
          </div>
          <AppSwitch
            checked={autoCropLetterbox}
            onChange={(v) => updatePref('autoCropLetterbox', v)}
            label="Auto-Crop Letterbox"
          />
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
          <div>
            <div className="text-sm font-semibold text-white">IMAX Cinema HDR Picture Profile</div>
            <div className="text-xs text-[var(--text-secondary)]">
              Applies libmpv cinema contrast, saturation, and highlight rolloff
            </div>
          </div>
          <AppSwitch
            checked={imaxPictureMode}
            onChange={(v) => updatePref('imaxPictureMode', v)}
            label="IMAX Cinema HDR Picture"
          />
        </div>
      </GlassSurface>

      <GlassSurface radius="card" className="p-5 space-y-4">
        <div className="space-y-2">
          <div className="text-sm font-semibold text-white">Default SubDL Subtitle Language</div>
          <div className="flex flex-wrap gap-2">
            {[
              ['en', 'English'],
              ['hi', 'Hindi'],
              ['en,hi', 'English + Hindi'],
              ['all', 'All Languages'],
              ['es', 'Spanish'],
              ['ar', 'Arabic'],
              ['ja', 'Japanese'],
            ].map(([code, lbl]) => (
              <FilterChip
                key={code}
                active={subdlLanguage === code}
                onClick={() => updatePref('subdlLanguage', code)}
              >
                {lbl}
              </FilterChip>
            ))}
          </div>
        </div>

        <div className="space-y-3 pt-3 border-t border-white/[0.06]">
          <div className="text-sm font-semibold text-white">Global Subtitle Styling</div>
          <div className="flex flex-wrap items-center gap-2">
            {[18, 22, 26, 30, 36].map((px) => (
              <FilterChip
                key={px}
                active={subtitleSizePx === px}
                onClick={() => updatePref('subtitleSizePx', px)}
              >
                {px}px
              </FilterChip>
            ))}
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {[
              ['#FFFFFF', 'White'],
              ['#EAB308', 'Yellow'],
              ['#9CA3B2', 'Silver'],
              ['#38BDF8', 'Sky'],
            ].map(([hex, label]) => (
              <FilterChip
                key={hex}
                active={subtitleColor.toUpperCase() === hex}
                onClick={() => updatePref('subtitleColor', hex)}
              >
                {label}
              </FilterChip>
            ))}
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <span className="text-xs text-[var(--text-secondary)]">Subtitle Background Box</span>
            <AppSwitch
              checked={subtitleBackgroundEnabled}
              onChange={(v) => updatePref('subtitleBackgroundEnabled', v)}
              label="Subtitle Background Box"
            />
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <span className="text-xs text-[var(--text-secondary)]">Subtitle Edge Outline</span>
            <AppSwitch
              checked={subtitleOutlineEnabled}
              onChange={(v) => updatePref('subtitleOutlineEnabled', v)}
              label="Subtitle Edge Outline"
            />
          </div>
        </div>

        <div className="pt-3 border-t border-white/[0.06] space-y-2">
          <div className="text-sm font-semibold text-white">External Desktop Player</div>
          <div className="flex gap-2">
            {(['vlc', 'mpv', 'mpc_hc'] as const).map((kind) => (
              <FilterChip
                key={kind}
                active={externalPlayerKind === kind}
                onClick={() => updatePref('externalPlayerKind', kind)}
              >
                {kind === 'mpc_hc' ? 'MPC-HC' : kind.toUpperCase()}
              </FilterChip>
            ))}
          </div>
        </div>
      </GlassSurface>
    </div>
  );
}
