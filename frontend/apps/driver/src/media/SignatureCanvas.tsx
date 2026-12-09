import SignaturePad from 'signature_pad';
import { useEffect, useRef } from 'react';
import { vi } from '../vi.js';

interface SignatureCanvasProps {
  /** Blob PNG nền trong suốt, hoặc null khi chưa ký / đã xoá. */
  onChange: (png: Blob | null) => void;
}

function dataUrlToBlob(dataUrl: string): Blob {
  const [head, body = ''] = dataUrl.split(',');
  const mime = /data:([^;]+)/.exec(head ?? '')?.[1] ?? 'image/png';
  const bytes = Uint8Array.from(atob(body), (c) => c.charCodeAt(0));
  return new Blob([bytes], { type: mime });
}

/** Ô ký bằng `signature_pad`; ra PNG nền trong suốt, cùng luồng tải lên như ảnh (tab 5). */
export function SignatureCanvas({ onChange }: SignatureCanvasProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const padRef = useRef<SignaturePad | null>(null);
  const onChangeRef = useRef(onChange);

  useEffect(() => {
    onChangeRef.current = onChange;
  }, [onChange]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) {
      return;
    }
    const ratio = Math.max(window.devicePixelRatio || 1, 1);
    canvas.width = canvas.offsetWidth * ratio;
    canvas.height = canvas.offsetHeight * ratio;
    canvas.getContext('2d')?.scale(ratio, ratio);
    const pad = new SignaturePad(canvas, { backgroundColor: 'rgba(0,0,0,0)' });
    padRef.current = pad;
    const onEnd = () => {
      onChangeRef.current(pad.isEmpty() ? null : dataUrlToBlob(pad.toDataURL('image/png')));
    };
    pad.addEventListener('endStroke', onEnd);
    return () => {
      pad.removeEventListener('endStroke', onEnd);
      pad.off();
      padRef.current = null;
    };
  }, []);

  return (
    <div className="signature">
      <canvas ref={canvasRef} className="signature-canvas" aria-label={vi.proof.signature} />
      <button
        type="button"
        className="btn-secondary"
        onClick={() => {
          padRef.current?.clear();
          onChange(null);
        }}
      >
        {vi.proof.signatureClear}
      </button>
    </div>
  );
}
