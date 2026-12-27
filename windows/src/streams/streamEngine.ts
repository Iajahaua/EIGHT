import type { EpisodeItem, MediaDetails, PlaybackHistoryEntry, PluginScraper, StreamProbeResult, StreamSource } from '../bridge/tauriBridge';
import {
  isIndianRegionContext,
  preferredAudioLanguages,
  regionUsesForeignDubLang,
} from './regionPresets';
import type { StreamMatchHints } from './matchScorer';
import { scoreStreamCandidate } from './matchScorer';

export interface EvaluatedStreamOption {
  id: string;
  stream: StreamSource;
  matchScore: number;
  height: number; // 2160 | 1440 | 1080 | 720 | 480 | 360 | 0
  resolutionLabel: string;
  sizeGb: number;
  isRemux: boolean;
  isDvOnly: boolean;
  isHdr: boolean;
  isImax: boolean;
  isMultiAudio: boolean;
  audioLangs: string[];
  isOfficialProvider: boolean;
  isCachedDebrid: boolean;
  isDirect: boolean;
  techTags: string[];
  latencyMs: number;
  probedSpeedBps: number;
  healthCategory: 'EXCELLENT' | 'AVERAGE' | 'POOR' | 'UNWATCHABLE' | null;
  finalScore?: number;
}

export function qualityPreferenceHeight(pref: string): number {
  const lower = (pref || 'auto').trim().toLowerCase();
  if (lower.includes('4k') || lower.includes('2160')) return 2160;
  if (lower.includes('1440') || lower.includes('2k')) return 1440;
  if (lower.includes('720')) return 720;
  if (lower.includes('480')) return 480;
  if (lower.includes('360')) return 360;
  return 1080; // Auto maps to 1080p priority per Android QualityPreference
}

export function extractResolutionHeight(stream: StreamSource): number {
  const txt = `${stream.quality ?? ''} ${stream.name} ${stream.title}`.toLowerCase().replace(/_/g, ' ');
  if (/\b(?:2160[pi]?|4k|uhd|3840x\d{3,4})\b/.test(txt)) return 2160;
  if (/\b(?:1440[pi]?|2k|2560x1440|qhd)\b/.test(txt)) return 1440;
  if (/\b(?:1080[pi]?|fhd|full[\s._-]*hd|1920x1080)\b/.test(txt)) return 1080;
  if (/\b(?:720[pi]?|hd|1280x720)\b/.test(txt)) return 720;
  if (/\b(?:480[pi]?|sd|854x480|720x480)\b/.test(txt)) return 480;
  if (/\b(?:360[pi]?|640x360)\b/.test(txt)) return 360;
  return 0;
}

export function isRealImaxEdition(text: string): boolean {
  return /\b(IMAX|IMAX[\s._-]?ENHANCED|OPEN[\s._-]?MATTE)\b/i.test(text);
}

const CACHED_DEBRID_RE =
  /(?:^|[^a-z0-9])(?:rd|tb|ad|pm)\+(?![a-z0-9+])|(?:\b|\[)cached(?:\b|\])/i;

export function formatResolutionLabel(h: number, raw?: string | null): string {
  if (h >= 2160) return '4K';
  if (h >= 1440) return '1440p';
  if (h >= 1080) return '1080p';
  if (h >= 720) return '720p';
  if (h >= 480) return '480p';
  if (h >= 360) return '360p';
  return raw?.trim() || 'Auto';
}

export function parseSizeGb(sizeStr?: string | null, title?: string): number {
  const src = `${sizeStr ?? ''} ${title ?? ''}`;
  const m = src.match(/(\d+(?:\.\d+)?)\s*(gb|gib|mb|mib)\b/i);
  if (!m) return 0;
  const val = Number(m[1]);
  if (!Number.isFinite(val)) return 0;
  return m[2].toLowerCase().startsWith('g') ? val : val / 1024;
}

