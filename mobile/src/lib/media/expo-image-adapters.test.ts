import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';

import { createExpoImageProcessor, createExpoImagePicker } from './expo-image-adapters';

jest.mock('expo-image-manipulator', () => ({
  SaveFormat: { JPEG: 'jpeg', PNG: 'png', WEBP: 'webp' },
  ImageManipulator: { manipulate: jest.fn() },
}));
jest.mock('expo-image-picker', () => ({
  launchImageLibraryAsync: jest.fn(),
  launchCameraAsync: jest.fn(),
}));
jest.mock('expo-file-system', () => ({
  File: jest.fn().mockImplementation(() => ({ size: 4321 })),
}));

describe('Expo image processor', () => {
  it('renders, saves as JPEG with the requested quality and releases the native objects', async () => {
    const image = {
      saveAsync: jest.fn().mockResolvedValue({ uri: 'file:///o.jpg', width: 1600, height: 1200 }),
      release: jest.fn(),
    };
    const context = {
      resize: jest.fn(),
      renderAsync: jest.fn().mockResolvedValue(image),
      release: jest.fn(),
    };
    (ImageManipulator.manipulate as jest.Mock).mockReturnValue(context);

    const result = await createExpoImageProcessor().toJpeg({
      uri: 'file:///in.heic',
      resize: { width: 1600 },
      quality: 0.8,
    });

    expect(ImageManipulator.manipulate).toHaveBeenCalledWith('file:///in.heic');
    expect(context.resize).toHaveBeenCalledWith({ width: 1600 });
    expect(image.saveAsync).toHaveBeenCalledWith({ format: SaveFormat.JPEG, compress: 0.8 });
    expect(result).toEqual({ uri: 'file:///o.jpg', width: 1600, height: 1200 });
    expect(image.release).toHaveBeenCalled();
    expect(context.release).toHaveBeenCalled();
  });

  it('does not resize when no size is requested, and still saves as JPEG', async () => {
    const image = {
      saveAsync: jest.fn().mockResolvedValue({ uri: 'file:///o.jpg', width: 10, height: 10 }),
      release: jest.fn(),
    };
    const context = {
      resize: jest.fn(),
      renderAsync: jest.fn().mockResolvedValue(image),
      release: jest.fn(),
    };
    (ImageManipulator.manipulate as jest.Mock).mockReturnValue(context);
    await createExpoImageProcessor().toJpeg({ uri: 'file:///in.png', quality: 0.5 });
    expect(context.resize).not.toHaveBeenCalled();
    expect(image.saveAsync).toHaveBeenCalledWith({ format: 'jpeg', compress: 0.5 });
  });

  it('reads the file size', async () => {
    expect(await createExpoImageProcessor().sizeOf('file:///o.jpg')).toBe(4321);
  });
});

describe('Expo image picker', () => {
  it('passes the limit as the selection limit, with ordered multiple selection', async () => {
    (ImagePicker.launchImageLibraryAsync as jest.Mock).mockResolvedValue({
      canceled: false,
      assets: [{ uri: 'file:///a', width: 1, height: 2, mimeType: 'image/jpeg' }],
    });
    const result = await createExpoImagePicker().pickFromLibrary({ limit: 4 });
    expect(ImagePicker.launchImageLibraryAsync).toHaveBeenCalledWith(
      expect.objectContaining({
        mediaTypes: ['images'],
        allowsMultipleSelection: true,
        selectionLimit: 4,
        exif: false,
      }),
    );
    expect(result).toEqual([{ uri: 'file:///a', width: 1, height: 2, mimeType: 'image/jpeg' }]);
  });

  it('allows a single selection when the limit is one, and reports cancellation', async () => {
    (ImagePicker.launchImageLibraryAsync as jest.Mock).mockResolvedValue({ canceled: true });
    expect(await createExpoImagePicker().pickFromLibrary({ limit: 1 })).toEqual([]);
    expect(ImagePicker.launchImageLibraryAsync).toHaveBeenLastCalledWith(
      expect.objectContaining({ allowsMultipleSelection: false }),
    );
    (ImagePicker.launchCameraAsync as jest.Mock).mockResolvedValue({ canceled: true });
    expect(await createExpoImagePicker().capture()).toBeNull();
  });
});
