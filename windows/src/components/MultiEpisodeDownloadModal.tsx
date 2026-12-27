import { useEffect, useMemo, useRef, useState } from 'react';
import { bridge, type EpisodeItem } from '../bridge/tauriBridge';
import { useLibraryStore } from '../state/useLibraryStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { useProfileStore } from '../state/useProfileStore';
import { deduplicateAndRankOptions, qualityPreferenceHeight } from '../streams/streamEngine';
import { parseRegionPresetList } from '../streams/regionPresets';
import { extractNumericTmdbId } from '../streams/useAutoStreamResolver';
import { ByngeModal, FilterChip, PrimaryButton, SecondaryButton } from './GlassPrimitives';
import { Check, Download } from './ByngeIcons';

type BatchPreset = 'unwatched' | 'next5' | 'all' | 'custom';

export function MultiEpisodeDownloadModal({
  open,
  seriesTitle,
  mediaId,
  tmdbId,
  imdbId,
  posterUrl,
  year,
  genres,
  episodes,
  onClose,
  onComplete,
}: {
  open: boolean;
  seriesTitle: string;
  mediaId: string;
  tmdbId?: number | null;
  imdbId?: string | null;
  posterUrl?: string | null;
  year?: number | null;
  genres?: string[];
  episodes: EpisodeItem[];
  onClose: () => void;
  onComplete: (count: number) => void;
}) {
  const { continueWatching } = useLibraryStore();
  const { activeProfileId } = useProfileStore();
  const {
    defaultQuality,
    contentRegionPresets,
    contentRegionPreset,
    preferredAudioLanguage,
    preferImax,
    debridEnabled,
    activeDebridProvider,
    debridApiKey,
    customTmdbApiKey,
    customFreekzToken,
    downloadDir,
    stremioAddonUrls,
  } = usePreferencesStore();

  const watchedKeys = useMemo(() => {
    const s = new Set<string>();
    for (const h of continueWatching) {
      if (h.mediaId === mediaId && h.profileId === activeProfileId && h.isCompleted) {
        s.add(`${h.seasonNumber}:${h.episodeNumber}`);
      }
    }
    return s;
  }, [activeProfileId, continueWatching, mediaId]);

  const [preset, setPreset] = useState<BatchPreset>('unwatched');
  const [customSelected, setCustomSelected] = useState<Set<string>>(() => new Set());
  const [running, setRunning] = useState(false);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const abortRef = useRef(false);

  useEffect(() => {
    if (!open) return;
    abortRef.current = false;
    setPreset('unwatched');
    setCustomSelected(new Set());
    setStatusMsg(null);
    setErrorMsg(null);
  }, [open, mediaId, episodes]);

  const selectedEpisodes = useMemo(() => {
    const sorted = [...episodes].sort((a, b) => a.episodeNumber - b.episodeNumber);
    if (preset === 'all') return sorted;
    if (preset === 'unwatched') {
      return sorted.filter((e) => !watchedKeys.has(`${e.seasonNumber}:${e.episodeNumber}`));
    }
    if (preset === 'next5') {
      const unwatched = sorted.filter((e) => !watchedKeys.has(`${e.seasonNumber}:${e.episodeNumber}`));
      return (unwatched.length > 0 ? unwatched : sorted).slice(0, 5);
    }
    return sorted.filter((e) => customSelected.has(`${e.seasonNumber}:${e.episodeNumber}`));
  }, [customSelected, episodes, preset, watchedKeys]);

  if (!open) return null;

  const toggleCustom = (ep: EpisodeItem) => {
    setPreset('custom');
    const key = `${ep.seasonNumber}:${ep.episodeNumber}`;
    setCustomSelected((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  const startBatchDownload = async () => {
    if (selectedEpisodes.length === 0) return;
    abortRef.current = false;
    setRunning(true);
    setErrorMsg(null);
    let queuedCount = 0;

    try {
      const hasDebrid = debridEnabled && debridApiKey.trim().length > 0;
      const installed = (await bridge.plugins.list()).filter((p) => p.enabled);
      const numericTmdb = extractNumericTmdbId(mediaId, tmdbId);
      const tmdbStr = numericTmdb != null ? String(numericTmdb) : '';
      let lockedScraperId: string | null = null;

      for (let i = 0; i < selectedEpisodes.length; i++) {
        if (abortRef.current) break;
        const ep = selectedEpisodes[i];
        setStatusMsg(`Resolving S${ep.seasonNumber}E${ep.episodeNumber} (${i + 1}/${selectedEpisodes.length})...`);

        const extraArgsJson = JSON.stringify({
          tmdbId: tmdbStr,
          id: tmdbStr,
          imdbId,
          title: seriesTitle,
          year,
          mediaType: 'tv',
          season: ep.seasonNumber,
          episode: ep.episodeNumber,
        });

        const stremioId = imdbId
          ? `${imdbId}:${ep.seasonNumber}:${ep.episodeNumber}`
          : tmdbStr
            ? `tmdb:${tmdbStr}`
            : mediaId;
        const rawPool = [];

        if (lockedScraperId) {
          const res = await bridge.plugins
            .executeStreams({
              scraperId: lockedScraperId,
              tmdbId: tmdbStr,
              mediaType: 'tv',
              season: ep.seasonNumber,
              episode: ep.episodeNumber,
              tmdbApiKey: customTmdbApiKey || undefined,
              freekzToken: customFreekzToken || undefined,
              extraArgsJson,
            })
            .catch(() => []);
          rawPool.push(...res);
        }

        if (rawPool.length === 0) {
          for (const addonUrl of stremioAddonUrls) {
            if (abortRef.current) break;
            const st = await bridge.catalogs.getStremioStreams(addonUrl, 'series', stremioId).catch(() => []);
            rawPool.push(...st);
          }
          for (const p of installed) {
            if (abortRef.current) break;
            const res = await bridge.plugins
              .executeStreams({
                scraperId: p.id,
                tmdbId: tmdbStr,
                mediaType: 'tv',
                season: ep.seasonNumber,
                episode: ep.episodeNumber,
                tmdbApiKey: customTmdbApiKey || undefined,
                freekzToken: customFreekzToken || undefined,
                extraArgsJson,
              })
              .catch(() => []);
            if (res.length > 0) {
              rawPool.push(...res);
              lockedScraperId = p.id;
              break;
            }
          }
        }
        if (abortRef.current) break;

        const candidates = rawPool.filter((s) => {
          const urlLower = (s.url ?? '').toLowerCase();
          if (urlLower.includes('.m3u8') || urlLower.includes('.mpd')) return false;
          if (!s.isTorrent && !urlLower.startsWith('magnet:') && s.url) return true;
          return hasDebrid && (urlLower.startsWith('magnet:') || Boolean(s.infoHash));
        });
        const ranked = deduplicateAndRankOptions(candidates, {
          hints: {
            titles: [seriesTitle],
            year,
            mediaType: 'TV_SERIES',
            season: ep.seasonNumber,
            episode: ep.episodeNumber,
          },
          hasDebrid,
          preferredHeight: qualityPreferenceHeight(defaultQuality),
          activePresetIds: parseRegionPresetList(contentRegionPresets, contentRegionPreset),
          manualAudioLang: preferredAudioLanguage || undefined,
          preferImax,
        });

        for (const cand of ranked.slice(0, 3)) {
          if (abortRef.current) break;
          const stream = cand.stream;
          let dlUrl = (stream.url ?? '').trim();
          const isMagnet = stream.isTorrent || dlUrl.startsWith('magnet:') || (!dlUrl.startsWith('http') && Boolean(stream.infoHash));
          if (isMagnet && hasDebrid) {
            const magnet = stream.infoHash && !dlUrl.startsWith('magnet:') ? `magnet:?xt=urn:btih:${stream.infoHash}` : dlUrl;
            try {
              const resolved = await bridge.debrid.resolveStream(activeDebridProvider, debridApiKey, magnet, {
                season: ep.seasonNumber,
                episode: ep.episodeNumber,
                fileIdx: stream.fileIdx ?? undefined,
              });
              dlUrl = resolved.url;
            } catch {
              continue;
            }
          }
          if (!dlUrl || !dlUrl.startsWith('http')) continue;
          await bridge.downloads.enqueue({
            profileId: activeProfileId,
            mediaId,
            title: seriesTitle,
            episodeLabel: `S${ep.seasonNumber}E${ep.episodeNumber}`,
            posterUrl: posterUrl ?? undefined,
            sourceUrl: dlUrl,
            headers: stream.headers,
            customDir: downloadDir || undefined,
          });
          queuedCount += 1;
          break;
        }
      }

      if (queuedCount === 0) {
        setErrorMsg('No direct downloadable MP4/MKV streams found for selected episodes (HLS/P2P streams skipped).');
      } else {
        onComplete(queuedCount);
        onClose();
      }
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'Batch download failed');
    } finally {
      setRunning(false);
      setStatusMsg(null);
    }
  };

  return (
    <ByngeModal open={open} title={`Batch Download · ${seriesTitle}`} onClose={running ? () => {} : onClose} maxWidthClass="max-w-[560px]">
      <div className="space-y-4">
        <div className="flex flex-wrap gap-2">
          <FilterChip active={preset === 'unwatched'} onClick={() => setPreset('unwatched')}>
            Unwatched
          </FilterChip>
          <FilterChip active={preset === 'next5'} onClick={() => setPreset('next5')}>
            Next 5
          </FilterChip>
          <FilterChip active={preset === 'all'} onClick={() => setPreset('all')}>
            Entire Season ({episodes.length})
          </FilterChip>
          <FilterChip
            active={preset === 'custom'}
            onClick={() => {
              if (customSelected.size === 0) {
                setCustomSelected(new Set(episodes.slice(0, 1).map((e) => `${e.seasonNumber}:${e.episodeNumber}`)));
              }
              setPreset('custom');
            }}
          >
            Custom ({preset === 'custom' ? customSelected.size : selectedEpisodes.length})
          </FilterChip>
        </div>

        <div className="max-h-60 overflow-y-auto space-y-1.5 pr-1">
          {episodes.map((ep) => {
            const key = `${ep.seasonNumber}:${ep.episodeNumber}`;
            const checked = selectedEpisodes.some((x) => `${x.seasonNumber}:${x.episodeNumber}` === key);
            return (
              <button
                key={key}
                type="button"
                onClick={() => toggleCustom(ep)}
                disabled={running}
                className={`w-full px-3 py-2 rounded-[12px] border text-left text-xs flex items-center justify-between gap-2 cursor-pointer ${
                  checked
                    ? 'border-[var(--accent-primary)]/60 bg-[var(--accent-primary)]/12 text-white'
                    : 'border-white/10 bg-white/[0.03] text-[var(--text-secondary)]'
                }`}
              >
                <span className="truncate">
                  <strong className="tabular-nums mr-2">E{ep.episodeNumber}</strong>
                  {ep.title}
                </span>
                {checked && <Check size={14} className="text-[var(--accent-primary)] shrink-0" />}
              </button>
            );
          })}
        </div>

        {statusMsg && <div className="text-xs text-[var(--accent-primary)]">{statusMsg}</div>}
        {errorMsg && <div className="text-xs text-[#FF453A]">{errorMsg}</div>}
        {genres && genres.length > 0 && (
          <div className="text-[11px] text-[var(--text-tertiary)]">
            Uses same-source lock after first resolved episode ({defaultQuality} target).
          </div>
        )}

        <div className="flex justify-end gap-2 pt-1">
          <SecondaryButton
            onClick={() => {
              if (running) {
                abortRef.current = true;
                setStatusMsg('Cancelling...');
                void bridge.plugins.cancelAll();
              } else {
                onClose();
              }
            }}
          >
            {running ? 'Stop Batch' : 'Cancel'}
          </SecondaryButton>
          <PrimaryButton onClick={() => void startBatchDownload()} disabled={running || selectedEpisodes.length === 0}>
            <Download size={14} /> {running ? 'Queueing...' : `Queue ${selectedEpisodes.length} Episode(s)`}
          </PrimaryButton>
        </div>
      </div>
    </ByngeModal>
  );
}
