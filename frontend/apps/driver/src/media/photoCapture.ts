import { v7 as uuidv7 } from 'uuid';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type LocalBlob } from '../db/driverDb.js';

/** Cạnh dài nhất của ảnh sau khi thu nhỏ, chất lượng JPEG và trần kích thước (tab 5 § Ảnh và chữ ký). */
export const MAX_EDGE_PX = 1600;
export const JPEG_QUALITY = 0.75;
export const MAX_UPLOAD_BYTES = 2 * 1024 * 1024;

export function scaleToMaxEdge(
  width: number,
  height: number,
  maxEdge: number = MAX_EDGE_PX,
): { width: number; height: number } {
  const longest = Math.max(width, height);
  if (longest <= maxEdge) {
    return { width, height };
  }
  const ratio = maxEdge / longest;
  return { width: Math.round(width * ratio), height: Math.round(height * ratio) };
}

/** Khoá S3 định sẵn trên máy: proofs/{company}/{yyyy}/{mm}/{proofId}.{jpg|png}, tháng theo UTC. */
export function buildProofKey(
  companyId: string,
  at: Date,
  proofId: string,
  ext: 'jpg' | 'png',
): string {
  const year = String(at.getUTCFullYear());
  const month = String(at.getUTCMonth() + 1).padStart(2, '0');
  return `proofs/${companyId}/${year}/${month}/${proofId}.${ext}`;
}

export interface StampInfo {
  at: Date;
  location: DriverEventLocationInput | null;
  tripCode: string;
}

/** Dòng chữ in ở góc dưới ảnh: giờ chụp, toạ độ, mã chuyến. */
export function stampText({ at, location, tripCode }: StampInfo): string {
  const two = (n: number) => String(n).padStart(2, '0');
  // Giờ Việt Nam (UTC+7, không có giờ mùa hè)
  const vn = new Date(at.getTime() + 7 * 3_600_000);
  const time = `${two(vn.getUTCDate())}/${two(vn.getUTCMonth() + 1)}/${String(vn.getUTCFullYear())} ${two(vn.getUTCHours())}:${two(vn.getUTCMinutes())}`;
  const where = location ? `${location.lat.toFixed(5)}, ${location.lon.toFixed(5)}` : '—';
  return `${time} · ${where} · ${tripCode}`;
}

export async function sha256Hex(blob: Blob): Promise<string> {
  return sha256OfBytes(await blob.arrayBuffer());
}

export async function sha256OfBytes(data: ArrayBuffer): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, '0')).join('');
}

export interface ProofBlobInput {
  data: Blob;
  mimeType: 'image/jpeg' | 'image/png';
  eventId: string;
  companyId: string;
  captureFallback?: boolean;
  now?: Date;
  proofId?: string;
}

/** Dựng bản ghi `blobs`: khoá S3 định sẵn và SHA-256, trạng thái chờ tải. */
export async function buildLocalBlob(input: ProofBlobInput): Promise<LocalBlob> {
  const now = input.now ?? new Date();
  const proofId = input.proofId ?? uuidv7();
  const ext = input.mimeType === 'image/png' ? 'png' : 'jpg';
  return {
    blobId: proofId,
    eventId: input.eventId,
    mimeType: input.mimeType,
    data: input.data,
    status: 'PENDING',
    s3Key: buildProofKey(input.companyId, now, proofId, ext),
    sha256: await sha256Hex(input.data),
    captureFallback: input.captureFallback ?? false,
    createdAt: now.getTime(),
  };
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality?: number): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => {
        if (blob) {
          resolve(blob);
        } else {
          reject(new Error('CANVAS_ENCODE_FAILED'));
        }
      },
      type,
      quality,
    );
  });
}

function drawStamp(ctx: CanvasRenderingContext2D, width: number, height: number, text: string) {
  const size = Math.max(14, Math.round(width / 45));
  ctx.font = `${String(size)}px sans-serif`;
  ctx.textBaseline = 'bottom';
  ctx.fillStyle = 'rgba(0,0,0,0.55)';
  ctx.fillRect(0, height - size * 1.8, width, size * 1.8);
  ctx.fillStyle = '#fff';
  ctx.fillText(text, size * 0.5, height - size * 0.4);
}

/**
 * Thu nhỏ và nén một khung hình/ảnh thành JPEG có đóng dấu. Canvas được thu về 0×0 ngay sau khi xong
 * để chụp liên tiếp 20 ảnh không giữ bộ nhớ (tab 5 § Thử trên thiết bị).
 */
export async function encodeStampedJpeg(
  source: CanvasImageSource,
  sourceWidth: number,
  sourceHeight: number,
  stamp: StampInfo,
): Promise<Blob> {
  const { width, height } = scaleToMaxEdge(sourceWidth, sourceHeight);
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  try {
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      throw new Error('CANVAS_UNAVAILABLE');
    }
    ctx.drawImage(source, 0, 0, width, height);
    drawStamp(ctx, width, height, stampText(stamp));
    return await canvasToBlob(canvas, 'image/jpeg', JPEG_QUALITY);
  } finally {
    canvas.width = 0;
    canvas.height = 0;
  }
}

/** Mở camera sau; không có chọn ảnh từ thư viện. Ném lỗi khi trình duyệt không cho dùng camera. */
export async function openRearCamera(): Promise<MediaStream> {
  try {
    return await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
  } catch {
    // Bị từ chối quyền, không có camera hoặc trang không an toàn (mediaDevices không có)
    throw new Error('CAMERA_UNAVAILABLE');
  }
}

export function stopStream(stream: MediaStream): void {
  stream.getTracks().forEach((track) => {
    track.stop();
  });
}

/** Giữ lại khung hình đang hiện ngay lúc gọi, để cảnh trên ảnh đúng lúc tài xế bấm chụp. */
function freezeFrame(video: HTMLVideoElement): HTMLCanvasElement {
  if (video.videoWidth === 0 || video.videoHeight === 0) {
    throw new Error('CAMERA_NOT_READY');
  }
  const { width, height } = scaleToMaxEdge(video.videoWidth, video.videoHeight);
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('CANVAS_UNAVAILABLE');
  }
  ctx.drawImage(video, 0, 0, width, height);
  return canvas;
}

/** Chụp một khung hình từ video đang phát: lấy hình trước, đợi giờ và toạ độ để đóng dấu sau. */
export async function captureFromVideo(
  video: HTMLVideoElement,
  stamp: () => StampInfo | Promise<StampInfo>,
): Promise<Blob> {
  const frame = freezeFrame(video);
  try {
    return await encodeStampedJpeg(frame, frame.width, frame.height, await stamp());
  } finally {
    frame.width = 0;
    frame.height = 0;
  }
}

/** Dự phòng khi không có camera: ảnh từ `<input capture>` cũng được thu nhỏ và đóng dấu như ảnh chụp. */
export async function processFallbackFile(file: File, stamp: StampInfo): Promise<Blob> {
  const bitmap = await createImageBitmap(file);
  try {
    return await encodeStampedJpeg(bitmap, bitmap.width, bitmap.height, stamp);
  } finally {
    bitmap.close();
  }
}
