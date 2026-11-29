import { create } from 'zustand';

import type { CreateCheckInMutation } from '@/graphql/graphql';
import type { AppError } from '@/lib/api';
import type { PreparedImage, UploadedMedia } from '@/lib/media';
import { newUuid } from '@/lib/uuid';

/** What the server returned for a check-in: the result screen shows exactly this. */
export type CheckInResultData = CreateCheckInMutation['createCheckIn'];

/** `uploading`: on its way; `uploaded`: has a media id; `failed`: kept so the user can retry or remove it. */
export type ComposePhotoStatus = 'uploading' | 'uploaded' | 'failed';

export type ComposePhoto = {
  /** Local id (never sent to the server): keeps a tile stable while its upload runs. */
  key: string;
  /** The optimized local image. Absent for a photo that is already saved on a check-in (editing). */
  image?: PreparedImage;
  status: ComposePhotoStatus;
  media?: UploadedMedia;
  error?: AppError;
};

/**
 * One compose session: from choosing a place until the check-in is saved or the flow closes.
 * `clientRequestId` is generated once here and reused for every retry of this session
 * (API_CONTRACT section 6, BR-3.2).
 */
export type ComposeSession = {
  clientRequestId: string;
  placeId: string;
  caption: string;
  photos: ComposePhoto[];
};

type ComposeState = {
  session: ComposeSession | null;
  /** The server's answer for the last saved check-in; read by the result screen. */
  result: CheckInResultData | null;
  /** Id of the check-in whose celebration already played, so a remounted screen never plays it twice. */
  celebratedId: string | null;
  /** Starts a session for the place; a session already open for the same place is kept (the draft survives going back). */
  begin: (placeId: string) => void;
  setCaption: (clientRequestId: string, caption: string) => void;
  /** Appends a photo, or replaces the one with `replaceKey` in the same position. */
  putPhoto: (clientRequestId: string, photo: ComposePhoto, replaceKey?: string) => void;
  updatePhoto: (clientRequestId: string, key: string, patch: Partial<ComposePhoto>) => void;
  removePhoto: (clientRequestId: string, key: string) => void;
  setResult: (result: CheckInResultData) => void;
  markCelebrated: (checkInId: string) => void;
  /** Drops the session and the result: the flow was closed. */
  reset: () => void;
};

let photoCounter = 0;

/** A fresh local photo id. */
export function nextPhotoKey(): string {
  photoCounter += 1;
  return `photo-${photoCounter}`;
}

/**
 * Changes made by an upload or an edit are addressed with the request id of the session they
 * started in, so a late answer can never write into a newer session.
 */
function inSession(
  state: ComposeState,
  clientRequestId: string,
  change: (session: ComposeSession) => ComposeSession,
): Partial<ComposeState> {
  if (!state.session || state.session.clientRequestId !== clientRequestId) return {};
  return { session: change(state.session) };
}

export const useComposeStore = create<ComposeState>()((set) => ({
  session: null,
  result: null,
  celebratedId: null,
  begin: (placeId) =>
    set((state) =>
      state.session?.placeId === placeId
        ? {}
        : {
            result: null,
            session: { clientRequestId: newUuid(), placeId, caption: '', photos: [] },
          },
    ),
  setCaption: (id, caption) => set((state) => inSession(state, id, (s) => ({ ...s, caption }))),
  putPhoto: (id, photo, replaceKey) =>
    set((state) =>
      inSession(state, id, (s) => {
        if (replaceKey && s.photos.some((p) => p.key === replaceKey)) {
          return { ...s, photos: s.photos.map((p) => (p.key === replaceKey ? photo : p)) };
        }
        return { ...s, photos: [...s.photos, photo] };
      }),
    ),
  updatePhoto: (id, key, patch) =>
    set((state) =>
      inSession(state, id, (s) => ({
        ...s,
        photos: s.photos.map((p) => (p.key === key ? { ...p, ...patch } : p)),
      })),
    ),
  removePhoto: (id, key) =>
    set((state) =>
      inSession(state, id, (s) => ({ ...s, photos: s.photos.filter((p) => p.key !== key) })),
    ),
  setResult: (result) => set({ result }),
  markCelebrated: (checkInId) => set({ celebratedId: checkInId }),
  reset: () => set({ session: null, result: null, celebratedId: null }),
}));
