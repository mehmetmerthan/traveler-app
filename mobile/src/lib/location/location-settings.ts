/**
 * Technical values for reading the device position. They are not business rules: the radius
 * and the accuracy limit of a check-in belong to the server and reach the app only inside the
 * `TOO_FAR_FROM_PLACE` and `LOCATION_INACCURATE` error details.
 */
export const locationSettings = {
  /** Milliseconds to wait for a GPS fix before giving up with a `timeout` failure. */
  fixTimeoutMs: 15000,
} as const;
