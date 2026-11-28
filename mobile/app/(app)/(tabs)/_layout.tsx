import { Tabs } from 'expo-router';

import { MainTabBar } from '@/features/shell/main-tab-bar';

/** The five tabs (NAV-1); the custom bar renders the center Check-in action (NAV-2). */
export default function TabsLayout() {
  return (
    <Tabs tabBar={(props) => <MainTabBar {...props} />} screenOptions={{ headerShown: false }}>
      <Tabs.Screen name="index" />
      <Tabs.Screen name="explore" />
      <Tabs.Screen name="check-in" />
      <Tabs.Screen name="leaderboard" />
      <Tabs.Screen name="profile" />
    </Tabs>
  );
}
