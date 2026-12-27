import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { StreamsFinderSheet, rankAndSortStreams } from '../components/StreamsFinderSheet';
import { VaultScreen } from '../screens/VaultScreen';
import { ProfilePinModal } from '../components/ProfilePinModal';
import type { StreamSource } from '../bridge/tauriBridge';

const UNSORTED_STREAMS: StreamSource[] = [
  {
    name: 'DirectHost',
    title: 'Movie.720p.WEB',
    url: 'https://cdn.example/720.mp4',
    quality: '720p',
    headers: {},
    subtitles: [],
    isTorrent: false,
  },
  {
    name: 'Torrentio',
    title: 'Movie.2160p.4K.Remux',
    url: 'magnet:?xt=urn:btih:abc',
    quality: '4K',
    headers: {},
    subtitles: [],
    isTorrent: true,
    seeders: 140,
    infoHash: 'abc',
  },
  {
    name: 'RealDebrid',
    title: 'Movie.1080p.Cached',
    url: 'https://rd.example/1080.mkv',
    quality: '1080p',
    headers: {},
    subtitles: [],
    isTorrent: false,
    providerId: 'real_debrid',
  },
];

describe('Task 10: Streams Finder, Vault 5 Tabs & Profile PIN Modal', () => {
  it('ranks 4K above 1080p above 720p and distinguishes TORRENT, DEBRID, and DIRECT badges', () => {
    const sorted = rankAndSortStreams(UNSORTED_STREAMS);
    expect(sorted[0].quality).toBe('4K');
    expect(sorted[1].quality).toBe('1080p');
    expect(sorted[2].quality).toBe('720p');

    render(
      <StreamsFinderSheet
        open={true}
        title="Fight Club"
        loading={false}
        streams={sorted}
        onClose={() => {}}
        onSelectStream={() => {}}
        onDownloadStream={() => {}}
      />
    );

    expect(screen.getByText('TORRENT P2P')).toBeInTheDocument();
    expect(screen.getByText('DEBRID')).toBeInTheDocument();
    expect(screen.getByText('DIRECT')).toBeInTheDocument();
  });

  it('switches cleanly across 1:1 Android Vault 3 tabs plus Release Calendar', () => {
    render(<VaultScreen onOpenDetails={() => {}} onPlayOffline={() => {}} />);
    expect(screen.getByRole('button', { name: 'Saved' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Playlists' }));
    expect(screen.getByPlaceholderText('New folder name...')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Downloads' }));
    expect(screen.getByText(/Offline .*Storage/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Upcoming/i }));
    expect(screen.getByText(/Upcoming & Reminders/i)).toBeInTheDocument();
  });

  it('blocks unlock and shows error on incorrect PIN', async () => {
    const onVerify = vi.fn().mockResolvedValue(false);
    const onSuccess = vi.fn();
    render(
      <ProfilePinModal
        open={true}
        profileName="Master"
        onClose={() => {}}
        onVerify={onVerify}
        onSuccess={onSuccess}
      />
    );

    fireEvent.change(screen.getByPlaceholderText('4–6 digit PIN'), { target: { value: '9999' } });
    fireEvent.click(screen.getByRole('button', { name: 'Unlock' }));

    await waitFor(() => {
      expect(screen.getByText(/Incorrect PIN/i)).toBeInTheDocument();
    });
    expect(onSuccess).not.toHaveBeenCalled();
  });
});
