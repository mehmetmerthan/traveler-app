import { Stack } from 'expo-router';

import { useStackScreenOptions } from '@/features/shell/stack-options';

export const unstable_settings = { anchor: 'intro' };

/** Signed-out area: Intro first, the auth forms pushed above it. */
export default function AuthLayout() {
  const options = useStackScreenOptions();
  return (
    <Stack screenOptions={options}>
      <Stack.Screen name="intro" options={{ headerShown: false }} />
    </Stack>
  );
}
