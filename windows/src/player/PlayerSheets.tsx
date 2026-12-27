import { useMemo, useState } from 'react';
import { open as openFileDialog } from '@tauri-apps/plugin-dialog';
import {
  bridge,
  type StreamSource,
  type StreamSubtitle,
  type StremioSubtitleItem,
  type SubDlSubtitleTrack,
} from '../bridge/tauriBridge';
import type { EvaluatedStreamOption } from '../streams/streamEngine';
import {
  buildDspPresetString,
  usePlayerStore,
  type AspectMode,
  type DialogueBoostLevel,
  type SleepTimerMode,
} from '../state/usePlayerStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';
import { FilterChip, SecondaryButton } from '../components/GlassPrimitives';
import { PlayerSidePanel } from './PlayerSidePanel';
import {
  Check,
  Clock,
  Crop,
  ExternalLink,
  FolderOpen,
  LockClosedIcon,
  Minus,
  Moon,
  Plus,
  Sparkles,
} from '../components/ByngeIcons';

const SUBDL_LANGUAGES: Array<{ code: string; label: string }> = [
  { code: 'en', label: 'English (en)' },
  { code: 'hi', label: 'Hindi (hi)' },
  { code: 'en,hi', label: 'English + Hindi' },
  { code: 'all', label: 'All Languages' },
  { code: 'es', label: 'Spanish (es)' },
  { code: 'fr', label: 'French (fr)' },
  { code: 'de', label: 'German (de)' },
  { code: 'ar', label: 'Arabic (ar)' },
  { code: 'ja', label: 'Japanese (ja)' },
  { code: 'ko', label: 'Korean (ko)' },
  { code: 'pt', label: 'Portuguese (pt)' },
  { code: 'tr', label: 'Turkish (tr)' },
  { code: 'id', label: 'Indonesian (id)' },
  { code: 'it', label: 'Italian (it)' },
];

const LANG_NAMES: Record<string, string> = {
  en: 'English',
  eng: 'English',
  hi: 'Hindi',
  hin: 'Hindi',
  ta: 'Tamil',
  tam: 'Tamil',
  te: 'Telugu',
  tel: 'Telugu',
  ml: 'Malayalam',
  mal: 'Malayalam',
  kn: 'Kannada',
  kan: 'Kannada',
  pa: 'Punjabi',
  pan: 'Punjabi',
  bn: 'Bengali',
  ben: 'Bengali',
  mr: 'Marathi',
  mar: 'Marathi',
  ja: 'Japanese',
  jpn: 'Japanese',
  ko: 'Korean',
  kor: 'Korean',
  ar: 'Arabic',
  ara: 'Arabic',
  es: 'Spanish',
  spa: 'Spanish',
  fr: 'French',
  fre: 'French',
  fra: 'French',
  de: 'German',
  ger: 'German',
  deu: 'German',
  it: 'Italian',
  ita: 'Italian',
  pt: 'Portuguese',
  por: 'Portuguese',
  ru: 'Russian',
  rus: 'Russian',
  tr: 'Turkish',
  tur: 'Turkish',
  id: 'Indonesian',
  ind: 'Indonesian',
  zh: 'Chinese',
  chi: 'Chinese',
  zho: 'Chinese',
  und: 'Default',
};

function formatLangName(codeOrLabel?: string | null): string {
  const clean = (codeOrLabel ?? '').trim();
  if (!clean) return 'Unknown';
  const mapped = LANG_NAMES[clean.toLowerCase()];
  if (mapped) return mapped;
  return clean.length <= 3 ? clean.toUpperCase() : clean;
}

type SourceFilter = 'all' | 'debrid' | 'p2p' | 'imax' | '4k' | '1080p' | '720p';
type SourceSort = 'best' | 'size_desc' | 'size_asc' | 'seeders' | 'latency';

const SUBTITLE_COLORS: Array<{ hex: string; label: string }> = [
  { hex: '#FFFFFF', label: 'White' },
  { hex: '#FACC15', label: 'Yellow' },
  { hex: '#38BDF8', label: 'Cyan' },
  { hex: '#4ADE80', label: 'Green' },
];

