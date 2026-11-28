import { createContext, use, type ReactNode } from 'react';

import { createCameraPermission } from '../permissions';
import { createAppImageService, type ImageService } from './image-service';

const ImageServiceContext = createContext<ImageService | null>(null);

let appService: ImageService | null = null;

/** The app's Expo-backed image service, created on first use. */
function getAppImageService(): ImageService {
  appService ??= createAppImageService(createCameraPermission());
  return appService;
}

/** Tests (and previews) provide a mocked service here; the app needs no provider. */
export function ImageServiceProvider({
  service,
  children,
}: {
  service: ImageService;
  children: ReactNode;
}) {
  return <ImageServiceContext value={service}>{children}</ImageServiceContext>;
}

export function useImageService(): ImageService {
  return use(ImageServiceContext) ?? getAppImageService();
}
