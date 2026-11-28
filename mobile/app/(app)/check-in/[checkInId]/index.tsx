import { useLocalSearchParams } from 'expo-router';

import { CheckInDetailScreen } from '@/features/checkin/checkin-screens';

export default function Route() {
  const { checkInId } = useLocalSearchParams<{ checkInId: string }>();
  return <CheckInDetailScreen checkInId={checkInId} />;
}
