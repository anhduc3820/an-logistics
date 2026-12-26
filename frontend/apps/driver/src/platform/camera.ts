import { encodeStampedJpeg, type StampInfo } from '../media/photoCapture.js';
import { capacitorOf } from './detectPlatform.js';

/** Một phần của plugin Camera (`@capacitor/camera`) mà ứng dụng dùng. */
interface CameraPlugin {
  getPhoto(options: {
    source: 'CAMERA';
    resultType: 'dataUrl';
    quality: number;
    allowEditing: false;
    saveToGallery: false;
  }): Promise<{ dataUrl?: string }>;
}

/**
 * Chụp bằng camera native của vỏ iOS. Nguồn chỉ có `CAMERA`, không bao giờ `PHOTOS` hay `PROMPT`: tài xế không
 * được chọn ảnh có sẵn (DRV-05). Ảnh đi tiếp qua cùng bước thu nhỏ và đóng dấu như ảnh chụp trên web.
 */
export async function captureNativePhoto(
  stamp: () => StampInfo | Promise<StampInfo>,
): Promise<Blob> {
  const camera = capacitorOf()?.Plugins?.['Camera'] as CameraPlugin | undefined;
  if (!camera) {
    throw new Error('CAMERA_UNAVAILABLE');
  }
  const photo = await camera.getPhoto({
    source: 'CAMERA',
    resultType: 'dataUrl',
    quality: 90,
    allowEditing: false,
    saveToGallery: false,
  });
  if (!photo.dataUrl) {
    throw new Error('CAMERA_UNAVAILABLE');
  }
  const info = await stamp();
  const bitmap = await createImageBitmap(await (await fetch(photo.dataUrl)).blob());
  try {
    return await encodeStampedJpeg(bitmap, bitmap.width, bitmap.height, info);
  } finally {
    bitmap.close();
  }
}
