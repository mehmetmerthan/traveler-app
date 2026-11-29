import { useApolloClient } from '@apollo/client/react';
import { router } from 'expo-router';
import { useCallback, useState } from 'react';

import { useSingleFlight } from '@/features/system/use-single-flight';
import { AppError, normalizeError } from '@/lib/api';
import { LocationError, useLocationService, type LocationFailure } from '@/lib/location';
import { routes } from '@/lib/routes';
import { withTimeout } from '@/lib/timeout';
import type { CreateCheckInInput } from '@/graphql/graphql';

import { CreateCheckInDocument } from './checkin-operations';
import { useComposeStore } from './compose-store';
import { submitTimeoutMs } from './submit-settings';

/** Why the last attempt did not produce a check-in. The compose state is untouched in every case. */
export type SubmitProblem =
  { kind: 'location'; reason: LocationFailure } | { kind: 'error'; error: AppError };

/** The ordered media ids of the photos that finished uploading. */
export function uploadedMediaIds(photos: { media?: { id: string } }[]): string[] {
  return photos.flatMap((photo) => (photo.media ? [photo.media.id] : []));
}

/**
 * Submits the compose session. The device position is read fresh at the moment of the attempt;
 * `clientRequestId` is the session's own, so every retry (network failure, timeout, rate limit,
 * a better location fix) reuses it. A second press while an attempt runs is ignored.
 */
export function useSubmitCheckIn() {
  const client = useApolloClient();
  const location = useLocationService();
  const singleFlight = useSingleFlight();
  const [submitting, setSubmitting] = useState(false);
  const [problem, setProblem] = useState<SubmitProblem | null>(null);

  const submit = useCallback(
    () =>
      singleFlight(async () => {
        const session = useComposeStore.getState().session;
        if (!session) return;
        setSubmitting(true);
        setProblem(null);
        try {
          const position = await location.getPosition();
          const caption = session.caption.trim();
          const input: CreateCheckInInput = {
            clientRequestId: session.clientRequestId,
            placeId: session.placeId,
            position: {
              latitude: position.latitude,
              longitude: position.longitude,
              accuracyMeters: position.accuracyMeters,
              isMocked: position.isMocked,
            },
            mediaIds: uploadedMediaIds(session.photos),
            ...(caption ? { caption } : {}),
          };
          const controller = new AbortController();
          const response = await withTimeout(
            client.mutate({
              mutation: CreateCheckInDocument,
              variables: { input },
              context: { fetchOptions: { signal: controller.signal } },
            }),
            submitTimeoutMs,
            () => {
              controller.abort();
              return new AppError('NETWORK_ERROR');
            },
          );
          const result = response.data?.createCheckIn;
          if (!result) throw new AppError('UNKNOWN', {}, false);
          useComposeStore.getState().setResult(result);
          router.replace(routes.checkInResult(result.checkIn.id));
        } catch (error) {
          setProblem(
            error instanceof LocationError
              ? { kind: 'location', reason: error.reason }
              : { kind: 'error', error: normalizeError(error) },
          );
        } finally {
          setSubmitting(false);
        }
      }),
    [client, location, singleFlight],
  );

  return {
    submit,
    submitting,
    problem,
    clearProblem: () => setProblem(null),
  };
}
