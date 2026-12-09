import { describe, expect, it } from 'vitest';
import { buildFleetGeoJson } from './fleetGeoJson';

const position = (vehicleId: string, lat = 10.8, lon = 106.7) => ({
  vehicleId,
  source: 'PHONE',
  recordedAt: '2026-12-09T03:00:00Z',
  lat,
  lon,
});

describe('buildFleetGeoJson (TRK-01, Đ-24)', () => {
  it('ghép trạng thái chuyến và điểm kế tiếp theo vehicleId, toạ độ theo thứ tự [lon, lat]', () => {
    const geo = buildFleetGeoJson(
      [position('v1')],
      [{ id: 'v1', plate: '51C-111.11' }],
      [
        { id: 't0', code: 'CX-1', status: 'DISPATCHED', vehicleId: 'v1' },
        {
          id: 't1',
          code: 'CX-2',
          status: 'IN_PROGRESS',
          vehicleId: 'v1',
          nextStopAddress: 'Kho A',
        },
        { id: 't2', code: 'CX-3', status: 'CANCELLED', vehicleId: 'v1' },
      ],
    );

    expect(geo.features).toHaveLength(1);
    expect(geo.features[0]?.geometry.coordinates).toEqual([106.7, 10.8]);
    expect(geo.features[0]?.properties).toMatchObject({
      plate: '51C-111.11',
      source: 'PHONE',
      tripCode: 'CX-2',
      tripStatus: 'IN_PROGRESS',
      nextStopAddress: 'Kho A',
    });
  });

  it('xe không có chuyến vẫn hiện, không kèm chuyến', () => {
    const geo = buildFleetGeoJson([position('v9')], [], []);
    expect(geo.features[0]?.properties).toMatchObject({ tripCode: null, tripStatus: null });
  });

  it('bỏ vị trí thiếu toạ độ', () => {
    const geo = buildFleetGeoJson([{ vehicleId: 'v1', source: 'PHONE' }], [], []);
    expect(geo.features).toHaveLength(0);
  });
});
