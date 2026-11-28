import { PlaceholderScreen } from '@/features/shell/placeholder-screen';

export function FollowersScreen() {
  return <PlaceholderScreen id="followers" icon="account-multiple-outline" />;
}

export function FollowingScreen() {
  return <PlaceholderScreen id="following" icon="account-arrow-right-outline" />;
}

export function FollowRequestsScreen() {
  return <PlaceholderScreen id="followRequests" icon="account-clock-outline" />;
}

/** Report dialog, presented as a modal route (reachable from profiles and check-ins). */
export function ReportScreen() {
  return <PlaceholderScreen id="report" icon="flag-outline" closable />;
}

/** Block confirmation, presented as a modal route. */
export function BlockScreen() {
  return <PlaceholderScreen id="block" icon="cancel" closable />;
}
