/**
 * Presentation timings of the result screen. They shape how the reward moment feels; none of
 * them is a product rule (every amount on the screen comes from the server).
 */

/** How long the total counts up to the value the server returned. */
export const countUpMs = 900;

/** Time between two count-up frames. */
export const countUpTickMs = 45;

/** After the result appears, how long the screen waits before the first celebration (the count-up finishes first). */
export const celebrationLeadMs = 1100;
