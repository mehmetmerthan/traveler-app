import type { ChallengesQuery } from '@/graphql/graphql';
import type { IconName } from '@/ui';

/** One challenge as the list query returns it. */
export type ChallengeCardItem = ChallengesQuery['challenges']['edges'][number]['node'];

/** What the card shows next to the title; an unknown rule type gets a neutral flag (schema doc). */
const ruleIcons: Record<string, IconName> = {
  CHECKINS_IN_HOURS: 'clock-outline',
  PHOTO_CHECKINS: 'camera-outline',
  CONSECUTIVE_DAYS: 'calendar-check-outline',
  BADGES_EARNED: 'medal-outline',
  WEEKEND_CHECKINS: 'calendar-weekend-outline',
  CATEGORY_DISTINCT_PLACES: 'shape-outline',
  NEW_CITIES: 'city-variant-outline',
  TOTAL_CHECKINS: 'map-marker-check-outline',
};

export function ruleIcon(ruleType: string): IconName {
  return Object.hasOwn(ruleIcons, ruleType) ? ruleIcons[ruleType]! : 'flag-checkered';
}

const knownUnits = ['CHECKINS', 'DAYS', 'BADGES', 'PLACES', 'CITIES'];

/** The base of the plural strings for a unit; unknown units have none (the label is the numbers only). */
export function unitKey(unit: string): string | null {
  return knownUnits.includes(unit) ? `challenges.units.${unit}` : null;
}

/** Whole days, hours, minutes and seconds of a number of seconds; never negative. */
export function splitSeconds(total: number) {
  const left = Math.max(0, Math.floor(total));
  return {
    days: Math.floor(left / 86400),
    hours: Math.floor((left % 86400) / 3600),
    minutes: Math.floor((left % 3600) / 60),
    seconds: left % 60,
  };
}
