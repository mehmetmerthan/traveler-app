import { PlaceholderScreen } from '@/features/shell/placeholder-screen';

export { PlaceScreen } from './place-screen';

export function CityScreen() {
  return <PlaceholderScreen id="city" icon="city-variant-outline" />;
}

export function SearchResultsScreen() {
  return <PlaceholderScreen id="search" icon="magnify" />;
}
