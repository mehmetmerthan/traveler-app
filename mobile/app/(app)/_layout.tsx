import { Stack } from 'expo-router';

import { useSeedChallengeCelebrations } from '@/features/challenges/use-challenge-celebrations';
import { useStackScreenOptions } from '@/features/shell/stack-options';

/** Signed-in area: tabs at the root, every pushed screen above them with a native header. */
export default function AppLayout() {
  const options = useStackScreenOptions();
  useSeedChallengeCelebrations();
  return (
    <Stack screenOptions={options}>
      <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
      <Stack.Screen name="new-check-in" options={{ headerShown: false, presentation: 'modal' }} />
      <Stack.Screen name="report" options={{ presentation: 'modal' }} />
      <Stack.Screen name="block/[userId]" options={{ presentation: 'modal' }} />
      <Stack.Screen name="leaderboard-filters" options={{ presentation: 'modal' }} />
      <Stack.Screen
        name="check-in/[checkInId]/photos"
        options={{ headerShown: false, presentation: 'fullScreenModal', animation: 'fade' }}
      />
    </Stack>
  );
}
