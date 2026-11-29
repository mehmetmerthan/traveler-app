/**
 * Technical values of the search screen. None of them is a business rule: they shape the screen
 * (how long a recent list is, how many rows a group shows at first) and never decide what the
 * server accepts. The server owns the minimum text length and the page sizes.
 */
export const searchSettings = {
  /** How many recent searches are kept on the device. */
  recentLimit: 8,
  /** Rows a result group shows first, and how many more each "Show more" reveals. */
  groupStep: 5,
} as const;

/** Preference key of the recent searches of one signed-in user on this device. */
export function recentSearchesKey(userId: string): string {
  return `gezgin.recentSearches.${userId}`;
}
