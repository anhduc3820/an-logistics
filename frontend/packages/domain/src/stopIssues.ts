import rules from './stop-issue-rules.json' with { type: 'json' };

/** Loại ngoại lệ tại điểm (Đ-12). Danh sách theo loại điểm nằm trong stop-issue-rules.json, máy chủ kiểm khớp. */
export type IssueType =
  'NOT_READY' | 'SHORT' | 'OVER' | 'WRONG_GOODS' | 'DAMAGED' | 'PARTIAL_REJECT';

export type FailureParty = 'CUSTOMER' | 'COMPANY' | 'OTHER';

export const ISSUE_TYPES = rules.issueTypes as Record<'PICKUP' | 'DELIVERY', readonly IssueType[]>;

export const FAILURE_PARTIES = rules.failureParties as readonly FailureParty[];
