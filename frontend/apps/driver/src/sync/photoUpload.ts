import { putToPresignedUrl, requestDriverUpload, S3UploadError } from '../api/driverApi.js';
import { type LocalBlob, type PhotoLossReason } from '../db/driverDb.js';
import { sha256OfBytes } from '../media/photoCapture.js';
import { classifySyncError } from './syncRetry.js';

/** Ảnh bị từ chối hoặc hỏng: không giữ các sự kiện sau để chờ nó. Mọi lỗi khác là tạm thời. */
export class PhotoLostError extends Error {
  readonly reason: PhotoLossReason;

  constructor(reason: PhotoLossReason) {
    super(reason);
    this.reason = reason;
    this.name = 'PhotoLostError';
  }
}

/** Dữ liệu khác lúc chụp thì S3 từ chối mãi vì sai mã SHA-256 đã ký, nên phải biết trước khi tải. */
async function assertIntact(data: Blob, sha256: string): Promise<void> {
  let content: ArrayBuffer;
  try {
    // Trình duyệt có thể mất tệp phía sau Blob trong IndexedDB; chỉ khi đọc mới biết
    content = await data.arrayBuffer();
  } catch {
    throw new PhotoLostError('PHOTO_UNREADABLE');
  }
  if (content.byteLength === 0 || (await sha256OfBytes(content)) !== sha256) {
    throw new PhotoLostError('PHOTO_UNREADABLE');
  }
}

/** Xin URL ký sẵn rồi PUT ảnh lên S3 đúng khoá đã định (tab 5 § Ảnh và chữ ký). */
export async function uploadBlobToS3(blob: LocalBlob): Promise<string> {
  const { s3Key, sha256, mimeType, data } = blob;
  if (!s3Key || !sha256 || (mimeType !== 'image/jpeg' && mimeType !== 'image/png')) {
    throw new PhotoLostError('PHOTO_UNREADABLE');
  }
  await assertIntact(data, sha256);

  const upload = async (): Promise<string> => {
    let presigned;
    try {
      presigned = await requestDriverUpload({
        key: s3Key,
        contentType: mimeType,
        contentLength: data.size,
        sha256,
      });
    } catch (err) {
      throw classifySyncError(err) === 'REFUSED' ? new PhotoLostError('PHOTO_REFUSED') : err;
    }
    await putToPresignedUrl(presigned, data);
    return presigned.key;
  };
  const isForbidden = (err: unknown) => err instanceof S3UploadError && err.status === 403;

  try {
    return await upload();
  } catch (err) {
    if (!isForbidden(err)) {
      throw err;
    }
  }
  // 403 lần đầu có thể do địa chỉ hết hạn: thử một địa chỉ mới
  try {
    return await upload();
  } catch (err) {
    throw isForbidden(err) ? new PhotoLostError('PHOTO_FORBIDDEN') : err;
  }
}
