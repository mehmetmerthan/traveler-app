/** An image as the system picker or camera returns it. Sizes can be 0 when unknown. */
export type PickedImage = {
  uri: string;
  width: number;
  height: number;
  mimeType?: string;
};

/** Where images come from. The Expo implementation is the only code that touches the picker. */
export interface ImagePickerPort {
  /** Opens the system gallery. Resolves `[]` when the user cancels. */
  pickFromLibrary: (options: { limit: number }) => Promise<PickedImage[]>;
  /** Opens the camera. Resolves `null` when the user cancels. */
  capture: () => Promise<PickedImage | null>;
}

export type JpegRequest = {
  uri: string;
  /** Pixels to scale to; omitted to keep the size. One side only: the other follows the ratio. */
  resize?: { width: number } | { height: number };
  /** 0 to 1. */
  quality: number;
};

export type JpegResult = { uri: string; width: number; height: number };

/** Re-encodes images. The Expo implementation is the only code that touches the manipulator. */
export interface ImageProcessorPort {
  /** Always produces a JPEG file, whatever the source format (HEIC, PNG, WebP, JPEG). */
  toJpeg: (request: JpegRequest) => Promise<JpegResult>;
  /** Size of a local file in bytes. */
  sizeOf: (uri: string) => Promise<number>;
}

/** An optimized image, ready for `POST /api/media`. */
export type PreparedImage = {
  uri: string;
  width: number;
  height: number;
  bytes: number;
  mimeType: 'image/jpeg';
};
