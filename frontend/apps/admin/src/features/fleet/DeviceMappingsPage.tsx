import { EnvironmentOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { unwrapResponse } from '@tms/api-client';
import { formatDateTime } from '@tms/domain';
import { Button, Card, Input, Select, Space, Table } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { ConfirmButton } from '../../lib/ConfirmButton';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { FLEET_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

const VI = FLEET_VI.devices;

interface Mapping {
  readonly deviceId: string;
  readonly vehicleId: string;
}

/** Gắn mã thiết bị giám sát hành trình với xe (TRK-02). Lưu là thay toàn bộ danh sách. */
export function DeviceMappingsPage() {
  const [deviceId, setDeviceId] = useState('');
  const [vehicleId, setVehicleId] = useState<string>();
  const [searchText, setSearchText] = useState('');

  const mappings = useQuery({
    queryKey: ['device-mappings'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/tracking/device-mappings')),
  });
  const vehicles = useQuery({
    queryKey: ['vehicles', 'options'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/vehicles', { params: { query: { page: 0, size: 200 } } }),
      ),
  });
  const rows = mappings.data ?? [];

  const save = useMutation({
    mutationFn: async (next: Mapping[]) => {
      const result = await api.PUT('/api/v1/tracking/device-mappings', {
        body: { mappings: next },
      });
      if (!result.response.ok) {
        unwrapResponse(result);
      }
    },
    onSuccess: () => {
      setDeviceId('');
      setVehicleId(undefined);
      void mappings.refetch();
    },
  });
  const current: Mapping[] = rows.map((r) => ({
    deviceId: r.deviceId ?? '',
    vehicleId: r.vehicleId ?? '',
  }));
  const q = searchText.trim().toLowerCase();
  const filteredRows = q
    ? rows.filter((r) => `${r.deviceId ?? ''} ${r.plate ?? ''}`.toLowerCase().includes(q))
    : rows;
  const failed = save.error;

  return (
    <Card title={<PageTitle icon={<EnvironmentOutlined />}>{VI.title}</PageTitle>}>
      <SaveErrorAlert error={failed} />
      <LoadErrorAlert queries={[mappings, vehicles]} />
      <Space wrap style={{ marginBottom: 12 }}>
        <Input
          aria-label={VI.deviceId}
          placeholder={VI.deviceId}
          value={deviceId}
          maxLength={100}
          onChange={(e) => {
            setDeviceId(e.target.value);
          }}
        />
        <Select
          aria-label={VI.vehicle}
          placeholder={VI.vehicle}
          showSearch={{ optionFilterProp: 'label' }}
          style={{ width: 200 }}
          value={vehicleId ?? null}
          options={(vehicles.data?.items ?? []).map((v) => ({
            value: v.id ?? '',
            label: v.plate ?? '',
          }))}
          onChange={setVehicleId}
        />
        <Button
          type="primary"
          disabled={!deviceId.trim() || !vehicleId || mappings.isLoading}
          loading={save.isPending}
          onClick={() => {
            const id = deviceId.trim();
            save.mutate([
              // thiết bị hoặc xe đã gắn thì thay ghép cũ
              ...current.filter((m) => m.deviceId !== id && m.vehicleId !== vehicleId),
              { deviceId: id, vehicleId: vehicleId ?? '' },
            ]);
          }}
        >
          {VI.link}
        </Button>
        <Input.Search
          allowClear
          value={searchText}
          placeholder={VI.searchPlaceholder}
          style={{ width: 260 }}
          onChange={(e) => {
            setSearchText(e.target.value);
          }}
        />
      </Space>
      <Table<(typeof rows)[number]>
        size="small"
        rowKey={(row) => row.deviceId ?? ''}
        loading={mappings.isLoading}
        dataSource={filteredRows}
        columns={[
          { title: VI.deviceId, dataIndex: 'deviceId' },
          { title: VI.vehicle, render: (_, row) => row.plate ?? '—' },
          {
            title: VI.since,
            render: (_, row) => (row.activeFrom ? formatDateTime(row.activeFrom) : '—'),
          },
          {
            title: '',
            render: (_, row) => (
              <ConfirmButton
                danger
                question={VI.unlinkConfirm}
                onConfirm={() => {
                  save.mutate(current.filter((m) => m.deviceId !== row.deviceId));
                }}
              >
                {VI.unlink}
              </ConfirmButton>
            ),
          },
        ]}
      />
    </Card>
  );
}
