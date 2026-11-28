import { Redirect } from 'expo-router';

import { routes } from '@/lib/routes';

/**
 * The Check-in tab is an action, not a screen: the tab bar opens the flow directly. This route
 * only exists so the slot is registered and so a stray `/check-in` link lands in the flow.
 */
export default function CheckInActionRoute() {
  return <Redirect href={routes.newCheckIn} />;
}
