import { AppError } from '@/lib/api';

import { nextPhotoKey, useComposeStore, type ComposePhoto } from './compose-store';

let mockCount = 0;
jest.mock('@/lib/uuid', () => ({ newUuid: () => `req-${++mockCount}` }));

const store = () => useComposeStore.getState();
const photo = (name: string): ComposePhoto => ({
  key: nextPhotoKey(),
  status: 'uploading',
  image: { uri: `file:///${name}.jpg`, width: 1, height: 1, bytes: 1, mimeType: 'image/jpeg' },
});

beforeEach(() => {
  mockCount = 0;
  store().reset();
});

describe('compose store', () => {
  it('generates the request id once per session and keeps it while the place stays', () => {
    store().begin('p1');
    expect(store().session?.clientRequestId).toBe('req-1');
    store().setCaption('req-1', 'draft');
    store().begin('p1');
    expect(store().session).toMatchObject({ clientRequestId: 'req-1', caption: 'draft' });
    expect(mockCount).toBe(1);
  });

  it('starts a fresh session with a new id for another place', () => {
    store().begin('p1');
    store().setCaption('req-1', 'draft');
    store().begin('p2');
    expect(store().session).toMatchObject({
      clientRequestId: 'req-2',
      placeId: 'p2',
      caption: '',
      photos: [],
    });
  });

  it('drops the session and the result on reset, so the next check-in gets a new id', () => {
    store().begin('p1');
    store().reset();
    expect(store().session).toBeNull();
    store().begin('p1');
    expect(store().session?.clientRequestId).toBe('req-2');
  });

  it('keeps photos in the order they were added and replaces one in place', () => {
    store().begin('p1');
    const [a, b, c] = [photo('a'), photo('b'), photo('c')];
    store().putPhoto('req-1', a);
    store().putPhoto('req-1', b);
    store().putPhoto('req-1', c, a.key);
    expect(store().session?.photos.map((p) => p.image?.uri)).toEqual([
      'file:///c.jpg',
      'file:///b.jpg',
    ]);
    store().removePhoto('req-1', b.key);
    expect(store().session?.photos).toHaveLength(1);
  });

  it('marks a failed upload without touching the rest of the session', () => {
    store().begin('p1');
    const a = photo('a');
    store().setCaption('req-1', 'kept');
    store().putPhoto('req-1', a);
    store().updatePhoto('req-1', a.key, { status: 'failed', error: new AppError('NETWORK_ERROR') });
    expect(store().session?.caption).toBe('kept');
    expect(store().session?.photos[0]).toMatchObject({ status: 'failed' });
  });

  it('ignores a late answer addressed to an older session', () => {
    store().begin('p1');
    const a = photo('a');
    store().putPhoto('req-1', a);
    store().begin('p2');
    store().updatePhoto('req-1', a.key, { status: 'uploaded' });
    store().putPhoto('req-1', photo('late'));
    expect(store().session?.photos).toEqual([]);
  });
});
