import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Pressable, Text } from 'react-native';

import { renderWithApi } from '@/features/profile/test-utils';

import type { FollowKind } from './follow-cache';
import { FollowStateFieldsFragment } from './follow-operations';
import { followOperationMock, followPayload, graphqlError, otherUserFixture } from './test-utils';
import { useFollowActions } from './use-follow-actions';

function Runner({ kind }: { kind: FollowKind }) {
  const { run, pending } = useFollowActions();
  return (
    <>
      <Text testID="pending">{pending ?? 'idle'}</Text>
      <Pressable testID="run" onPress={() => void run(kind, 'user-2')}>
        <Text>run</Text>
      </Pressable>
    </>
  );
}

/** Every follow operation, the field it answers under and a state only the server could know. */
const cases: [FollowKind, Parameters<typeof followOperationMock>[0], Record<string, unknown>][] = [
  ['follow', 'follow', { viewerRelationship: 'FOLLOWING', followersCount: 6 }],
  ['unfollow', 'unfollow', { viewerRelationship: 'NONE', followersCount: 4 }],
  ['cancelRequest', 'cancelFollowRequest', { viewerRelationship: 'NONE', isContentHidden: true }],
  ['accept', 'acceptFollowRequest', { followsViewer: true, hasRequestedViewer: false }],
  ['reject', 'rejectFollowRequest', { hasRequestedViewer: false }],
  ['removeFollower', 'removeFollower', { followsViewer: false, followingCount: 2 }],
];

describe('follow operations update the cache from the payload', () => {
  it.each(cases)(
    '%s writes the other user and the viewer exactly as answered',
    async (kind, operation, user) => {
      const view = await renderWithApi(<Runner kind={kind} />, {
        mocks: [
          followOperationMock(
            operation,
            'user-2',
            followPayload('user-2', user, { followersCount: 99, followingCount: 98 }),
          ),
        ] as never,
      });
      // The profile of the other user is already cached, as the screen that offers the action had it.
      view.client.cache.writeFragment({
        id: 'User:user-2',
        fragment: FollowStateFieldsFragment,
        data: otherUserFixture('user-2', {
          followersCount: 5,
          followingCount: 3,
          hasRequestedViewer: kind === 'accept' || kind === 'reject',
        }) as never,
      });
      await fireEvent.press(screen.getByTestId('run'));
      await waitFor(() => expect(screen.getByTestId('pending')).toHaveTextContent(kind));
      await view.release();
      await waitFor(() => expect(screen.getByTestId('pending')).toHaveTextContent('idle'));

      const cached = view.client.cache.extract() as Record<string, Record<string, unknown>>;
      expect(cached['User:user-2']).toMatchObject(user);
      expect(cached['User:user-1']).toMatchObject({ followersCount: 99, followingCount: 98 });
    },
  );

  it('is idempotent: running the same operation again leaves the same state', async () => {
    const mock = followOperationMock(
      'follow',
      'user-2',
      followPayload('user-2', { viewerRelationship: 'FOLLOWING' }),
    );
    const view = await renderWithApi(<Runner kind="follow" />, {
      mocks: [mock, mock] as never,
    });
    for (let round = 0; round < 2; round += 1) {
      await fireEvent.press(screen.getByTestId('run'));
      await view.release();
      await waitFor(() => expect(screen.getByTestId('pending')).toHaveTextContent('idle'));
    }
    const cached = view.client.cache.extract() as Record<string, Record<string, unknown>>;
    expect(cached['User:user-2']).toMatchObject({ viewerRelationship: 'FOLLOWING' });
  });

  it('leaves the cache alone when the operation fails', async () => {
    const view = await renderWithApi(<Runner kind="follow" />, {
      mocks: [followOperationMock('follow', 'user-2', graphqlError('NOT_FOUND'))] as never,
    });
    await fireEvent.press(screen.getByTestId('run'));
    await view.release();
    await waitFor(() => expect(screen.getByTestId('pending')).toHaveTextContent('idle'));
    const cached = view.client.cache.extract() as Record<string, unknown>;
    expect(cached['User:user-2']).toBeUndefined();
  });
});
