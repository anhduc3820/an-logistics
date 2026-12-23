import { useLiveQuery } from 'dexie-react-hooks';
import { useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';
import { PhotoField } from '../media/PhotoField.js';
import { SignatureCanvas } from '../media/SignatureCanvas.js';
import { findLostPhotos, type LostPhoto, retakePhoto } from '../trips/photoRetake.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText } from './ProofParts.js';

interface LostPhotosProps {
  db: TmsDriverDb;
  /** Chỉ ảnh của chuyến này (và ảnh bắt đầu chuyến); không truyền thì mọi ảnh. */
  tripId?: string | undefined;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
}

/** Ảnh hoặc chữ ký không bao giờ gửi được: tài xế làm lại ngay tại đây, sự kiện cũ được gửi với ảnh mới. */
export function LostPhotos({ db, tripId, captureLocation, onQueued }: LostPhotosProps) {
  const lost = useLiveQuery(() => findLostPhotos(db, tripId), [db, tripId]) ?? [];
  const [error, setError] = useState<string | null>(null);
  const [signatures, setSignatures] = useState<Record<string, Blob | null>>({});

  if (lost.length === 0) {
    return null;
  }

  const replace = async (item: LostPhoto, data: Blob, captureFallback: boolean) => {
    try {
      const photo = await buildChecked(db, {
        data,
        mimeType: item.kind === 'SIGNATURE' ? 'image/png' : 'image/jpeg',
        eventId: item.event.eventId,
        captureFallback,
      });
      setError(null);
      if (await retakePhoto(db, item.blob.blobId, photo)) {
        onQueued();
      }
    } catch (err) {
      setError(captureErrorText(err));
    }
  };

  return (
    <section className="card" role="alert" aria-label={vi.lostPhotos.title}>
      <h2>{vi.lostPhotos.title}</h2>
      <p>{vi.lostPhotos.hint}</p>
      {lost.map((item, index) => {
        const label = [
          `${String(index + 1)}. ${vi.lostPhotos.kind[item.kind]}`,
          ...(item.place ? [item.place] : []),
        ].join(' – ');
        const signature = signatures[item.blob.blobId];
        return item.kind === 'SIGNATURE' ? (
          <div key={item.blob.blobId} className="field">
            <p>{label}</p>
            <SignatureCanvas
              onChange={(png) => {
                setSignatures((prev) => ({ ...prev, [item.blob.blobId]: png }));
              }}
            />
            <button
              type="button"
              className="btn-primary"
              disabled={!signature}
              onClick={() => {
                if (signature) {
                  void replace(item, signature, false);
                }
              }}
            >
              {vi.lostPhotos.saveSignature}
            </button>
          </div>
        ) : (
          <PhotoField
            key={item.blob.blobId}
            label={label}
            stamp={async () => ({
              at: new Date(),
              location: await captureLocation(),
              tripCode: item.tripCode,
            })}
            onCaptured={(jpeg, fallback) => void replace(item, jpeg, fallback)}
          />
        );
      })}
      {error && <p>{error}</p>}
    </section>
  );
}
