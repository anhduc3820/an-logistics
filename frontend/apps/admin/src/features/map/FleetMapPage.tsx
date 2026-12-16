import { EnvironmentOutlined, UnorderedListOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { formatDateTime, getStatusMeta, toVietnamInput, TRIP_STATUS } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Card, Empty, Space, Table, Tag } from 'antd';
import { useCallback, useMemo } from 'react';
import { api } from '../../lib/api';
import { buildFleetGeoJson, type FleetFeatureProperties } from './fleetGeoJson';
import { useFleetMap } from './useFleetMap';
import { MAP_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type SourceKey = keyof typeof MAP_VI.sources;

const today = () => toVietnamInput(new Date().toISOString()).slice(0, 10);
const sourceLabel = (source: string) =>
  source in MAP_VI.sources ? MAP_VI.sources[source as SourceKey] : source;

/**
 * Bản đồ đội xe (TRK-01): vị trí mới nhất từ `/fleet-map` ghép với trạng thái chuyến từ `/dispatch-board` theo
 * `vehicleId` (Đ-24). Làm mới nhờ luồng SSE ở `AppLayout`, không hỏi định kỳ.
 */
export function FleetMapPage() {
  const date = today();
  const positions = useQuery({
    queryKey: ['fleet-map'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/fleet-map')),
  });
  const board = useQuery({
    queryKey: ['dispatch-board', date],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/dispatch-board', { params: { query: { date } } })),
  });

  const failed = positions.error ?? board.error;
  const geo = useMemo(
    () =>
      buildFleetGeoJson(positions.data ?? [], board.data?.vehicles ?? [], board.data?.trips ?? []),
    [positions.data, board.data],
  );
  const byVehicle = useMemo(
    () => new Map(geo.features.map((f) => [f.properties.vehicleId, f.properties])),
    [geo],
  );
  const describe = useCallback(
    (id: string) => {
      const p = byVehicle.get(id);
      return p ? `${p.plate} · ${sourceLabel(p.source)} · ${formatDateTime(p.recordedAt)}` : id;
    },
    [byVehicle],
  );
  const containerRef = useFleetMap(geo, describe);

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card title={<PageTitle icon={<EnvironmentOutlined />}>{MAP_VI.title}</PageTitle>}>
        <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
        <div
          ref={containerRef}
          data-testid="fleet-map"
          style={{ height: 480, borderRadius: 8, overflow: 'hidden' }}
        />
      </Card>
      <Card title={<PageTitle icon={<UnorderedListOutlined />}>{MAP_VI.listTitle}</PageTitle>}>
        <Table<FleetFeatureProperties>
          rowKey="vehicleId"
          size="small"
          pagination={false}
          dataSource={geo.features.map((f) => f.properties)}
          locale={{ emptyText: <Empty description={MAP_VI.empty} /> }}
          columns={[
            { title: MAP_VI.plate, dataIndex: 'plate' },
            { title: MAP_VI.source, dataIndex: 'source', render: (s: string) => sourceLabel(s) },
            {
              title: MAP_VI.recordedAt,
              dataIndex: 'recordedAt',
              render: (t: string) => formatDateTime(t),
            },
            {
              title: MAP_VI.trip,
              dataIndex: 'tripCode',
              render: (c: string | null) => c ?? MAP_VI.noTrip,
            },
            {
              title: MAP_VI.tripStatus,
              dataIndex: 'tripStatus',
              render: (s: string | null) =>
                s ? <Tag>{getStatusMeta(TRIP_STATUS, s).label}</Tag> : null,
            },
            { title: MAP_VI.nextStop, dataIndex: 'nextStopAddress' },
          ]}
        />
      </Card>
    </Space>
  );
}
