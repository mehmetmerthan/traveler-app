import { useLocalSearchParams } from 'expo-router';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';

import { PeopleListScreen } from './people-list-screen';

export { FollowRequestsScreen } from './follow-requests-screen';

/** Followers of `/user/[userId]` (FLW-4). */
export function FollowersScreen() {
  const { userId } = useLocalSearchParams<{ userId: string }>();
  return <PeopleListScreen kind="followers" userId={userId} />;
}

/** The people `/user/[userId]` follows (FLW-5). */
export function FollowingScreen() {
  const { userId } = useLocalSearchParams<{ userId: string }>();
  return <PeopleListScreen kind="following" userId={userId} />;
}

/** Report dialog, presented as a modal route (reachable from profiles and check-ins). */
export function ReportScreen() {
  return <PlaceholderScreen id="report" icon="flag-outline" closable />;
}

/** Block confirmation, presented as a modal route. */
export function BlockScreen() {
  return <PlaceholderScreen id="block" icon="cancel" closable />;
}
