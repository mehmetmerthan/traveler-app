import { useQuery } from '@apollo/client/react';
import { fireEvent, screen, waitFor } from '@testing-library/react-native';

import { CheckInDocument } from '@/features/checkin/checkin-operations';
import { renderWithApi } from '@/features/profile/test-utils';
import { lightHaptic } from '@/lib/haptics';

import { LikeButton } from './like-button';
import { graphqlError, likeMock, socialCheckIn, unlikeMock } from './test-utils';

jest.mock('@/lib/haptics', () => ({
  successHaptic: jest.fn(() => Promise.resolve()),
  lightHaptic: jest.fn(() => Promise.resolve()),
}));

beforeEach(() => jest.clearAllMocks());

const checkInMock = (overrides: Record<string, unknown> = {}) => ({
  request: { query: CheckInDocument, variables: { id: 'c1' } },
  result: { data: { checkIn: socialCheckIn('c1', overrides) } },
});

/** A like control fed by the cache, the way the feed and the detail feed it. */
function Harness() {
  const { data } = useQuery(CheckInDocument, { variables: { id: 'c1' } });
  return data ? <LikeButton checkIn={data.checkIn} testID="like" /> : null;
}

async function open(mocks: object[], overrides: Record<string, unknown> = {}) {
  const view = await renderWithApi(<Harness />, {
    mocks: [checkInMock(overrides), ...mocks] as never,
  });
  await view.release();
  await screen.findByTestId('like');
  return view;
}

const shown = () => ({
  label: screen.getByTestId('like').props.accessibilityLabel as string,
  count: screen.queryByTestId('like-count')?.props.children as string | undefined,
});

/** The cache tells the screen asynchronously, so a state is awaited, never read at once. */
const expectShown = (expected: ReturnType<typeof shown>) =>
  waitFor(() => expect(shown()).toEqual(expected));

describe('like control: optimistic toggle', () => {
  it('shows the server state first: outline heart, its label and the count', async () => {
    await open([]);
    await expectShown({ label: 'Like', count: '3' });
    expect(screen.getByTestId('like').props.accessibilityValue.text).toBe('3 likes');
    expect(screen.getByTestId('like').props.accessibilityState.selected).toBe(false);
  });

  it('draws no number for a check-in nobody has liked', async () => {
    await open([], { likeCount: 0 });
    expect(screen.queryByTestId('like-count')).toBeNull();
  });

  it('changes the state and the count at once, before the server answers, with a haptic', async () => {
    const view = await open([likeMock({ likeCount: 4 })]);
    await fireEvent.press(screen.getByTestId('like'));

    await expectShown({ label: 'Unlike', count: '4' });
    expect(screen.getByTestId('like').props.accessibilityState.selected).toBe(true);
    expect(lightHaptic).toHaveBeenCalledTimes(1);
    expect(view.gate.held()).toBe(true);

    await view.release();
    await expectShown({ label: 'Unlike', count: '4' });
  });

  it('takes the idempotent server answer as the truth, also when it differs from the guess', async () => {
    const view = await open([likeMock({ likeCount: 9 })]);
    await fireEvent.press(screen.getByTestId('like'));
    await expectShown({ label: 'Unlike', count: '4' });
    await view.release();
    await expectShown({ label: 'Unlike', count: '9' });
  });

  it('unlikes with no haptic and counts down', async () => {
    const view = await open([unlikeMock({ likeCount: 11 })], {
      viewerHasLiked: true,
      likeCount: 12,
    });
    await expectShown({ label: 'Unlike', count: '12' });
    await fireEvent.press(screen.getByTestId('like'));
    await expectShown({ label: 'Like', count: '11' });
    expect(lightHaptic).not.toHaveBeenCalled();
    await view.release();
    await expectShown({ label: 'Like', count: '11' });
  });
});

