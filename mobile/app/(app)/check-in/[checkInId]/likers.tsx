import { useLocalSearchParams } from 'expo-router';

import { LikersScreen } from '@/features/social/likers-screen';

export default function Route() {
  const { checkInId } = useLocalSearchParams<{ checkInId: string }>();
  return <LikersScreen checkInId={checkInId} />;
}
