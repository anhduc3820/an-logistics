import { useQuery } from '@tanstack/react-query';
import { type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime } from '@tms/domain';
import { Alert, Card, Table, Tag } from 'antd';
import { api } from '../../lib/api';
import { PLATFORM_VI } from './vi';

type IntegrationView = components['schemas']['IntegrationView'];

const V = PLATFORM_VI.integrations;

/** Tích hợp nào đang tắt (ENG-505); chỉ hiện cho người có `settings.manage`. */
export function IntegrationsCard() {
  const query = useQuery({
    queryKey: ['integrations'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/integrations')),
  });

  return (
    <Card title={V.title} style={{ marginBottom: 16 }}>
      {query.isError ? <Alert type="error" showIcon title={V.loadError} /> : null}
      <Table<IntegrationView>
        rowKey={(r) => r.name ?? ''}
        size="small"
        loading={query.isLoading}
        dataSource={query.data ?? []}
        pagination={false}
        columns={[
          {
            title: V.name,
            dataIndex: 'name',
            render: (v: string | undefined) => V.names[v ?? ''] ?? v,
          },
          {
            title: V.state,
            dataIndex: 'state',
            render: (v: IntegrationView['state']) => (
              <Tag color={v === 'ON' ? 'success' : 'default'}>{v === 'ON' ? V.on : V.off}</Tag>
            ),
          },
          {
            title: V.lastSuccess,
            dataIndex: 'lastSuccessAt',
            render: (v: string | undefined) => (v ? formatDateTime(v) : '—'),
          },
          {
            title: V.lastError,
            dataIndex: 'lastErrorAt',
            render: (v: string | undefined) => (v ? formatDateTime(v) : '—'),
          },
        ]}
      />
    </Card>
  );
}
