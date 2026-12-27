export interface StreamMatchHints {
  titles: string[];
  year?: number | null;
  mediaType: 'MOVIE' | 'TV_SERIES' | 'ANIME' | 'LIVE_TV' | string;
  season?: number | null;
  episode?: number | null;
}

export interface StreamMatchResult {
  score: number;
  accepted: boolean;
}

const GENERIC_CDN_RE =
  /(hubcloud|gdflix|pixeldrain|gofile|\bfsl\b|vcloud|gdrive|fastcloud|\br2\b|cloudflare|10gbps|1gbps|desiupload|indiashare|filepress|zipdisk|google\s*cdn|\bserver\s+\d+\b)/i;

export function normalizeMatchText(s: string): string {
  return s
    .toLowerCase()
    .replace(/['’]/g, '')
    .replace(/[^a-z0-9\u0900-\u097f\u3040-\u30ff\u4e00-\u9faf]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function jaroWinkler(s1: string, s2: string): number {
  if (!s1 || !s2) return 0;
  if (s1 === s2) return 1;

  const len1 = s1.length;
  const len2 = s2.length;
  const matchWindow = Math.max(0, Math.floor(Math.max(len1, len2) / 2) - 1);
  const s1Matches = new Array<boolean>(len1).fill(false);
  const s2Matches = new Array<boolean>(len2).fill(false);

  let matches = 0;
  for (let i = 0; i < len1; i++) {
    const start = Math.max(0, i - matchWindow);
    const end = Math.min(i + matchWindow + 1, len2);
    for (let j = start; j < end; j++) {
      if (s2Matches[j] || s1[i] !== s2[j]) continue;
      s1Matches[i] = true;
      s2Matches[j] = true;
      matches++;
      break;
    }
  }
  if (matches === 0) return 0;

  let k = 0;
  let transpositions = 0;
  for (let i = 0; i < len1; i++) {
    if (!s1Matches[i]) continue;
    while (!s2Matches[k]) k++;
    if (s1[i] !== s2[k]) transpositions++;
    k++;
  }

  const m = matches;
  const jaro = (m / len1 + m / len2 + (m - transpositions / 2) / m) / 3;
  let prefix = 0;
  const maxPrefix = Math.min(4, len1, len2);
  for (let i = 0; i < maxPrefix; i++) {
    if (s1[i] === s2[i]) prefix++;
    else break;
  }
  return jaro + prefix * 0.1 * (1 - jaro);
}

function tokenOverlapF1(aNorm: string, bNorm: string): number {
  const aSet = new Set(aNorm.split(' ').filter((w) => w.length >= 2));
  const bSet = new Set(bNorm.split(' ').filter((w) => w.length >= 2));
  if (aSet.size === 0 || bSet.size === 0) return 0;
  let overlap = 0;
  for (const t of aSet) {
    if (bSet.has(t)) overlap++;
  }
  if (overlap === 0) return 0;
  const p = overlap / bSet.size;
  const r = overlap / aSet.size;
  return (2 * p * r) / (p + r);
}

function extractReleaseTitleSegment(rawText: string): string {
  const cleaned = rawText
    .replace(/\.mkv|\.mp4|\.avi|\.webm/gi, ' ')
    .replace(/[\[\]()]/g, ' ')
    .replace(/[._]/g, ' ');
  const stopIdx = cleaned.search(
    /\b(2160p|4k|1440p|1080p|720p|480p|360p|web-?dl|webrip|bluray|blu-ray|bdrip|remux|hdr10\+?|hdr|dovi|dolby|hevc|x265|x264|avc|10bit|multi|dual|hindi|english|tamil|telugu|s\d{1,2}e\d{1,3}|s\d{1,2}\b|(?:19|20)\d{2})\b/i
  );
  const head = stopIdx > 2 ? cleaned.slice(0, stopIdx) : cleaned;
  return normalizeMatchText(head);
}

function isGenericServerLabel(rawText: string): boolean {
  const norm = normalizeMatchText(rawText);
  if (!norm) return true;
  if (GENERIC_CDN_RE.test(rawText)) return true;
  const techOnly = norm.replace(
    /\b(4k|2160p|1440p|1080p|720p|480p|360p|hd|fhd|uhd|sd|hls|mp4|mkv|webm|avi|ts|m3u8|direct|server|link|stream|fast|cdn|mb|gb|gib|mib|multi|dual|audio|hindi|english|tamil|telugu|malayalam|kannada|punjabi|bengali|marathi|japanese|korean|sub|dub|eng|hin|tam|tel|imax|hdr|hdr10|dv|dovi|hevc|x265|x264|avc|10bit|aac|ac3|eac3|dts|atmos|backup|mirror|main|auto|quality)\b/g,
    ''
  ).trim();
  return techOnly.length <= 2;
}

export function scoreStreamCandidate(
  candidateName: string,
  candidateTitle: string,
  hints: StreamMatchHints
): StreamMatchResult {
  const combined = `${candidateName} ${candidateTitle}`.trim();
  if (!combined) return { score: 0.65, accepted: true };

  const isMovie = hints.mediaType === 'MOVIE';
  const seMatch = combined.match(/\bs(\d{1,2})\s*e(\d{1,3})\b/i) || combined.match(/\b(\d{1,2})x(\d{1,3})\b/i);
  const packMatch = !seMatch ? combined.match(/\b(?:s|season)\s*(\d{1,2})\b/i) : null;

  if (isMovie && (seMatch || packMatch)) {
    return { score: 0, accepted: false };
  }
  if (!isMovie && hints.season != null && hints.episode != null) {
    if (seMatch) {
      const sNum = Number(seMatch[1]);
      const eNum = Number(seMatch[2]);
      if (sNum !== hints.season || eNum !== hints.episode) {
        return { score: 0, accepted: false };
      }
    } else if (packMatch) {
      const sNum = Number(packMatch[1]);
      if (sNum !== hints.season) {
        return { score: 0, accepted: false };
      }
    }
  }

  // Extract candidate years early so year conflicts are rejected even for generic server labels.
  const yearMatches = combined.match(/\b(19\d{2}|20\d{2})\b/g);
  const candYears = yearMatches ? yearMatches.map(Number) : [];
  let minYearDiff: number | null = null;
  if (hints.year && candYears.length > 0) {
    minYearDiff = Math.min(...candYears.map((y) => Math.abs(y - hints.year!)));
  }

  // If the release/stream title itself is a generic tech/quality label (common in direct JS plugins where `name` is provider city/server), accept unless year conflicts.
  if (isGenericServerLabel(candidateTitle) || isGenericServerLabel(combined)) {
    if (minYearDiff !== null && ((isMovie && minYearDiff > 2) || (!isMovie && minYearDiff > 1))) {
      return { score: 0, accepted: false };
    }
    return {
      score: GENERIC_CDN_RE.test(combined) ? 0.78 : 0.65,
      accepted: true,
    };
  }

  const candHead = extractReleaseTitleSegment(candidateTitle || candidateName);
  let maxTitleSim = 0;
  for (const h of hints.titles) {
    const hNorm = normalizeMatchText(h);
    if (!hNorm || !candHead) continue;
    const jw = jaroWinkler(hNorm, candHead);
    const f1 = tokenOverlapF1(hNorm, candHead);
    let sim = jw;
    if (f1 === 0 && jw < 0.96) sim = Math.min(jw, 0.30);
    else if (f1 < 0.50 && jw < 0.96) sim = jw * 0.45 + f1 * 0.55;
    if (sim > maxTitleSim) maxTitleSim = sim;
  }

  // Year match
  let yearBonus = 0;
  if (minYearDiff !== null) {
    if ((isMovie && minYearDiff > 2) || (!isMovie && minYearDiff > 1 && maxTitleSim < 0.75)) {
      return { score: 0, accepted: false };
    }
    yearBonus = minYearDiff === 0 ? 0.20 : minYearDiff === 1 ? 0.10 : -0.15;
  }

  // Episode / season pack bonus
  let episodeBonus = 0;
  let isSeasonPack = false;
  if (!isMovie && hints.season != null && hints.episode != null) {
    if (seMatch && Number(seMatch[1]) === hints.season && Number(seMatch[2]) === hints.episode) {
      episodeBonus = 0.25;
    } else if (packMatch && Number(packMatch[1]) === hints.season) {
      episodeBonus = 0.20;
      isSeasonPack = true;
    }
  }

  const finalScore = Math.max(0, Math.min(1, maxTitleSim * 0.70 + yearBonus + episodeBonus));
  if (isSeasonPack && maxTitleSim >= 0.50) {
    return { score: Math.max(0.80, finalScore), accepted: true };
  }
  const hasStrongConfirmation = (minYearDiff !== null && yearBonus >= 0.10) || episodeBonus >= 0.15;
  if (hasStrongConfirmation) {
    return { score: finalScore, accepted: maxTitleSim >= 0.40 && finalScore >= 0.40 };
  }
  return { score: finalScore, accepted: maxTitleSim >= 0.55 && finalScore >= 0.38 };
}
