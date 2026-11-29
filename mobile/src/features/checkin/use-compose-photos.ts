import { useCallback, useMemo, useRef, useState } from 'react';

import { AppError, normalizeError, useErrorMessage, useRestAccess } from '@/lib/api';
import { uploadMedia, useImageService, type PreparedImage } from '@/lib/media';
import type { PermissionState } from '@/lib/permissions';

import { nextPhotoKey, useComposeStore, type ComposePhoto } from './compose-store';

export type PhotoSource = 'library' | 'camera';

/** The server's limits for photos, read from `checkInRules`. */
export type PhotoLimits = { maxPhotos: number; maxUploadBytes: number };

/**
 * Where the photos of one session live. The compose flow keeps them in the compose store, the
 * edit screen in a store of its own; the picker and the uploads work against this interface.
 */
export type PhotoListAccess = {
  list: () => readonly ComposePhoto[];
  /** Appends a photo, or replaces the one with `replaceKey` in the same position. */
  put: (photo: ComposePhoto, replaceKey?: string) => void;
  update: (key: string, patch: Partial<ComposePhoto>) => void;
  remove: (key: string) => void;
};

/**
 * Picks, optimizes and uploads photos into a `PhotoListAccess`. Every photo is uploaded as soon
 * as it is chosen, so a failed upload leaves the caption and the other photos untouched and the
 * failed one can be retried, replaced or removed.
 */
export function usePhotoPicker(access: PhotoListAccess, limits: PhotoLimits) {
  const imageService = useImageService();
  const { authFetch, restBaseUrl } = useRestAccess();
  const message = useErrorMessage();
  const [picking, setPicking] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [permission, setPermission] = useState<Exclude<PermissionState, 'granted'> | null>(null);
  const busy = useRef(false);

  const upload = useCallback(
    async (key: string, image: PreparedImage) => {
      access.update(key, { status: 'uploading', error: undefined });
      try {
        const media = await uploadMedia(authFetch, restBaseUrl, image);
        access.update(key, { status: 'uploaded', media, error: undefined });
      } catch (error) {
        access.update(key, { status: 'failed', error: normalizeError(error) });
      }
    },
    [authFetch, restBaseUrl, access],
  );

  /** Adds the images (or swaps the one at `replaceKey`), then uploads them one after another. */
  const addImages = useCallback(
    async (images: PreparedImage[], replaceKey?: string) => {
      const added: ComposePhoto[] = images.map((image) => ({
        key: nextPhotoKey(),
        image,
        status: 'uploading',
      }));
      added.forEach((photo, index) => access.put(photo, index === 0 ? replaceKey : undefined));
      for (const photo of added) if (photo.image) await upload(photo.key, photo.image);
    },
    [access, upload],
  );

  const choose = useCallback(
    async (source: PhotoSource, replaceKey?: string) => {
      if (busy.current) return;
      busy.current = true;
      setPicking(true);
      setNotice(null);
      setPermission(null);
      try {
        const room = replaceKey ? 1 : limits.maxPhotos - access.list().length;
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
    [imageService, limits.maxPhotos, limits.maxUploadBytes, access, addImages, message],
  );

  /** Uploads a failed photo again. */
  const retry = useCallback(
    (key: string) => {
      const photo = access.list().find((p) => p.key === key);
      if (photo && photo.status === 'failed' && photo.image) void upload(key, photo.image);
    },
    [access, upload],
  );

  const remove = useCallback(
    (key: string) => {
      setNotice(null);
      access.remove(key);
    },
    [access],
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

/** The photos of the compose session, kept in the compose store under the session's request id. */
export function useComposePhotos(clientRequestId: string, limits: PhotoLimits) {
  const access = useMemo<PhotoListAccess>(() => {
    const { putPhoto, updatePhoto, removePhoto } = useComposeStore.getState();
    return {
      list: () => useComposeStore.getState().session?.photos ?? [],
      put: (photo, replaceKey) => putPhoto(clientRequestId, photo, replaceKey),
      update: (key, patch) => updatePhoto(clientRequestId, key, patch),
      remove: (key) => removePhoto(clientRequestId, key),
    };
  }, [clientRequestId]);
  return usePhotoPicker(access, limits);
}
