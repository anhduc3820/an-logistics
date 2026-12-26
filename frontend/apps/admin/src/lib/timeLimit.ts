/** Máy chủ treo mà mạng không đứt thì trình duyệt chờ vài phút; quá hạn ở đây thì bỏ cuộc và báo lỗi (tab 8). */
export const READ_LIMIT_MS = 30_000;
/** Dài hơn hạn dài nhất ở máy chủ (kho tệp 60 giây, chờ kết nối 5 giây) để không bỏ cuộc khi máy chủ còn đang lưu. */
export const WRITE_LIMIT_MS = 75_000;
/** Tải ảnh lên kho tệp, bằng ứng dụng tài xế. */
export const UPLOAD_LIMIT_MS = 120_000;

/** Tệp PDF được dựng và lưu ngay trong lời gọi GET nên tính như thao tác ghi. */
export function timeLimitOf(request: Request): number {
  return request.method === 'GET' && !new URL(request.url).pathname.endsWith('.pdf')
    ? READ_LIMIT_MS
    : WRITE_LIMIT_MS;
}

/** Lỗi do `AbortSignal.timeout`. */
export function isTimeout(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'TimeoutError';
}
