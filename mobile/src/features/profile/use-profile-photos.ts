import { useCallback, useRef, useState } from 'react';

import { AppError, normalizeError, useErrorMessage, useRestAccess } from '@/lib/api';
import { uploadMedia, useImageService, type PreparedImage, type UploadedMedia } from '@/lib/media';
import type { PermissionState } from '@/lib/permissions';

export type PhotoTarget = 'avatar' | 'cover';

/** What the user did with a photo, not yet saved: a freshly uploaded image, or its removal. */
export type PhotoChange = { kind: 'new'; media: UploadedMedia } | { kind: 'cleared' } | null;

export type PhotoSource = 'library' | 'camera';

export type PhotoIssue = { message: string; retryable: boolean };

/**
 * Picks, uploads and removes the avatar and the cover of the profile being edited. A picked
 * photo is optimized by the image service, uploaded to `POST /api/media` and kept as a pending
 * change (its media id) until the profile is saved with `updateProfile`. One upload at a time.
 */
export function useProfilePhotos() {
  const imageService = useImageService();
  const { authFetch, restBaseUrl } = useRestAccess();
  const message = useErrorMessage();
  const [changes, setChanges] = useState<Record<PhotoTarget, PhotoChange>>({
    avatar: null,
    cover: null,
  });
  const [busy, setBusy] = useState<PhotoTarget | null>(null);
  const [issue, setIssue] = useState<PhotoIssue | null>(null);
  const [permission, setPermission] = useState<{
    target: PhotoTarget;
    state: Exclude<PermissionState, 'granted'>;
  } | null>(null);
  const [failedUpload, setFailedUpload] = useState<{
    target: PhotoTarget;
    image: PreparedImage;
  } | null>(null);
  const inFlight = useRef(false);

  const fail = useCallback(
    (error: unknown) =>
      setIssue({ message: message(error), retryable: normalizeError(error).retryable }),
    [message],
  );

  const upload = useCallback(
    async (target: PhotoTarget, image: PreparedImage) => {
      setBusy(target);
      try {
        const media = await uploadMedia(authFetch, restBaseUrl, image);
        setFailedUpload(null);
        setChanges((current) => ({ ...current, [target]: { kind: 'new', media } }));
      } catch (error) {
        setFailedUpload({ target, image });
        fail(error);
      } finally {
        setBusy(null);
      }
    },
    [authFetch, restBaseUrl, fail],
  );

  const choose = useCallback(
    async (target: PhotoTarget, source: PhotoSource) => {
      if (inFlight.current) return;
      inFlight.current = true;
      setIssue(null);
      setPermission(null);
      setFailedUpload(null);
      try {
        setBusy(target);
        const result =
          source === 'library'
            ? await imageService.pickFromLibrary({ maxCount: 1 })
            : await imageService.capture();
        if (result.kind === 'cancelled') return;
        if (result.kind === 'permission') {
          setPermission({ target, state: result.state });
          return;
        }
        const image = result.images[0];
        if (!image) {
          fail(result.rejected[0] ?? new AppError('MEDIA_INVALID'));
          return;
        }
        await upload(target, image);
      } catch (error) {
        fail(error);
      } finally {
        setBusy(null);
        inFlight.current = false;
      }
    },
    [imageService, upload, fail],
  );

  /** Uploads the last photo again after a failure that can succeed on a repeat. */
  const retry = useCallback(async () => {
    const last = failedUpload;
    if (!last || inFlight.current) return;
    inFlight.current = true;
    setIssue(null);
    try {
      await upload(last.target, last.image);
    } finally {
      inFlight.current = false;
    }
  }, [upload, failedUpload]);

  const remove = useCallback((target: PhotoTarget) => {
    setIssue(null);
    setChanges((current) => ({ ...current, [target]: { kind: 'cleared' } }));
  }, []);

  return {
    changes,
    busy,
    issue,
    permission,
    choose,
    retry,
    remove,
    dismissPermission: () => setPermission(null),
    dismissIssue: () => setIssue(null),
    canRetry: failedUpload !== null,
  };
}
