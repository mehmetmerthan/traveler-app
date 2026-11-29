import { useMemo } from 'react';
import { createStore, useStore } from 'zustand';

import type { ComposePhoto } from './compose-store';
import type { CheckInPhotoData } from './check-in-photo';
import { usePhotoPicker, type PhotoLimits, type PhotoListAccess } from './use-compose-photos';

/** A photo that is already on the check-in, in the shape the photo strip works with. */
export function savedPhoto(photo: CheckInPhotoData & { width: number; height: number }) {
  return {
    key: `saved-${photo.id}`,
    status: 'uploaded',
    media: {
      id: photo.id,
      url: photo.url,
      thumbnailUrl: photo.thumbnailUrl,
      width: photo.width,
      height: photo.height,
    },
  } satisfies ComposePhoto;
}

/**
 * The photos of one edit session. Unlike the compose session they live in a store made for this
 * screen only, so editing never touches a compose draft. Saved photos are kept by their media id,
 * new ones are uploaded as soon as they are chosen, and `mediaIds` is the complete ordered list
 * the server expects (API_CONTRACT section 10: `updateCheckIn.mediaIds`).
 */
export function useEditPhotos(
  initial: readonly (CheckInPhotoData & { width: number; height: number })[],
  limits: PhotoLimits,
) {
  const store = useMemo(
    () => createStore<{ photos: ComposePhoto[] }>(() => ({ photos: initial.map(savedPhoto) })),
    // The session starts from the photos the screen opened with; later server changes do not reset it.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );
  const photos = useStore(store, (state) => state.photos);

  const access = useMemo<PhotoListAccess>(
    () => ({
      list: () => store.getState().photos,
      put: (photo, replaceKey) =>
        store.setState((state) =>
          replaceKey && state.photos.some((p) => p.key === replaceKey)
            ? { photos: state.photos.map((p) => (p.key === replaceKey ? photo : p)) }
            : { photos: [...state.photos, photo] },
        ),
      update: (key, patch) =>
        store.setState((state) => ({
          photos: state.photos.map((p) => (p.key === key ? { ...p, ...patch } : p)),
        })),
      remove: (key) =>
        store.setState((state) => ({ photos: state.photos.filter((p) => p.key !== key) })),
    }),
    [store],
  );

  const picker = usePhotoPicker(access, limits);
  return { photos, picker };
}

/** The ids to send: every photo has one once it is saved or uploaded. */
export function mediaIdsOf(photos: readonly ComposePhoto[]): string[] {
  return photos.flatMap((photo) => (photo.media ? [photo.media.id] : []));
}
