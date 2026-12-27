import { render, screen, fireEvent } from '@testing-library/react';
import { bridge } from '../bridge/tauriBridge';
import { PlayerScreen } from '../player/PlayerScreen';
import type { PlayLaunchPayload } from '../screens/MediaDetailsScreen';

const PAYLOAD: PlayLaunchPayload = {
  url: 'https://cdn.example/video.mkv',
  title: 'Inception',
  mediaId: 'tmdb:27205',
  mediaType: 'MOVIE',
  headers: {},
  candidates: [
    {
      name: 'Primary',
      title: 'Primary 1080p',
      url: 'https://cdn.example/video.mkv',
      quality: '1080p',
      headers: {},
      subtitles: [],
      isTorrent: false,
    },
    {
      name: 'Backup',
      title: 'Backup 720p',
      url: 'https://cdn.example/backup.mkv',
      quality: '720p',
      headers: {},
      subtitles: [],
      isTorrent: false,
    },
  ],
};

describe('Task 12: 1:1 BYNGE Glass Player HUD, Lock, Subtitles Off, Failover & Unmount', () => {
  it('calls setSubTrack(null) when choosing Off in Subtitle sheet', () => {
    const spy = vi.spyOn(bridge.player, 'setSubTrack').mockResolvedValue(undefined);
    render(<PlayerScreen payload={PAYLOAD} onExit={() => {}} />);

    fireEvent.click(screen.getByRole('button', { name: 'Subtitles' }));
    fireEvent.click(screen.getByRole('button', { name: 'Off' }));

    expect(spy).toHaveBeenCalledWith(null);
    spy.mockRestore();
  });

  it('triggers localized seek pill on double-click without half-screen flash overlay', () => {
    const seekSpy = vi.spyOn(bridge.player, 'seek').mockResolvedValue(undefined);
    render(<PlayerScreen payload={PAYLOAD} onExit={() => {}} />);

    const canvas = screen.getByTestId('player-gesture-surface');
    vi.spyOn(canvas, 'getBoundingClientRect').mockReturnValue({
      left: 0,
      top: 0,
      width: 1000,
      height: 600,
      right: 1000,
      bottom: 600,
      x: 0,
      y: 0,
      toJSON: () => ({}),
    });

    fireEvent.doubleClick(canvas, { clientX: 850, clientY: 300 });
    expect(seekSpy).toHaveBeenCalledWith(10, false);
    expect(screen.getByText('+10s')).toBeInTheDocument();
    expect(screen.queryByTestId('half-screen-seek-flash')).not.toBeInTheDocument();
    seekSpy.mockRestore();
  });

  it('locks keyboard seek shortcuts until unlocked', () => {
    const seekSpy = vi.spyOn(bridge.player, 'seek').mockResolvedValue(undefined);
    render(<PlayerScreen payload={PAYLOAD} onExit={() => {}} />);

    fireEvent.click(screen.getByRole('button', { name: 'More playback actions' }));
    fireEvent.click(screen.getByRole('button', { name: 'Lock screen' }));
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    expect(seekSpy).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Unlock screen' }));
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    expect(seekSpy).toHaveBeenCalledWith(10, false);
    seekSpy.mockRestore();
  });

  it('calls player.stopAndHide cleanly when unmounting', () => {
    const stopSpy = vi.spyOn(bridge.player, 'stopAndHide').mockResolvedValue(undefined);
    const { unmount } = render(<PlayerScreen payload={PAYLOAD} onExit={() => {}} />);
    unmount();
    expect(stopSpy).toHaveBeenCalledTimes(1);
    stopSpy.mockRestore();
  });
});
