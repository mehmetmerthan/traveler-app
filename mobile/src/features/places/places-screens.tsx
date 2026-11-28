import { PlaceholderScreen } from '@/features/shell/placeholder-screen';

export function PlaceScreen() {
  return <PlaceholderScreen id="place" icon="map-marker-outline" />;
}

export function CityScreen() {
  return <PlaceholderScreen id="city" icon="city-variant-outline" />;
}

export function SearchResultsScreen() {
  return <PlaceholderScreen id="search" icon="magnify" />;
}
