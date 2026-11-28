import type MaterialCommunityIcons from '@expo/vector-icons/MaterialCommunityIcons';
import type { ComponentProps } from 'react';

/** Glyph names of the one icon set used by the app (DESIGN_SYSTEM section 8). */
export type IconName = ComponentProps<typeof MaterialCommunityIcons>['name'];

/**
 * Place category codes of SEED_CATALOG section 1. The server owns the catalog; this list only
 * maps the known codes to icons. Unknown codes fall back to `OTHER` through `categoryIcon`.
 */
export const placeCategoryCodes = [
  'HISTORIC_SITE',
  'MUSEUM',
  'ANCIENT_CITY',
  'MONUMENT',
  'PLACE_OF_WORSHIP',
  'NATURAL_SITE',
  'PARK',
  'RESTAURANT',
  'CAFE',
  'SHOPPING_MALL',
  'UNIVERSITY',
  'HOTEL',
  'AIRPORT',
  'TRAIN_STATION',
  'TOURIST_AREA',
  'OTHER',
] as const;

export type PlaceCategoryCode = (typeof placeCategoryCodes)[number];

export const categoryIcons = {
  HISTORIC_SITE: 'castle',
  MUSEUM: 'bank-outline',
  ANCIENT_CITY: 'pillar',
  MONUMENT: 'star-circle-outline',
  PLACE_OF_WORSHIP: 'mosque',
  NATURAL_SITE: 'image-filter-hdr',
  PARK: 'tree-outline',
  RESTAURANT: 'silverware-fork-knife',
  CAFE: 'coffee-outline',
  SHOPPING_MALL: 'shopping-outline',
  UNIVERSITY: 'school-outline',
  HOTEL: 'bed-outline',
  AIRPORT: 'airplane',
  TRAIN_STATION: 'train',
  TOURIST_AREA: 'map-marker-star-outline',
  OTHER: 'map-marker-outline',
} as const satisfies Record<PlaceCategoryCode, IconName>;

/** Icon for a category code from the server; unknown codes get the `OTHER` icon. */
export function categoryIcon(code: string): IconName {
  return Object.hasOwn(categoryIcons, code)
    ? categoryIcons[code as PlaceCategoryCode]
    : categoryIcons.OTHER;
}

/** Icons shared by navigation and common actions. Outline style throughout. */
export const uiIcons = {
  home: 'home-outline',
  map: 'map-outline',
  checkIn: 'plus',
  rewards: 'trophy-outline',
  profile: 'account-outline',
  search: 'magnify',
  notifications: 'bell-outline',
  back: 'chevron-left',
  forward: 'chevron-right',
  close: 'close',
  done: 'check',
  more: 'dots-horizontal',
  like: 'heart-outline',
  comment: 'comment-outline',
  share: 'share-variant-outline',
  settings: 'cog-outline',
  camera: 'camera-outline',
  photo: 'image-outline',
  locked: 'lock-outline',
  offline: 'wifi-off',
  error: 'alert-circle-outline',
  success: 'check-circle-outline',
  friends: 'account-group-outline',
  badge: 'medal-outline',
  compass: 'compass-outline',
} as const satisfies Record<string, IconName>;
