import type { ReportReason, ReportTargetType } from '@/graphql/graphql';

/** The kinds of thing that can be reported, as the schema names them (`ReportTargetType`). */
export const reportTargetTypes: readonly ReportTargetType[] = [
  'USER',
  'CHECKIN',
  'COMMENT',
  'PHOTO',
];

/** The reasons, in the order they are offered (`ReportReason`, BR-20.1). */
export const reportReasons: readonly ReportReason[] = [
  'SPAM',
  'INAPPROPRIATE',
  'HARASSMENT',
  'FAKE',
  'OTHER',
];

/** UX mirror of `ReportContentInput.note`: at most 500 characters after trimming (schema doc). */
export const reportNoteMaxLength = 500;

export type ReportTarget = { type: ReportTargetType; id: string };

/**
 * Reads the route parameters of `/report`. A missing or unknown target gives `null`, and the
 * screen says the report is not possible instead of sending a request that cannot work.
 */
export function parseReportTarget(
  targetType: string | string[] | undefined,
  targetId: string | string[] | undefined,
): ReportTarget | null {
  const type = Array.isArray(targetType) ? targetType[0] : targetType;
  const id = Array.isArray(targetId) ? targetId[0] : targetId;
  if (!id || !reportTargetTypes.includes(type as ReportTargetType)) return null;
  return { type: type as ReportTargetType, id };
}

/** Where a localized copy of a rule violation lives, from the server's field and rule. */
export function isOwnContentError(details: Readonly<Record<string, unknown>>): boolean {
  if (!Array.isArray(details.fields)) return false;
  return (details.fields as unknown[]).some((entry) => {
    if (!entry || typeof entry !== 'object') return false;
    const { field, rule } = entry as { field?: unknown; rule?: unknown };
    return field === 'targetId' && rule === 'OwnContent';
  });
}
