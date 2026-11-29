import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { router } from 'expo-router';

import { renderWithApi } from '@/features/profile/test-utils';
import type { ReportReason, ReportTargetType } from '@/graphql/graphql';
import { languages } from '@/lib/i18n/languages';

import { reportNoteMaxLength } from './report-model';
import { ReportScreen } from './report-screen';
import { ReportContentDocument } from './safety-operations';

let mockParams: Record<string, string | undefined> = {};
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => mockParams,
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockParams = {};
});

const reportMock = (
  targetType: ReportTargetType,
  targetId: string,
  reason: ReportReason,
  options: { note?: string; alreadyReported?: boolean; error?: object } = {},
) => ({
  request: {
    query: ReportContentDocument,
    variables: {
      input: { targetType, targetId, reason, ...(options.note ? { note: options.note } : {}) },
    },
  },
  result: options.error ?? {
    data: {
      reportContent: {
        __typename: 'ReportPayload',
        reportId: 'r1',
        status: 'OPEN',
        alreadyReported: options.alreadyReported ?? false,
      },
    },
  },
});

const failure = (code: string, details: Record<string, unknown> = {}) => ({
  errors: [{ message: code, extensions: { code, ...details } }],
});

async function openReport(
  targetType: string | undefined,
  targetId: string | undefined,
  mocks: object[] = [],
) {
  mockParams = { targetType, targetId };
  return renderWithApi(<ReportScreen />, { mocks: mocks as never });
}

