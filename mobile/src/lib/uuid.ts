import { randomUUID } from 'expo-crypto';

/**
 * A random version 4 UUID from the platform's secure random source. Used for `clientRequestId`
 * (API_CONTRACT section 6). Tests replace this module to get predictable ids.
 */
export function newUuid(): string {
  return randomUUID();
}
