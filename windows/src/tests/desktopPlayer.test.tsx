import { render, screen, fireEvent } from '@testing-library/react';
import { PlayerScreen } from '../player/PlayerScreen';
import { usePlayerStore } from '../state/usePlayerStore';
import type { PlayLaunchPayload } from '../screens/MediaDetailsScreen';

const SERIES_PAYLOAD: PlayLaunchPayload = {
  url: 'https://cdn.example/s1e1.mkv',
  title: 'Severance',
  mediaId: 'tmdb:95396',
  mediaType: 'TV_SERIES',
  seasonNumber: 1,
  episodeNumber: 1,
  episodeTitle: 'Good News About Hell',
  seasonCount: 2,
  episodes: [
    { seasonNumber: 1, episodeNumber: 1, title: 'Good News About Hell', overview: 'Mark leads MDR.', runtimeMinutes: 57 },
    { seasonNumber: 1, episodeNumber: 2, title: 'Half Loop', overview: 'Helly starts orientation.', runtimeMinutes: 55 },
  ],
  headers: {},
  candidates: [
    {
      name: 'Direct 4K',
      title: 'Severance S01E01 2160p',
      url: 'https://cdn.example/s1e1.mkv',
      quality: '4K',
      headers: {},
      subtitles: [],
      isTorrent: false,
    },
  ],
};

describe('Task 25: Distinct Windows Cinema Player', () => {
  it('renders Stats, PiP, and Fullscreen in desktop top bar without thumb Lock button', () => {
    render(<PlayerScreen payload={SERIES_PAYLOAD} onExit={() => {}} />);
    expect(screen.getByRole('button', { name: 'Toggle stats OSD' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Mini player PiP' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Toggle fullscreen' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Lock screen' })).not.toBeInTheDocument();
  });

  it('toggles Stats OSD and hides horizontal Episodes drawer when scrubbing', () => {
    render(<PlayerScreen payload={SERIES_PAYLOAD} onExit={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'Toggle stats OSD' }));
    expect(screen.getByTestId('player-stats-osd')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Episodes' }));
    expect(screen.getByTestId('desktop-episodes-drawer')).toBeInTheDocument();

    usePlayerStore.getState().setMpvUpdate({ durationSec: 3600 });
    fireEvent.change(screen.getByRole('slider', { name: 'Seek slider' }), { target: { value: '120' } });
    expect(screen.queryByTestId('desktop-episodes-drawer')).not.toBeInTheDocument();
  });
});
