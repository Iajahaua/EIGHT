import { useEffect, useRef, useState } from 'react';
import { usePlayerStore, type AspectMode } from '../state/usePlayerStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { bridge } from '../bridge/tauriBridge';
import { formatPlayerTime } from './PlayerGestures';
import { SeekPreviewCard } from './SeekPreviewCard';
import { StatsOsd } from './StatsOsd';
import { GlassSurface } from '../components/GlassPrimitives';
import {
  ArrowLeft,
  ChevronRight,
  Clock,
  Copy,
  Crop,
  ExternalLink,
  FhdBadgeIcon,
  Headphones,
  Layers,
  LockClosedIcon,
  LockUnlockedIcon,
  Maximize2,
  Minimize2,
  MoreVertical,
  Pause,
  PictureInPicture2,
  Play,
  RotateCcw,
  SkipBack,
  SkipBack10Icon,
  SkipForward,
  SkipForward10Icon,
  Sliders,
  Sparkles,
  Subtitles,
  Tv,
  Volume2,
  VolumeX,
  Zap,
} from '../components/ByngeIcons';

export function PlayerControls({
  title,
  subtitleLabel,
  genres,
  year,
  hasEpisodes,
  hasPrevEpisode = false,
  hasNextEpisode = false,
  streamCount = 0,
  hasImaxStream = false,
  hasActiveUrl = false,
  onExit,
  onTogglePlay,
  onSeekDelta,
  onSeekAbsolute,
  onToggleFullscreen,
  onTogglePip,
  onSwitchImax,
  onPrevEpisode,
  onNextEpisode,
  onStartOver,
  onOpenExternal,
  onCopyStreamUrl,
}: {
  title: string;
  subtitleLabel?: string;
  genres?: string[];
  year?: number | null;
  hasEpisodes: boolean;
  hasPrevEpisode?: boolean;
  hasNextEpisode?: boolean;
  streamCount?: number;
  hasImaxStream?: boolean;
  hasActiveUrl?: boolean;
  onExit: () => void;
  onTogglePlay: () => void;
  onSeekDelta: (sec: number) => void;
  onSeekAbsolute: (sec: number) => void;
  onToggleFullscreen: () => void;
  onTogglePip: () => void;
  onSwitchImax?: () => void;
  onPrevEpisode?: () => void;
  onNextEpisode?: () => void;
  onStartOver?: () => void;
  onOpenExternal?: () => void;
  onCopyStreamUrl?: () => void;
}) {
  const positionSec = usePlayerStore((s) => s.positionSec);
  const durationSec = usePlayerStore((s) => s.durationSec);
  const paused = usePlayerStore((s) => s.paused);
  const volume = usePlayerStore((s) => s.volume);
  const speed = usePlayerStore((s) => s.speed);
  const aspectMode = usePlayerStore((s) => s.aspectMode);
  const isLocked = usePlayerStore((s) => s.isLocked);
  const isFullscreen = usePlayerStore((s) => s.isFullscreen);
  const isHold2x = usePlayerStore((s) => s.isHold2x);
  const controlsVisible = usePlayerStore((s) => s.controlsVisible);
  const episodePanelOpen = usePlayerStore((s) => s.episodePanelOpen);
  const activeServerName = usePlayerStore((s) => s.activeServerName);
  const activeResolutionLabel = usePlayerStore((s) => s.activeResolutionLabel);
  const isOfflinePlayback = usePlayerStore((s) => s.isOfflinePlayback);
  const isImaxStream = usePlayerStore((s) => s.isImaxStream);
  const isP2pActive = usePlayerStore((s) => s.isP2pActive);
  const p2pStats = usePlayerStore((s) => s.p2pStats);
  const isSearchingStreams = usePlayerStore((s) => s.isSearchingStreams);
  const showRemainingTime = usePlayerStore((s) => s.showRemainingTime);
  const sleepTimerMode = usePlayerStore((s) => s.sleepTimerMode);
  const sleepSecondsLeft = usePlayerStore((s) => s.sleepSecondsLeft);
  const resumeNoticeSec = usePlayerStore((s) => s.resumeNoticeSec);
  const setLocked = usePlayerStore((s) => s.setLocked);
  const setActiveSheet = usePlayerStore((s) => s.setActiveSheet);
  const setMpvUpdate = usePlayerStore((s) => s.setMpvUpdate);

  const seekIntervalSeconds = usePreferencesStore((s) => s.seekIntervalSeconds);
  const decoderMode = usePreferencesStore((s) => s.decoderMode);
  const imaxPictureMode = usePreferencesStore((s) => s.imaxPictureMode);
  const autoCropLetterbox = usePreferencesStore((s) => s.autoCropLetterbox);
  const updatePref = usePreferencesStore((s) => s.updatePref);

  const [moreOpen, setMoreOpen] = useState(false);
  const [quickCapsOpen, setQuickCapsOpen] = useState(false);
  const [statsOpen, setStatsOpen] = useState(false);
  const [hoverSeek, setHoverSeek] = useState<{ pct: number; sec: number } | null>(null);
  const [copyToast, setCopyToast] = useState(false);
  const sliderTrackRef = useRef<HTMLDivElement>(null);
  const moreMenuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const onStatsKey = (e: KeyboardEvent) => {
      const tag = (document.activeElement as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;
      if (e.key.toLowerCase() === 's' && e.shiftKey) {
        e.preventDefault();
        setStatsOpen((v) => !v);
      }
    };
    window.addEventListener('keydown', onStatsKey);
    return () => window.removeEventListener('keydown', onStatsKey);
  }, []);

  useEffect(() => {
    if (!moreOpen) return;
    const onDown = (e: MouseEvent) => {
      if (moreMenuRef.current && !moreMenuRef.current.contains(e.target as Node)) {
        setMoreOpen(false);
      }
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMoreOpen(false);
    };
    window.addEventListener('mousedown', onDown);
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('mousedown', onDown);
      window.removeEventListener('keydown', onKey);
    };
  }, [moreOpen]);

  if (isLocked) {
    return (
      <div
        className="absolute top-5 right-6 z-40"
        onClick={(e) => e.stopPropagation()}
        onPointerDown={(e) => e.stopPropagation()}
      >
        <button
          type="button"
          aria-label="Unlock screen"
          onClick={() => setLocked(false)}
          className="bynge-glass px-3.5 h-10 rounded-full flex items-center gap-2 text-[var(--accent-primary)] hover:bg-white/15 cursor-pointer"
        >
          <LockUnlockedIcon size={18} />
          <span className="text-xs font-semibold">Unlock</span>
        </button>
      </div>
    );
  }

  if (!controlsVisible) {
    return isHold2x ? (
      <div className="pointer-events-none absolute top-5 left-1/2 -translate-x-1/2 z-30">
        <GlassSurface radius="pill" className="px-4 py-1.5 text-xs font-bold text-white flex items-center gap-1.5">
          <Zap size={13} className="text-[var(--accent-primary)]" /> 2.0x Speed
        </GlassSurface>
      </div>
    ) : null;
  }

  const progress = durationSec > 0 ? Math.min(1, positionSec / durationSec) : 0;
  const remainingSec = Math.max(0, durationSec - positionSec);

  const cycleAspect = () => {
    const order: AspectMode[] = ['fit', 'fill', '16:9', '21:9', 'stretch'];
    const idx = order.indexOf(aspectMode);
    const next = order[(idx + 1) % order.length];
    setMpvUpdate({ aspectMode: next });
    void bridge.player.setAspect(next);
  };

  const cycleSpeed = () => {
    const order = [0.75, 1.0, 1.25, 1.5, 2.0];
    const idx = order.findIndex((s) => Math.abs(s - speed) < 0.05);
    const next = order[(idx + 1) % order.length];
    setMpvUpdate({ speed: next });
    void bridge.player.setSpeed(next);
  };

  const cycleDecoder = () => {
    const order: Array<'auto' | 'hw' | 'sw'> = ['auto', 'hw', 'sw'];
    const idx = order.indexOf(decoderMode);
    const next = order[(idx + 1) % order.length];
    updatePref('decoderMode', next);
    void bridge.player.setDecoder(next);
  };

  const formatP2pRate = (kbps: number) => {
    if (kbps >= 1024) return `${(kbps / 1024).toFixed(1)} MB/s`;
    return `${Math.round(kbps)} KB/s`;
  };

  return (
    <div className="absolute inset-0 z-20 flex flex-col justify-between p-6 bg-gradient-to-t from-black/90 via-transparent to-black/80 pointer-events-none">
      <StatsOsd visible={statsOpen} />
      {/* Zone 1: Desktop Cinema Top Header Bar (Stats, PiP, Fullscreen — no thumb Lock) */}
      <div
        className="flex items-start justify-between gap-4 pointer-events-auto"
        onClick={(e) => e.stopPropagation()}
        onPointerDown={(e) => e.stopPropagation()}
        onDoubleClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-3 min-w-0">
          <button
            type="button"
            aria-label="Back from player"
            onClick={onExit}
            className="bynge-glass w-10 h-10 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer shrink-0"
          >
            <ArrowLeft size={18} />
          </button>
          <div className="min-w-0">
            <div className="flex items-center gap-2 min-w-0">
              <h2 className="text-base font-semibold text-white truncate">{title}</h2>
              {isImaxStream && (
                <span className="px-2 py-0.5 rounded-md bg-amber-500/20 border border-amber-400/40 text-amber-300 text-[10px] font-bold tracking-wider shrink-0">
                  IMAX
                </span>
              )}
              {isOfflinePlayback && (
                <span className="px-2 py-0.5 rounded-md bg-emerald-500/20 border border-emerald-400/40 text-emerald-300 text-[10px] font-bold shrink-0">
                  OFFLINE
                </span>
              )}
              {activeResolutionLabel && activeResolutionLabel !== 'Auto' && (
                <span className="px-2 py-0.5 rounded-md bg-white/10 border border-white/15 text-white text-[10px] font-bold shrink-0">
                  {activeResolutionLabel}
                </span>
              )}
              {activeServerName && (
                <span className="hidden sm:inline-block px-2 py-0.5 rounded-md bg-white/8 text-[var(--text-secondary)] text-[10px] font-medium truncate max-w-[180px]">
                  {activeServerName}
                </span>
              )}
            </div>
            {subtitleLabel && (
              <div className="text-xs text-[var(--text-secondary)] truncate">{subtitleLabel}</div>
            )}
          </div>
        </div>

        <div className="flex items-center gap-2 shrink-0">
          {sleepTimerMode !== 'off' && (
            <button
              type="button"
              onClick={() => setActiveSheet('sleep_timer')}
              className="bynge-glass px-2.5 h-9 rounded-full text-[11px] font-semibold text-amber-300 flex items-center gap-1.5 cursor-pointer"
            >
              <Clock size={13} />
              {sleepTimerMode === 'episode'
                ? 'End of Ep'
                : sleepSecondsLeft != null
                  ? `${Math.ceil(sleepSecondsLeft / 60)}m`
                  : `${sleepTimerMode}m`}
            </button>
          )}
          <button
            type="button"
            aria-label="Toggle stats OSD"
            onClick={() => setStatsOpen((v) => !v)}
            className={`bynge-glass px-3 h-9 rounded-full text-[11px] font-mono font-semibold flex items-center gap-1.5 cursor-pointer ${
              statsOpen ? 'text-[var(--accent-primary)] border-white/35' : 'text-white/90 hover:bg-white/15'
            }`}
          >
            Stats
          </button>
          <button
            type="button"
            aria-label="Mini player PiP"
            onClick={onTogglePip}
            className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer"
          >
            <PictureInPicture2 size={16} />
          </button>
          <button
            type="button"
            aria-label="Toggle fullscreen"
            onClick={onToggleFullscreen}
            className="bynge-glass w-9 h-9 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer"
          >
            {isFullscreen ? <Minimize2 size={16} /> : <Maximize2 size={16} />}
          </button>
        </div>
      </div>

      {/* Zone 2: Center Transport + P2P Swarm Pill */}
      <div className="flex flex-col items-center gap-3">
        <div
          className="flex items-center justify-center gap-6 sm:gap-9 pointer-events-auto"
          onClick={(e) => e.stopPropagation()}
          onPointerDown={(e) => e.stopPropagation()}
          onDoubleClick={(e) => e.stopPropagation()}
        >
          {hasEpisodes && (
            <button
              type="button"
              aria-label="Previous episode"
              disabled={!hasPrevEpisode}
              onClick={onPrevEpisode}
              className="bynge-glass bynge-press w-10 h-10 rounded-full flex items-center justify-center text-white hover:bg-white/15 disabled:opacity-35 cursor-pointer"
            >
              <SkipBack size={18} />
            </button>
          )}

          <button
            type="button"
            aria-label={`Seek back ${seekIntervalSeconds}s`}
            onClick={() => onSeekDelta(-seekIntervalSeconds)}
            className="bynge-glass bynge-press w-12 h-12 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer relative"
            title={`Rewind ${seekIntervalSeconds}s`}
          >
            <SkipBack10Icon size={23} />
          </button>

          <button
            type="button"
            aria-label={paused ? 'Play' : 'Pause'}
            onClick={onTogglePlay}
            className="bynge-press w-16 h-16 rounded-full bg-[var(--accent-primary)] text-[#05070B] flex items-center justify-center shadow-2xl cursor-pointer"
          >
            {paused ? <Play size={26} /> : <Pause size={26} />}
          </button>

          <button
            type="button"
            aria-label={`Seek forward ${seekIntervalSeconds}s`}
            onClick={() => onSeekDelta(seekIntervalSeconds)}
            className="bynge-glass bynge-press w-12 h-12 rounded-full flex items-center justify-center text-white hover:bg-white/15 cursor-pointer relative"
            title={`Forward ${seekIntervalSeconds}s`}
          >
            <SkipForward10Icon size={23} />
          </button>

          {hasEpisodes && (
            <button
              type="button"
              aria-label="Next episode"
              disabled={!hasNextEpisode}
              onClick={onNextEpisode}
              className="bynge-glass bynge-press w-10 h-10 rounded-full flex items-center justify-center text-white hover:bg-white/15 disabled:opacity-35 cursor-pointer"
            >
              <SkipForward size={18} />
            </button>
          )}
        </div>

        {isP2pActive && p2pStats && (
          <GlassSurface radius="pill" className="px-3.5 py-1 text-[11px] text-sky-200 flex items-center gap-2">
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
            P2P · {p2pStats.livePeers} peers · ↓ {formatP2pRate(p2pStats.downloadKbps)} ·{' '}
            {p2pStats.bufferPercent.toFixed(0)}%
          </GlassSurface>
        )}

        {resumeNoticeSec != null && resumeNoticeSec > 10 && onStartOver && (
          <div
            className="pointer-events-auto"
            onClick={(e) => e.stopPropagation()}
            onPointerDown={(e) => e.stopPropagation()}
          >
            <GlassSurface radius="pill" className="px-3.5 py-1.5 text-xs text-white flex items-center gap-3">
              <span>Resumed from {formatPlayerTime(resumeNoticeSec)}</span>
              <button
                type="button"
                onClick={onStartOver}
                className="text-[var(--accent-primary)] font-semibold hover:underline flex items-center gap-1 cursor-pointer"
              >
                <RotateCcw size={12} /> Start Over
              </button>
            </GlassSurface>
          </div>
        )}
      </div>

      {/* Zone 3: Bottom 3-Row Control Dock */}
      <div
        className="space-y-2.5 pointer-events-auto relative"
        onClick={(e) => e.stopPropagation()}
        onPointerDown={(e) => e.stopPropagation()}
        onDoubleClick={(e) => e.stopPropagation()}
      >
        {/* Row 1: Expandable Metadata & Quick Toggles */}
        <div className="flex flex-wrap items-center justify-between gap-2 text-[11px]">
          <div className="flex flex-wrap items-center gap-1.5 text-[var(--text-secondary)]">
            {year && <span className="px-2 py-0.5 rounded-full bg-white/8 text-white/85">{year}</span>}
            {genres?.slice(0, 2).map((g) => (
              <span key={g} className="px-2 py-0.5 rounded-full bg-white/8 text-white/85">
                {g}
              </span>
            ))}
            {hasImaxStream && onSwitchImax && (
              <button
                type="button"
                onClick={onSwitchImax}
                className={`px-2.5 py-0.5 rounded-full flex items-center gap-1 cursor-pointer ${
                  isImaxStream
                    ? 'bg-amber-500/25 text-amber-200 border border-amber-400/40'
                    : 'bg-white/10 text-amber-200/90 hover:bg-amber-500/20'
                }`}
              >
                <Sparkles size={11} /> {isImaxStream ? 'IMAX Edition Active' : 'Switch to IMAX Edition'}
              </button>
            )}
            <button
              type="button"
              onClick={() => setQuickCapsOpen((v) => !v)}
              className="px-2.5 py-0.5 rounded-full bg-white/10 text-white hover:bg-white/18 flex items-center gap-1 cursor-pointer"
            >
              <span>{aspectMode.toUpperCase()}</span>
              <span>·</span>
              <span>{speed}x</span>
              <span>·</span>
              <span>{decoderMode.toUpperCase()}</span>
              <ChevronRight size={11} className={`transition-transform ${quickCapsOpen ? 'rotate-90' : ''}`} />
            </button>

            {quickCapsOpen && (
              <>
                <button
                  type="button"
                  onClick={cycleAspect}
                  className="px-2.5 py-0.5 rounded-full bg-white/12 text-white hover:bg-white/20 cursor-pointer"
                >
                  Aspect: {aspectMode.toUpperCase()}
                </button>
                <button
                  type="button"
                  onClick={cycleSpeed}
                  className="px-2.5 py-0.5 rounded-full bg-white/12 text-white hover:bg-white/20 cursor-pointer"
                >
                  Speed: {speed}x
                </button>
                <button
                  type="button"
                  onClick={cycleDecoder}
                  className="px-2.5 py-0.5 rounded-full bg-white/12 text-white hover:bg-white/20 cursor-pointer"
                >
                  Decoder: {decoderMode.toUpperCase()}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const next = !imaxPictureMode;
                    updatePref('imaxPictureMode', next);
                    void bridge.player.setPictureMode(autoCropLetterbox, next);
                  }}
                  className={`px-2.5 py-0.5 rounded-full flex items-center gap-1 cursor-pointer ${
                    imaxPictureMode ? 'bg-amber-500/25 text-amber-200 border border-amber-400/40' : 'bg-white/12 text-white'
                  }`}
                >
                  <Sparkles size={11} /> IMAX HDR
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const next = !autoCropLetterbox;
                    updatePref('autoCropLetterbox', next);
                    void bridge.player.setPictureMode(next, imaxPictureMode);
                  }}
                  className={`px-2.5 py-0.5 rounded-full flex items-center gap-1 cursor-pointer ${
                    autoCropLetterbox ? 'bg-sky-500/25 text-sky-200 border border-sky-400/40' : 'bg-white/12 text-white'
                  }`}
                >
                  <Crop size={11} /> Auto-Crop
                </button>
              </>
            )}
          </div>

          {copyToast && (
            <span className="px-2.5 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300 font-medium">
              Stream URL copied
            </span>
          )}
        </div>

        {/* Row 2: Scrubber + Hover Time Tooltip + Clickable Remaining Time */}
        <div
          ref={sliderTrackRef}
          className="relative flex items-center gap-3 text-xs text-white tabular-nums"
          onMouseMove={(e) => {
            if (!sliderTrackRef.current || durationSec <= 0) return;
            const input = sliderTrackRef.current.querySelector('input');
            const rect = (input ?? sliderTrackRef.current).getBoundingClientRect();
            const pct = Math.max(0, Math.min(1, (e.clientX - rect.left) / Math.max(1, rect.width)));
            setHoverSeek({ pct, sec: pct * durationSec });
          }}
          onMouseLeave={() => setHoverSeek(null)}
        >
          {hoverSeek && (
            <SeekPreviewCard percent={hoverSeek.pct} seconds={hoverSeek.sec} />
          )}
          <span className="w-14 text-right font-mono tabular-nums">{formatPlayerTime(positionSec)}</span>
          <input
            type="range"
            min={0}
            max={Math.max(1, durationSec)}
            step={0.5}
            value={Math.min(positionSec, Math.max(1, durationSec))}
            onChange={(e) => {
              if (episodePanelOpen) {
                setMpvUpdate({ episodePanelOpen: false });
              }
              onSeekAbsolute(Number(e.target.value));
            }}
            aria-label="Seek slider"
            className="flex-1 accent-[var(--accent-primary)] cursor-pointer h-1 hover:h-2 transition-all"
            style={{ backgroundSize: `${progress * 100}% 100%` }}
          />
          <button
            type="button"
            onClick={() => setMpvUpdate({ showRemainingTime: !showRemainingTime })}
            title="Click to toggle remaining vs total duration"
            className="w-16 text-left font-mono tabular-nums text-[var(--text-secondary)] hover:text-white cursor-pointer"
          >
            {showRemainingTime ? `-${formatPlayerTime(remainingSec)}` : formatPlayerTime(durationSec)}
          </button>
        </div>

        {/* Row 3: Centered Desktop Floating Glass Capsule */}
        <div className="flex justify-center">
        <GlassSurface radius="pill" className="bynge-glass-hud px-3 sm:px-4 py-2 inline-flex items-center gap-1.5 sm:gap-2 relative shadow-2xl">
          <div className="flex items-center flex-wrap gap-1 sm:gap-1.5">
            {hasEpisodes && (
              <button
                type="button"
                onClick={() => setMpvUpdate({ episodePanelOpen: !episodePanelOpen, activeSheet: 'none' })}
                className={`px-3 h-8 rounded-full text-xs font-medium flex items-center gap-1.5 cursor-pointer ${
                  episodePanelOpen ? 'bg-white/15 text-white' : 'hover:bg-white/10 text-white'
                }`}
              >
                <Tv size={14} /> Episodes
              </button>
            )}
            <button
              type="button"
              onClick={() => setActiveSheet('audio')}
              className="px-3 h-8 rounded-full hover:bg-white/10 text-xs font-medium text-white flex items-center gap-1.5 cursor-pointer"
            >
              <Headphones size={14} /> Audio & DSP
            </button>
            <button
              type="button"
              onClick={() => setActiveSheet('subtitles')}
              className="px-3 h-8 rounded-full hover:bg-white/10 text-xs font-medium text-white flex items-center gap-1.5 cursor-pointer"
            >
              <Subtitles size={14} /> Subtitles
            </button>
            <button
              type="button"
              onClick={() => setActiveSheet('quality')}
              className="px-3 h-8 rounded-full hover:bg-white/10 text-xs font-medium text-white flex items-center gap-1.5 cursor-pointer"
            >
              <FhdBadgeIcon size={15} /> Quality
            </button>
            <button
              type="button"
              onClick={() => setActiveSheet('sources')}
              className="px-3 h-8 rounded-full hover:bg-white/10 text-xs font-medium text-white flex items-center gap-1.5 cursor-pointer"
            >
              <Layers size={14} />
              <span>Sources{streamCount > 0 ? ` (${streamCount})` : ''}</span>
              {isSearchingStreams && (
                <span className="w-2 h-2 rounded-full bg-[var(--accent-primary)] animate-ping" />
              )}
            </button>
            <button
              type="button"
              onClick={() => setActiveSheet('settings')}
              className="px-3 h-8 rounded-full hover:bg-white/10 text-xs font-medium text-white flex items-center gap-1.5 cursor-pointer"
            >
              <Sliders size={14} /> Settings
            </button>

            <div ref={moreMenuRef} className="relative">
              <button
                type="button"
                aria-label="More playback actions"
                onClick={() => setMoreOpen((v) => !v)}
                className="w-8 h-8 rounded-full hover:bg-white/10 text-white flex items-center justify-center cursor-pointer"
              >
                <MoreVertical size={15} />
              </button>
              {moreOpen && (
                <div className="absolute bottom-11 left-0 w-48 rounded-[16px] bg-[#121620]/95 backdrop-blur-xl border border-white/15 p-1.5 shadow-2xl space-y-1 z-50">
                  <button
                    type="button"
                    onClick={() => {
                      setMoreOpen(false);
                      setActiveSheet('sleep_timer');
                    }}
                    className="w-full px-3 py-2 rounded-[10px] hover:bg-white/10 text-left text-xs text-white flex items-center gap-2 cursor-pointer"
                  >
                    <Clock size={14} /> Sleep Timer
                  </button>
                  {onOpenExternal && (
                    <button
                      type="button"
                      disabled={!hasActiveUrl}
                      onClick={() => {
                        setMoreOpen(false);
                        onOpenExternal();
                      }}
                      className="w-full px-3 py-2 rounded-[10px] hover:bg-white/10 disabled:opacity-40 text-left text-xs text-white flex items-center gap-2 cursor-pointer"
                    >
                      <ExternalLink size={14} /> Open External Player
                    </button>
                  )}
                  {onCopyStreamUrl && (
                    <button
                      type="button"
                      disabled={!hasActiveUrl}
                      onClick={() => {
                        setMoreOpen(false);
                        onCopyStreamUrl();
                        setCopyToast(true);
                        window.setTimeout(() => setCopyToast(false), 2000);
                      }}
                      className="w-full px-3 py-2 rounded-[10px] hover:bg-white/10 disabled:opacity-40 text-left text-xs text-white flex items-center gap-2 cursor-pointer"
                    >
                      <Copy size={14} /> Copy Stream Link
                    </button>
                  )}
                  <button
                    type="button"
                    aria-label="Lock screen"
                    onClick={() => {
                      setMoreOpen(false);
                      setLocked(true);
                    }}
                    className="w-full px-3 py-2 rounded-[10px] hover:bg-white/10 text-left text-xs text-white flex items-center gap-2 cursor-pointer"
                  >
                    <LockClosedIcon size={14} /> Lock Keyboard
                  </button>
                </div>
              )}
            </div>
          </div>

          <div className="flex items-center gap-1.5 shrink-0 pl-1 border-l border-white/10">
            <button
              type="button"
              aria-label="Toggle mute"
              onClick={() => {
                const nextVol = volume > 0 ? 0 : 100;
                setMpvUpdate({ volume: nextVol });
                void bridge.player.setVolume(nextVol);
              }}
              className="w-8 h-8 rounded-full flex items-center justify-center text-white hover:bg-white/10 cursor-pointer"
            >
              {volume === 0 ? <VolumeX size={16} /> : <Volume2 size={16} />}
            </button>
          </div>
        </GlassSurface>
        </div>
      </div>
    </div>
  );
}
