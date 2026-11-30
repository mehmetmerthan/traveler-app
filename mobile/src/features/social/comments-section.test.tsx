import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { useState } from 'react';
import { Pressable } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { CheckInDocument } from '@/features/checkin/checkin-operations';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { CommentsSection, maxFocusPages } from './comments-section';
import {
  AddCommentDocument,
  CheckInSocialFieldsFragment,
  DeleteCommentDocument,
} from './social-operations';
import {
  commentFixture,
  commentRulesMock,
  commentsMock,
  graphqlError,
  personFixture,
  socialCheckIn,
  socialCounters,
} from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const onCheckInGone = jest.fn();

const addMock = (
  body: string,
  comment: ReturnType<typeof commentFixture>,
  commentCount: number,
  response: Record<string, unknown> = {},
) => ({
  request: { query: AddCommentDocument, variables: { input: { checkInId: 'c1', body } } },
  result: {
    data: {
      addComment: {
        __typename: 'AddCommentPayload',
        comment,
        checkIn: socialCounters('c1', { commentCount }),
      },
    },
  },
  ...response,
});

const deleteMock = (commentId: string, commentCount: number, response: object = {}) => ({
  request: { query: DeleteCommentDocument, variables: { input: { commentId } } },
  result: {
    data: {
      deleteComment: {
        __typename: 'DeleteCommentPayload',
        success: true,
        checkIn: socialCounters('c1', { commentCount }),
      },
    },
  },
  ...response,
});

async function open(mocks: object[], commentCount = 2) {
  const view = await renderWithApi(
    <CommentsSection checkInId="c1" commentCount={commentCount} onCheckInGone={onCheckInGone} />,
    { mocks: mocks as never },
  );
  // The check-in whose counters the answers update.
  view.client.writeQuery({
    query: CheckInDocument,
    variables: { id: 'c1' },
    data: { checkIn: socialCheckIn('c1', { commentCount }) } as never,
  });
  return view;
}

const counters = (client: Awaited<ReturnType<typeof open>>['client']) =>
  client.readFragment({ id: 'CheckIn:c1', fragment: CheckInSocialFieldsFragment });

const bodies = () =>
  screen.queryAllByTestId(/^comment-m\d+-body$/).map((node) => node.props.children as string);

const type = async (text: string) =>
  fireEvent.changeText(screen.getByTestId('comment-input'), text);

