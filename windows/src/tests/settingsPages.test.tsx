import { render, screen, fireEvent } from '@testing-library/react';
import { SettingsRootScreen } from '../screens/settings/SettingsRootScreen';
import { usePreferencesStore } from '../state/usePreferencesStore';

describe('Task 13: Settings Hub Search, Appearance, Debrid & BYO API Keys', () => {
  it('filters settings sidebar sections by search query and switches pages', () => {
    render(<SettingsRootScreen onBack={() => {}} />);

    fireEvent.change(screen.getByPlaceholderText('Search settings...'), {
      target: { value: 'Debrid' },
    });
    expect(screen.getByRole('button', { name: /Integrations/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /About/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Integrations/i }));
    fireEvent.click(screen.getByRole('switch', { name: /Enable Debrid/i }));

    expect(usePreferencesStore.getState().debridEnabled).toBe(true);
    expect(screen.getByPlaceholderText('Enter Debrid API key')).toBeInTheDocument();
  });

  it('persists custom BYO TMDB & SubDL keys and switches accent/glass presets', () => {
    render(<SettingsRootScreen onBack={() => {}} />);

    fireEvent.click(screen.getByRole('button', { name: /Cinema Gold/i }));
    expect(usePreferencesStore.getState().accent).toBe('gold');
    expect(document.documentElement.dataset.accent).toBe('gold');

    fireEvent.click(screen.getByRole('button', { name: /Integrations/i }));
    fireEvent.change(screen.getByPlaceholderText('Optional Custom SubDL API Key'), {
      target: { value: 'subdl_user_key_123' },
    });
    expect(usePreferencesStore.getState().customSubdlApiKey).toBe('subdl_user_key_123');
  });
});