describe('like control: rollback', () => {
  it('puts the old state back and says why when the server refuses', async () => {
    const view = await open([likeMock({ likeCount: 4 }, { result: graphqlError('NOT_FOUND') })]);
    await fireEvent.press(screen.getByTestId('like'));
    await expectShown({ label: 'Unlike', count: '4' });

    await view.release();
    await expectShown({ label: 'Like', count: '3' });
    expect(await screen.findByText(/could not find what you were looking for/i)).toBeTruthy();
  });

  it('rolls back to the last confirmed state when a later request in a burst fails', async () => {
    const view = await open([
      likeMock({ likeCount: 4 }),
      unlikeMock({ likeCount: 3 }, { result: graphqlError('INTERNAL_ERROR') }),
    ]);
    await fireEvent.press(screen.getByTestId('like'));
    await fireEvent.press(screen.getByTestId('like'));
    await expectShown({ label: 'Like', count: '3' });

    await view.release(); // the like is confirmed, the unlike is sent
    await view.release(); // the unlike fails
    // The server holds the like and refused the unlike: the confirmed state returns.
    await expectShown({ label: 'Unlike', count: '4' });
    expect(await screen.findByText(/went wrong on our side/i)).toBeTruthy();
  });

  it('works again after a failure', async () => {
    const view = await open([
      likeMock({ likeCount: 4 }, { result: graphqlError('INTERNAL_ERROR') }),
      likeMock({ likeCount: 4 }),
    ]);
    await fireEvent.press(screen.getByTestId('like'));
    await view.release();
    await expectShown({ label: 'Like', count: '3' });
    await fireEvent.press(screen.getByTestId('like'));
    await view.release();
    await expectShown({ label: 'Unlike', count: '4' });
  });
});

describe('like control: racing taps', () => {
  it('ends in the state of the last tap: like then unlike sends both, in order', async () => {
    const likeResult = jest.fn(() => likeMock({ likeCount: 4 }).result);
    const unlikeResult = jest.fn(() => unlikeMock({ likeCount: 3 }).result);
    const view = await open([
      likeMock({ likeCount: 4 }, { result: likeResult }),
      unlikeMock({ likeCount: 3 }, { result: unlikeResult }),
    ]);

    await fireEvent.press(screen.getByTestId('like'));
    await fireEvent.press(screen.getByTestId('like'));
    await expectShown({ label: 'Like', count: '3' });

    await view.release();
    // While the second request is on its way the screen already shows the last tap.
    await expectShown({ label: 'Like', count: '3' });
    expect(unlikeResult).not.toHaveBeenCalled();
    await view.release();
    await waitFor(() => expect(likeResult).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(unlikeResult).toHaveBeenCalledTimes(1));
    await expectShown({ label: 'Like', count: '3' });
    expect(view.gate.held()).toBe(false);
  });

  it('three taps are one request: like, unlike, like ends liked without a second call', async () => {
    const likeResult = jest.fn(() => likeMock({ likeCount: 4 }).result);
    const unlikeResult = jest.fn(() => unlikeMock({ likeCount: 3 }).result);
    const view = await open([
      likeMock({ likeCount: 4 }, { result: likeResult }),
      unlikeMock({ likeCount: 3 }, { result: unlikeResult }),
    ]);

    await fireEvent.press(screen.getByTestId('like'));
    await fireEvent.press(screen.getByTestId('like'));
    await fireEvent.press(screen.getByTestId('like'));
    await expectShown({ label: 'Unlike', count: '4' });

    await view.release();
    await expectShown({ label: 'Unlike', count: '4' });
    expect(view.gate.held()).toBe(false);
    await waitFor(() => expect(likeResult).toHaveBeenCalledTimes(1));
    expect(unlikeResult).not.toHaveBeenCalled();
  });

  it('a double tap ends in the server state even when the answers carry other likes', async () => {
    const view = await open([likeMock({ likeCount: 10 }), unlikeMock({ likeCount: 9 })]);
    await fireEvent.press(screen.getByTestId('like'));
    await fireEvent.press(screen.getByTestId('like'));
    await view.release();
    await view.release();
    await expectShown({ label: 'Like', count: '9' });
  });
});
