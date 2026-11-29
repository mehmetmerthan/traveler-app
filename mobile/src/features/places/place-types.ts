import type { PlaceCheckInFieldsFragment, PlaceDetailQuery } from '@/graphql/graphql';

/** The place as the detail screen reads it (`PlaceDetail` query). */
export type PlaceDetail = PlaceDetailQuery['place'];

/** A badge a check-in at the place can earn. */
export type ObtainableBadge = PlaceDetail['obtainableBadges'][number];

/** The check-in fields a list item shows (the `PlaceCheckInFields` fragment). */
export type PlaceCheckInData = PlaceCheckInFieldsFragment;
