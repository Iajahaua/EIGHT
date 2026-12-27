import { create } from 'zustand';
import type { MpvTrack, P2pStats, SkipInterval } from '../bridge/tauriBridge';

export type ActivePlayerSheet =
  | 'none'
  | 'sources'
  | 'audio'
  | 'subtitles'
  | 'quality'
  | 'settings'
  | 'sleep_timer';

export type AspectMode = 'fit' | 'fill' | '16:9' | '21:9' | 'imax' | 'stretch';
export type DialogueBoostLevel = 'off' | 'low' | 'medium' | 'high';
export type SleepTimerMode = 'off' | '15' | '30' | '45' | '60' | 'episode';

export function buildDspPresetString(
  boost: DialogueBoostLevel,
  nightDrc: boolean,
  imaxTheater = false
): string {
  if (imaxTheater) return 'imax';
  if (boost === 'off' && !nightDrc) return 'off';
  if (boost === 'off' && nightDrc) return 'night';
  const base = boost === 'low' ? 'dialogue_low' : boost === 'high' ? 'dialogue_high' : 'dialogue_med';
  return nightDrc ? `${base}+night` : base;
}

interface PlayerStoreState {
  positionSec: number;
  durationSec: number;
  paused: boolean;
  buffering: boolean;
  volume: number;
  speed: number;
  audioDelayMs: number;
  subDelayMs: number;
  aspectMode: AspectMode;
  dialogueBoost: DialogueBoostLevel;
  nightModeDrc: boolean;
  imaxTheaterAudio: boolean;
  tracks: MpvTrack[];
  activeSubId: number | null;
  activeAudioId: number | null;
  isLocked: boolean;
  isFullscreen: boolean;
  isPip: boolean;
  controlsVisible: boolean;
  activeSheet: ActivePlayerSheet;
  episodePanelOpen: boolean;
  brightnessOffset: number;
  seekFeedback: { label: string; side: 'left' | 'right' } | null;
  isHold2x: boolean;
  isSearchingStreams: boolean;
  skipIntervals: SkipInterval[];
  failoverBanner: string | null;
  playbackError: string | null;
  showRemainingTime: boolean;
  sleepTimerMode: SleepTimerMode;
  sleepSecondsLeft: number | null;
  activeServerName: string;
  activeResolutionLabel: string;
  isOfflinePlayback: boolean;
  isImaxStream: boolean;
  isP2pActive: boolean;
  p2pStats: P2pStats | null;
  resumeNoticeSec: number | null;
  setMpvUpdate: (patch: Partial<PlayerStoreState>) => void;
  setActiveSheet: (sheet: ActivePlayerSheet) => void;
  setLocked: (locked: boolean) => void;
  setControlsVisible: (visible: boolean) => void;
  setSeekFeedback: (fb: { label: string; side: 'left' | 'right' } | null) => void;
  reset: () => void;
}

export const usePlayerStore = create<PlayerStoreState>((set) => ({
  positionSec: 0,
  durationSec: 0,
  paused: false,
  buffering: false,
  volume: 100,
  speed: 1,
  audioDelayMs: 0,
  subDelayMs: 0,
  aspectMode: 'fit',
  dialogueBoost: 'off',
  nightModeDrc: false,
  imaxTheaterAudio: false,
  tracks: [],
  activeSubId: null,
  activeAudioId: null,
  isLocked: false,
  isFullscreen: false,
  isPip: false,
  controlsVisible: true,
  activeSheet: 'none',
  episodePanelOpen: false,
  brightnessOffset: 0,
  seekFeedback: null,
  isHold2x: false,
  isSearchingStreams: false,
  skipIntervals: [],
  failoverBanner: null,
  playbackError: null,
  showRemainingTime: false,
  sleepTimerMode: 'off',
  sleepSecondsLeft: null,
  activeServerName: '',
  activeResolutionLabel: '',
  isOfflinePlayback: false,
  isImaxStream: false,
  isP2pActive: false,
  p2pStats: null,
  resumeNoticeSec: null,

  setMpvUpdate: (patch) => set((s) => ({ ...s, ...patch })),
  setActiveSheet: (activeSheet) => set({ activeSheet, episodePanelOpen: false }),
  setLocked: (isLocked) => set({ isLocked, activeSheet: 'none', episodePanelOpen: false }),
  setControlsVisible: (controlsVisible) => set({ controlsVisible }),
  setSeekFeedback: (seekFeedback) => set({ seekFeedback }),
  reset: () =>
    set({
      positionSec: 0,
      durationSec: 0,
      paused: false,
      buffering: false,
      audioDelayMs: 0,
      subDelayMs: 0,
      aspectMode: 'fit',
      dialogueBoost: 'off',
      nightModeDrc: false,
      imaxTheaterAudio: false,
      tracks: [],
      activeSubId: null,
      activeAudioId: null,
      isLocked: false,
      isFullscreen: false,
      isPip: false,
      controlsVisible: true,
      activeSheet: 'none',
      episodePanelOpen: false,
      brightnessOffset: 0,
      seekFeedback: null,
      isHold2x: false,
      isSearchingStreams: false,
      skipIntervals: [],
      failoverBanner: null,
      playbackError: null,
      showRemainingTime: false,
      sleepTimerMode: 'off',
      sleepSecondsLeft: null,
      activeServerName: '',
      activeResolutionLabel: '',
      isOfflinePlayback: false,
      isImaxStream: false,
      isP2pActive: false,
      p2pStats: null,
      resumeNoticeSec: null,
    }),
}));
