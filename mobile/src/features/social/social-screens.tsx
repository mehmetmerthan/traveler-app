import { useLocalSearchParams } from 'expo-router';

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
