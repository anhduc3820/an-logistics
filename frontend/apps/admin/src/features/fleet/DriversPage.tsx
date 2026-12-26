import { IdcardOutlined, PlusOutlined } from '@ant-design/icons';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { type components, unwrapResponse } from '@tms/api-client';
import { DRIVER_STATUS, getStatusMeta } from '@tms/domain';
import { Can, VersionConflictModal } from '@tms/ui';
import { Button, Card, Input, Select, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { CreateDriverDialog } from './CreateDriverDialog';
import { DriverDocumentsDrawer } from './DriverDocumentsDrawer';
import { DriverLeavesDrawer } from './DriverLeavesDrawer';
import { EditDriverDialog } from './EditDriverDialog';
import { FLEET_VI } from './vi';
import { RowActions } from '../../lib/RowActions';
import { PageTitle } from '../../lib/PageTitle';

type DriverDto = components['schemas']['DriverDto'];

export interface DriversPageProps {
  readonly q?: string | undefined;
  readonly status?: string | undefined;
  readonly page: number;
}

export function DriversPage({ q, status, page }: DriversPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState<DriverDto | null>(null);
  const [docsTarget, setDocsTarget] = useState<DriverDto | null>(null);
  const [leavesTarget, setLeavesTarget] = useState<DriverDto | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const normalizedQ = q?.trim().toLowerCase() ?? '';
  const hasSearch = normalizedQ.length > 0;

  const driversQuery = useQuery({
    queryKey: ['drivers', { status, page: hasSearch ? 'all' : page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers', {
          params: {
            query: {
              ...(status ? { status } : {}),
              includeArchived: true,
              page: hasSearch ? 0 : page,
              size: hasSearch ? 200 : 20,
            },
          },
        }),
      ),
  });

  const allItems = driversQuery.data?.items ?? [];
  const filteredItems = hasSearch
    ? allItems.filter((d) => {
        const hay = `${d.employeeCode ?? ''} ${d.fullName ?? ''} ${d.phone ?? ''}`.toLowerCase();
        return hay.includes(normalizedQ);
      })
    : allItems;
  const displayedItems = hasSearch
    ? filteredItems.slice(page * 20, (page + 1) * 20)
    : filteredItems;
  const displayedTotal = hasSearch ? filteredItems.length : (driversQuery.data?.total ?? 0);

  const updateFilter = (next: {
    q?: string | undefined;
    status?: string | undefined;
    page?: number;
  }) => {
    void navigate({
      to: '/drivers',
      search: {
        q: 'q' in next ? next.q : q,
        status: 'status' in next ? next.status : status,
        page: next.page ?? 0,
      },
    });
  };

  return (
    <Card
      title={<PageTitle icon={<IdcardOutlined />}>{FLEET_VI.drivers.title}</PageTitle>}
      extra={
        <Can permission="fleet.write">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              setCreateOpen(true);
            }}
          >
            {FLEET_VI.common.create}
          </Button>
        </Can>
      }
    >
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search
          allowClear
          defaultValue={q ?? ''}
          placeholder={FLEET_VI.drivers.searchPlaceholder}
          style={{ width: 280 }}
          onSearch={(val) => {
            updateFilter({ q: val.trim() || undefined, page: 0 });
          }}
        />
        <Select
          allowClear
          placeholder={FLEET_VI.drivers.allStatuses}
          value={status}
          style={{ width: 200 }}
          options={Object.entries(DRIVER_STATUS).map(([value, meta]) => ({
            value,
            label: meta.label,
          }))}
          onChange={(v: string | undefined) => {
            updateFilter({ status: v, page: 0 });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[driversQuery]} />
      <Table<DriverDto>
        rowKey={(r) => r.id ?? ''}
        loading={driversQuery.isLoading}
        dataSource={displayedItems}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: displayedTotal,
          onChange: (p) => {
            updateFilter({ page: p - 1 });
          },
        }}
        columns={[
          {
            title: FLEET_VI.drivers.employeeCode,
            dataIndex: 'employeeCode',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: FLEET_VI.drivers.fullName,
            dataIndex: 'fullName',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: FLEET_VI.drivers.phone,
            dataIndex: 'phone',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: FLEET_VI.common.status,
            dataIndex: 'status',
            render: (v: string | undefined) => {
              const meta = getStatusMeta(DRIVER_STATUS, v);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          {
            title: FLEET_VI.common.actions,
            render: (_, row) => (
              <RowActions
                primary={{
                  label: FLEET_VI.common.edit,
                  onClick: () => {
                    setEditing(row);
                  },
                  permission: 'fleet.write',
                }}
                more={[
                  {
                    label: FLEET_VI.drivers.documents,
                    onClick: () => {
                      setDocsTarget(row);
                    },
                  },
                  {
                    label: FLEET_VI.drivers.leaves,
                    onClick: () => {
                      setLeavesTarget(row);
                    },
                  },
                ]}
              />
            ),
          },
        ]}
      />

      <CreateDriverDialog
        open={createOpen}
        onClose={() => {
          setCreateOpen(false);
        }}
      />
      <EditDriverDialog
        driver={editing}
        onClose={() => {
          setEditing(null);
        }}
        onConflict={() => {
          setConflictOpen(true);
        }}
      />
      <DriverDocumentsDrawer
        driver={docsTarget}
        onClose={() => {
          setDocsTarget(null);
        }}
      />
      <DriverLeavesDrawer
        driver={leavesTarget}
        onClose={() => {
          setLeavesTarget(null);
        }}
      />

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setEditing(null);
          void qc.invalidateQueries({ queryKey: ['drivers'] });
        }}
      />
    </Card>
  );
}
