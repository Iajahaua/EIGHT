import { render, screen, fireEvent } from '@testing-library/react';
import { preferredAudioLanguages } from '../streams/regionPresets';
import { deduplicateAndRankOptions } from '../streams/streamEngine';
import { PlayerSheets } from '../player/PlayerSheets';
import { usePlayerStore } from '../state/usePlayerStore';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { ProfilePinModal } from '../components/ProfilePinModal';
import { SettingsRootScreen } from '../screens/settings/SettingsRootScreen';

describe('win-v1.2.0 Multi-Language, Subtitles, IMAX Edition & UI Fixes', () => {
  it('honors explicit GLOBAL region preset as English instead of forcing locale fallback', () => {
    expect(preferredAudioLanguages(['GLOBAL'])).toEqual(['en']);
    expect(preferredAudioLanguages(['INDIA_ALL']).slice(0, 2)).toEqual(['hi', 'en']);
  });

  it('switches stream languages & IMAX edition in PlayerSheets Audio & Sources without duplicating Recommended', () => {
    const ranked = deduplicateAndRankOptions(
      [
        {
          name: 'StreamHub [HIN]',
          title: 'Dune Part Two 2024 1080p Hindi',
          url: 'https://cdn.example/hi.mp4',
          quality: '1080p',
          language: 'hi',
          headers: {},
          subtitles: [],
          isTorrent: false,
        },
        {
          name: 'OpenMatte IMAX [ENG]',
          title: 'Dune Part Two 2024 2160p IMAX Enhanced English',
          url: 'https://cdn.example/imax.mp4',
          quality: '4K',
          language: 'en',
          headers: {},
          subtitles: [{ url: 'https://subs.example/en.vtt', lang: 'en', label: 'English (Web)' }],
          isTorrent: false,
        },
      ],
      {
        hints: { titles: ['Dune Part Two'], year: 2024, mediaType: 'MOVIE' },
        hasDebrid: false,
        preferredHeight: 1080,
        activePresetIds: ['INDIA_ALL'],
      }
    );

    const onSwitchSource = vi.fn();
    usePlayerStore.setState({ activeSheet: 'audio', aspectMode: 'fit', tracks: [] });

    const { rerender } = render(
      <PlayerSheets
        title="Dune: Part Two"
        mediaId="tmdb:693134"
        mediaType="MOVIE"
        currentUrl="https://cdn.example/hi.mp4"
        candidates={ranked.map((r) => r.stream)}
        evaluatedOptions={ranked}
        activeSubtitles={[{ url: 'https://subs.example/en.vtt', lang: 'en', label: 'English (Provider)' }]}
        stremioSubtitles={[{ url: 'https://stremio.example/hi.srt', lang: 'hi', label: 'Hindi OpenSubtitles' }]}
        onSwitchSource={onSwitchSource}
      />
    );

    expect(screen.getByText(/Switch Stream Language/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /IMAX Edition/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /English \(1\)/i }));
    expect(onSwitchSource).toHaveBeenCalledWith(
      expect.objectContaining({ url: 'https://cdn.example/imax.mp4' }),
      expect.objectContaining({ isImax: true })
    );

    usePlayerStore.setState({ activeSheet: 'subtitles' });
    rerender(
      <PlayerSheets
        title="Dune: Part Two"
        mediaId="tmdb:693134"
        mediaType="MOVIE"
        currentUrl="https://cdn.example/imax.mp4"
        candidates={ranked.map((r) => r.stream)}
        evaluatedOptions={ranked}
        activeSubtitles={[{ url: 'https://subs.example/en.vtt', lang: 'en', label: 'English (Provider)' }]}
        stremioSubtitles={[{ url: 'https://stremio.example/hi.srt', lang: 'hi', label: 'Hindi OpenSubtitles' }]}
        onSwitchSource={onSwitchSource}
      />
    );
    expect(screen.getByText('English (Provider)')).toBeInTheDocument();
    expect(screen.getByText('Hindi OpenSubtitles')).toBeInTheDocument();

    usePlayerStore.setState({ activeSheet: 'sources' });
    rerender(
      <PlayerSheets
        title="Dune: Part Two"
        mediaId="tmdb:693134"
        mediaType="MOVIE"
        currentUrl="https://cdn.example/hi.mp4"
        candidates={ranked.map((r) => r.stream)}
        evaluatedOptions={ranked}
        onSwitchSource={onSwitchSource}
      />
    );
    // Recommended shows top item once, regular list shows remaining 1 item
    expect(screen.getAllByText('StreamHub [HIN]').length).toBe(1);
    expect(screen.getByRole('button', { name: /IMAX \(1\)/i })).toBeInTheDocument();

    usePlayerStore.setState({ activeSheet: 'settings', aspectMode: 'fit' });
    rerender(
      <PlayerSheets
        title="Dune: Part Two"
        mediaId="tmdb:693134"
        mediaType="MOVIE"
        currentUrl="https://cdn.example/hi.mp4"
        candidates={ranked.map((r) => r.stream)}
        evaluatedOptions={ranked}
        onSwitchSource={onSwitchSource}
      />
    );
    fireEvent.click(screen.getByRole('button', { name: /Auto-Crop Letterbox/i }));
    expect(usePlayerStore.getState().aspectMode).toBe('fit');
  });

  it('strips non-digits and offers Switch Profile escape on locked ProfilePinModal', () => {
    const onSwitchProfile = vi.fn();
    render(
      <ProfilePinModal
        open={true}
        profileName="Master"
        allowCancel={false}
        onSwitchProfile={onSwitchProfile}
        onClose={() => {}}
        onVerify={async () => false}
        onSuccess={() => {}}
      />
    );

    const input = screen.getByPlaceholderText('4–6 digit PIN') as HTMLInputElement;
    fireEvent.change(input, { target: { value: '12ab34!' } });
    expect(input.value).toBe('1234');
    fireEvent.click(screen.getByRole('button', { name: 'Switch Profile' }));
    expect(onSwitchProfile).toHaveBeenCalled();
  });

  it('hides Developer Options behind 7-tap About unlock', () => {
    usePreferencesStore.setState({ developerModeUnlocked: false });
    render(<SettingsRootScreen onBack={() => {}} />);

    expect(screen.queryByRole('button', { name: 'Developer Options' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'About' }));
    const verBtn = screen.getByRole('button', { name: /EIGHT Desktop/i });
    for (let i = 0; i < 7; i++) {
      fireEvent.click(verBtn);
    }
    expect(usePreferencesStore.getState().developerModeUnlocked).toBe(true);
    expect(screen.getByRole('button', { name: 'Developer Options' })).toBeInTheDocument();
  });
});
