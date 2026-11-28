import { File } from 'expo-file-system';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';

import type { ImagePickerPort, ImageProcessorPort, PickedImage } from './image-ports';

function toPicked(asset: ImagePicker.ImagePickerAsset): PickedImage {
  return {
    uri: asset.uri,
    width: asset.width,
    height: asset.height,
    mimeType: asset.mimeType,
  };
}

/**
 * Gallery and camera through `expo-image-picker`. The system photo picker needs no library
 * permission; the camera needs the camera permission, which the caller secures first.
 * `quality: 1` and no EXIF: the picker hands over the original, the processor compresses it.
 */
export function createExpoImagePicker(): ImagePickerPort {
  return {
    pickFromLibrary: async ({ limit }) => {
      const result = await ImagePicker.launchImageLibraryAsync({
        mediaTypes: ['images'],
        allowsMultipleSelection: limit > 1,
        selectionLimit: limit,
        orderedSelection: true,
        quality: 1,
        exif: false,
      });
      return result.canceled ? [] : result.assets.map(toPicked);
    },
    capture: async () => {
      const result = await ImagePicker.launchCameraAsync({
        mediaTypes: ['images'],
        quality: 1,
        exif: false,
      });
      return result.canceled || result.assets.length === 0 ? null : toPicked(result.assets[0]);
    },
  };
}

/** Resize and JPEG compression through `expo-image-manipulator`, file size through `expo-file-system`. */
export function createExpoImageProcessor(): ImageProcessorPort {
  return {
    toJpeg: async ({ uri, resize, quality }) => {
      const context = ImageManipulator.manipulate(uri);
      try {
        if (resize) context.resize(resize);
        const image = await context.renderAsync();
        try {
          const saved = await image.saveAsync({ format: SaveFormat.JPEG, compress: quality });
          return { uri: saved.uri, width: saved.width, height: saved.height };
        } finally {
          image.release();
        }
      } finally {
        context.release();
      }
    },
    sizeOf: (uri) => Promise.resolve(new File(uri).size ?? 0),
  };
}
