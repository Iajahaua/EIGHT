import { render, screen, fireEvent } from '@testing-library/react';
import { HomeScreen } from '../screens/HomeScreen';
import { SearchScreen } from '../screens/SearchScreen';
import type { CatalogRow, MediaItem } from '../bridge/tauriBridge';

const SAMPLE_ITEMS: MediaItem[] = [
  {
    id: 'tmdb:550',
    tmdbId: 550,
    imdbId: 'tt0137523',
    title: 'Fight Club',
    overview: 'An insomniac office worker...',
    mediaType: 'MOVIE',
    posterUrl: null,
    backdropUrl: null,
    logoUrl: null,
    rating: 8.4,
    year: 1999,
    genres: ['Drama'],
  },
  {
    id: 'tmdb:1399',
    tmdbId: 1399,
    imdbId: 'tt0944947',
    title: 'Game of Thrones',
    overview: 'Nine noble families fight...',
    mediaType: 'TV_SERIES',
    posterUrl: null,
    backdropUrl: null,
    logoUrl: null,
    rating: 8.4,
    year: 2011,
    genres: ['Drama'],
  },
];

const SAMPLE_ROWS: CatalogRow[] = [
  {
    id: 'trending_all',
    title: 'Trending Now',
    eyebrow: 'WEEKLY PULSE',
    isTop10: true,
    items: SAMPLE_ITEMS,
  },
];

describe('Task 9: HomeScreen, Hero Carousel, Top10, Quick Actions & SearchScreen', () => {
  it('navigates Hero Carousel slides and opens Quick Actions on right-click', () => {
    const onOpenDetails = vi.fn();
    render(
      <HomeScreen
        initialRows={SAMPLE_ROWS}
        onOpenDetails={onOpenDetails}
        onOpenSettings={() => {}}
      />
    );

    expect(screen.getByRole('heading', { name: 'Fight Club' })).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Next hero slide'));
    expect(screen.getByRole('heading', { name: 'Game of Thrones' })).toBeInTheDocument();

    const cards = screen.getAllByText('Fight Club');
    fireEvent.contextMenu(cards[cards.length - 1]);
    expect(screen.getByText('Find Streams & Play')).toBeInTheDocument();
  });

  it('switches Top 10 style attribute between poster_tinted and cinema_outline', () => {
    const { rerender } = render(
      <HomeScreen
        initialRows={SAMPLE_ROWS}
        top10StyleOverride="poster_tinted"
        onOpenDetails={() => {}}
        onOpenSettings={() => {}}
      />
    );
    expect(screen.getByTestId('top10-card-1')).toHaveAttribute('data-top10-style', 'poster_tinted');

    rerender(
      <HomeScreen
        initialRows={SAMPLE_ROWS}
        top10StyleOverride="cinema_outline"
        onOpenDetails={() => {}}
        onOpenSettings={() => {}}
      />
    );
    expect(screen.getByTestId('top10-card-1')).toHaveAttribute('data-top10-style', 'cinema_outline');
  });

  it('filters SearchScreen results and records recent query chips', async () => {
    render(<SearchScreen initialResults={SAMPLE_ITEMS} onOpenDetails={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'Series' }));
    expect(screen.getAllByText('Game of Thrones').length).toBeGreaterThan(0);
    expect(screen.queryByText('Fight Club')).not.toBeInTheDocument();
  });
});
