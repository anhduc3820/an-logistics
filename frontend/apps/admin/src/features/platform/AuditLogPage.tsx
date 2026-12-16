import { AuditOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime } from '@tms/domain';
import { Button, Card, Descriptions, Drawer, Input, Space, Table, Tag, Typography } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { PLATFORM_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type AuditEntry = components['schemas']['AuditEntry'];

export interface AuditLogPageProps {
  readonly entityType?: string | undefined;
  readonly entityId?: string | undefined;
  readonly page: number;
}

export function AuditLogPage({ entityType, entityId, page }: AuditLogPageProps) {
  const navigate = useNavigate();
  const [selected, setSelected] = useState<AuditEntry | null>(null);

  const query = useQuery({
    queryKey: ['audit-log', { entityType, entityId, page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/audit-log', {
          params: {
            query: {
              ...(entityType ? { entityType } : {}),
              ...(entityId ? { entityId } : {}),
              page,
              size: 25,
            },
          },
        }),
      ),
  });

  const updateFilter = (next: {
    entityType?: string | undefined;
    entityId?: string | undefined;
    page?: number;
  }) => {
    void navigate({
      to: '/audit-log',
      search: {
        entityType: 'entityType' in next ? next.entityType : entityType,
        entityId: 'entityId' in next ? next.entityId : entityId,
        page: next.page ?? 0,
      },
    });
  };

  return (
    <Card title={<PageTitle icon={<AuditOutlined />}>{PLATFORM_VI.audit.title}</PageTitle>}>
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search
          allowClear
          defaultValue={entityType ?? ''}
          placeholder={PLATFORM_VI.audit.entityType}
          style={{ width: 220 }}
          onSearch={(val) => {
            updateFilter({ entityType: val.trim() || undefined, page: 0 });
          }}
        />
        <Input.Search
          allowClear
          defaultValue={entityId ?? ''}
          placeholder={PLATFORM_VI.audit.entityId}
          style={{ width: 320 }}
          onSearch={(val) => {
            updateFilter({ entityId: val.trim() || undefined, page: 0 });
          }}
        />
      </Space>

      <Table<AuditEntry>
        rowKey={(r) => String(r.id ?? '')}
        loading={query.isLoading}
        dataSource={query.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: 25,
          total: query.data?.total ?? 0,
          onChange: (p) => {
            updateFilter({ page: p - 1 });
          },
        }}
        columns={[
          {
            title: PLATFORM_VI.audit.occurredAt,
            dataIndex: 'occurredAt',
            render: (v: string | undefined) => formatDateTime(v),
          },
          {
            title: PLATFORM_VI.audit.action,
            dataIndex: 'action',
            render: (v: string | undefined) => <Tag>{v}</Tag>,
          },
          { title: PLATFORM_VI.audit.entityType, dataIndex: 'entityType' },
          {
            title: PLATFORM_VI.audit.reason,
            render: (_, r) => r.reasonText ?? r.reasonCode ?? '—',
          },
          {
            title: PLATFORM_VI.common.actions,
            render: (_, record) => (
              <Button
                size="small"
                onClick={() => {
                  setSelected(record);
                }}
              >
                {PLATFORM_VI.audit.viewDetail}
              </Button>
            ),
          },
        ]}
      />

      <Drawer
        open={selected !== null}
        title={PLATFORM_VI.audit.detailTitle}
        size="large"
        onClose={() => {
          setSelected(null);
        }}
      >
        {selected && (
          <Space orientation="vertical" style={{ width: '100%' }} size="middle">
            <Descriptions column={1} bordered size="small">
              <Descriptions.Item label={PLATFORM_VI.audit.occurredAt}>
                {formatDateTime(selected.occurredAt)}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.action}>
                {selected.action}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.entityType}>
                {selected.entityType}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.entityId}>
                {selected.entityId ?? '—'}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.actor}>
                {selected.actorUserId ?? '—'}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.requestId}>
                {selected.requestId ?? '—'}
              </Descriptions.Item>
            </Descriptions>
            <div>
              <Typography.Text strong>{PLATFORM_VI.audit.before}</Typography.Text>
              <pre
                style={{ background: '#f5f5f5', padding: 12, borderRadius: 6, overflow: 'auto' }}
              >
                {JSON.stringify(selected.before ?? null, null, 2)}
              </pre>
            </div>
            <div>
              <Typography.Text strong>{PLATFORM_VI.audit.after}</Typography.Text>
              <pre
                style={{ background: '#f5f5f5', padding: 12, borderRadius: 6, overflow: 'auto' }}
              >
                {JSON.stringify(selected.after ?? null, null, 2)}
              </pre>
            </div>
          </Space>
        )}
      </Drawer>
    </Card>
  );
}
