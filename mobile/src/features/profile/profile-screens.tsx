import { PlaceholderScreen } from '@/features/shell/placeholder-screen';

import { UserProfileScreen } from './user-profile-screen';

export { EditProfileScreen } from './edit-profile-screen';
export { HometownScreen } from './hometown-screen';

/** Another traveler's profile (see `UserProfileScreen`). */
export function UserScreen({ userId }: { userId: string }) {
  return <UserProfileScreen userId={userId} />;
}

export function StatisticsScreen() {
  return <PlaceholderScreen id="statistics" icon="chart-line" />;
}
