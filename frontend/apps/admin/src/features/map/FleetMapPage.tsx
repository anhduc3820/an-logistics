import {
  AimOutlined,
  EnvironmentOutlined,
  ReloadOutlined,
  UnorderedListOutlined,
} from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { formatDateTime, getStatusMeta, toVietnamInput, TRIP_STATUS } from '@tms/domain';
import { FieldErrorsAlert, PlateBadge } from '@tms/ui';
import { Alert, Button, Card, Empty, Input, Select, Space, Table, Tag } from 'antd';
import 'maplibre-gl/dist/maplibre-gl.css';
import { useCallback, useMemo, useState } from 'react';
import { api } from '../../lib/api';
import { PageTitle } from '../../lib/PageTitle';
import { hasPmtilesBasemap } from '../masterdata/useMapLibre';
import { buildFleetGeoJson, type FleetFeatureProperties } from './fleetGeoJson';
import { useFleetMap } from './useFleetMap';
import { MAP_VI } from './vi';

type SourceKey = keyof typeof MAP_VI.sources;
type TripFilter = 'WITH_TRIP' | 'WITHOUT_TRIP';

const today = () => toVietnamInput(new Date().toISOString()).slice(0, 10);
const sourceLabel = (source: string) =>
  source in MAP_VI.sources ? MAP_VI.sources[source as SourceKey] : source;

/**
 * Bản đồ đội xe (TRK-01): vị trí mới nhất từ `/fleet-map` ghép với trạng thái chuyến từ `/dispatch-board` theo
 * `vehicleId` (Đ-24). Làm mới nhờ luồng SSE ở `AppLayout`, không hỏi định kỳ.
 */
export function FleetMapPage() {
  const date = today();
  const [searchText, setSearchText] = useState('');
  const [sourceFilter, setSourceFilter] = useState<string>();
  const [tripFilter, setTripFilter] = useState<TripFilter>();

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
  const fullGeo = useMemo(
    () =>
      buildFleetGeoJson(positions.data ?? [], board.data?.vehicles ?? [], board.data?.trips ?? []),
    [positions.data, board.data],
  );

  const filteredGeo = useMemo(() => {
    const q = searchText.trim().toLowerCase();
    const features = fullGeo.features.filter((f) => {
      const p = f.properties;
      if (sourceFilter && p.source !== sourceFilter) {
        return false;
      }
      if (tripFilter === 'WITH_TRIP' && !p.tripCode) {
        return false;
      }
      if (tripFilter === 'WITHOUT_TRIP' && p.tripCode) {
        return false;
      }
      if (q) {
        const hay = `${p.plate} ${p.tripCode ?? ''} ${p.nextStopAddress ?? ''}`.toLowerCase();
        if (!hay.includes(q)) {
          return false;
        }
      }
      return true;
    });
    return { type: 'FeatureCollection' as const, features };
  }, [fullGeo, searchText, sourceFilter, tripFilter]);

  const byVehicle = useMemo(
    () => new Map(fullGeo.features.map((f) => [f.properties.vehicleId, f.properties])),
    [fullGeo],
  );
  const describe = useCallback(
    (id: string) => {
      const p = byVehicle.get(id);
      return p ? `${p.plate} · ${sourceLabel(p.source)} · ${formatDateTime(p.recordedAt)}` : id;
    },
    [byVehicle],
  );
  const { containerRef, focusVehicle } = useFleetMap(filteredGeo, describe);

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title={<PageTitle icon={<EnvironmentOutlined />}>{MAP_VI.title}</PageTitle>}
        extra={
          <Space wrap>
            <Tag color="processing">{MAP_VI.liveBadge}</Tag>
            <Button
              size="small"
              icon={<ReloadOutlined aria-hidden />}
              loading={positions.isFetching || board.isFetching}
              onClick={() => {
                void positions.refetch();
                void board.refetch();
              }}
            >
              {MAP_VI.refresh}
            </Button>
          </Space>
        }
      >
        <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
        {!hasPmtilesBasemap() ? (
          <Alert
            type="info"
            showIcon
            closable
            title={MAP_VI.noBasemapNotice}
            style={{ marginBottom: 12 }}
          />
        ) : null}
        <Space wrap style={{ marginBottom: 12 }}>
          <Input.Search
            allowClear
            value={searchText}
            placeholder={MAP_VI.searchPlaceholder}
            style={{ width: 260 }}
            onChange={(e) => {
              setSearchText(e.target.value);
            }}
          />
          <Select
            allowClear
            placeholder={MAP_VI.allSources}
            style={{ width: 190 }}
            value={sourceFilter}
            options={Object.entries(MAP_VI.sources).map(([value, label]) => ({ value, label }))}
            onChange={(val: string | undefined) => {
              setSourceFilter(val);
            }}
          />
          <Select<TripFilter>
            allowClear
            placeholder={MAP_VI.allTripStates}
            style={{ width: 200 }}
            value={tripFilter ?? null}
            options={[
              { value: 'WITH_TRIP', label: MAP_VI.withTrip },
              { value: 'WITHOUT_TRIP', label: MAP_VI.withoutTrip },
            ]}
            onChange={(val?: TripFilter | null) => {
              setTripFilter(val ?? undefined);
            }}
          />
        </Space>
        <div
          ref={containerRef}
          data-testid="fleet-map"
          style={{
            height: 480,
            borderRadius: 8,
            overflow: 'hidden',
            border: '1px solid var(--tms-line)',
          }}
        />
      </Card>
      <Card title={<PageTitle icon={<UnorderedListOutlined />}>{MAP_VI.listTitle}</PageTitle>}>
        <Table<FleetFeatureProperties>
          rowKey="vehicleId"
          size="small"
          pagination={false}
          dataSource={filteredGeo.features.map((f) => f.properties)}
          locale={{ emptyText: <Empty description={MAP_VI.empty} /> }}
          columns={[
            { title: MAP_VI.plate, render: (_, row) => <PlateBadge plate={row.plate} /> },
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
                s ? (
                  <Tag color={getStatusMeta(TRIP_STATUS, s).color}>
                    {getStatusMeta(TRIP_STATUS, s).label}
                  </Tag>
                ) : (
                  '—'
                ),
            },
            {
              title: MAP_VI.nextStop,
              dataIndex: 'nextStopAddress',
              render: (v: string | null) => v ?? '—',
            },
            {
              title: MAP_VI.actions,
              render: (_, row) => (
                <Button
                  size="small"
                  icon={<AimOutlined aria-hidden />}
                  onClick={() => {
                    focusVehicle(row.vehicleId);
                  }}
                >
                  {MAP_VI.focusOnMap}
                </Button>
              ),
            },
          ]}
        />
      </Card>
    </Space>
  );
}
