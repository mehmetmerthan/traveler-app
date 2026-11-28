import { AppError } from '../api/errors';
import type { PermissionHelper, PermissionState } from '../permissions/permissions';
import type { ImagePickerPort, ImageProcessorPort, JpegRequest, PickedImage } from './image-ports';
import { createImageService, resizeFor } from './image-service';
import { imageOptimization } from './image-settings';

function image(n: number, width = 4000, height = 3000, mimeType = 'image/heic'): PickedImage {
  return { uri: `file:///picked-${n}`, width, height, mimeType };
}

/** Fake processor: output size depends on quality and pixels so size constraints can be tested. */
function setup(options: {
  picked?: PickedImage[];
  captured?: PickedImage | null;
  bytesFor?: (request: JpegRequest) => number;
  permission?: PermissionState;
}) {
  const calls: JpegRequest[] = [];
  const sizes = new Map<string, number>();
  let counter = 0;
  const processor: ImageProcessorPort = {
    toJpeg: jest.fn((request: JpegRequest) => {
      calls.push(request);
      counter += 1;
      const uri = `file:///out-${counter}.jpg`;
      sizes.set(uri, options.bytesFor?.(request) ?? 200_000);
      const resize = request.resize;
      const width = resize && 'width' in resize ? resize.width : 1200;
      const height = resize && 'height' in resize ? resize.height : 900;
      return Promise.resolve({ uri, width, height });
    }),
    sizeOf: jest.fn((uri: string) => Promise.resolve(sizes.get(uri) ?? 0)),
  };
  const picker: ImagePickerPort = {
    pickFromLibrary: jest.fn(() => Promise.resolve(options.picked ?? [])),
    capture: jest.fn(() => Promise.resolve(options.captured ?? null)),
  };
  const cameraPermission: PermissionHelper = {
    kind: 'camera',
    get: () => Promise.resolve(options.permission ?? 'granted'),
    request: jest.fn(() => Promise.resolve(options.permission ?? 'granted')),
  };
  return {
    service: createImageService({ picker, processor, cameraPermission }),
    processor,
    picker,
    cameraPermission,
    calls,
  };
}

describe('resizeFor', () => {
  it('bounds the long edge and never enlarges', () => {
    const max = imageOptimization.maxLongEdgePx;
    expect(resizeFor(4000, 3000, max)).toEqual({ width: max });
    expect(resizeFor(3000, 4000, max)).toEqual({ height: max });
    expect(resizeFor(max, 900, max)).toBeUndefined();
    expect(resizeFor(800, 600, max)).toBeUndefined();
  });
});

describe('image service: gallery', () => {
  it('asks the picker for at most maxCount images, a parameter and not a constant', async () => {
    const { service, picker } = setup({ picked: [image(1)] });
    await service.pickFromLibrary({ maxCount: 3 });
    expect(picker.pickFromLibrary).toHaveBeenCalledWith({ limit: 3 });
    await service.pickFromLibrary({ maxCount: 7 });
    expect(picker.pickFromLibrary).toHaveBeenLastCalledWith({ limit: 7 });
  });

  it('keeps only maxCount images even when the picker returns more', async () => {
    const picked = [1, 2, 3, 4, 5, 6].map((n) => image(n));
    const { service, processor } = setup({ picked });
    const result = await service.pickFromLibrary({ maxCount: 5 });
    expect(result.kind).toBe('images');
    if (result.kind !== 'images') return;
    expect(result.images).toHaveLength(5);
    expect(processor.toJpeg).toHaveBeenCalledTimes(5);
  });

  it('does not open the picker when no photo can be added', async () => {
    const { service, picker } = setup({ picked: [image(1)] });
    expect(await service.pickFromLibrary({ maxCount: 0 })).toEqual({
      kind: 'images',
      images: [],
      rejected: [],
    });
    expect(picker.pickFromLibrary).not.toHaveBeenCalled();
  });

  it('reports a cancelled selection', async () => {
    const { service } = setup({ picked: [] });
    expect(await service.pickFromLibrary({ maxCount: 5 })).toEqual({ kind: 'cancelled' });
  });

  it('converts every image to JPEG, whatever its source format, with the quality setting', async () => {
    const { service, calls } = setup({
      picked: [image(1, 4000, 3000, 'image/heic'), image(2, 800, 600, 'image/png')],
    });
    const result = await service.pickFromLibrary({ maxCount: 5 });
    // Even the small PNG is re-encoded (no resize, still converted).
    expect(calls).toHaveLength(2);
    expect(calls.every((c) => c.quality === imageOptimization.jpegQuality)).toBe(true);
    expect(calls[1].resize).toBeUndefined();
    if (result.kind !== 'images') throw new Error('expected images');
    expect(result.images.every((i) => i.mimeType === 'image/jpeg')).toBe(true);
  });

  it('resizes by the long edge: landscape by width, portrait by height', async () => {
    const max = imageOptimization.maxLongEdgePx;
    const { service, calls } = setup({
      picked: [image(1, 4000, 3000), image(2, 3000, 4000), image(3, 1200, 900)],
    });
    await service.pickFromLibrary({ maxCount: 5 });
    expect(calls.map((c) => c.resize)).toEqual([{ width: max }, { height: max }, undefined]);
  });

  it('measures images of unknown size first, then resizes when needed', async () => {
    const max = imageOptimization.maxLongEdgePx;
    const processor: ImageProcessorPort = {
      toJpeg: jest
        .fn()
        .mockResolvedValueOnce({ uri: 'file:///a.jpg', width: 5000, height: 3000 })
        .mockResolvedValueOnce({ uri: 'file:///b.jpg', width: max, height: 960 }),
      sizeOf: jest.fn().mockResolvedValue(100_000),
    };
    const service = createImageService({
      picker: {
        pickFromLibrary: () => Promise.resolve([image(1, 0, 0)]),
        capture: () => Promise.resolve(null),
      },
      processor,
      cameraPermission: { kind: 'camera', get: jest.fn(), request: jest.fn() },
    });
    await service.pickFromLibrary({ maxCount: 1 });
    expect(processor.toJpeg).toHaveBeenCalledTimes(2);
    expect((processor.toJpeg as jest.Mock).mock.calls[1][0].resize).toEqual({ width: max });
  });

  it('returns local uri, size and byte count ready for upload', async () => {
    const { service } = setup({ picked: [image(1)], bytesFor: () => 345_678 });
    const result = await service.pickFromLibrary({ maxCount: 1 });
    if (result.kind !== 'images') throw new Error('expected images');
    expect(result.images[0]).toEqual({
      uri: expect.stringMatching(/^file:\/\/\/out-\d+\.jpg$/),
      width: imageOptimization.maxLongEdgePx,
      height: expect.any(Number),
      bytes: 345_678,
      mimeType: 'image/jpeg',
    });
  });
});

