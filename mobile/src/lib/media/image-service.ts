import { AppError } from '../api/errors';
import type { PermissionHelper, PermissionState } from '../permissions/permissions';
import { createExpoImagePicker, createExpoImageProcessor } from './expo-image-adapters';
import type {
  ImagePickerPort,
  ImageProcessorPort,
  JpegRequest,
  PickedImage,
  PreparedImage,
} from './image-ports';
import { imageOptimization, optimizedMimeType } from './image-settings';

export type PrepareOptions = {
  /** Upload size limit from the server (`media.maxUploadBytes`). Never hard-coded in the app. */
  maxBytes?: number;
};

export type PickOptions = PrepareOptions & {
  /** Photos the user may still add, from the server (`checkin.maxPhotos`). Never hard-coded. */
  maxCount: number;
};

export type PickResult =
  | {
      kind: 'images';
      images: PreparedImage[];
      /** Images that could not be prepared: `MEDIA_TOO_LARGE` or `MEDIA_INVALID`. */
      rejected: AppError[];
    }
  | { kind: 'cancelled' }
  /** The camera permission is missing; show the `PermissionPrompt` for this state. */
  | { kind: 'permission'; state: Exclude<PermissionState, 'granted'> };

export type ImageService = {
  pickFromLibrary: (options: PickOptions) => Promise<PickResult>;
  capture: (options?: PrepareOptions) => Promise<PickResult>;
  /** Optimizes images that already exist as local files. */
  prepare: (images: PickedImage[], options?: PrepareOptions) => Promise<PreparedImage[]>;
};

export type ImageServiceDeps = {
  picker: ImagePickerPort;
  processor: ImageProcessorPort;
  /** Asked before the camera opens. */
  cameraPermission: PermissionHelper;
};

/** Pixels to scale to so the long edge is `maxLongEdgePx`; `undefined` when it already fits. */
export function resizeFor(
  width: number,
  height: number,
  maxLongEdgePx: number,
): JpegRequest['resize'] {
  if (Math.max(width, height) <= maxLongEdgePx) return undefined;
  return width >= height ? { width: maxLongEdgePx } : { height: maxLongEdgePx };
}

export function createImageService({
  picker,
  processor,
  cameraPermission,
}: ImageServiceDeps): ImageService {
  /** One image: resize to the long-edge bound, compress to JPEG, shrink further if too big. */
  async function prepareOne(image: PickedImage, maxBytes?: number): Promise<PreparedImage> {
    const { maxLongEdgePx, jpegQuality, fallbackQualities, fallbackScale } = imageOptimization;
    let width = image.width;
    let height = image.height;

    let result = await processor.toJpeg({
      uri: image.uri,
      resize: resizeFor(width, height, maxLongEdgePx),
      quality: jpegQuality,
    });
    // The picker could not tell the size: the first pass measured it, so resize now if needed.
    if (width <= 0 || height <= 0) {
      width = result.width;
      height = result.height;
      const resize = resizeFor(width, height, maxLongEdgePx);
      if (resize) result = await processor.toJpeg({ uri: image.uri, resize, quality: jpegQuality });
    }
    let bytes = await processor.sizeOf(result.uri);

    if (maxBytes !== undefined && bytes > maxBytes) {
      const longEdge = Math.min(Math.max(width, height), maxLongEdgePx);
      const attempts: { quality: number; scale: number }[] = [
        ...fallbackQualities.map((quality) => ({ quality, scale: 1 })),
        { quality: fallbackQualities[fallbackQualities.length - 1], scale: fallbackScale },
      ];
      for (const { quality, scale } of attempts) {
        if (bytes <= maxBytes) break;
        const edge = Math.round(longEdge * scale);
        result = await processor.toJpeg({
          uri: image.uri,
          resize: width >= height ? { width: edge } : { height: edge },
          quality,
        });
        bytes = await processor.sizeOf(result.uri);
      }
      if (bytes > maxBytes) throw new AppError('MEDIA_TOO_LARGE', { maxBytes });
    }

    return {
      uri: result.uri,
      width: result.width,
      height: result.height,
      bytes,
      mimeType: optimizedMimeType,
    };
  }

  async function prepareAll(
    images: PickedImage[],
    options: PrepareOptions = {},
  ): Promise<{ images: PreparedImage[]; rejected: AppError[] }> {
    const prepared: PreparedImage[] = [];
    const rejected: AppError[] = [];
    for (const image of images) {
      try {
        prepared.push(await prepareOne(image, options.maxBytes));
      } catch (error) {
        rejected.push(error instanceof AppError ? error : new AppError('MEDIA_INVALID'));
      }
    }
    return { images: prepared, rejected };
  }

  return {
    async prepare(images, options) {
      const { images: prepared, rejected } = await prepareAll(images, options);
      if (prepared.length === 0 && rejected.length > 0) throw rejected[0];
      return prepared;
    },

    async pickFromLibrary({ maxCount, maxBytes }) {
      const limit = Math.floor(maxCount);
      if (!(limit > 0)) return { kind: 'images', images: [], rejected: [] };
      const picked = await picker.pickFromLibrary({ limit });
      if (picked.length === 0) return { kind: 'cancelled' };
      // The system picker may ignore the limit on some platforms: enforce it here as well.
      const { images, rejected } = await prepareAll(picked.slice(0, limit), { maxBytes });
      return { kind: 'images', images, rejected };
    },

    async capture(options) {
      const state = await cameraPermission.request();
      if (state !== 'granted') return { kind: 'permission', state };
      const picked = await picker.capture();
      if (!picked) return { kind: 'cancelled' };
      const { images, rejected } = await prepareAll([picked], options);
      return { kind: 'images', images, rejected };
    },
  };
}

/** The app's image service: Expo picker and manipulator, camera permission through its helper. */
export function createAppImageService(cameraPermission: PermissionHelper): ImageService {
  return createImageService({
    picker: createExpoImagePicker(),
    processor: createExpoImageProcessor(),
    cameraPermission,
  });
}