const AUDIO_TOKEN_MAP: Array<[RegExp, string]> = [
  [/\b(hindi|hin)\b/i, 'hi'],
  [/\b(tamil|tam)\b/i, 'ta'],
  [/\b(telugu|tel)\b/i, 'te'],
  [/\b(malayalam|mal)\b/i, 'ml'],
  [/\b(kannada|kan)\b/i, 'kn'],
  [/\b(punjabi|pan)\b/i, 'pa'],
  [/\b(bengali|ben)\b/i, 'bn'],
  [/\b(marathi|mar)\b/i, 'mr'],
  [/\b(english|eng)\b/i, 'en'],
  [/\b(japanese|jpn|jap)\b/i, 'ja'],
  [/\b(korean|kor)\b/i, 'ko'],
  [/\b(arabic|ara)\b/i, 'ar'],
  [/\b(spanish|spa|castellano|latino)\b/i, 'es'],
  [/\b(french|fre|vostfr)\b/i, 'fr'],
  [/\b(german|ger)\b/i, 'de'],
  [/\b(italian|ita)\b/i, 'it'],
  [/\b(portuguese|por|dublado)\b/i, 'pt'],
  [/\b(russian|rus)\b/i, 'ru'],
  [/\b(turkish|tur)\b/i, 'tr'],
];

const UNWANTED_FOREIGN_TOKENS = [
  '[rus]', 'russian', '[spa]', 'castellano', 'latino',
  '[fre]', 'french', '[ita]', '[ger]', '[por]', 'dublado', 'vostfr',
];

export function evaluateStreamOption(
  stream: StreamSource,
  matchScore: number,
  isOfficialProvider: boolean,
  probe?: StreamProbeResult
): EvaluatedStreamOption {
  const combined = `${stream.name} ${stream.title} ${stream.language ?? ''}`.toLowerCase();
  const upper = `${stream.name} ${stream.title}`.toUpperCase();
  const height = extractResolutionHeight(stream);
  const urlLower = (stream.url ?? '').toLowerCase();

  const isHdr = /\bhdr10\+?\b|\bhdr\b|\bhlg\b/i.test(combined);
  const isDolbyVision = /\bdovi\b|\bdolby[\s.]*vision\b|\bdv\b/i.test(combined);
  const isDvOnly = isDolbyVision && !isHdr;
  const isRemux = /\bremux\b/i.test(combined);
  const isImax = isRealImaxEdition(upper);
  const isMultiAudio = /dual[\s-]*audio|multi[\s-]*audio|\bmulti\b/i.test(combined);

  const audioLangs: string[] = [];
  for (const [re, iso] of AUDIO_TOKEN_MAP) {
    if (re.test(combined) && !audioLangs.includes(iso)) audioLangs.push(iso);
  }
  const rawLang = (stream.language ?? '').trim().toLowerCase();
  if (rawLang && rawLang.length >= 2 && rawLang.length <= 3 && !audioLangs.includes(rawLang)) {
    audioLangs.push(rawLang.slice(0, 2));
  }

  const techTags: string[] = [];
  if (isImax) techTags.push('IMAX');
  if (isDolbyVision) techTags.push('DV');
  if (isHdr) techTags.push('HDR');
  if (/\b(hevc|x265|h265)\b/i.test(combined)) techTags.push('HEVC');
  if (/\batmos\b/i.test(combined)) techTags.push('Atmos');
  if (isMultiAudio) techTags.push('Multi-Audio');
  if (isRemux) techTags.push('REMUX');

  const isCachedDebrid =
    CACHED_DEBRID_RE.test(combined) ||
    (stream.providerId ?? '').toLowerCase().includes('debrid');

  const isDirect =
    !stream.isTorrent &&
    (urlLower.includes('.m3u8') ||
      urlLower.includes('.mpd') ||
      urlLower.includes('.mp4') ||
      urlLower.includes('.mkv') ||
      urlLower.includes('.webm') ||
      urlLower.includes('r2.cloudflarestorage.com') ||
      urlLower.includes('hakunaymatata.com') ||
      urlLower.includes('pixeldrain'));

  return {
    id: `${stream.url}|${stream.infoHash ?? ''}|${stream.name}`,
    stream,
    matchScore,
    height,
    resolutionLabel: formatResolutionLabel(height, stream.quality),
    sizeGb: parseSizeGb(stream.size, stream.title),
    isRemux,
    isDvOnly,
    isHdr,
    isImax,
    isMultiAudio,
    audioLangs,
    isOfficialProvider,
    isCachedDebrid,
    isDirect,
    techTags,
    latencyMs: probe?.latencyMs ?? 0,
    probedSpeedBps: probe?.probedSpeedBps ?? 0,
    healthCategory: (probe?.healthCategory as EvaluatedStreamOption['healthCategory']) ?? null,
  };
}

