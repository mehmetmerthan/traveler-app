import type { ExploreSectionKind } from '@/graphql/graphql';
import type { IconName } from '@/ui';

type Slug = 'nearby' | 'popular' | 'badge-places';

const slugs: Record<ExploreSectionKind, Slug> = {
  NEARBY: 'nearby',
  POPULAR: 'popular',
  BADGE_PLACES: 'badge-places',
};

/** The path segment of a section's "see all" screen. */
export function slugOfKind(kind: ExploreSectionKind): Slug {
  return slugs[kind];
}

/** The section a path segment names, or null for anything else. */
export function kindOfSlug(slug: string | undefined): ExploreSectionKind | null {
  const found = (Object.keys(slugs) as ExploreSectionKind[]).find((kind) => slugs[kind] === slug);
  return found ?? null;
}

export const sectionIcons: Record<ExploreSectionKind, IconName> = {
  NEARBY: 'map-marker-radius-outline',
  POPULAR: 'fire',
  BADGE_PLACES: 'medal-outline',
};
