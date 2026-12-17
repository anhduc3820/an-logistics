import { DISPATCH_VI } from './vi';

const ISSUE_LABELS: Readonly<Record<string, string>> = DISPATCH_VI.issueTypes;
const ACTION_LABELS: Readonly<Record<string, string>> = DISPATCH_VI.driverActions;

const ISSUE_PREFIX = 'Ngoại lệ tại điểm: ';
const ACTION_PATTERN =
  /\b(TRIP_SEEN|TRIP_ACCEPTED|TRIP_REJECTED|CHANGE_ACKNOWLEDGED|TRIP_STARTED|STOP_ARRIVED|STOP_WORK_STARTED|TASK_COMPLETED|TASK_ISSUE_REPORTED|TASK_FAILED|STOP_SKIPPED|STOPS_REORDERED|STOP_DEPARTED|TRIP_COMPLETED|INCIDENT_REPORTED|SOS_RAISED|SHIFT_ENDED)\b/g;

/**
 * Việt hoá mã thao tác và mã ngoại lệ thô trong tiêu đề việc cần xử lý (bao gồm cả các bản ghi cũ trong CSDL).
 */
export function formatWorkItemTitle(title: string | null | undefined): string {
  if (!title) {
    return '—';
  }
  let text = title;
  if (text.startsWith(ISSUE_PREFIX)) {
    const code = text.slice(ISSUE_PREFIX.length).trim();
    const label = ISSUE_LABELS[code];
    if (label) {
      text = `${ISSUE_PREFIX}${label}`;
    }
  }
  return text.replace(ACTION_PATTERN, (code) => `"${ACTION_LABELS[code] ?? code}"`);
}