export function scoreServerAudioMatch(
  opt: EvaluatedStreamOption,
  prefAudioOrder: string[],
  activePresetIds: string[]
): number {
  const primary = prefAudioOrder[0] ?? 'en';
  const secondary = prefAudioOrder[1];
  const inIndia = isIndianRegionContext(activePresetIds);
  const combined = `${opt.stream.name} ${opt.stream.title}`.toLowerCase();

  if (opt.audioLangs.includes(primary)) {
    return 160;
  }
  if (opt.isMultiAudio && primary !== 'en') {
    return inIndia ? 130 : 75;
  }
  if (secondary && opt.audioLangs.includes(secondary)) {
    return 55;
  }
  if (opt.audioLangs.includes('en') || combined.includes('english') || combined.includes('[eng]') || combined.includes('(eng)')) {
    return 45;
  }

  for (const tok of UNWANTED_FOREIGN_TOKENS) {
    if (combined.includes(tok)) {
      const langGuess = tok.includes('spa') || tok.includes('castellano') || tok.includes('latino')
        ? 'es'
        : tok.includes('fre') || tok.includes('vostfr')
        ? 'fr'
        : tok.includes('ger')
        ? 'de'
        : tok.includes('ita')
        ? 'it'
        : tok.includes('por') || tok.includes('dublado')
        ? 'pt'
        : 'ru';
      if (!regionUsesForeignDubLang(activePresetIds, langGuess)) {
        return -180;
      }
    }
  }
  return 0;
}

export function scoreServerForInitialAutoPlay(
  opt: EvaluatedStreamOption,
  params: {
    hasDebrid: boolean;
    preferredHeight: number;
    activePresetIds: string[];
    manualAudioLang?: string;
    preferImax?: boolean;
    failedIds?: Set<string>;
  }
): number {
  if (opt.healthCategory === 'UNWATCHABLE' || params.failedIds?.has(opt.id)) {
    return -1000;
  }

  let score = 0;
  const isTorrentUncached = opt.stream.isTorrent && !params.hasDebrid;

  // 1. Health & Latency / Speed
  if (!isTorrentUncached) {
    if (opt.healthCategory === 'EXCELLENT') score += 320;
    else if (opt.healthCategory === 'AVERAGE') score += 280;
    else if (opt.healthCategory === null) score += 260;
    else score += 170;

    const latDelta = Math.max(-60, Math.min(60, 400 - opt.latencyMs));
    score += latDelta * 0.25;

    if (opt.probedSpeedBps >= 1_500_000) score += 35;
    else if (opt.probedSpeedBps >= 500_000) score += 20;
    else if (opt.probedSpeedBps >= 150_000) score += 5;
    else if (opt.probedSpeedBps > 0) score -= 25;
  } else {
    const seeds = opt.stream.seeders ?? 0;
    if (seeds >= 50) score += 150;
    else if (seeds >= 25) score += 100;
    else if (seeds >= 10) score += 50;
    else if (seeds >= 3) score += 20;
    else score -= 50;
  }

  // 2. Match confidence & Official & Transport
  if (opt.matchScore >= 0.80) score += 200;
  else if (opt.matchScore >= 0.65) score += 100;
  else if (opt.matchScore > 0) score += opt.matchScore * 100;

  if (opt.isOfficialProvider) score += 120;

  if (isTorrentUncached) score -= 180;
  else if (opt.isDirect) score += 90;
  else score -= 60;

  if (params.hasDebrid && opt.isCachedDebrid) score += 150;

  // 3. Preferred Resolution
  const h = opt.height;
  const pref = params.preferredHeight;
  if (pref >= 2160) {
    score += h >= 2160 ? 220 : h === 1440 ? 160 : h === 1080 ? 120 : h === 0 ? 90 : h === 720 ? 80 : 40;
  } else if (pref === 1440) {
    score += h === 1440 ? 220 : h === 1080 ? 150 : h >= 2160 ? 130 : h === 0 ? 100 : h === 720 ? 90 : 50;
  } else if (pref === 720) {
    score += h === 720 ? 220 : h === 1080 ? 130 : h === 480 ? 110 : h === 0 ? 100 : h >= 1440 ? 70 : 50;
  } else if (pref === 480) {
    score += h === 480 ? 220 : h === 720 ? 140 : h === 360 ? 110 : h === 0 ? 90 : h === 1080 ? 90 : 40;
  } else {
    // 1080p / Auto
    score += h === 1080 ? 260 : h === 720 ? 180 : h === 0 ? 140 : h >= 2160 ? 130 : h === 480 ? 45 : 10;
  }

  // 4. Remux & DV penalties
  if (opt.isRemux && (opt.sizeGb > 20 || opt.sizeGb === 0)) {
    score += pref >= 2160 ? -30 : -95;
  }
  if (opt.isDvOnly) score -= 30;

  // 5. Location & Audio preference
  const audioOrder = preferredAudioLanguages(params.activePresetIds, params.manualAudioLang);
  score += scoreServerAudioMatch(opt, audioOrder, params.activePresetIds);

  // 6. Optional IMAX priority
  if (params.preferImax && opt.isImax) {
    score += 65;
  }

  return score;
}

