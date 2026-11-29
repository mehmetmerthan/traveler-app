import { createContext, use, type ReactNode } from 'react';

import { createExpoLocationService } from './expo-location-service';
import type { LocationService } from './location-port';

const LocationServiceContext = createContext<LocationService | null>(null);

let appService: LocationService | null = null;

function getAppLocationService(): LocationService {
  appService ??= createExpoLocationService();
  return appService;
}

/** Tests (and previews) provide a mocked service here; the app needs no provider. */
export function LocationServiceProvider({
  service,
  children,
}: {
  service: LocationService;
  children: ReactNode;
}) {
  return <LocationServiceContext value={service}>{children}</LocationServiceContext>;
}

export function useLocationService(): LocationService {
  return use(LocationServiceContext) ?? getAppLocationService();
}
