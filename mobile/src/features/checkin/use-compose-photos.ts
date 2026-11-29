import { useCallback, useRef, useState } from 'react';

import { AppError, normalizeError, useErrorMessage, useRestAccess } from '@/lib/api';
import { uploadMedia, useImageService, type PreparedImage } from '@/lib/media';
import type { PermissionState } from '@/lib/permissions';

import { nextPhotoKey, useComposeStore, type ComposePhoto } from './compose-store';

export type PhotoSource = 'library' | 'camera';

/** The server's limits for photos, read from `checkInRules`. */
export type PhotoLimits = { maxPhotos: number; maxUploadBytes: number };

/**
 * Picks, optimizes and uploads the photos of the compose session. Every photo is uploaded as
 * soon as it is chosen and lives in the compose store, so a failed upload leaves the caption
 * and the other photos untouched and the failed one can be retried, replaced or removed.
 */
export function useComposePhotos(clientRequestId: string, limits: PhotoLimits) {
  const imageService = useImageService();
  const { authFetch, restBaseUrl } = useRestAccess();
  const message = useErrorMessage();
  const { putPhoto, updatePhoto, removePhoto } = useComposeStore.getState();
  const [picking, setPicking] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [permission, setPermission] = useState<Exclude<PermissionState, 'granted'> | null>(null);
  const busy = useRef(false);

  const upload = useCallback(
    async (key: string, image: PreparedImage) => {
      updatePhoto(clientRequestId, key, { status: 'uploading', error: undefined });
      try {
        const media = await uploadMedia(authFetch, restBaseUrl, image);
        updatePhoto(clientRequestId, key, { status: 'uploaded', media, error: undefined });
      } catch (error) {
        updatePhoto(clientRequestId, key, { status: 'failed', error: normalizeError(error) });
      }
    },
    [authFetch, restBaseUrl, clientRequestId, updatePhoto],
  );

  /** Adds the images (or swaps the one at `replaceKey`), then uploads them one after another. */
  const addImages = useCallback(
    async (images: PreparedImage[], replaceKey?: string) => {
      const added: ComposePhoto[] = images.map((image) => ({
        key: nextPhotoKey(),
        image,
        status: 'uploading',
      }));
      added.forEach((photo, index) =>
        putPhoto(clientRequestId, photo, index === 0 ? replaceKey : undefined),
      );
      for (const photo of added) await upload(photo.key, photo.image);
    },
    [clientRequestId, putPhoto, upload],
  );

  const choose = useCallback(
    async (source: PhotoSource, replaceKey?: string) => {
      if (busy.current) return;
      busy.current = true;
      setPicking(true);
      setNotice(null);
      setPermission(null);
      try {
        const current = useComposeStore.getState().session?.photos.length ?? 0;
        const room = replaceKey ? 1 : limits.maxPhotos - current;
        if (room <= 0) return;
        const options = { maxBytes: limits.maxUploadBytes };
        const result =
          source === 'library'
            ? await imageService.pickFromLibrary({ ...options, maxCount: room })
            : await imageService.capture(options);
        if (result.kind === 'cancelled') return;
        if (result.kind === 'permission') {
          setPermission(result.state);
          return;
        }
        if (result.rejected.length > 0) setNotice(message(result.rejected[0]));
        if (result.images.length > 0) void addImages(result.images.slice(0, room), replaceKey);
      } catch (error) {
        setNotice(message(error instanceof AppError ? error : new AppError('MEDIA_INVALID')));
      } finally {
        busy.current = false;
        setPicking(false);
      }
    },
    [imageService, limits.maxPhotos, limits.maxUploadBytes, addImages, message],
  );

  /** Uploads a failed photo again. */
  const retry = useCallback(
    (key: string) => {
      const photo = useComposeStore.getState().session?.photos.find((p) => p.key === key);
      if (photo && photo.status === 'failed') void upload(key, photo.image);
    },
    [upload],
  );

  const remove = useCallback(
    (key: string) => {
      setNotice(null);
      removePhoto(clientRequestId, key);
    },
    [clientRequestId, removePhoto],
  );

  return {
    picking,
    notice,
    permission,
    choose,
    retry,
    remove,
    dismissNotice: () => setNotice(null),
    dismissPermission: () => setPermission(null),
  };
}