describe('report dialog: every target', () => {
  it.each<[ReportTargetType, string, string]>([
    ['USER', 'user-2', 'Tell us what is wrong with this profile.'],
    ['CHECKIN', 'c1', 'Tell us what is wrong with this check-in.'],
    ['COMMENT', 'm1', 'Tell us what is wrong with this comment.'],
    ['PHOTO', 'p1', 'Tell us what is wrong with this photo.'],
  ])('reports a %s by its id with the chosen reason', async (type, id, intro) => {
    const view = await openReport(type, id, [reportMock(type, id, 'HARASSMENT')]);
    expect(screen.getByTestId('screen-report')).toBeTruthy();
    expect(screen.getByTestId('report-intro').props.children).toContain(intro);
    await fireEvent.press(screen.getByTestId('report-reason-HARASSMENT'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    expect(await screen.findByTestId('report-sent')).toBeTruthy();
    expect(screen.getByText('Thanks for letting us know')).toBeTruthy();
  });
});

describe('report dialog: form', () => {
  it('offers the five reasons and keeps Send disabled until one is chosen', async () => {
    await openReport('USER', 'user-2');
    for (const reason of ['SPAM', 'INAPPROPRIATE', 'HARASSMENT', 'FAKE', 'OTHER']) {
      expect(screen.getByTestId(`report-reason-${reason}`)).toBeTruthy();
    }
    expect(screen.getByTestId('report-submit')).toBeDisabled();
    await fireEvent.press(screen.getByTestId('report-reason-SPAM'));
    expect(screen.getByTestId('report-reason-SPAM').props.accessibilityState.checked).toBe(true);
    expect(screen.getByTestId('report-submit')).toBeEnabled();
  });

  it('sends the trimmed note, limited to the 500 characters the schema allows', async () => {
    const view = await openReport('CHECKIN', 'c1', [
      reportMock('CHECKIN', 'c1', 'FAKE', { note: 'Never been there' }),
    ]);
    const field = screen.getByTestId('report-note');
    expect(field.props.maxLength).toBe(reportNoteMaxLength);
    expect(reportNoteMaxLength).toBe(500);
    await fireEvent.changeText(field, '  Never been there  ');
    await fireEvent.press(screen.getByTestId('report-reason-FAKE'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    expect(await screen.findByTestId('report-sent')).toBeTruthy();
  });

  it('holds the button busy while the report is on its way and sends it once', async () => {
    const view = await openReport('USER', 'user-2', [reportMock('USER', 'user-2', 'SPAM')]);
    await fireEvent.press(screen.getByTestId('report-reason-SPAM'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    expect(screen.getByTestId('report-submit').props.accessibilityState.busy).toBe(true);
    await view.release();
    expect(await screen.findByTestId('report-sent')).toBeTruthy();
  });

  it('closes from the Done button', async () => {
    const view = await openReport('USER', 'user-2', [reportMock('USER', 'user-2', 'SPAM')]);
    await fireEvent.press(screen.getByTestId('report-reason-SPAM'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Done' }));
    expect(router.back).toHaveBeenCalled();
  });
});

describe('report dialog: answers', () => {
  it('shows alreadyReported as a success with its own wording, not as an error', async () => {
    const view = await openReport('COMMENT', 'm1', [
      reportMock('COMMENT', 'm1', 'OTHER', { alreadyReported: true }),
    ]);
    await fireEvent.press(screen.getByTestId('report-reason-OTHER'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    expect(await screen.findByTestId('report-already')).toBeTruthy();
    expect(screen.getByText('You already reported this')).toBeTruthy();
    expect(screen.queryByTestId('report-error')).toBeNull();
    expect(screen.queryByTestId('report-sent')).toBeNull();
  });

  it('says reporting your own content is not possible (OwnContent)', async () => {
    const view = await openReport('CHECKIN', 'c1', [
      reportMock('CHECKIN', 'c1', 'SPAM', {
        error: failure('VALIDATION_FAILED', {
          fields: [{ field: 'targetId', rule: 'OwnContent' }],
        }),
      }),
    ]);
    await fireEvent.press(screen.getByTestId('report-reason-SPAM'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    const notice = await screen.findByTestId('report-error');
    expect(notice).toHaveTextContent(/You cannot report your own profile or content./);
  });

  it('says the target is no longer available on NOT_FOUND', async () => {
    const view = await openReport('USER', 'user-2', [
      reportMock('USER', 'user-2', 'SPAM', { error: failure('NOT_FOUND') }),
    ]);
    await fireEvent.press(screen.getByTestId('report-reason-SPAM'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    expect(await screen.findByTestId('report-gone')).toBeTruthy();
    expect(screen.getByText('No longer available')).toBeTruthy();
  });

  it('keeps the choice and note after a failure and sends again safely', async () => {
    const view = await openReport('PHOTO', 'p1', [
      reportMock('PHOTO', 'p1', 'INAPPROPRIATE', {
        note: 'Details',
        error: failure('RATE_LIMITED', { retryAfterSeconds: 30 }),
      }),
      reportMock('PHOTO', 'p1', 'INAPPROPRIATE', { note: 'Details' }),
    ]);
    await fireEvent.changeText(screen.getByTestId('report-note'), 'Details');
    await fireEvent.press(screen.getByTestId('report-reason-INAPPROPRIATE'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    expect(await screen.findByTestId('report-error')).toHaveTextContent(/30 seconds/);
    expect(screen.getByTestId('report-reason-INAPPROPRIATE').props.accessibilityState.checked).toBe(
      true,
    );
    expect(screen.getByTestId('report-note').props.value).toBe('Details');
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    expect(await screen.findByTestId('report-sent')).toBeTruthy();
  });

  it('shows a localized message for a network failure', async () => {
    const view = await openReport('USER', 'user-2', [
      reportMock('USER', 'user-2', 'SPAM', { error: failure('INTERNAL_ERROR') }),
    ]);
    await fireEvent.press(screen.getByTestId('report-reason-SPAM'));
    await fireEvent.press(screen.getByTestId('report-submit'));
    await view.release();
    await waitFor(() => expect(screen.getByTestId('report-error')).toBeTruthy());
    expect(screen.getByTestId('report-error')).toHaveTextContent(
      /Something went wrong on our side/,
    );
  });
});

describe('report dialog: bad links', () => {
  it.each([
    ['an unknown type', 'SOMETHING', 'x1'],
    ['a missing id', 'USER', undefined],
    ['the old CHECK_IN spelling', 'CHECK_IN', 'c1'],
  ])('shows "nothing to report" for %s and sends nothing', async (_name, type, id) => {
    await openReport(type, id);
    expect(screen.getByTestId('report-invalid')).toBeTruthy();
    expect(screen.queryByTestId('report-submit')).toBeNull();
  });
});

describe('report copy', () => {
  it('has the same keys in Turkish and English, with every reason and target', () => {
    for (const language of ['tr', 'en'] as const) {
      const report = (
        languages[language].translation as unknown as {
          safety: {
            report: { reasons: Record<string, string>; intro: Record<string, string> };
          };
        }
      ).safety.report;
      for (const reason of ['SPAM', 'INAPPROPRIATE', 'HARASSMENT', 'FAKE', 'OTHER']) {
        expect(report.reasons[reason]?.length).toBeGreaterThan(0);
      }
      for (const target of ['USER', 'CHECKIN', 'COMMENT', 'PHOTO']) {
        expect(report.intro[target]?.length).toBeGreaterThan(0);
      }
    }
  });
});