describe('comments: list', () => {
  it('shows a skeleton, then the comments oldest first, with the server counter in the title', async () => {
    const view = await open(
      [commentsMock([commentFixture('m1'), commentFixture('m2')]), commentRulesMock()],
      40,
    );
    expect(screen.getByTestId('comments-skeleton')).toBeTruthy();
    await view.release();
    await screen.findByTestId('comments-list');
    expect(bodies()).toEqual(['Comment m1', 'Comment m2']);
    // 40 comments exist on the server although two are listed: the count is never derived.
    expect(screen.getByText('Comments (40)')).toBeTruthy();
    expect(screen.queryByTestId('comments-skeleton')).toBeNull();
  });

  it('shows the username of each author and says it in the accessibility label (CMT-2)', async () => {
    const view = await open([
      commentsMock([
        commentFixture('m1', { author: personFixture('user-9', { username: 'grace' }) }),
      ]),
      commentRulesMock(),
    ]);
    await view.release();
    expect(await screen.findByTestId('comment-m1-username')).toHaveTextContent('@grace');
    expect(screen.getByTestId('comment-m1-when')).toBeTruthy();
    expect(screen.getByTestId('comment-m1-author').props.accessibilityLabel).toBe(
      'Grace Hopper user-9, @grace. Open profile',
    );
  });

  it('invites the first comment when there are none', async () => {
    const view = await open([commentsMock([]), commentRulesMock()], 0);
    await view.release();
    expect(await screen.findByTestId('comments-empty')).toBeTruthy();
    expect(screen.getByText('No comments yet')).toBeTruthy();
    expect(screen.getByText('Comments')).toBeTruthy();
  });

  it('opens the profile of an author, and the own profile tab for the own comment', async () => {
    const own = personFixture('user-1', { firstName: 'Ada', lastName: 'Lovelace' });
    const view = await open([
      commentsMock([commentFixture('m1'), commentFixture('m2', { author: own })]),
      commentRulesMock(),
    ]);
    await view.release();
    await fireEvent.press(await screen.findByTestId('comment-m1-author'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-9'));
    await fireEvent.press(screen.getByTestId('comment-m2-author'));
    expect(router.push).toHaveBeenLastCalledWith(routes.profile);
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await open([
      commentsMock([], null, { checkInId: 'c1' }, { result: graphqlError('INTERNAL_ERROR') }),
      commentsMock([commentFixture('m1')]),
      commentRulesMock(),
    ]);
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('comments-list')).toBeTruthy();
  });

  it('pages: "Show more comments" appends the next page in order, once', async () => {
    const view = await open([
      commentsMock([commentFixture('m1')], 'cursor-m1'),
      commentsMock([commentFixture('m2'), commentFixture('m3')], null, {
        checkInId: 'c1',
        after: 'cursor-m1',
      }),
      commentRulesMock(),
    ]);
    await view.release();
    await screen.findByTestId('comments-list');
    expect(bodies()).toEqual(['Comment m1']);

    await fireEvent.press(screen.getByTestId('comments-more'));
    await view.release();
    await waitFor(() => expect(bodies()).toEqual(['Comment m1', 'Comment m2', 'Comment m3']));
    expect(screen.queryByTestId('comments-more')).toBeNull();
  });

  it('keeps the loaded comments and offers a retry when the next page fails', async () => {
    const view = await open([
      commentsMock([commentFixture('m1')], 'cursor-m1'),
      commentsMock(
        [],
        null,
        { checkInId: 'c1', after: 'cursor-m1' },
        {
          result: graphqlError('INTERNAL_ERROR'),
        },
      ),
      commentsMock([commentFixture('m2')], null, { checkInId: 'c1', after: 'cursor-m1' }),
      commentRulesMock(),
    ]);
    await view.release();
    await screen.findByTestId('comments-list');
    await fireEvent.press(screen.getByTestId('comments-more'));
    await view.release();
    expect(await screen.findByTestId('comments-more-error')).toBeTruthy();
    expect(bodies()).toEqual(['Comment m1']);

    await fireEvent.press(within(screen.getByTestId('comments-more-error')).getByText('Try again'));
    await view.release();
    await waitFor(() => expect(bodies()).toEqual(['Comment m1', 'Comment m2']));
  });

  it('tells the screen when the check-in is gone', async () => {
    const view = await open([
      commentsMock([], null, { checkInId: 'c1' }, { result: graphqlError('NOT_FOUND') }),
      commentRulesMock(),
    ]);
    await view.release();
    await waitFor(() => expect(onCheckInGone).toHaveBeenCalled());
  });
});

describe('comments: composer', () => {
  const ready = async (extra: object[] = [], comments = [commentFixture('m1')]) => {
    const view = await open([commentsMock(comments), commentRulesMock(200), ...extra], 1);
    await view.release();
    await screen.findByTestId('comment-input');
    return view;
  };

  it('waits for the limit from the server and shows a live counter from it', async () => {
    const view = await open([commentsMock([]), commentRulesMock(120)], 0);
    expect(screen.getByTestId('comment-composer-skeleton')).toBeTruthy();
    await view.release();
    await screen.findByTestId('comment-input');
    expect(screen.getByText('0 / 120')).toBeTruthy();
    await type('Lovely view');
    expect(screen.getByText('11 / 120')).toBeTruthy();
    expect(screen.getByTestId('comment-input').props.maxLength).toBe(120);
  });

  it('cannot post an empty or blank comment', async () => {
    await ready();
    expect(screen.getByTestId('comment-send').props.accessibilityState.disabled).toBe(true);
    await type('    ');
    expect(screen.getByTestId('comment-send').props.accessibilityState.disabled).toBe(true);
    await type('  hi  ');
    expect(screen.getByTestId('comment-send').props.accessibilityState.disabled).toBe(false);
  });

  it('shows the comment as pending at once, then adds it at the end and updates the count', async () => {
    const view = await ready([
      addMock(
        'Great place',
        commentFixture('m2', { body: 'Great place', viewerCanDelete: true }),
        2,
      ),
    ]);
    await type('  Great place  ');
    await fireEvent.press(screen.getByTestId('comment-send'));

    // While the request is held: a dimmed pending row, a clear field, no second send.
    expect(screen.getByTestId('comment-pending')).toBeTruthy();
    expect(screen.getByText('Sending')).toBeTruthy();
    expect(screen.getByTestId('comment-input').props.value).toBe('');
    expect(view.gate.held()).toBe(true);

    await view.release();
    await waitFor(() => expect(screen.queryByTestId('comment-pending')).toBeNull());
    await waitFor(() => expect(bodies()).toEqual(['Comment m1', 'Great place']));
    expect(counters(view.client)?.commentCount).toBe(2);
  });

  it('sends one request however often the button is pressed while it is busy', async () => {
    const result = jest.fn(() => addMock('Once', commentFixture('m2'), 2).result);
    const view = await ready([addMock('Once', commentFixture('m2'), 2, { result })]);
    await type('Once');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    await waitFor(() => expect(screen.queryByTestId('comment-pending')).toBeNull());
    expect(result).toHaveBeenCalledTimes(1);
  });

  it('puts the text back with a reason when the same text was just posted (Duplicate)', async () => {
    const view = await ready([
      addMock('Again', commentFixture('m2'), 2, {
        result: graphqlError('VALIDATION_FAILED', {
          fields: [{ field: 'body', rule: 'Duplicate' }],
        }),
      }),
    ]);
    await type('Again');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    expect(
      await screen.findByText('You just posted this. Wait a moment before posting it again.'),
    ).toBeTruthy();
    expect(screen.getByTestId('comment-input').props.value).toBe('Again');
    expect(screen.queryByTestId('comment-pending')).toBeNull();
    expect(bodies()).toEqual(['Comment m1']);

    // Typing clears the reason.
    await type('Again!');
    expect(screen.queryByText(/You just posted this/)).toBeNull();
  });

  it.each([
    ['NotBlank', 'Write something before you post.'],
    ['Size', 'This comment is too long.'],
  ])('shows the server rule %s next to the field', async (rule, message) => {
    const view = await ready([
      addMock('x', commentFixture('m2'), 2, {
        result: graphqlError('VALIDATION_FAILED', { fields: [{ field: 'body', rule }] }),
      }),
    ]);
    await type('x');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    expect(await screen.findByText(message)).toBeTruthy();
  });

  it('says how long to wait when rate limited, and holds the button for that time', async () => {
    const view = await ready([
      addMock('Fast', commentFixture('m2'), 2, {
        result: graphqlError('RATE_LIMITED', { retryAfterSeconds: 42 }),
      }),
    ]);
    await type('Fast');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    expect(
      await screen.findByText('You are doing that too often. Try again in 42 seconds.'),
    ).toBeTruthy();
    expect(screen.getByText('Post in 42 s')).toBeTruthy();
    expect(screen.getByTestId('comment-send').props.accessibilityState.disabled).toBe(true);
    expect(screen.getByTestId('comment-input').props.value).toBe('Fast');
  });

  it('says so when the check-in disappeared, and asks the screen to check it', async () => {
    const view = await ready([
      addMock('Late', commentFixture('m2'), 2, { result: graphqlError('NOT_FOUND') }),
    ]);
    await type('Late');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    expect(await screen.findByTestId('comment-gone')).toBeTruthy();
    expect(screen.getByText('This check-in is no longer available')).toBeTruthy();
    expect(onCheckInGone).toHaveBeenCalled();
    expect(screen.getByTestId('comment-send').props.accessibilityState.disabled).toBe(true);
  });

  it('keeps the text and shows a notice for other failures, and sends again on retry', async () => {
    const view = await ready([
      addMock('Hello', commentFixture('m2'), 2, { result: graphqlError('INTERNAL_ERROR') }),
      addMock('Hello', commentFixture('m2', { body: 'Hello' }), 2),
    ]);
    await type('Hello');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    expect(await screen.findByTestId('comment-error')).toBeTruthy();
    expect(screen.getByTestId('comment-input').props.value).toBe('Hello');

    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    await waitFor(() => expect(bodies()).toEqual(['Comment m1', 'Hello']));
    expect(screen.queryByTestId('comment-error')).toBeNull();
  });

  it('does not show a new comment behind pages that are not loaded yet, and says where it went', async () => {
    const view = await open([
      commentsMock([commentFixture('m1')], 'cursor-m1'),
      commentRulesMock(),
      addMock('Behind', commentFixture('m9', { body: 'Behind' }), 5),
    ]);
    await view.release();
    await screen.findByTestId('comment-input');
    await type('Behind');
    await fireEvent.press(screen.getByTestId('comment-send'));
    await view.release();
    expect(
      await screen.findByText('Comment posted. Show the earlier comments to see it.'),
    ).toBeTruthy();
    expect(bodies()).toEqual(['Comment m1']);
    expect(counters(view.client)?.commentCount).toBe(5);
  });
});

describe('comments: deleting (CMT-5)', () => {
  const ready = async (extra: object[] = []) => {
    const view = await open(
      [
        commentsMock([
          commentFixture('m1', { viewerCanDelete: true }),
          commentFixture('m2', { viewerCanDelete: false }),
        ]),
        commentRulesMock(),
        ...extra,
      ],
      2,
    );
    await view.release();
    await screen.findByTestId('comments-list');
    return view;
  };

  it('offers delete only on the comments the server allows', async () => {
    await ready();
    expect(screen.getByTestId('comment-m1-delete')).toBeTruthy();
    expect(screen.queryByTestId('comment-m2-delete')).toBeNull();
  });

  it('asks first, and keeps the comment when the viewer cancels', async () => {
    const view = await ready([deleteMock('m1', 1)]);
    await fireEvent.press(screen.getByTestId('comment-m1-delete'));
    const dialog = await screen.findByTestId('comment-delete-dialog');
    expect(within(dialog).getByText('Delete this comment?')).toBeTruthy();
    await fireEvent.press(within(dialog).getByRole('button', { name: 'Keep it' }));
    expect(view.gate.held()).toBe(false);
    expect(bodies()).toEqual(['Comment m1', 'Comment m2']);
  });

  it('deletes: the comment leaves the list and the counter comes from the answer', async () => {
    const view = await ready([deleteMock('m1', 1)]);
    await fireEvent.press(screen.getByTestId('comment-m1-delete'));
    await fireEvent.press(
      within(await screen.findByTestId('comment-delete-dialog')).getByRole('button', {
        name: 'Delete',
      }),
    );
    await view.release();
    await waitFor(() => expect(bodies()).toEqual(['Comment m2']));
    expect(counters(view.client)?.commentCount).toBe(1);
    expect(await screen.findByText('Comment deleted')).toBeTruthy();
    expect(screen.queryByTestId('comment-delete-dialog')).toBeNull();
  });

  it('keeps the comment and says why when the server refuses, then deletes on retry', async () => {
    const view = await ready([
      deleteMock('m1', 1, { result: graphqlError('FORBIDDEN') }),
      deleteMock('m1', 1),
    ]);
    await fireEvent.press(screen.getByTestId('comment-m1-delete'));
    await fireEvent.press(
      within(await screen.findByTestId('comment-delete-dialog')).getByRole('button', {
        name: 'Delete',
      }),
    );
    await view.release();
    expect(await screen.findByTestId('comment-delete-error')).toBeTruthy();
    expect(screen.getByText('You are not allowed to do that.')).toBeTruthy();
    expect(bodies()).toEqual(['Comment m1', 'Comment m2']);

    await fireEvent.press(
      within(screen.getByTestId('comment-delete-dialog')).getByRole('button', { name: 'Delete' }),
    );
    await view.release();
    await waitFor(() => expect(bodies()).toEqual(['Comment m2']));
  });
});

describe('comments: report entry', () => {
  it('offers Report on comments by other people only and opens the report for that comment', async () => {
    const view = await open(
      [
        commentsMock([
          commentFixture('m1'),
          commentFixture('m2', { author: personFixture('user-1', { viewerRelationship: 'SELF' }) }),
        ]),
        commentRulesMock(),
      ],
      2,
    );
    await view.release();
    await screen.findByTestId('comments-list');
    expect(screen.queryByTestId('comment-m2-report')).toBeNull();
    await fireEvent.press(screen.getByTestId('comment-m1-report'));
    expect(router.push).toHaveBeenLastCalledWith(routes.report('COMMENT', 'm1'));
    expect(screen.getByTestId('comment-m1-report').props.accessibilityLabel).toMatch(
      /^Report the comment by Grace/,
    );
  });
});

/** Lets timers and promises that are already due run (the mock link answers on a timer). */
const tick = () => act(async () => new Promise<void>((resolve) => setTimeout(resolve, 0)));

describe('comments section: a comment brought into view', () => {
  const second = { checkInId: 'c1', after: 'cursor-m1' };

  it('loads later pages until the comment is found, marks it and reveals it once', async () => {
    const onReveal = jest.fn();
    const view = await renderWithApi(
      <CommentsSection
        checkInId="c1"
        commentCount={3}
        onCheckInGone={onCheckInGone}
        focusCommentId="m3"
        onRevealComment={onReveal}
      />,
      {
        mocks: [
          commentsMock([commentFixture('m1')], 'cursor-m1'),
          commentsMock([commentFixture('m2'), commentFixture('m3')], null, second),
          commentRulesMock(),
        ] as never,
      },
    );
    await view.release();
    await waitFor(async () => {
      if (view.gate.held()) await view.release();
      expect(bodies()).toEqual(['Comment m1', 'Comment m2', 'Comment m3']);
    });
    await waitFor(() => expect(onReveal).toHaveBeenCalledTimes(1));
    expect(onReveal.mock.calls[0][0]).toBeTruthy();
  });

  it('stops looking when the comment does not exist', async () => {
    const onReveal = jest.fn();
    const view = await renderWithApi(
      <CommentsSection
        checkInId="c1"
        commentCount={2}
        onCheckInGone={onCheckInGone}
        focusCommentId="gone"
        onRevealComment={onReveal}
      />,
      {
        mocks: [
          commentsMock([commentFixture('m1')], 'cursor-m1'),
          commentsMock([commentFixture('m2')], null, second),
          commentRulesMock(),
        ] as never,
      },
    );
    await view.release();
    await waitFor(async () => {
      if (view.gate.held()) await view.release();
      expect(bodies()).toEqual(['Comment m1', 'Comment m2']);
    });
    expect(onReveal).not.toHaveBeenCalled();
  });

  it('gives up after the page cap: a missing comment never loads the whole conversation', async () => {
    const pages = 13;
    const mocks = Array.from({ length: pages }, (_unused, index) =>
      commentsMock(
        [commentFixture(`m${index + 1}`)],
        index < pages - 1 ? `cursor-${index + 1}` : null,
        index === 0 ? { checkInId: 'c1' } : { checkInId: 'c1', after: `cursor-${index}` },
      ),
    );
    const view = await renderWithApi(
      <CommentsSection
        checkInId="c1"
        commentCount={pages}
        onCheckInGone={onCheckInGone}
        focusCommentId="never"
      />,
      { mocks: [...mocks, commentRulesMock()] as never },
    );
    await view.release();
    // The first page plus `maxFocusPages` more; then it stops although more pages exist.
    // Answer each page as it is asked for. No clock is involved, so a slow machine cannot fail it.
    for (let round = 0; round < 40; round += 1) {
      await tick();
      if (view.gate.held()) await view.release();
      await tick();
    }
    expect(view.gate.held()).toBe(false);
    expect(bodies()).toHaveLength(maxFocusPages + 1);
    expect(screen.getByTestId('comments-more')).toBeTruthy();
  });

  it('starts the search again when another comment is asked for on the same screen', async () => {
    const onReveal = jest.fn();
    function Harness() {
      const [id, setId] = useState('m2');
      return (
        <>
          <CommentsSection
            checkInId="c1"
            commentCount={3}
            onCheckInGone={onCheckInGone}
            focusCommentId={id}
            onRevealComment={onReveal}
          />
          <Pressable
            testID="ask-m3"
            accessibilityRole="button"
            accessibilityLabel="Ask for m3"
            onPress={() => setId('m3')}
          />
        </>
      );
    }
    const view = await renderWithApi(<Harness />, {
      mocks: [
        commentsMock([commentFixture('m1'), commentFixture('m2'), commentFixture('m3')]),
        commentRulesMock(),
      ] as never,
    });
    await view.release();
    await waitFor(() => expect(onReveal).toHaveBeenCalledTimes(1));
    await fireEvent.press(screen.getByTestId('ask-m3'));
    await waitFor(() => expect(onReveal).toHaveBeenCalledTimes(2));
  });
});
