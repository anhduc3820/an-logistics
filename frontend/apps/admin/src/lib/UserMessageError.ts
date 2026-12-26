/** Lỗi do ứng dụng tự ném, `message` là câu tiếng Việt hiện thẳng cho người dùng. */
export class UserMessageError extends Error {
  override readonly name = 'UserMessageError';
}