const STRIP_QUERY_PARAMS = new Set([
  'token', '_t', 'expires', 'auth', 'sign', 'signature', 'key', 'timestamp', 'session', 'sig', 'h', 'ip',
]);

export function computeTransportKey(stream: StreamSource): string {
  if (stream.infoHash) {
    return `torrent:${stream.infoHash.toLowerCase()}`;
  }
  const raw = (stream.url ?? '').trim();
  try {
    const u = new URL(raw);
    const kept = [...u.searchParams.entries()]
      .filter(([k]) => !STRIP_QUERY_PARAMS.has(k.toLowerCase()))
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([k, v]) => `${k}=${v}`)
      .join('&');
    return `url:${u.origin}${u.pathname}${kept ? `?${kept}` : ''}`;
  } catch {
    return `url:${raw}`;
  }
}

export function deduplicateAndRankOptions(
  streams: StreamSource[],
  params: {
    hints: StreamMatchHints;
    hasDebrid: boolean;
    preferredHeight: number;
    activePresetIds: string[];
    manualAudioLang?: string;
    preferImax?: boolean;
    probes?: Map<string, StreamProbeResult>;
    failedIds?: Set<string>;
  }
): EvaluatedStreamOption[] {
  const dedup = new Map<string, EvaluatedStreamOption>();

  for (const s of streams) {
    const match = scoreStreamCandidate(s.name, s.title, params.hints);
    if (!match.accepted) continue;

    const provId = (s.providerId ?? '').toLowerCase();
    const isOfficial =
      provId.includes('thearcreactorguy') || provId.includes('repo_5f50abfa7fbbadf0453aee31979dd8b2');
    const probe = params.probes?.get(s.url);
    const evalOpt = evaluateStreamOption(s, match.score, isOfficial, probe);
    const tKey = computeTransportKey(s);

    const existing = dedup.get(tKey);
    if (!existing) {
      const clonedOpt: EvaluatedStreamOption = {
        ...evalOpt,
        stream: { ...evalOpt.stream },
      };
      clonedOpt.finalScore = scoreServerForInitialAutoPlay(clonedOpt, params);
      dedup.set(tKey, clonedOpt);
    } else {
      const takeSeeders = (evalOpt.stream.seeders ?? 0) > (existing.stream.seeders ?? 0);
      const takeSize = !existing.stream.size && Boolean(evalOpt.stream.size);
      const nextStream: StreamSource =
        takeSeeders || takeSize
          ? {
              ...existing.stream,
              ...(takeSeeders ? { seeders: evalOpt.stream.seeders } : {}),
              ...(takeSize ? { size: evalOpt.stream.size } : {}),
            }
          : existing.stream;
      const mergedOpt: EvaluatedStreamOption = {
        ...existing,
        stream: nextStream,
        sizeGb: existing.sizeGb > 0 ? existing.sizeGb : evalOpt.sizeGb,
        isCachedDebrid: existing.isCachedDebrid || evalOpt.isCachedDebrid,
        matchScore: Math.max(existing.matchScore, evalOpt.matchScore),
        techTags: Array.from(new Set([...existing.techTags, ...evalOpt.techTags])),
      };
      mergedOpt.finalScore = scoreServerForInitialAutoPlay(mergedOpt, params);
      dedup.set(tKey, mergedOpt);
    }
  }

  return [...dedup.values()].sort((a, b) => (b.finalScore ?? 0) - (a.finalScore ?? 0));
}

