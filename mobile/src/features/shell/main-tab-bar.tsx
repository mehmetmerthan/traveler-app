import { router, type Tabs } from 'expo-router';
import type { ComponentProps } from 'react';
import { useTranslation } from 'react-i18next';

import { routes } from '@/lib/routes';
import { TabBar, type TabBarItem } from '@/ui';

type BottomTabBarProps = Parameters<NonNullable<ComponentProps<typeof Tabs>['tabBar']>>[0];

type Slot = {
  route: string;
  key: string;
  icon: TabBarItem['icon'];
  activeIcon?: TabBarItem['icon'];
  labelKey: string;
  emphasis?: boolean;
};

/** Fixed order of NAV-1: Home, Explore, Check-in (center action), Leaderboard, Profile. */
export const tabSlots: readonly Slot[] = [
  { route: 'index', key: 'home', icon: 'home-outline', activeIcon: 'home', labelKey: 'nav.home' },
  {
    route: 'explore',
    key: 'explore',
    icon: 'compass-outline',
    activeIcon: 'compass',
    labelKey: 'nav.explore',
  },
  { route: 'check-in', key: 'check-in', icon: 'plus', labelKey: 'nav.checkIn', emphasis: true },
  {
    route: 'leaderboard',
    key: 'leaderboard',
    icon: 'trophy-outline',
    activeIcon: 'trophy',
    labelKey: 'nav.leaderboard',
  },
  {
    route: 'profile',
    key: 'profile',
    icon: 'account-outline',
    activeIcon: 'account',
    labelKey: 'nav.profile',
  },
];

/**
 * Adapter between the router's tab state and the presentational `TabBar`. The Check-in slot is
 * an action: pressing it opens the check-in modal flow instead of selecting a tab.
 */
export function MainTabBar({ state, emitter, navigateToTab }: BottomTabBarProps) {
  const { t } = useTranslation();
  const focusedName = state.routes[state.index]?.name;

  const items: TabBarItem[] = tabSlots.map((slot) => {
    const route = state.routes.find((candidate) => candidate.name === slot.route);
    const focused = !slot.emphasis && route?.name === focusedName;
    return {
      key: slot.key,
      testID: `tab-${slot.key}`,
      label: t(slot.labelKey),
      icon: slot.icon,
      activeIcon: slot.activeIcon,
      emphasis: slot.emphasis,
      focused,
      onPress: () => {
        if (slot.emphasis) {
          router.push(routes.newCheckIn);
          return;
        }
        if (!route) return;
        const event = emitter.emit({
          type: 'tabPress',
          target: route.key,
          canPreventDefault: true,
        });
        if (!focused && !event.defaultPrevented) navigateToTab(route.key);
      },
    };
  });

  return <TabBar items={items} testID="main-tab-bar" />;
}
