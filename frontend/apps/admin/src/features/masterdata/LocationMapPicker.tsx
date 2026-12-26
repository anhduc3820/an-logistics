import { Typography } from 'antd';
import 'maplibre-gl/dist/maplibre-gl.css';
import { useLocationMap } from './useMapLibre';
import { MASTERDATA_VI } from './vi';

export interface LocationMapPickerProps {
  readonly lat: number;
  readonly lng: number;
  /** Bỏ trống thì không vẽ vùng địa lý. */
  readonly radiusM?: number;
  readonly onPick: (lat: number, lng: number) => void;
}

/** Bản đồ có ghim kéo được; bấm vào bản đồ cũng đặt lại ghim. */
export default function LocationMapPicker({ lat, lng, radiusM, onPick }: LocationMapPickerProps) {
  const containerRef = useLocationMap({ lat, lng, radiusM, onPick });
  return (
    <div>
      <div
        ref={containerRef}
        style={{
          width: '100%',
          height: 260,
          borderRadius: 6,
          border: '1px solid #d9d9d9',
          overflow: 'hidden',
        }}
      />
      <Typography.Text type="secondary" style={{ fontSize: 12 }}>
        {MASTERDATA_VI.locations.mapHint}
      </Typography.Text>
    </div>
  );
}
