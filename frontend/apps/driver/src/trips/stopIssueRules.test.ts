import { FAILURE_PARTIES, ISSUE_TYPES } from '@tms/domain';
import { describe, expect, it } from 'vitest';
import { vi as text } from '../vi.js';

/** TC-117-U2: danh sách đọc từ file chung; thêm bớt ở file mà không sửa nhãn thì hỏng ở đây. */
describe('quy tắc ngoại lệ dùng chung với máy chủ (DRV-06, Đ-12)', () => {
  it('mỗi loại ngoại lệ có đúng một nhãn', () => {
    const types = new Set([...ISSUE_TYPES.PICKUP, ...ISSUE_TYPES.DELIVERY]);
    expect([...types].sort()).toEqual(Object.keys(text.exception.types).sort());
  });

  it('mỗi bên chịu trách nhiệm có đúng một nhãn', () => {
    expect([...FAILURE_PARTIES].sort()).toEqual(Object.keys(text.exception.parties).sort());
  });
});
