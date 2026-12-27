import { render, screen, fireEvent } from '@testing-library/react';
import { CONTENT_REGION_PRESETS, preferredAudioLanguages } from '../streams/regionPresets';
import { usePreferencesStore } from '../state/usePreferencesStore';
import { UniverseTrackerScreen } from '../screens/UniverseTrackerScreen';
import { PlaybackSettingsPage } from '../screens/settings/pages/PlaybackSettingsPage';
import { CatalogRegionsSettingsPage } from '../screens/settings/pages/CatalogRegionsSettingsPage';
import { PluginsSettingsPage } from '../screens/settings/pages/PluginsSettingsPage';

describe('win-v1.1.0 1:1 Android Parity & IMAX Suite', () => {
  it('provides all 24 Android ContentRegionPresets with India multi-language priority', () => {
    expect(CONTENT_REGION_PRESETS.length).toBe(24);
    expect(preferredAudioLanguages(['INDIA_ALL']).slice(0, 3)).toEqual(['hi', 'en', 'ta']);
  });

  it('renders full 12 franchises (243 entries) in UniverseTrackerScreen and opens Details on click', () => {
    const onOpenDetails = vi.fn();
    render(<UniverseTrackerScreen onBack={() => {}} onOpenDetails={onOpenDetails} />);

    expect(screen.getByText(/12 franchises · 243 canon entries/i)).toBeInTheDocument();
    fireEvent.click(screen.getByText('Iron Man'));
    expect(onOpenDetails).toHaveBeenCalledWith(
      expect.objectContaining({
        id: 'tmdb:1726',
        title: 'Iron Man',
      })
    );
  });

  it('persists IMAX Enhanced Suite settings in PlaybackSettingsPage', () => {
    render(<PlaybackSettingsPage />);
    const imaxSwitch = screen.getByRole('switch', { name: /IMAX Cinema HDR Picture/i });
    const prev = usePreferencesStore.getState().imaxPictureMode;
    fireEvent.click(imaxSwitch);
    expect(usePreferencesStore.getState().imaxPictureMode).toBe(!prev);

    const cropSwitch = screen.getByRole('switch', { name: /Auto-Crop Letterbox/i });
    const prevCrop = usePreferencesStore.getState().autoCropLetterbox;
    fireEvent.click(cropSwitch);
    expect(usePreferencesStore.getState().autoCropLetterbox).toBe(!prevCrop);
  });

  it('allows multi-region blending across 24 presets in CatalogRegionsSettingsPage', () => {
    render(<CatalogRegionsSettingsPage />);
    fireEvent.click(screen.getByRole('button', { name: 'Pan-India (All)' }));
    fireEvent.click(screen.getByRole('button', { name: 'Japan (Anime & Cinema)' }));
    expect(usePreferencesStore.getState().contentRegionPresets).toEqual(['INDIA_ALL', 'JP']);
  });

  it('supports Local .js import label and Stremio presets in PluginsSettingsPage', () => {
    render(<PluginsSettingsPage />);
    expect(screen.getByText(/Import Local \.js/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Addons/i }));
    expect(screen.getByRole('button', { name: /Torrentio/i })).toBeInTheDocument();
  });
});
