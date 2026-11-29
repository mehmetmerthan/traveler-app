import { screen } from '@testing-library/react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { renderWithApi } from '@/features/profile/test-utils';

import { CheckInDetailScreen } from './check-in-detail-screen';
import { CheckInDocument } from './checkin-operations';
import * as reveal from './reveal-comment';
import { checkInFixture } from './test-utils';

let mockParams: Record<string, string> = {};
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => mockParams,
}));

// The conversation is replaced by a stub that shows what the screen hands to it.
type Props = { focusCommentId?: string; onRevealComment?: (row: object) => void };
let mockSectionProps: Props = {};
jest.mock('@/features/social/comments-section', () => ({
  CommentsSection: (props: Props) => {
    mockSectionProps = props;
    return null;
  },
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockParams = {};
  mockSectionProps = {};
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const open = async () => {
  const view = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
    mocks: [
      {
        request: { query: CheckInDocument, variables: { id: 'c1' } },
        result: { data: { checkIn: checkInFixture('c1') } },
      },
    ] as never,
  });
  await view.release();
  await screen.findByTestId('check-in-card');
};

describe('check-in detail: a comment from a notification', () => {
  it('hands the commentId of the link to the conversation', async () => {
    mockParams = { commentId: 'm7' };
    await open();
    expect(mockSectionProps.focusCommentId).toBe('m7');
  });

  it('asks for no comment when the link has none', async () => {
    await open();
    expect(mockSectionProps.focusCommentId).toBeUndefined();
  });

  it('scrolls the row the conversation reveals into view, through the scroll view', async () => {
    const spy = jest.spyOn(reveal, 'scrollToRow').mockImplementation(() => undefined);
    mockParams = { commentId: 'm7' };
    await open();
    const row = { name: 'row' };
    mockSectionProps.onRevealComment?.(row);
    expect(spy).toHaveBeenCalledTimes(1);
    const [, revealedRow, margin, animated] = spy.mock.calls[0];
    expect(revealedRow).toBe(row);
    expect(margin).toBeGreaterThan(0);
    expect(typeof animated).toBe('boolean');
    spy.mockRestore();
  });
});
