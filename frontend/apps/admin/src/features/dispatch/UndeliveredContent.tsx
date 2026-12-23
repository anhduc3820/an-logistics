import type { components } from '@tms/api-client';
import { DISPATCH_VI } from './vi';

const VI = DISPATCH_VI.undelivered;
const ISSUE_LABELS: Readonly<Record<string, string>> = DISPATCH_VI.issueTypes;

type Photo = components['schemas']['UndeliveredPhoto'];

export const photoName = (photo: Photo): string =>
  `${photo.kind ? VI.photoKinds[photo.kind] : ''} ${(photo.key ?? '').split('/').at(-1) ?? ''}`.trim();

/** Tên ảnh theo chỗ của nó; kho ảnh lỗi thì chưa biết ảnh có ở đó không, không được báo là thiếu. */
export const photoGroups = (photos: readonly Photo[]) => ({
  uploaded: photos.filter((p) => p.uploaded).map(photoName),
  missing: photos.filter((p) => p.checked && !p.uploaded).map(photoName),
  unchecked: photos.filter((p) => !p.checked).map(photoName),
});

interface IssueItem {
  readonly actualQty?: unknown;
  readonly expectedQty?: unknown;
}

const quantity = (value: unknown): string =>
  typeof value === 'number' || typeof value === 'string' ? String(value) : '?';

const isItem = (value: unknown): value is IssueItem => typeof value === 'object' && value !== null;

/** Loại ngoại lệ, mã lý do và số lượng tài xế đã báo; chỉ đọc. */
export function UndeliveredIssue({ payload }: { readonly payload: Record<string, unknown> }) {
  const { issueType, reasonCode, items } = payload;
  const type = typeof issueType === 'string' ? (ISSUE_LABELS[issueType] ?? issueType) : '—';
  const quantities = (Array.isArray(items) ? items : [])
    .filter(isItem)
    .map((item) => `${quantity(item.actualQty)} / ${quantity(item.expectedQty)}`);
  return (
    <span>
      {VI.issue}: {type}
      {typeof reasonCode === 'string' ? ` (${reasonCode})` : ''}
      {quantities.length > 0 ? `. ${VI.quantity}: ${quantities.join('; ')}` : ''}
    </span>
  );
}