export function PlayerSheets({
  title,
  mediaId,
  tmdbId,
  imdbId,
  mediaType,
  seasonNumber,
  episodeNumber,
  currentUrl,
  candidates,
  evaluatedOptions = [],
  activeSubtitles = [],
  stremioSubtitles = [],
  resolverProgress = null,
  onSwitchSource,
}: {
  title: string;
  mediaId: string;
  tmdbId?: number | null;
  imdbId?: string | null;
  mediaType: string;
  seasonNumber?: number;
  episodeNumber?: number;
  currentUrl: string;
  candidates: StreamSource[];
  evaluatedOptions?: EvaluatedStreamOption[];
  activeSubtitles?: StreamSubtitle[];
  stremioSubtitles?: StremioSubtitleItem[];
  resolverProgress?: { done: number; total: number } | null;
  onSwitchSource: (stream: StreamSource, opt?: EvaluatedStreamOption) => void;
}) {
  const activeSheet = usePlayerStore((s) => s.activeSheet);
  const setActiveSheet = usePlayerStore((s) => s.setActiveSheet);
  const setLocked = usePlayerStore((s) => s.setLocked);
  const tracks = usePlayerStore((s) => s.tracks);
  const activeSubId = usePlayerStore((s) => s.activeSubId);
  const activeAudioId = usePlayerStore((s) => s.activeAudioId);
  const speed = usePlayerStore((s) => s.speed);
  const audioDelayMs = usePlayerStore((s) => s.audioDelayMs);
  const subDelayMs = usePlayerStore((s) => s.subDelayMs);
  const aspectMode = usePlayerStore((s) => s.aspectMode);
  const dialogueBoost = usePlayerStore((s) => s.dialogueBoost);
  const nightModeDrc = usePlayerStore((s) => s.nightModeDrc);
  const imaxTheaterAudio = usePlayerStore((s) => s.imaxTheaterAudio);
  const isSearchingStreams = usePlayerStore((s) => s.isSearchingStreams);
  const sleepTimerMode = usePlayerStore((s) => s.sleepTimerMode);
  const sleepSecondsLeft = usePlayerStore((s) => s.sleepSecondsLeft);
  const setMpvUpdate = usePlayerStore((s) => s.setMpvUpdate);

  const {
    subtitleSizePx,
    subtitleColor,
    subtitleBackgroundEnabled,
    subtitleOutlineEnabled,
    subdlLanguage,
    customSubdlApiKey,
    externalPlayerKind,
    defaultQuality,
    decoderMode,
    imaxPictureMode,
    autoCropLetterbox,
    seekIntervalSeconds,
    smartFailoverEnabled,
    updatePref,
  } = usePreferencesStore();

  const [subdlResults, setSubdlResults] = useState<SubDlSubtitleTrack[]>([]);
  const [subdlLoading, setSubdlLoading] = useState(false);
  const [sheetError, setSheetError] = useState<string | null>(null);
  const [sourceFilter, setSourceFilter] = useState<SourceFilter>('all');
  const [langFilter, setLangFilter] = useState<string>('all');
  const [sourceSort, setSourceSort] = useState<SourceSort>('best');
  const [activeExtSubUrl, setActiveExtSubUrl] = useState<string | null>(null);

  const audioTracks = useMemo(() => tracks.filter((t) => t.trackType === 'audio'), [tracks]);
  const subTracks = useMemo(() => tracks.filter((t) => t.trackType === 'sub'), [tracks]);

  const availableStreamLangs = useMemo(() => {
    const langBest = new Map<string, EvaluatedStreamOption>();
    for (const opt of evaluatedOptions) {
      for (const code of opt.audioLangs) {
        if (!langBest.has(code)) {
          langBest.set(code, opt);
        }
      }
      if (opt.isMultiAudio && !langBest.has('multi')) {
        langBest.set('multi', opt);
      }
    }
    return Array.from(langBest.entries()).map(([code, bestOpt]) => ({
      code,
      label: code === 'multi' ? 'Multi-Audio' : formatLangName(code),
      count: evaluatedOptions.filter((o) =>
        code === 'multi' ? o.isMultiAudio : o.audioLangs.includes(code)
      ).length,
      bestOpt,
    }));
  }, [evaluatedOptions]);

  const imaxStreamOptions = useMemo(
    () => evaluatedOptions.filter((o) => o.isImax),
    [evaluatedOptions]
  );

  const combinedOnlineSubs = useMemo(() => {
    const merged: Array<{ url: string; lang: string; label: string; headers?: Record<string, string>; source: string }> = [];
    const seen = new Set<string>();
    for (const s of activeSubtitles) {
      if (!s.url || seen.has(s.url)) continue;
      seen.add(s.url);
      merged.push({
        url: s.url,
        lang: s.lang || 'en',
        label: s.label || `${formatLangName(s.lang)} (Provider)`,
        headers: s.headers,
        source: 'Provider',
      });
    }
    for (const s of stremioSubtitles) {
      if (!s.url || seen.has(s.url)) continue;
      seen.add(s.url);
      merged.push({
        url: s.url,
        lang: s.lang || 'en',
        label: s.label || `${formatLangName(s.lang)} (OpenSubtitles)`,
        source: 'Addon',
      });
    }
    return merged;
  }, [activeSubtitles, stremioSubtitles]);

  const close = () => {
    setSheetError(null);
    setActiveSheet('none');
  };

  const setSleepTimer = (mode: SleepTimerMode) => {
    const secs = mode === 'off' || mode === 'episode' ? null : Number(mode) * 60;
    setMpvUpdate({ sleepTimerMode: mode, sleepSecondsLeft: secs });
  };

  const applyDsp = (nextDialogue: DialogueBoostLevel, nextNight: boolean, nextImax: boolean) => {
    const dspStr = buildDspPresetString(nextDialogue, nextNight, nextImax);
    setMpvUpdate({
      dialogueBoost: nextDialogue,
      nightModeDrc: nextNight,
      imaxTheaterAudio: nextImax,
    });
    void bridge.player.setDsp(dspStr);
  };

  const applySubStyle = (
    nextSize: number,
    nextColor: string,
    nextBg: boolean,
    nextOutline: boolean
  ) => {
    const clamped = Math.max(12, Math.min(34, nextSize));
    updatePref('subtitleSizePx', clamped);
    updatePref('subtitleColor', nextColor);
    updatePref('subtitleBackgroundEnabled', nextBg);
    updatePref('subtitleOutlineEnabled', nextOutline);
    void bridge.player.setSubStyle({
      sizePx: clamped,
      color: nextColor,
      background: nextBg,
      outline: nextOutline,
    });
  };

  const searchSubdl = async () => {
    setSubdlLoading(true);
    setSheetError(null);
    try {
      const numericTmdb = extractNumericTmdbId(mediaId, tmdbId);
      const list = await bridge.catalogs.searchSubdl({
        tmdbId: numericTmdb != null ? String(numericTmdb) : undefined,
        imdbId: imdbId || undefined,
        mediaType,
        season: seasonNumber,
        episode: episodeNumber,
        language: subdlLanguage || 'en',
        customSubdlKey: customSubdlApiKey || undefined,
      });
      setSubdlResults(list);
      if (list.length === 0) {
        setSheetError('No matching subtitles found on SubDL.');
      }
    } catch (e) {
      setSheetError(e instanceof Error ? e.message : 'SubDL search failed');
    } finally {
      setSubdlLoading(false);
    }
  };

  const pickLocalSub = async () => {
    setSheetError(null);
    try {
      const chosen = await openFileDialog({
        filters: [{ name: 'Subtitles', extensions: ['srt', 'ass', 'ssa', 'vtt', 'zip'] }],
      });
      if (typeof chosen === 'string' && chosen) {
        await bridge.player.addExternalSub(chosen);
        close();
      }
    } catch (e) {
      setSheetError(e instanceof Error ? e.message : 'Failed loading subtitle file');
    }
  };

  const sourceCounts = useMemo(() => {
    return {
      all: evaluatedOptions.length,
      debrid: evaluatedOptions.filter((o) => o.isCachedDebrid || o.isDirect).length,
      p2p: evaluatedOptions.filter((o) => o.stream.isTorrent && !o.isCachedDebrid).length,
      imax: evaluatedOptions.filter((o) => o.isImax).length,
      '4k': evaluatedOptions.filter((o) => o.height >= 2160).length,
      '1080p': evaluatedOptions.filter((o) => o.height === 1080).length,
      '720p': evaluatedOptions.filter((o) => o.height === 720).length,
    };
  }, [evaluatedOptions]);

  const filteredSortedOptions = useMemo(() => {
    const filtered = evaluatedOptions.filter((o) => {
      if (sourceFilter === 'debrid' && !(o.isCachedDebrid || o.isDirect)) return false;
      if (sourceFilter === 'p2p' && !(o.stream.isTorrent && !o.isCachedDebrid)) return false;
      if (sourceFilter === 'imax' && !o.isImax) return false;
      if (sourceFilter === '4k' && o.height < 2160) return false;
      if (sourceFilter === '1080p' && o.height !== 1080) return false;
      if (sourceFilter === '720p' && o.height !== 720) return false;
      if (langFilter === 'multi') return o.isMultiAudio;
      if (langFilter !== 'all') return o.audioLangs.includes(langFilter) || o.isMultiAudio;
      return true;
    });
    return [...filtered].sort((a, b) => {
      if (sourceSort === 'size_desc') return b.sizeGb - a.sizeGb;
      if (sourceSort === 'size_asc') return (a.sizeGb || 999) - (b.sizeGb || 999);
      if (sourceSort === 'seeders') return (b.stream.seeders ?? 0) - (a.stream.seeders ?? 0);
      if (sourceSort === 'latency') {
        const la = a.latencyMs > 0 ? a.latencyMs : 99999;
        const lb = b.latencyMs > 0 ? b.latencyMs : 99999;
        return la - lb;
      }
      return (b.finalScore ?? b.matchScore) - (a.finalScore ?? a.matchScore);
    });
  }, [evaluatedOptions, langFilter, sourceFilter, sourceSort]);

  const bestPick = filteredSortedOptions[0] ?? null;
  const listOptions = useMemo(
    () =>
      bestPick && sourceSort === 'best' && sourceFilter === 'all' && langFilter === 'all'
        ? filteredSortedOptions.filter((o) => o.id !== bestPick.id)
        : filteredSortedOptions,
    [bestPick, filteredSortedOptions, langFilter, sourceFilter, sourceSort]
  );

  const qualityFilteredOptions = useMemo(() => {
    const targetH =
      defaultQuality === '4K'
        ? 2160
        : defaultQuality === '1440p'
          ? 1440
          : defaultQuality === '1080p'
            ? 1080
            : defaultQuality === '720p'
              ? 720
              : defaultQuality === '480p'
                ? 480
                : 0;
    if (targetH === 0) return evaluatedOptions.slice(0, 8);
    return evaluatedOptions.filter((o) => o.height === targetH || o.height === 0).slice(0, 8);
  }, [defaultQuality, evaluatedOptions]);

  return (
    <>
      {/* 1. Sources Sheet */}
      <PlayerSidePanel open={activeSheet === 'sources'} title="Stream Sources" onClose={close}>
        <div className="space-y-4">
          {evaluatedOptions.length > 0 ? (
            <>
              <div className="flex flex-wrap gap-1.5">
                {(
                  [
                    ['all', `All (${sourceCounts.all})`],
                    ['debrid', `Direct/RD (${sourceCounts.debrid})`],
                    ['p2p', `P2P (${sourceCounts.p2p})`],
                    ...(sourceCounts.imax > 0 ? [['imax', `IMAX (${sourceCounts.imax})`]] : []),
                    ['4k', `4K (${sourceCounts['4k']})`],
                    ['1080p', `1080p (${sourceCounts['1080p']})`],
                    ['720p', `720p (${sourceCounts['720p']})`],
                  ] as Array<[SourceFilter, string]>
                ).map(([key, label]) => (
                  <FilterChip key={key} active={sourceFilter === key} onClick={() => setSourceFilter(key)}>
                    {label}
                  </FilterChip>
                ))}
              </div>

              {availableStreamLangs.length > 0 && (
                <div className="flex flex-wrap gap-1.5">
                  <FilterChip active={langFilter === 'all'} onClick={() => setLangFilter('all')}>
                    All Languages
                  </FilterChip>
                  {availableStreamLangs.map((lang) => (
                    <FilterChip
                      key={lang.code}
                      active={langFilter === lang.code}
                      onClick={() => setLangFilter(lang.code)}
                    >
                      {lang.label} ({lang.count})
                    </FilterChip>
                  ))}
                </div>
              )}

              <div className="flex items-center justify-between gap-2">
                <span className="text-[11px] uppercase tracking-[0.12em] text-[var(--text-secondary)]">
                  Sort by
                </span>
                <select
                  aria-label="Sort sources"
                  value={sourceSort}
                  onChange={(e) => setSourceSort(e.target.value as SourceSort)}
                  className="bg-white/8 border border-white/15 rounded-lg px-2.5 py-1 text-xs text-white outline-none"
                >
                  <option value="best" className="bg-[#0B0E14]">Best Match</option>
                  <option value="size_desc" className="bg-[#0B0E14]">Size: Largest</option>
                  <option value="size_asc" className="bg-[#0B0E14]">Size: Smallest</option>
                  <option value="seeders" className="bg-[#0B0E14]">Seeders</option>
                  <option value="latency" className="bg-[#0B0E14]">Lowest Latency</option>
                </select>
              </div>

              {bestPick && sourceSort === 'best' && sourceFilter === 'all' && langFilter === 'all' && (
                <button
                  type="button"
                  onClick={() => {
                    onSwitchSource(bestPick.stream, bestPick);
                    close();
                  }}
                  className={`w-full p-3.5 rounded-[16px] border text-left cursor-pointer space-y-1.5 ${
                    bestPick.stream.url === currentUrl
                      ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/18 text-white'
                      : 'border-amber-400/35 bg-amber-500/10 text-white hover:bg-amber-500/18'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full bg-amber-400/20 text-amber-300 flex items-center gap-1">
                      <Sparkles size={10} /> Recommended
                    </span>
                    <span className="text-xs font-bold text-[var(--accent-primary)]">
                      {bestPick.resolutionLabel}
                    </span>
                  </div>
                  <div className="text-xs font-semibold truncate">{bestPick.stream.name}</div>
                  <div className="text-[11px] text-[var(--text-secondary)] truncate">{bestPick.stream.title}</div>
                  {bestPick.audioLangs.length > 0 && (
                    <div className="flex flex-wrap gap-1 pt-0.5">
                      {bestPick.audioLangs.slice(0, 4).map((l) => (
                        <span key={l} className="px-1.5 py-0.5 rounded bg-white/10 text-[9px] font-semibold text-white/90 uppercase">
                          {formatLangName(l)}
                        </span>
                      ))}
                    </div>
                  )}
                </button>
              )}

              <div className="space-y-2">
                {listOptions.map((opt) => {
                  const s = opt.stream;
                  const active = s.url === currentUrl;
                  return (
                    <button
                      key={opt.id}
                      type="button"
                      onClick={() => {
                        onSwitchSource(s, opt);
                        close();
                      }}
                      className={`w-full p-3 rounded-[14px] border text-left cursor-pointer space-y-1.5 ${
                        active
                          ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                          : 'border-white/10 bg-white/[0.04] text-[var(--text-secondary)] hover:text-white'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-semibold text-white truncate">
                          {s.name}
                        </span>
                        <span className="text-[10px] font-bold px-2 py-0.5 rounded bg-white/10 text-white shrink-0">
                          {opt.resolutionLabel}
                        </span>
                      </div>
                      <div className="text-[11px] opacity-75 truncate">{s.title}</div>
                      <div className="flex flex-wrap items-center gap-1.5 text-[10px]">
                        {opt.isImax && (
                          <span className="px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-300 font-bold">IMAX</span>
                        )}
                        {opt.isCachedDebrid && (
                          <span className="px-1.5 py-0.5 rounded bg-emerald-500/20 text-emerald-300 font-bold">RD+</span>
                        )}
                        {opt.audioLangs.slice(0, 3).map((l) => (
                          <span key={l} className="px-1.5 py-0.5 rounded bg-sky-500/15 text-sky-200 font-semibold">
                            {formatLangName(l)}
                          </span>
                        ))}
                        {opt.techTags.slice(0, 3).map((tag) => (
                          <span key={tag} className="px-1.5 py-0.5 rounded bg-white/8 text-white/80">
                            {tag}
                          </span>
                        ))}
                        {opt.sizeGb > 0 && (
                          <span className="text-white/60">{opt.sizeGb.toFixed(1)} GB</span>
                        )}
                        {opt.latencyMs > 0 && (
                          <span className="text-emerald-300">{opt.latencyMs}ms</span>
                        )}
                        {(s.seeders ?? 0) > 0 && (
                          <span className="text-sky-300">{s.seeders} seeds</span>
                        )}
                      </div>
                    </button>
                  );
                })}
              </div>
            </>
          ) : (
            <div className="space-y-2.5">
              {candidates.map((s, idx) => (
                <button
                  key={`${s.url}-${idx}`}
                  type="button"
                  onClick={() => {
                    onSwitchSource(s);
                    close();
                  }}
                  className={`w-full p-3 rounded-[14px] border text-left cursor-pointer ${
                    s.url === currentUrl
                      ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                      : 'border-white/10 bg-white/[0.04] text-[var(--text-secondary)] hover:text-white'
                  }`}
                >
                  <div className="text-xs font-semibold">
                    {s.name} {s.quality ? `· ${s.quality}` : ''}
                  </div>
                  <div className="text-[11px] opacity-75 truncate">{s.title}</div>
                </button>
              ))}
            </div>
          )}

          {isSearchingStreams && (
            <div className="p-2.5 rounded-xl bg-white/[0.04] border border-white/10 text-[11px] text-[var(--text-secondary)] flex items-center justify-between">
              <span>Finding more sources...</span>
              {resolverProgress && (
                <span className="tabular-nums text-[var(--accent-primary)] font-semibold">
                  {resolverProgress.done}/{resolverProgress.total}
                </span>
              )}
            </div>
          )}
        </div>
      </PlayerSidePanel>

      {/* 2. Audio & DSP Sheet */}
      <PlayerSidePanel open={activeSheet === 'audio'} title="Audio & DSP" onClose={close}>
        <div className="space-y-5">
          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Audio Tracks (Current Stream)
            </div>
            {audioTracks.length === 0 ? (
              <div className="text-xs text-[var(--text-tertiary)]">Default Stream Audio</div>
            ) : (
              audioTracks.map((t) => {
                const isSelected = (activeAudioId ?? audioTracks.find((x) => x.selected)?.id) === t.id;
                const displayName =
                  t.title && t.lang
                    ? `${t.title} (${formatLangName(t.lang)})`
                    : t.title || (t.lang ? formatLangName(t.lang) : `Audio #${t.id}`);
                return (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => {
                      setMpvUpdate({ activeAudioId: t.id });
                      void bridge.player.setAudioTrack(t.id);
                    }}
                    className={`w-full p-2.5 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                      isSelected
                        ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                        : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
                    }`}
                  >
                    <span className="truncate">{displayName}</span>
                    {isSelected && <Check size={14} />}
                  </button>
                );
              })
            )}
          </div>

          {availableStreamLangs.length > 0 && (
            <div className="space-y-2">
              <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
                Switch Stream Language ({availableStreamLangs.length})
              </div>
              <div className="flex flex-wrap gap-1.5">
                {availableStreamLangs.map((lang) => {
                  const active = lang.bestOpt.stream.url === currentUrl;
                  return (
                    <FilterChip
                      key={lang.code}
                      active={active}
                      onClick={() => {
                        onSwitchSource(lang.bestOpt.stream, lang.bestOpt);
                        close();
                      }}
                    >
                      {lang.label} ({lang.count})
                    </FilterChip>
                  );
                })}
                {imaxStreamOptions.length > 0 && (
                  <FilterChip
                    active={imaxStreamOptions[0].stream.url === currentUrl}
                    onClick={() => {
                      onSwitchSource(imaxStreamOptions[0].stream, imaxStreamOptions[0]);
                      close();
                    }}
                  >
                    IMAX Edition ({imaxStreamOptions.length})
                  </FilterChip>
                )}
              </div>
            </div>
          )}

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Dialogue Clarity Boost
            </div>
            <div className="flex flex-wrap gap-1.5">
              {(
                [
                  ['off', 'Off'],
                  ['low', 'Low (+3dB)'],
                  ['medium', 'Med (+6dB)'],
                  ['high', 'High (+9dB)'],
                ] as Array<[DialogueBoostLevel, string]>
              ).map(([lvl, label]) => (
                <FilterChip
                  key={lvl}
                  active={dialogueBoost === lvl}
                  onClick={() => applyDsp(lvl, nightModeDrc, imaxTheaterAudio)}
                >
                  {label}
                </FilterChip>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Sound Processing
            </div>
            <button
              type="button"
              onClick={() => applyDsp(dialogueBoost, !nightModeDrc, imaxTheaterAudio)}
              className={`w-full p-3 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                nightModeDrc
                  ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                  : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
              }`}
            >
              <div>
                <div className="font-semibold text-white flex items-center gap-1.5">
                  <Moon size={13} /> Night Mode (DRC)
                </div>
                <div className="text-[11px] opacity-75">Compresses loud explosions and boosts whispers</div>
              </div>
              <span className="font-bold">{nightModeDrc ? 'ON' : 'OFF'}</span>
            </button>

            <button
              type="button"
              onClick={() => applyDsp(dialogueBoost, nightModeDrc, !imaxTheaterAudio)}
              className={`w-full p-3 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                imaxTheaterAudio
                  ? 'border-amber-400/50 bg-amber-500/15 text-white'
                  : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
              }`}
            >
              <div>
                <div className="font-semibold text-amber-200 flex items-center gap-1.5">
                  <Sparkles size={13} /> IMAX Theater Soundstage
                </div>
                <div className="text-[11px] opacity-75">Sub-bass floor warmth + panoramic EQ</div>
              </div>
              <span className="font-bold">{imaxTheaterAudio ? 'ON' : 'OFF'}</span>
            </button>
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Audio Delay: {audioDelayMs} ms
            </div>
            <div className="flex items-center gap-2">
              {[-250, -50, 0, 50, 250].map((delta) => (
                <button
                  key={delta}
                  type="button"
                  onClick={() => {
                    const next = delta === 0 ? 0 : audioDelayMs + delta;
                    setMpvUpdate({ audioDelayMs: next });
                    void bridge.player.setDelays(next, subDelayMs);
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-white/8 text-[11px] text-white hover:bg-white/15 cursor-pointer"
                >
                  {delta === 0 ? 'Reset' : `${delta > 0 ? '+' : ''}${delta}`}
                </button>
              ))}
            </div>
          </div>
        </div>
      </PlayerSidePanel>

      {/* 3. Subtitles Sheet */}
      <PlayerSidePanel open={activeSheet === 'subtitles'} title="Subtitles" onClose={close}>
        <div className="space-y-5">
          <div className="space-y-2">
            <button
              type="button"
              onClick={() => {
                setActiveExtSubUrl(null);
                setMpvUpdate({ activeSubId: null });
                void bridge.player.setSubTrack(null);
              }}
              className={`w-full p-2.5 rounded-[12px] border text-left text-xs font-semibold cursor-pointer ${
                activeSubId === null && !activeExtSubUrl
                  ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                  : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
              }`}
            >
              Off
            </button>

            {subTracks.map((t) => (
              <button
                key={t.id}
                type="button"
                onClick={() => {
                  setActiveExtSubUrl(null);
                  setMpvUpdate({ activeSubId: t.id });
                  void bridge.player.setSubTrack(t.id);
                }}
                className={`w-full p-2.5 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                  activeSubId === t.id
                    ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                    : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
                }`}
              >
                <span className="truncate">
                  {t.title && t.lang
                    ? `${t.title} (${formatLangName(t.lang)})`
                    : t.title || (t.lang ? formatLangName(t.lang) : `Subtitle #${t.id}`)}
                </span>
                {activeSubId === t.id && <Check size={14} />}
              </button>
            ))}

            {combinedOnlineSubs.length > 0 && (
              <div className="space-y-1.5 pt-2">
                <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
                  Provider & Addon Subtitles ({combinedOnlineSubs.length})
                </div>
                <div className="space-y-1.5 max-h-44 overflow-y-auto pr-1">
                  {combinedOnlineSubs.map((sub, i) => (
                    <button
                      key={`${sub.url}-${i}`}
                      type="button"
                      onClick={() => {
                        setSheetError(null);
                        setActiveExtSubUrl(sub.url);
                        void bridge.player
                          .addExternalSub(sub.url, sub.headers)
                          .catch((e) => setSheetError(e instanceof Error ? e.message : 'Failed loading subtitle'));
                      }}
                      className={`w-full p-2.5 rounded-[10px] border text-left text-[11px] flex items-center justify-between cursor-pointer ${
                        activeExtSubUrl === sub.url
                          ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                          : 'border-white/10 bg-white/[0.04] hover:bg-white/10 text-white'
                      }`}
                    >
                      <span className="truncate">{sub.label}</span>
                      <span className="text-[10px] text-[var(--text-secondary)] shrink-0 ml-2">{sub.source}</span>
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              SubDL Online Search ({SUBDL_LANGUAGES.length} languages)
            </div>
            <div className="flex items-center gap-2">
              <select
                aria-label="SubDL Language"
                value={subdlLanguage}
                onChange={(e) => updatePref('subdlLanguage', e.target.value)}
                className="flex-1 bg-white/8 border border-white/15 rounded-xl px-2.5 py-2 text-xs text-white outline-none"
              >
                {SUBDL_LANGUAGES.map((l) => (
                  <option key={l.code} value={l.code} className="bg-[#0B0E14]">
                    {l.label}
                  </option>
                ))}
              </select>
              <SecondaryButton className="h-9 px-3 text-xs shrink-0" onClick={() => void searchSubdl()} disabled={subdlLoading}>
                {subdlLoading ? 'Searching...' : 'Search SubDL'}
              </SecondaryButton>
            </div>
            <SecondaryButton className="w-full h-8 text-xs" onClick={() => void pickLocalSub()}>
              <FolderOpen size={13} /> Local File (.srt/.ass/.zip)
            </SecondaryButton>
          </div>

          {sheetError && <div className="text-xs text-[#FF453A]">{sheetError}</div>}
          {subdlResults.length > 0 && (
            <div className="space-y-1.5 max-h-44 overflow-y-auto pr-1">
              {subdlResults.map((sub, i) => (
                <button
                  key={`${sub.url}-${i}`}
                  type="button"
                  onClick={() => {
                    setSheetError(null);
                    setActiveExtSubUrl(sub.url);
                    void bridge.player
                      .addExternalSub(sub.url)
                      .catch((e) => setSheetError(e instanceof Error ? e.message : 'Failed adding subtitle'));
                  }}
                  className={`w-full p-2 rounded-[10px] border text-left text-[11px] flex items-center justify-between cursor-pointer ${
                    activeExtSubUrl === sub.url
                      ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                      : 'border-transparent bg-white/[0.04] hover:bg-white/10 text-white'
                  }`}
                >
                  <span className="truncate">{sub.label}</span>
                  {activeExtSubUrl === sub.url && <Check size={12} />}
                </button>
              ))}
            </div>
          )}

          <div className="space-y-3 pt-2 border-t border-white/10">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Subtitle Presets & Style
            </div>
            <div className="flex flex-wrap gap-1.5">
              <FilterChip
                active={subtitleSizePx === 18 && subtitleColor === '#FFFFFF' && !subtitleBackgroundEnabled}
                onClick={() => applySubStyle(18, '#FFFFFF', false, true)}
              >
                Default
              </FilterChip>
              <FilterChip
                active={subtitleSizePx === 22 && subtitleColor === '#FFFFFF' && !subtitleBackgroundEnabled}
                onClick={() => applySubStyle(22, '#FFFFFF', false, true)}
              >
                Large
              </FilterChip>
              <FilterChip
                active={subtitleColor === '#FACC15' && subtitleBackgroundEnabled}
                onClick={() => applySubStyle(22, '#FACC15', true, true)}
              >
                High Contrast
              </FilterChip>
            </div>

            <div className="flex items-center justify-between gap-2 bg-white/[0.04] rounded-xl px-3 py-2">
              <span className="text-xs text-[var(--text-secondary)]">Size</span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  aria-label="Decrease subtitle size"
                  onClick={() => applySubStyle(subtitleSizePx - 2, subtitleColor, subtitleBackgroundEnabled, subtitleOutlineEnabled)}
                  className="w-7 h-7 rounded-lg bg-white/10 flex items-center justify-center text-white cursor-pointer"
                >
                  <Minus size={13} />
                </button>
                <span className="text-xs font-semibold text-white w-10 text-center tabular-nums">
                  {subtitleSizePx}px
                </span>
                <button
                  type="button"
                  aria-label="Increase subtitle size"
                  onClick={() => applySubStyle(subtitleSizePx + 2, subtitleColor, subtitleBackgroundEnabled, subtitleOutlineEnabled)}
                  className="w-7 h-7 rounded-lg bg-white/10 flex items-center justify-center text-white cursor-pointer"
                >
                  <Plus size={13} />
                </button>
              </div>
            </div>

            <div className="flex items-center justify-between gap-2">
              <span className="text-xs text-[var(--text-secondary)]">Color</span>
              <div className="flex items-center gap-2">
                {SUBTITLE_COLORS.map((c) => (
                  <button
                    key={c.hex}
                    type="button"
                    aria-label={`Subtitle color ${c.label}`}
                    onClick={() => applySubStyle(subtitleSizePx, c.hex, subtitleBackgroundEnabled, subtitleOutlineEnabled)}
                    className={`w-6 h-6 rounded-full border-2 cursor-pointer ${
                      subtitleColor.toUpperCase() === c.hex ? 'border-[var(--accent-primary)] scale-110' : 'border-white/25'
                    }`}
                    style={{ backgroundColor: c.hex }}
                  />
                ))}
              </div>
            </div>

            <div className="flex gap-2">
              <FilterChip
                active={subtitleBackgroundEnabled}
                onClick={() => applySubStyle(subtitleSizePx, subtitleColor, !subtitleBackgroundEnabled, subtitleOutlineEnabled)}
              >
                Dark Box
              </FilterChip>
              <FilterChip
                active={subtitleOutlineEnabled}
                onClick={() => applySubStyle(subtitleSizePx, subtitleColor, subtitleBackgroundEnabled, !subtitleOutlineEnabled)}
              >
                Outline
              </FilterChip>
            </div>
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Subtitle Delay: {subDelayMs} ms
            </div>
            <div className="flex items-center gap-2">
              {[-250, -50, 0, 50, 250].map((delta) => (
                <button
                  key={delta}
                  type="button"
                  onClick={() => {
                    const next = delta === 0 ? 0 : subDelayMs + delta;
                    setMpvUpdate({ subDelayMs: next });
                    void bridge.player.setDelays(audioDelayMs, next);
                  }}
                  className="px-2.5 py-1.5 rounded-lg bg-white/8 text-[11px] text-white hover:bg-white/15 cursor-pointer"
                >
                  {delta === 0 ? 'Reset' : `${delta > 0 ? '+' : ''}${delta}`}
                </button>
              ))}
            </div>
          </div>
        </div>
      </PlayerSidePanel>

      {/* 4. Video Quality Sheet */}
      <PlayerSidePanel open={activeSheet === 'quality'} title="Video Quality" onClose={close}>
        <div className="space-y-4">
          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Preferred Resolution
            </div>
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

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Matching Streams
            </div>
            {qualityFilteredOptions.length === 0 ? (
              <div className="text-xs text-[var(--text-tertiary)]">
                Current preference will guide auto-selection on next source switch.
              </div>
            ) : (
              qualityFilteredOptions.map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => {
                    onSwitchSource(opt.stream, opt);
                    close();
                  }}
                  className={`w-full p-2.5 rounded-[12px] border text-left text-xs cursor-pointer flex items-center justify-between ${
                    opt.stream.url === currentUrl
                      ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                      : 'border-white/10 bg-white/[0.04] text-[var(--text-secondary)] hover:text-white'
                  }`}
                >
                  <span className="truncate">{opt.stream.name}</span>
                  <span className="font-bold text-white shrink-0 ml-2">{opt.resolutionLabel}</span>
                </button>
              ))
            )}
          </div>
        </div>
      </PlayerSidePanel>

      {/* 5. Player Settings Sheet */}
      <PlayerSidePanel open={activeSheet === 'settings'} title="Player Settings" onClose={close}>
        <div className="space-y-5">
          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Playback Speed ({speed}x)
            </div>
            <div className="flex flex-wrap gap-2">
              {[0.5, 0.75, 1.0, 1.25, 1.5, 2.0].map((sp) => (
                <FilterChip
                  key={sp}
                  active={Math.abs(speed - sp) < 0.01}
                  onClick={() => {
                    setMpvUpdate({ speed: sp });
                    void bridge.player.setSpeed(sp);
                  }}
                >
                  {sp}x
                </FilterChip>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Aspect Ratio / Zoom
            </div>
            <div className="flex flex-wrap gap-2">
              {(['fit', 'fill', '16:9', '21:9', 'stretch'] as AspectMode[]).map((mode) => (
                <FilterChip
                  key={mode}
                  active={aspectMode === mode}
                  onClick={() => {
                    setMpvUpdate({ aspectMode: mode });
                    void bridge.player.setAspect(mode);
                  }}
                >
                  {mode.toUpperCase()}
                </FilterChip>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Video Decoder
            </div>
            <div className="flex flex-wrap gap-2">
              {(
                [
                  ['auto', 'Auto'],
                  ['hw', 'Hardware'],
                  ['sw', 'Software'],
                ] as const
              ).map(([m, label]) => (
                <FilterChip
                  key={m}
                  active={decoderMode === m}
                  onClick={() => {
                    updatePref('decoderMode', m);
                    void bridge.player.setDecoder(m);
                  }}
                >
                  {label}
                </FilterChip>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            {imaxStreamOptions.length > 0 && (
              <button
                type="button"
                onClick={() => {
                  onSwitchSource(imaxStreamOptions[0].stream, imaxStreamOptions[0]);
                  close();
                }}
                className={`w-full p-2.5 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                  imaxStreamOptions.some((o) => o.stream.url === currentUrl)
                    ? 'border-amber-400/50 bg-amber-500/15 text-amber-200'
                    : 'border-white/10 bg-white/[0.03] text-white hover:bg-white/[0.07]'
                }`}
              >
                <span className="flex items-center gap-1.5 font-medium">
                  <Sparkles size={13} /> Switch to IMAX Content Edition ({imaxStreamOptions.length})
                </span>
                <span className="font-bold text-[10px] text-amber-300">STREAM</span>
              </button>
            )}

            <button
              type="button"
              onClick={() => {
                const next = !imaxPictureMode;
                updatePref('imaxPictureMode', next);
                void bridge.player.setPictureMode(autoCropLetterbox, next);
              }}
              className={`w-full p-2.5 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                imaxPictureMode
                  ? 'border-amber-400/50 bg-amber-500/15 text-amber-200'
                  : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
              }`}
            >
              <span className="flex items-center gap-1.5 font-medium">
                <Sparkles size={13} /> IMAX Cinema HDR Picture
              </span>
              <span className="font-bold">{imaxPictureMode ? 'ON' : 'OFF'}</span>
            </button>

            <button
              type="button"
              onClick={() => {
                const next = !autoCropLetterbox;
                updatePref('autoCropLetterbox', next);
                void bridge.player.setPictureMode(next, imaxPictureMode);
              }}
              className={`w-full p-2.5 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                autoCropLetterbox
                  ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                  : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
              }`}
            >
              <span className="flex items-center gap-1.5 font-medium">
                <Crop size={13} /> Auto-Crop Letterbox
              </span>
              <span className="font-bold">{autoCropLetterbox ? 'ON' : 'OFF'}</span>
            </button>

            <button
              type="button"
              onClick={() => updatePref('smartFailoverEnabled', !smartFailoverEnabled)}
              className={`w-full p-2.5 rounded-[12px] border text-left text-xs flex items-center justify-between cursor-pointer ${
                smartFailoverEnabled
                  ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                  : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
              }`}
            >
              <span className="font-medium">Smart Stream Failover</span>
              <span className="font-bold">{smartFailoverEnabled ? 'ON' : 'OFF'}</span>
            </button>
          </div>

          <div className="space-y-2">
            <div className="text-[11px] uppercase tracking-[0.14em] text-[var(--text-secondary)] font-semibold">
              Seek Step ({seekIntervalSeconds}s)
            </div>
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

          <div className="grid grid-cols-2 gap-2 pt-2 border-t border-white/10">
            <SecondaryButton className="h-9 text-xs" onClick={() => setActiveSheet('sleep_timer')}>
              <Clock size={13} /> Sleep Timer
            </SecondaryButton>
            <SecondaryButton
              className="h-9 text-xs"
              onClick={() => {
                close();
                setLocked(true);
              }}
            >
              <LockClosedIcon size={13} /> Lock Screen
            </SecondaryButton>
          </div>

          <div className="space-y-2">
            <SecondaryButton
              className="w-full h-9 text-xs"
              onClick={() => {
                setSheetError(null);
                void bridge.player
                  .openInExternalPlayer(externalPlayerKind, currentUrl, title)
                  .catch((e) => setSheetError(e instanceof Error ? e.message : 'External player failed to launch'));
              }}
            >
              <ExternalLink size={14} /> Open in {externalPlayerKind.toUpperCase()}
            </SecondaryButton>
            {sheetError && <div className="text-xs text-[#FF453A]">{sheetError}</div>}
          </div>
        </div>
      </PlayerSidePanel>

      {/* 6. Sleep Timer Sheet */}
      <PlayerSidePanel open={activeSheet === 'sleep_timer'} title="Sleep Timer" onClose={close}>
        <div className="space-y-3">
          {sleepTimerMode !== 'off' && sleepSecondsLeft != null && (
            <div className="p-3 rounded-xl bg-amber-500/15 border border-amber-400/35 text-xs text-amber-200 tabular-nums">
              Playback will pause in {Math.floor(sleepSecondsLeft / 60)}:
              {String(sleepSecondsLeft % 60).padStart(2, '0')}
            </div>
          )}
          {(
            [
              ['off', 'Off'],
              ['15', '15 Minutes'],
              ['30', '30 Minutes'],
              ['45', '45 Minutes'],
              ['60', '60 Minutes'],
              ['episode', 'End of Current Episode'],
            ] as Array<[SleepTimerMode, string]>
          ).map(([mode, label]) => (
            <button
              key={String(mode)}
              type="button"
              onClick={() => {
                setSleepTimer(mode);
                close();
              }}
              className={`w-full p-3 rounded-[12px] border text-left text-xs font-medium flex items-center justify-between cursor-pointer ${
                sleepTimerMode === mode
                  ? 'border-[var(--accent-primary)] bg-[var(--accent-primary)]/15 text-white'
                  : 'border-white/10 bg-white/[0.04] text-[var(--text-secondary)] hover:text-white'
              }`}
            >
              <span>{label}</span>
              {sleepTimerMode === mode && <Check size={14} />}
            </button>
          ))}
        </div>
      </PlayerSidePanel>
    </>
  );
}
