/**
 * Technical value, not a business rule: how long the app waits for `createCheckIn` before it
 * treats the request as lost and offers a retry. The retry reuses the same `clientRequestId`, so
 * if the first request did reach the server the answer is its original result (BR-3.2).
 */
export const submitTimeoutMs = 30000;
