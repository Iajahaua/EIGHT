import { fireEvent, render, screen } from '@testing-library/react';
import { HomeUpdateBanner } from '../components/HomeUpdateBanner';
import { parseReleaseNotes, ReleaseNotesView } from '../components/ReleaseNotesView';
import type { WindowsUpdateInfo } from '../bridge/tauriBridge';

const SAMPLE_UPDATE: WindowsUpdateInfo = {
  tagName: 'win-v2.1.0',
  versionName: '2.1.0',
  releaseTitle: 'EIGHT Desktop v2.1.0 — Performance & Reliability',
  changelog: [
    'Instant API-free updates now roll out automatically.',
    '',
    "### What's New",
    '- Added structured release notes modal',
    '',
    '### Fixed',
    '- Fixed subtitle persistence race',
    '',
    '### Security',
    '- Mandatory SHA-256 verification for downloaded installers',
  ].join('\n'),
  publishedAt: '2026-12-28T10:00:00Z',
  installerUrl: 'https://github.com/Iajahaua/EIGHT/releases/download/win-v2.1.0/EIGHT-Setup-win-v2.1.0-x64.exe',
  installerSizeBytes: 52_428_800,
  hasUpdate: true,
};

describe('API-free Updater Release Notes UI', () => {
  it('parses markdown changelog into structured professional sections', () => {
    const parsed = parseReleaseNotes(SAMPLE_UPDATE.changelog);
    expect(parsed.summary).toContain('Instant API-free updates');
    expect(parsed.sections.map((s) => s.label)).toEqual(["What's New", 'Fixed', 'Security']);
    expect(parsed.sections[0].items[0]).toBe('Added structured release notes modal');
    expect(parsed.sections[2].items[0]).toContain('SHA-256');
  });

  it('opens professional release notes modal from HomeUpdateBanner and triggers install', () => {
    const onInstall = vi.fn();
    render(<HomeUpdateBanner update={SAMPLE_UPDATE} onInstall={onInstall} onDismiss={() => {}} />);

    expect(screen.getByText(/EIGHT Desktop win-v2.1.0/i)).toBeInTheDocument();
    expect(screen.getByText(/50.0 MB/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /What's New/i }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    expect(screen.getByText('Fixed subtitle persistence race')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Download & Install/i }));
    expect(onInstall).toHaveBeenCalledWith(SAMPLE_UPDATE.installerUrl);
  });

  it('renders plain fallback text gracefully when changelog is simple', () => {
    render(<ReleaseNotesView changelog="Minor reliability improvements." />);
    expect(screen.getByText('Minor reliability improvements.')).toBeInTheDocument();
  });
});
