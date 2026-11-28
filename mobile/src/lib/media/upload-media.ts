import type { AuthenticatedFetch } from '../api/authenticated-fetch';
import { AppError, errorFromResponse, normalizeError } from '../api/errors';
import type { PreparedImage } from './image-ports';

/** The answer of `POST /api/media` (API_CONTRACT section 8). Use the URLs exactly as returned. */
export type UploadedMedia = {
  id: string;
  url: string;
  thumbnailUrl: string;
  width: number;
  height: number;
};

function isUploadedMedia(value: unknown): value is UploadedMedia {
  if (!value || typeof value !== 'object') return false;
  const media = value as Record<string, unknown>;
  return (
    typeof media.id === 'string' &&
    typeof media.url === 'string' &&
    typeof media.thumbnailUrl === 'string'
  );
}

/**
 * Uploads one prepared image as the single multipart part `file`. Rejects with an `AppError`
 * (`MEDIA_INVALID`, `MEDIA_TOO_LARGE` with `maxBytes`, `RATE_LIMITED`, `NETWORK_ERROR`, ...).
 */
export async function uploadMedia(
  authFetch: AuthenticatedFetch,
  restBaseUrl: string,
  image: PreparedImage,
): Promise<UploadedMedia> {
  const form = new FormData();
  // React Native reads a file part from `{ uri, name, type }`; there is no Blob for a file URI.
  form.append('file', { uri: image.uri, name: 'photo.jpg', type: image.mimeType } as never);
  let response: Response;
  try {
    response = await authFetch(`${restBaseUrl}/api/media`, { method: 'POST', body: form });
  } catch (error) {
    throw normalizeError(error);
  }
  if (!response.ok) throw await errorFromResponse(response);
  const body: unknown = await response.json().catch(() => null);
  if (!isUploadedMedia(body)) throw new AppError('UNKNOWN', {}, false);
  return body;
}