export function scheduleScrapersByTier(
  scrapers: PluginScraper[],
  mediaType: string,
  genres: string[],
  activePresetIds: string[],
  animeSpecialistIds: Set<string>
): { tier0: PluginScraper[]; tier1: PluginScraper[]; tier2: PluginScraper[] } {
  const isAnimation = genres.some((g) => g.toLowerCase().includes('anim'));
  const prefLangs = new Set(preferredAudioLanguages(activePresetIds).filter((l) => l !== 'en'));
  const target = mediaType === 'TV_SERIES' ? 'tv' : 'movie';

  const eligible = scrapers.filter((p) => {
    if (!p.enabled) return false;
    if (!p.supportedTypes || p.supportedTypes.length === 0) return true;
    return p.supportedTypes.some((t) => {
      const n = t.toLowerCase().trim();
      return n === target || n === 'all' || (target === 'tv' && (n === 'series' || n === 'show')) || n === 'anime';
    });
  });

  const tier0: PluginScraper[] = [];
  const tier1: PluginScraper[] = [];
  const tier2: PluginScraper[] = [];

  for (const p of eligible) {
    const repoLower = p.repositoryUrl.toLowerCase();
    const cleanId = p.id.split(':').pop()?.toLowerCase().trim() ?? '';
    const cleanName = p.name.toLowerCase().trim();
    const isOfficial = repoLower.includes('thearcreactorguy/plugins');
    const isAnimeSpec =
      !isOfficial &&
      (animeSpecialistIds.has(cleanId) ||
        cleanId.includes('anime') ||
        cleanName.includes('anime') ||
        cleanName.includes('cartoon') ||
        (p.supportedTypes.length > 0 && p.supportedTypes.every((t) => t.toLowerCase() === 'anime')));

    if (isAnimeSpec && !isAnimation) {
      tier2.push(p);
      continue;
    }

    const hintsRegionalLang =
      repoLower.includes('abinanthankv') ||
      [...prefLangs].some((l) => cleanId.includes(l) || cleanName.includes('hindi') || cleanName.includes('desi') || cleanName.includes('tamil') || cleanName.includes('telugu') || cleanName.includes('bolly'));

    if (isOfficial || hintsRegionalLang) {
      tier0.push(p);
    } else {
      tier1.push(p);
    }
  }

  return { tier0, tier1, tier2 };
}

export interface PlaybackTargetResolution {
  label: string;
  episode?: EpisodeItem;
  startPositionSec?: number;
}

export function resolveDetailsPlaybackTarget(
  details: MediaDetails | null,
  episodes: EpisodeItem[],
  mediaType: string,
  historyEntries: PlaybackHistoryEntry[],
  mediaId: string,
  profileId: string
): PlaybackTargetResolution {
  const relevant = historyEntries.filter((h) => h.mediaId === mediaId && h.profileId === profileId);

  if (mediaType === 'TV_SERIES') {
    const sortedEps = [...episodes].sort((a, b) => a.episodeNumber - b.episodeNumber);
    const inProgress = sortedEps.find((ep) => {
      const h = relevant.find((r) => r.seasonNumber === ep.seasonNumber && r.episodeNumber === ep.episodeNumber);
      return h && !h.isCompleted && h.currentPositionMs > 5000;
    });
    if (inProgress) {
      const h = relevant.find((r) => r.seasonNumber === inProgress.seasonNumber && r.episodeNumber === inProgress.episodeNumber)!;
      return {
        label: `Resume S${inProgress.seasonNumber} E${inProgress.episodeNumber}`,
        episode: inProgress,
        startPositionSec: Math.round(h.currentPositionMs / 1000),
      };
    }
    const nextUnwatched = sortedEps.find((ep) => {
      const h = relevant.find((r) => r.seasonNumber === ep.seasonNumber && r.episodeNumber === ep.episodeNumber);
      return !h || !h.isCompleted;
    });
    if (nextUnwatched) {
      return {
        label: `Play S${nextUnwatched.seasonNumber} E${nextUnwatched.episodeNumber}`,
        episode: nextUnwatched,
      };
    }
    const first = sortedEps[0] ?? { seasonNumber: 1, episodeNumber: 1, title: 'Episode 1', overview: '' };
    return {
      label: details?.seasonCount ? `Watch S${first.seasonNumber} E${first.episodeNumber}` : 'Play',
      episode: first,
    };
  }

  const movieHist = relevant.find((h) => h.seasonNumber == null && h.episodeNumber == null);
  if (movieHist && !movieHist.isCompleted && movieHist.currentPositionMs > 5000) {
    return {
      label: 'Resume',
      startPositionSec: Math.round(movieHist.currentPositionMs / 1000),
    };
  }
  if (movieHist?.isCompleted) {
    return { label: 'Watch again' };
  }
  return { label: 'Play' };
}
