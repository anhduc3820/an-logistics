import { useEffect, useRef, useState } from 'react';
import { captureNativePhoto } from '../platform/camera.js';
import { detectPlatform } from '../platform/detectPlatform.js';
import { vi } from '../vi.js';
import {
  captureFromVideo,
  openRearCamera,
  processFallbackFile,
  type StampInfo,
  stopStream,
} from './photoCapture.js';

interface PhotoFieldProps {
  label: string;
  /** Giờ, toạ độ, mã chuyến in lên ảnh; gọi lại ở mỗi lần chụp. */
  stamp: () => StampInfo | Promise<StampInfo>;
  onCaptured: (jpeg: Blob, captureFallback: boolean) => void;
  disabled?: boolean;
}

/**
 * Chụp ảnh ngay trong ứng dụng bằng camera sau (không có nút chọn ảnh từ thư viện). Khi trình duyệt không
 * cho dùng camera thì dùng `<input capture>` và gắn cờ captureFallback (Đ-03).
 */
export function PhotoField({ label, stamp, onCaptured, disabled = false }: PhotoFieldProps) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const [live, setLive] = useState(false);
  const [fallback, setFallback] = useState(false);
  const [busy, setBusy] = useState(false);
  const [ready, setReady] = useState(false);
  const [failed, setFailed] = useState(false);
  const native = detectPlatform() === 'ios-native';

  const closeCamera = () => {
    if (streamRef.current) {
      stopStream(streamRef.current);
      streamRef.current = null;
    }
    setLive(false);
    setReady(false);
    setFailed(false);
  };

  // Gắn luồng camera sau khi thẻ video đã có trên trang; gắn sớm hơn thì khung hình đen
  useEffect(() => {
    if (live && videoRef.current) {
      videoRef.current.srcObject = streamRef.current;
    }
  }, [live]);

  useEffect(
    () => () => {
      if (streamRef.current) {
        stopStream(streamRef.current);
      }
    },
    [],
  );

  const captureNative = async () => {
    setBusy(true);
    try {
      onCaptured(await captureNativePhoto(stamp), false);
    } catch {
      // Tài xế đóng camera hoặc không cấp quyền: không có ảnh, không có dự phòng chọn từ thư viện (DRV-05)
    } finally {
      setBusy(false);
    }
  };

  const openCamera = async () => {
    if (native) {
      await captureNative();
      return;
    }
    try {
      const stream = await openRearCamera();
      streamRef.current = stream;
      setLive(true);
      setFallback(false);
    } catch {
      setFallback(true);
    }
  };

  const takePhoto = async () => {
    if (!videoRef.current) {
      return;
    }
    setBusy(true);
    setFailed(false);
    try {
      onCaptured(await captureFromVideo(videoRef.current, stamp), false);
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
    }
  };

  const onFile = async (file: File | undefined) => {
    if (!file) {
      return;
    }
    setBusy(true);
    try {
      onCaptured(await processFallbackFile(file, await stamp()), true);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="photo-field">
      {!live && !fallback && (
        <button
          type="button"
          className="btn-secondary"
          disabled={disabled || busy}
          onClick={() => void openCamera()}
        >
          {busy ? vi.proof.processing : `${vi.proof.capture}: ${label}`}
        </button>
      )}
      {live && (
        <>
          <video
            ref={videoRef}
            className="camera-preview"
            autoPlay
            playsInline
            muted
            onLoadedData={() => {
              setReady(true);
            }}
          />
          {failed && <p role="alert">{vi.proof.captureFailed}</p>}
          <button
            type="button"
            className="btn-primary"
            disabled={busy || !ready}
            onClick={() => void takePhoto()}
          >
            {busy ? vi.proof.processing : vi.proof.takePhoto}
          </button>
          <button type="button" className="btn-secondary" onClick={closeCamera}>
            {vi.proof.closeCamera}
          </button>
        </>
      )}
      {fallback && (
        <div className="field">
          <p className="muted">{vi.proof.cameraUnavailable}</p>
          {busy && <p role="status">{vi.proof.processing}</p>}
          <label htmlFor={`fallback-${label}`}>{vi.proof.fallbackLabel}</label>
          <input
            id={`fallback-${label}`}
            type="file"
            accept="image/*"
            capture="environment"
            disabled={disabled || busy}
            onChange={(e) => {
              void onFile(e.target.files?.[0]);
              e.target.value = '';
            }}
          />
        </div>
      )}
    </div>
  );
}
