import { render, screen } from '@testing-library/react';
import { App } from '../App';

describe('EIGHT Windows smoke test', () => {
  it('renders EIGHT unified top navigation shell', () => {
    render(<App />);
    expect(screen.getAllByText('EIGHT').length).toBeGreaterThan(0);
    expect(screen.getByRole('button', { name: 'Home' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Library' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Search' })).toBeInTheDocument();
  });
});
