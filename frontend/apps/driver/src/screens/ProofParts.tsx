import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type LocalBlob, type TmsDriverDb } from '../db/driverDb.js';
import { PhotoField } from '../media/PhotoField.js';
import {
  buildLocalBlob,
  MAX_UPLOAD_BYTES,
  type ProofBlobInput,
  type StampInfo,
} from '../media/photoCapture.js';
import { COMPANY_ID_KEY } from '../session/resolveSession.js';
import { vi } from '../vi.js';

/** Mã công ty lưu ở máy khi đăng nhập, để dựng khoá S3 định sẵn kể cả lúc mất sóng. */
export async function loadCompanyId(db: TmsDriverDb): Promise<string | null> {
  return (await db.meta.get(COMPANY_ID_KEY))?.value ?? null;
}

/** Đợi GPS tối đa chừng này để in toạ độ lên ảnh; quá hạn thì ảnh ghi giờ và mã chuyến, không có toạ độ (Đ-77). */
export const STAMP_LOCATION_WAIT_MS = 3_000;

/**
 * Dấu in lên ảnh lấy giờ và vị trí ngay lúc chụp (không dùng vị trí của lần chụp trước); cùng vị trí đó đi kèm sự
 * kiện, kể cả khi tới sau lúc ảnh đã đóng dấu.
 */
export function stampFor(
  tripCode: string,
  captureLocation: () => Promise<DriverEventLocationInput | null>,
  onLocation: (location: DriverEventLocationInput | null) => void,
): () => Promise<StampInfo> {
  return async () => {
    const at = new Date();
    const captured = captureLocation().catch(() => null);
    void captured.then(onLocation);
    let timer: ReturnType<typeof setTimeout> | undefined;
    const expired = new Promise<null>((resolve) => {
      timer = setTimeout(() => {
        resolve(null);
      }, STAMP_LOCATION_WAIT_MS);
    });
    const location = await Promise.race([captured, expired]);
    clearTimeout(timer);
    return { at, location, tripCode };
  };
}

/** Dựng bản ghi `blobs`; ném mã lỗi khi thiếu mã công ty trên máy hoặc tệp quá trần 2 MB (Đ-39). */
export async function buildChecked(
  db: TmsDriverDb,
  input: Omit<ProofBlobInput, 'companyId'>,
): Promise<LocalBlob> {
  const companyId = await loadCompanyId(db);
  if (!companyId) {
    throw new Error('NO_COMPANY');
  }
  if (input.data.size > MAX_UPLOAD_BYTES) {
    throw new Error('TOO_LARGE');
  }
  return buildLocalBlob({ ...input, companyId });
}

export function captureErrorText(err: unknown): string {
  return err instanceof Error && err.message === 'TOO_LARGE'
    ? vi.proof.tooLarge
    : vi.proof.noCompany;
}

interface PhotoListProps {
  label: string;
  photos: LocalBlob[];
  stamp: () => Promise<StampInfo>;
  onCaptured: (jpeg: Blob, captureFallback: boolean) => void;
  onRemove: (blobId: string) => void;
}

/** Danh sách ảnh đã chụp (có nút xoá) kèm nút chụp thêm. */
export function PhotoList({ label, photos, stamp, onCaptured, onRemove }: PhotoListProps) {
  return (
    <div className="field">
      <PhotoField label={label} stamp={stamp} onCaptured={onCaptured} />
      <ul className="photo-list">
        {photos.map((photo, index) => (
          <li key={photo.blobId}>
            {label} {String(index + 1)}{' '}
            <button
              type="button"
              className="btn-compact"
              onClick={() => {
                onRemove(photo.blobId);
              }}
            >
              {vi.proof.remove}
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

interface PalletFieldsProps {
  idPrefix: string;
  delivered: string;
  returned: string;
  onDelivered: (value: string) => void;
  onReturned: (value: string) => void;
}

/** BR-33: hai ô số nguyên cho khách có thu hồi vỏ pallet; nhập 0 khi không thu được vỏ. */
export function PalletFields({
  idPrefix,
  delivered,
  returned,
  onDelivered,
  onReturned,
}: PalletFieldsProps) {
  return (
    <div className="field">
      <label htmlFor={`${idPrefix}-pallets-delivered`}>{vi.proof.palletsDelivered}</label>
      <input
        id={`${idPrefix}-pallets-delivered`}
        inputMode="numeric"
        value={delivered}
        onChange={(e) => {
          onDelivered(e.target.value);
        }}
      />
      <label htmlFor={`${idPrefix}-pallets-returned`}>{vi.proof.palletsReturned}</label>
      <input
        id={`${idPrefix}-pallets-returned`}
        inputMode="numeric"
        value={returned}
        onChange={(e) => {
          onReturned(e.target.value);
        }}
      />
      <p className="muted">{vi.proof.palletsHint}</p>
    </div>
  );
}