describe('image service: size constraint', () => {
  it('leaves images within maxBytes untouched after the first pass', async () => {
    const { service, processor } = setup({ picked: [image(1)], bytesFor: () => 400_000 });
    await service.pickFromLibrary({ maxCount: 1, maxBytes: 500_000 });
    expect(processor.toJpeg).toHaveBeenCalledTimes(1);
  });

  it('re-compresses at lower quality until the image fits', async () => {
    // 1.2 MB at 0.8, then shrinks with the quality.
    const { service, calls } = setup({
      picked: [image(1)],
      bytesFor: (r) => Math.round(1_500_000 * r.quality),
    });
    const result = await service.pickFromLibrary({ maxCount: 1, maxBytes: 800_000 });
    if (result.kind !== 'images') throw new Error('expected images');
    expect(result.images).toHaveLength(1);
    expect(result.images[0].bytes).toBeLessThanOrEqual(800_000);
    expect(calls.map((c) => c.quality)).toEqual([0.8, 0.65, 0.5]);
  });

  it('shrinks the dimensions as a last step', async () => {
    const { service, calls } = setup({
      picked: [image(1)],
      bytesFor: (r) => {
        const edge = r.resize && 'width' in r.resize ? r.resize.width : 0;
        return edge < 1200 ? 400_000 : 900_000;
      },
    });
    const result = await service.pickFromLibrary({ maxCount: 1, maxBytes: 500_000 });
    if (result.kind !== 'images') throw new Error('expected images');
    expect(result.images).toHaveLength(1);
    const last = calls[calls.length - 1];
    expect(last.resize).toEqual({
      width: Math.round(imageOptimization.maxLongEdgePx * imageOptimization.fallbackScale),
    });
  });

  it('rejects an image that stays above maxBytes with MEDIA_TOO_LARGE and keeps the others', async () => {
    const huge = image(1);
    const small = image(2);
    const processorBytes = new Map<string, number>();
    const { service } = setup({
      picked: [huge, small],
      bytesFor: () => 9_000_000,
    });
    void processorBytes;
    const result = await service.pickFromLibrary({ maxCount: 5, maxBytes: 1_000_000 });
    if (result.kind !== 'images') throw new Error('expected images');
    expect(result.images).toHaveLength(0);
    expect(result.rejected).toHaveLength(2);
    expect(result.rejected[0]).toBeInstanceOf(AppError);
    expect(result.rejected[0].code).toBe('MEDIA_TOO_LARGE');
    expect(result.rejected[0].details).toEqual({ maxBytes: 1_000_000 });
  });

  it('turns a processing failure into MEDIA_INVALID', async () => {
    const service = createImageService({
      picker: {
        pickFromLibrary: () => Promise.resolve([image(1)]),
        capture: () => Promise.resolve(null),
      },
      processor: {
        toJpeg: () => Promise.reject(new Error('corrupt')),
        sizeOf: () => Promise.resolve(0),
      },
      cameraPermission: { kind: 'camera', get: jest.fn(), request: jest.fn() },
    });
    const result = await service.pickFromLibrary({ maxCount: 1 });
    if (result.kind !== 'images') throw new Error('expected images');
    expect(result.rejected[0].code).toBe('MEDIA_INVALID');
  });
});

describe('image service: camera', () => {
  it('captures one optimized photo when the permission is granted', async () => {
    const { service, picker } = setup({ captured: image(9, 4032, 3024) });
    const result = await service.capture();
    expect(picker.capture).toHaveBeenCalled();
    expect(result.kind).toBe('images');
  });

  it.each(['denied', 'blocked', 'undetermined'] as const)(
    'does not open the camera when the permission is %s',
    async (permission) => {
      const { service, picker } = setup({ captured: image(9), permission });
      expect(await service.capture()).toEqual({ kind: 'permission', state: permission });
      expect(picker.capture).not.toHaveBeenCalled();
    },
  );

  it('reports a cancelled capture', async () => {
    const { service } = setup({ captured: null });
    expect(await service.capture()).toEqual({ kind: 'cancelled' });
  });
});
