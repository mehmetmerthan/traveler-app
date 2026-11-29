import type { PermissionHelper, PermissionState } from '@/lib/permissions';
import type { PushPayload, PushService } from '@/lib/push';

import { UnreadNotificationCountDocument } from './notification-operations';
import { createPushRegistration, type PushRegistrationClient } from './push-registration';
import type { PushRuntime } from './push-context';

/**
 * The bell's count query, answered any number of times. Every test that renders Home (directly
 * or through the router) needs it; pass a count to test the badge.
 */
export const unreadCountMock = (count = 0) => ({
  request: { query: UnreadNotificationCountDocument },
  result: { data: { unreadNotificationCount: count } },
  maxUsageCount: Number.POSITIVE_INFINITY,
});

/** The people and references a notification can carry, as the list query returns them. */
export const actorFixture = (id = 'user-9', overrides: Record<string, unknown> = {}) => ({
  __typename: 'User' as const,
  id,
  username: `user_${id}`,
  firstName: 'Grace',
  lastName: 'Hopper',
  avatar: null,
  viewerRelationship: 'NONE' as const,
  followsViewer: false,
  ...overrides,
});

/** One notification (`NotificationFields`); every reference is null unless given. */
export function notificationFixture(
  id = 'n1',
  type = 'NEW_FOLLOWER',
  overrides: Record<string, unknown> = {},
) {
  return {
    __typename: 'Notification' as const,
    id,
    type,
    target: 'USER',
    createdAt: '2026-11-29T10:00:00Z',
    readAt: null as string | null,
    isRead: false,
    month: null as string | null,
    actor: null as ReturnType<typeof actorFixture> | null,
    checkIn: null as object | null,
    comment: null as object | null,
    badge: null as object | null,
    challenge: null as object | null,
    ...overrides,
  };
}

/** The eight types with the references the server sets for each (API_CONTRACT section 11). */
export const notificationsByType = {
  NEW_FOLLOWER: notificationFixture('n-follower', 'NEW_FOLLOWER', { actor: actorFixture() }),
  FOLLOW_REQUEST: notificationFixture('n-request', 'FOLLOW_REQUEST', { actor: actorFixture() }),
  FOLLOW_REQUEST_ACCEPTED: notificationFixture('n-accepted', 'FOLLOW_REQUEST_ACCEPTED', {
    actor: actorFixture(),
  }),
  CHECKIN_LIKED: notificationFixture('n-liked', 'CHECKIN_LIKED', {
    target: 'CHECKIN',
    actor: actorFixture(),
    checkIn: {
      __typename: 'CheckIn',
      id: 'c1',
      place: { __typename: 'Place', id: 'place-1', name: 'Galata Tower' },
    },
  }),
  CHECKIN_COMMENTED: notificationFixture('n-commented', 'CHECKIN_COMMENTED', {
    target: 'CHECKIN',
    actor: actorFixture(),
    checkIn: {
      __typename: 'CheckIn',
      id: 'c1',
      place: { __typename: 'Place', id: 'place-1', name: 'Galata Tower' },
    },
    comment: { __typename: 'Comment', id: 'm1' },
  }),
  BADGE_EARNED: notificationFixture('n-badge', 'BADGE_EARNED', {
    target: 'BADGE',
    badge: { __typename: 'BadgeSummary', id: 'badge-1', name: 'Explorer' },
  }),
  CHALLENGE_COMPLETED: notificationFixture('n-challenge', 'CHALLENGE_COMPLETED', {
    target: 'CHALLENGE',
    challenge: { __typename: 'ChallengeSummary', id: 'ch-1', title: 'Five cities' },
  }),
  MONTHLY_CHAMPION: notificationFixture('n-champion', 'MONTHLY_CHAMPION', {
    target: 'LEADERBOARD',
    month: '2026-10',
  }),
};

/** A page of notifications; `next` is the cursor of the following page, or null for the last. */
export function notificationsPage(
  nodes: ReturnType<typeof notificationFixture>[],
  next: string | null,
) {
  return {
    __typename: 'NotificationConnection' as const,
    edges: nodes.map((node) => ({
      __typename: 'NotificationEdge' as const,
      cursor: `cursor-${node.id}`,
      node,
    })),
    pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
  };
}

/** A push service that does nothing natively; tests emit what the system would deliver. */
export function createFakePush(
  options: { token?: string | null; launchTap?: PushPayload | null } = {},
) {
  const tokenChange = new Set<() => void>();
  const received = new Set<(payload: PushPayload | null) => void>();
  const taps = new Set<(payload: PushPayload) => void>();
  const state = { token: options.token ?? null, launchTap: options.launchTap ?? null };
  const service: PushService = {
    prepare: jest.fn(() => Promise.resolve()),
    getToken: jest.fn(() => Promise.resolve(state.token)),
    onTokenChange: jest.fn((listener) => {
      tokenChange.add(listener);
      return () => tokenChange.delete(listener);
    }),
    onReceived: jest.fn((listener) => {
      received.add(listener);
      return () => received.delete(listener);
    }),
    onTap: jest.fn((listener) => {
      taps.add(listener);
      return () => taps.delete(listener);
    }),
    takeLaunchTap: jest.fn(() => {
      const tap = state.launchTap;
      state.launchTap = null;
      return Promise.resolve(tap);
    }),
  };
  return {
    service,
    setToken: (token: string | null) => {
      state.token = token;
    },
    rotateToken: () => tokenChange.forEach((listener) => listener()),
    receive: (payload: PushPayload | null = null) =>
      received.forEach((listener) => listener(payload)),
    tap: (payload: PushPayload) => taps.forEach((listener) => listener(payload)),
    subscribers: () => tokenChange.size + received.size + taps.size,
  };
}

/** A permission helper in a given state; a request resolves to `afterRequest`. */
export function createFakePermission(
  initial: PermissionState,
  afterRequest: PermissionState = 'granted',
) {
  let current = initial;
  const helper: PermissionHelper & { get: jest.Mock; request: jest.Mock } = {
    kind: 'notifications',
    get: jest.fn(() => Promise.resolve(current)),
    request: jest.fn(() => {
      current = afterRequest;
      return Promise.resolve(current);
    }),
  };
  return helper;
}

/** The push runtime the screens and the bridge read, over fakes and the given client. */
export function createFakePushRuntime(
  client: PushRegistrationClient,
  {
    permission = 'granted',
    ...options
  }: Parameters<typeof createFakePush>[0] & {
    permission?: PermissionState | ReturnType<typeof createFakePermission>;
  } = {},
) {
  const push = createFakePush(options);
  const helper = typeof permission === 'string' ? createFakePermission(permission) : permission;
  const runtime: PushRuntime = {
    push: push.service,
    permission: helper,
    registration: createPushRegistration({ client, push: push.service, permission: helper }),
  };
  return { runtime, push, permission: helper };
}
