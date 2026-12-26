import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { STAMP_LOCATION_WAIT_MS, stampFor } from '../screens/ProofParts.js';
import { vi } from '../vi.js';
import { PhotoField } from './PhotoField.js';
import { type StampInfo } from './photoCapture.js';

const stream = { getTracks: () => [{ stop: vitest.fn() }] } as unknown as MediaStream;
const drawn: unknown[] = [];
let encoded: Blob | null = new Blob(['jpeg'], { type: 'image/jpeg' });

beforeEach(() => {
  drawn.length = 0;
  encoded = new Blob(['jpeg'], { type: 'image/jpeg' });
  vitest.stubGlobal('navigator', {
    userAgent: navigator.userAgent,
    mediaDevices: { getUserMedia: () => Promise.resolve(stream) },
  });
  const ctx = {
    drawImage: (source: unknown) => drawn.push(source),
    fillRect: vitest.fn(),
    fillText: vitest.fn(),
  };
  vitest.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(ctx as unknown as null);
  vitest.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((done) => {
    done(encoded);
  });
});

afterEach(() => {
  cleanup();
  vitest.useRealTimers();
  vitest.unstubAllGlobals();
  vitest.restoreAllMocks();
});

async function openCamera(stamp: () => Promise<StampInfo>, width = 640) {
  const onCaptured = vitest.fn();
  const { container } = render(<PhotoField label="Hàng" stamp={stamp} onCaptured={onCaptured} />);
  fireEvent.click(screen.getByRole('button', { name: /Chụp ảnh/ }));
  await screen.findByRole('button', { name: vi.proof.takePhoto });
  const video = container.querySelector('video');
  if (!video) {
    throw new Error('không có khung camera');
  }
  Object.defineProperty(video, 'videoWidth', { value: width });
  Object.defineProperty(video, 'videoHeight', { value: 480 });
  return { video, onCaptured };
}

const shutter = () => screen.getByRole('button', { name: vi.proof.takePhoto });

describe('Chụp ảnh bằng chứng (DRV-05)', () => {
  it('lấy khung hình ngay khi bấm, không đợi GPS', async () => {
    let locate: (stamp: StampInfo) => void = () => undefined;
    const { video, onCaptured } = await openCamera(
      () =>
        new Promise((resolve) => {
          locate = resolve;
        }),
    );
    fireEvent.loadedData(video);
    fireEvent.click(shutter());
    expect(drawn).toEqual([video]);
    expect(onCaptured).not.toHaveBeenCalled();
    act(() => {
      locate({ at: new Date(), location: null, tripCode: 'CX-1' });
    });
    await waitFor(() => {
      expect(onCaptured).toHaveBeenCalledWith(encoded, false);
    });
    expect(drawn.filter((source) => source === video)).toHaveLength(1);
  });

  it('khung camera có hình ngay cả khi trình duyệt vẽ khung chậm', async () => {
    // Trước đây luồng camera được gắn trong requestAnimationFrame, có lúc chạy trước khi có thẻ video
    vitest.stubGlobal('requestAnimationFrame', () => 0);
    const { video } = await openCamera(() => Promise.reject(new Error('không dùng')));
    expect(video.srcObject).toBe(stream);
  });

  it('chưa có hình thì chưa cho bấm Chụp', async () => {
    const { video } = await openCamera(() => Promise.reject(new Error('không dùng')));
    expect(shutter()).toBeDisabled();
    fireEvent.loadedData(video);
    expect(shutter()).toBeEnabled();
  });

  it('chụp hỏng thì báo cho tài xế và cho chụp lại', async () => {
    encoded = null;
    const { video, onCaptured } = await openCamera(() =>
      Promise.resolve({ at: new Date(), location: null, tripCode: 'CX-1' }),
    );
    fireEvent.loadedData(video);
    fireEvent.click(shutter());
    expect(await screen.findByRole('alert')).toHaveTextContent(vi.proof.captureFailed);
    expect(onCaptured).not.toHaveBeenCalled();
    expect(shutter()).toBeEnabled();
  });
});

describe('Dấu in lên ảnh', () => {
  it('giữ giờ bấm và chỉ đợi GPS trong giới hạn ngắn; vị trí tới muộn vẫn đi kèm sự kiện', async () => {
    vitest.useFakeTimers({ now: new Date('2026-12-26T03:00:00Z') });
    const here = { lat: 10.7, lon: 106.7 };
    const onLocation = vitest.fn();
    const stamp = stampFor(
      'CX-1',
      () =>
        new Promise((resolve) => {
          setTimeout(() => {
            resolve(here);
          }, 9_000);
        }),
      onLocation,
    )();
    await vitest.advanceTimersByTimeAsync(STAMP_LOCATION_WAIT_MS);
    await expect(stamp).resolves.toEqual({
      at: new Date('2026-12-26T03:00:00Z'),
      location: null,
      tripCode: 'CX-1',
    });
    await vitest.advanceTimersByTimeAsync(9_000);
    expect(onLocation).toHaveBeenLastCalledWith(here);
  });
});
