/**
 * Technical image optimization values (BR-17.1, QLT-8). These are NOT business rules: the
 * photo count and the upload size limit belong to the server (BR-2 `checkin.maxPhotos`,
 * `media.maxUploadBytes`) and are passed in as parameters. These only decide how the device
 * shrinks a photo before sending it, and can be tuned without touching any product rule.
 *
 * Choice (P1-04): a 1600 px long edge is sharper than any phone screen needs at the largest
 * display size the app uses (a full-width photo is about 1200 px on a 3x device) and keeps a
 * typical camera photo around 300-700 KB after JPEG compression at 0.8. The server re-encodes a
 * display version and a thumbnail anyway, so the device does not try to be exact.
 */
export const imageOptimization = {
  /** Longest side in pixels after resizing. Smaller images are never enlarged. */
  maxLongEdgePx: 1600,
  /** JPEG quality (0 to 1) of the first compression pass. */
  jpegQuality: 0.8,
  /** Lower qualities tried, in order, when an image is still above the caller's `maxBytes`. */
  fallbackQualities: [0.65, 0.5, 0.35],
  /** After the qualities are exhausted the long edge is multiplied by this and tried once more. */
  fallbackScale: 0.7,
} as const;

/** Every optimized image is JPEG (BR-17.2): HEIC, PNG and WebP sources are converted. */
export const optimizedMimeType = 'image/jpeg';
