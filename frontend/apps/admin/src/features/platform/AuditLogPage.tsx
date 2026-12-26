import { AuditOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime, fromVietnamInput } from '@tms/domain';
import { usePermissions } from '@tms/ui';
import {
  Button,
  Card,
  Descriptions,
  Drawer,
  Input,
  Select,
  Space,
  Table,
  Tag,
  Tooltip,
  Typography,
} from 'antd';
import { useMemo, useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { PageTitle } from '../../lib/PageTitle';
import { PLATFORM_VI } from './vi';

type AuditEntry = components['schemas']['AuditEntry'];

export interface AuditLogPageProps {
  readonly entityType?: string | undefined;
  readonly entityId?: string | undefined;
  readonly actorUserId?: string | undefined;
  readonly action?: string | undefined;
  readonly from?: string | undefined;
  readonly to?: string | undefined;
  readonly page: number;
}

function actionLabel(code: string | undefined): string {
  if (!code) {
    return '—';
  }
  return PLATFORM_VI.audit.actions[code] ?? code;
}

function entityTypeLabel(code: string | undefined): string {
  if (!code) {
    return '—';
  }
  return PLATFORM_VI.audit.entityTypes[code] ?? code;
}

function toStartInstant(date: string | undefined): string | undefined {
  if (!date) {
    return undefined;
  }
  return fromVietnamInput(`${date}T00:00`) ?? undefined;
}

function toEndInstant(date: string | undefined): string | undefined {
  if (!date) {
    return undefined;
  }
  const base = fromVietnamInput(`${date}T23:59`);
  if (!base) {
    return undefined;
  }
  const ms = Date.parse(base);
  return Number.isNaN(ms) ? base : new Date(ms + 59_999).toISOString();
}

export function AuditLogPage({
  entityType,
  entityId,
  actorUserId,
  action,
  from,
  to,
  page,
}: AuditLogPageProps) {
  const navigate = useNavigate();
  const { hasPermission } = usePermissions();
  const canReadUsers = hasPermission('user.manage');
  const [selected, setSelected] = useState<AuditEntry | null>(null);

  const fromIso = toStartInstant(from);
  const toIso = toEndInstant(to);

  const query = useQuery({
    queryKey: ['audit-log', { entityType, entityId, actorUserId, action, fromIso, toIso, page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/audit-log', {
          params: {
            query: {
              ...(entityType ? { entityType } : {}),
              ...(entityId ? { entityId } : {}),
              ...(actorUserId ? { actorUserId } : {}),
              ...(action ? { action } : {}),
              ...(fromIso ? { from: fromIso } : {}),
              ...(toIso ? { to: toIso } : {}),
              page,
              size: 25,
            },
          },
        }),
      ),
  });

  const usersQuery = useQuery({
    queryKey: ['users', 'audit-options'],
    enabled: canReadUsers,
    staleTime: 60_000,
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/users', { params: { query: { page: 0, size: 200 } } })),
  });

  const reasonCodesQuery = useQuery({
    queryKey: ['reason-codes', 'audit-options'],
    staleTime: 60_000,
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/reason-codes', {})),
  });

  const userMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const u of usersQuery.data?.items ?? []) {
      if (u.id) {
        map.set(u.id, u.fullName ?? u.phone ?? u.id);
      }
    }
    return map;
  }, [usersQuery.data]);

  const reasonMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const r of reasonCodesQuery.data ?? []) {
      if (r.code && r.label) {
        map.set(r.code, r.label);
      }
    }
    return map;
  }, [reasonCodesQuery.data]);

  const entityTypeOptions = useMemo(
    () =>
      Object.entries(PLATFORM_VI.audit.entityTypes).map(([value, label]) => ({
        value,
        label: `${label} (${value})`,
      })),
    [],
  );

  const actionOptions = useMemo(
    () =>
      Object.entries(PLATFORM_VI.audit.actions).map(([value, label]) => ({
        value,
        label,
      })),
    [],
  );

  const userOptions = useMemo(
    () =>
      (usersQuery.data?.items ?? []).map((u) => ({
        value: u.id ?? '',
        label: `${u.fullName ?? ''} (${u.phone ?? ''})`,
      })),
    [usersQuery.data],
  );

  const updateFilter = (next: {
    entityType?: string | undefined;
    entityId?: string | undefined;
    actorUserId?: string | undefined;
    action?: string | undefined;
    from?: string | undefined;
    to?: string | undefined;
    page?: number;
  }) => {
    void navigate({
      to: '/audit-log',
      search: {
        entityType: 'entityType' in next ? next.entityType : entityType,
        entityId: 'entityId' in next ? next.entityId : entityId,
        actorUserId: 'actorUserId' in next ? next.actorUserId : actorUserId,
        action: 'action' in next ? next.action : action,
        from: 'from' in next ? next.from : from,
        to: 'to' in next ? next.to : to,
        page: next.page ?? 0,
      },
    });
  };

  const formatActor = (uid: string | undefined) => {
    if (!uid) {
      return PLATFORM_VI.audit.systemActor;
    }
    return userMap.get(uid) ?? uid.slice(0, 8);
  };

  const formatReason = (r: AuditEntry) => {
    if (r.reasonText) {
      return r.reasonText;
    }
    if (r.reasonCode) {
      return reasonMap.get(r.reasonCode) ?? r.reasonCode;
    }
    return '—';
  };

  return (
    <Card title={<PageTitle icon={<AuditOutlined />}>{PLATFORM_VI.audit.title}</PageTitle>}>
      <Space style={{ marginBottom: 16 }} wrap>
        <Select
          allowClear
          showSearch={{ optionFilterProp: 'label' }}
          placeholder={PLATFORM_VI.audit.allEntityTypes}
          value={entityType}
          style={{ width: 230 }}
          options={entityTypeOptions}
          onChange={(val: string | undefined) => {
            updateFilter({ entityType: val, page: 0 });
          }}
        />
        <Select
          allowClear
          showSearch={{ optionFilterProp: 'label' }}
          placeholder={PLATFORM_VI.audit.action}
          value={action}
          style={{ width: 220 }}
          options={actionOptions}
          onChange={(val: string | undefined) => {
            updateFilter({ action: val, page: 0 });
          }}
        />
        {canReadUsers ? (
          <Select
            allowClear
            showSearch={{ optionFilterProp: 'label' }}
            placeholder={PLATFORM_VI.audit.allActors}
            value={actorUserId}
            style={{ width: 230 }}
            options={userOptions}
            onChange={(val: string | undefined) => {
              updateFilter({ actorUserId: val, page: 0 });
            }}
          />
        ) : null}
        <Input
          type="date"
          aria-label={PLATFORM_VI.audit.from}
          value={from ?? ''}
          style={{ width: 155 }}
          onChange={(e) => {
            updateFilter({ from: e.target.value || undefined, page: 0 });
          }}
        />
        <Input
          type="date"
          aria-label={PLATFORM_VI.audit.to}
          value={to ?? ''}
          style={{ width: 155 }}
          onChange={(e) => {
            updateFilter({ to: e.target.value || undefined, page: 0 });
          }}
        />
        <Input.Search
          allowClear
          defaultValue={entityId ?? ''}
          placeholder={PLATFORM_VI.audit.entityId}
          style={{ width: 260 }}
          onSearch={(val) => {
            updateFilter({ entityId: val.trim() || undefined, page: 0 });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[query]} />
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
            className: 'nowrap',
            render: (v: string | undefined) => formatDateTime(v),
          },
          {
            title: PLATFORM_VI.audit.actor,
            dataIndex: 'actorUserId',
            render: (v: string | undefined) =>
              v ? <Tooltip title={v}>{formatActor(v)}</Tooltip> : PLATFORM_VI.audit.systemActor,
          },
          {
            title: PLATFORM_VI.audit.action,
            dataIndex: 'action',
            render: (v: string | undefined) => (
              <Tooltip title={v}>
                <Tag color="blue">{actionLabel(v)}</Tag>
              </Tooltip>
            ),
          },
          {
            title: PLATFORM_VI.audit.entityType,
            dataIndex: 'entityType',
            render: (v: string | undefined) => entityTypeLabel(v),
          },
          {
            title: PLATFORM_VI.audit.reason,
            render: (_, r) => formatReason(r),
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
                {actionLabel(selected.action)} ({selected.action})
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.entityType}>
                {entityTypeLabel(selected.entityType)} ({selected.entityType})
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.entityId}>
                {selected.entityId ?? '—'}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.actor}>
                {selected.actorUserId
                  ? `${formatActor(selected.actorUserId)} (${selected.actorUserId})`
                  : PLATFORM_VI.audit.systemActor}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.reason}>
                {formatReason(selected)}
              </Descriptions.Item>
              <Descriptions.Item label={PLATFORM_VI.audit.requestId}>
                {selected.requestId ?? '—'}
              </Descriptions.Item>
            </Descriptions>
            <div>
              <Typography.Text strong>{PLATFORM_VI.audit.before}</Typography.Text>
              {selected.before === null || selected.before === undefined ? (
                <div style={{ background: '#f5f5f5', padding: 12, borderRadius: 6, marginTop: 4 }}>
                  <Typography.Text type="secondary">
                    {PLATFORM_VI.audit.emptyPayload}
                  </Typography.Text>
                </div>
              ) : (
                <pre
                  style={{
                    background: '#f5f5f5',
                    padding: 12,
                    borderRadius: 6,
                    overflow: 'auto',
                    marginTop: 4,
                  }}
                >
                  {JSON.stringify(selected.before, null, 2)}
                </pre>
              )}
            </div>
            <div>
              <Typography.Text strong>{PLATFORM_VI.audit.after}</Typography.Text>
              {selected.after === null || selected.after === undefined ? (
                <div style={{ background: '#f5f5f5', padding: 12, borderRadius: 6, marginTop: 4 }}>
                  <Typography.Text type="secondary">
                    {PLATFORM_VI.audit.emptyPayload}
                  </Typography.Text>
                </div>
              ) : (
                <pre
                  style={{
                    background: '#f5f5f5',
                    padding: 12,
                    borderRadius: 6,
                    overflow: 'auto',
                    marginTop: 4,
                  }}
                >
                  {JSON.stringify(selected.after, null, 2)}
                </pre>
              )}
            </div>
          </Space>
        )}
      </Drawer>
    </Card>
  );
}
