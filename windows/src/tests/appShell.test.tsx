import { render, screen, fireEvent } from '@testing-library/react';
import { useState } from 'react';
import { AppShell } from '../navigation/AppShell';
import type { NavTab } from '../navigation/FloatingNavbar';
import type { TopNavSection } from '../components/TopNavBar';
import { SkipBack10Icon, FhdBadgeIcon, LockClosedIcon } from '../components/ByngeIcons';

function Harness({
  isPlayerActive = false,
  isLocked = false,
  hideNavbar = false,
  onOpenProfileSwitcher,
}: {
  isPlayerActive?: boolean;
  isLocked?: boolean;
  hideNavbar?: boolean;
  onOpenProfileSwitcher?: () => void;
}) {
  const [tab, setTab] = useState<NavTab>('home');
  const [section, setSection] = useState<TopNavSection>('home');
  return (
    <AppShell
      activeTab={tab}
      activeTopSection={tab === 'search' || tab === 'profile' ? null : section}
      onNavigateTab={setTab}
      onNavigateSection={(s) => {
        setSection(s);
        setTab(s === 'library' ? 'library' : 'home');
      }}
      isPlayerActive={isPlayerActive}
      isLocked={isLocked}
      hideNavbar={hideNavbar}
      onOpenProfileSwitcher={onOpenProfileSwitcher}
    >
      <div>Active:{tab}</div>
      <div>Section:{section}</div>
      <input aria-label="Search text" />
      <select aria-label="Sort select">
        <option value="a">A</option>
      </select>
      <div contentEditable={true} data-testid="editable-div" suppressContentEditableWarning />
      <SkipBack10Icon />
      <FhdBadgeIcon />
      <LockClosedIcon />
    </AppShell>
  );
}

describe('AppShell & TopNavBar', () => {
  it('switches sections via unified 52px top bar, Ctrl+1..5, and Ctrl+K search shortcut', () => {
    render(<Harness />);
    expect(screen.getByTestId('top-nav-bar')).toHaveClass('h-[52px]');
    expect(screen.getByText('Active:home')).toBeInTheDocument();
    expect(screen.getByTestId('nav-underline-home')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /notification/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Library' }));
    expect(screen.getByText('Active:library')).toBeInTheDocument();
    expect(screen.getByText('Section:library')).toBeInTheDocument();

    fireEvent.keyDown(window, { key: '2', ctrlKey: true });
    expect(screen.getByText('Section:movies')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: '3', ctrlKey: true });
    expect(screen.getByText('Section:series')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: '4', ctrlKey: true });
    expect(screen.getByText('Section:anime')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: '5', ctrlKey: true });
    expect(screen.getByText('Section:library')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: '1', ctrlKey: true });
    expect(screen.getByText('Section:home')).toBeInTheDocument();

    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    expect(screen.getByText('Active:search')).toBeInTheDocument();
  });

  it('ignores / shortcut when focus is inside INPUT, SELECT, or contentEditable', () => {
    render(<Harness />);
    const input = screen.getByLabelText('Search text');
    input.focus();
    fireEvent.keyDown(input, { key: '/' });
    expect(screen.getByText('Active:home')).toBeInTheDocument();

    const select = screen.getByLabelText('Sort select');
    select.focus();
    fireEvent.keyDown(select, { key: '/' });
    expect(screen.getByText('Active:home')).toBeInTheDocument();

    const editable = screen.getByTestId('editable-div');
    editable.focus();
    fireEvent.keyDown(editable, { key: '/' });
    expect(screen.getByText('Active:home')).toBeInTheDocument();

    editable.blur();
    fireEvent.keyDown(window, { key: '/' });
    expect(screen.getByText('Active:search')).toBeInTheDocument();
  });

  it('locks global shortcuts when isLocked or hideNavbar is true', () => {
    const { rerender } = render(<Harness isLocked={true} />);
    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    fireEvent.keyDown(window, { key: '5', ctrlKey: true });
    fireEvent.keyDown(window, { key: '/' });
    expect(screen.getByText('Active:home')).toBeInTheDocument();

    rerender(<Harness hideNavbar={true} />);
    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    fireEvent.keyDown(window, { key: '5', ctrlKey: true });
    fireEvent.keyDown(window, { key: '/' });
    expect(screen.getByText('Active:home')).toBeInTheDocument();
  });

  it('opens avatar profile menu and triggers QuickProfileSwitcher', () => {
    const onOpenProfileSwitcher = vi.fn();
    render(<Harness onOpenProfileSwitcher={onOpenProfileSwitcher} />);
    fireEvent.click(screen.getByRole('button', { name: 'Open profile menu' }));
    expect(screen.getByRole('menu', { name: 'Profile menu' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('menuitem', { name: 'Switch Profile' }));
    expect(onOpenProfileSwitcher).toHaveBeenCalledTimes(1);
  });

  it('sets transparent player root flag when isPlayerActive is true', () => {
    const { unmount } = render(<Harness isPlayerActive={true} />);
    expect(document.documentElement.dataset.playerActive).toBe('true');
    unmount();
    expect(document.documentElement.dataset.playerActive).toBe('false');
  });
});
