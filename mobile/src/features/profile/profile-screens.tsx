import { UserProfileScreen } from './user-profile-screen';

export { EditProfileScreen } from './edit-profile-screen';
export { HometownScreen } from './hometown-screen';
export { StatisticsScreen } from '@/features/statistics/statistics-screen';

/** Another traveler's profile (see `UserProfileScreen`). */
export function UserScreen({ userId }: { userId: string }) {
  return <UserProfileScreen userId={userId} />;
}
