import { useLocalSearchParams } from 'expo-router';

import { UserScreen } from '@/features/profile/profile-screens';

export default function Route() {
  const { userId } = useLocalSearchParams<{ userId: string }>();
  return <UserScreen userId={userId} />;
}
