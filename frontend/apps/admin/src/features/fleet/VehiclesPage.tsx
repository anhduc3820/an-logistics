import { CarOutlined, PlusOutlined } from '@ant-design/icons';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { type components, unwrapResponse } from '@tms/api-client';
import { formatWeightKg, getStatusMeta, VEHICLE_AVAILABILITY } from '@tms/domain';
import { Can, VersionConflictModal } from '@tms/ui';
import { Button, Card, Input, Select, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { DocumentTypesDrawer } from './DocumentTypesDrawer';
import { VehicleAvailabilityDialog } from './VehicleAvailabilityDialog';
import { VehicleDocumentsDrawer } from './VehicleDocumentsDrawer';
import { VehicleFormDialog } from './VehicleFormDialog';
import { FLEET_VI } from './vi';
import { PlateBadge } from '@tms/ui';
import { RowActions } from '../../lib/RowActions';
import { PageTitle } from '../../lib/PageTitle';

type VehicleDto = components['schemas']['VehicleDto'];

export { toVehicleBody, toVehicleFormValues, vehicleFormSchema } from './vehicleForm';

export interface VehiclesPageProps {
  readonly q?: string | undefined;
  readonly kind?: string | undefined;
  readonly availability?: string | undefined;
  readonly page: number;
}

export function VehiclesPage({ q, kind, availability, page }: VehiclesPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<VehicleDto | null>(null);
  const [availTarget, setAvailTarget] = useState<VehicleDto | null>(null);
  const [docsTarget, setDocsTarget] = useState<VehicleDto | null>(null);
  const [docTypesOpen, setDocTypesOpen] = useState(false);
  const [conflictOpen, setConflictOpen] = useState(false);

  const vehiclesQuery = useQuery({
    queryKey: ['vehicles', { q, kind, availability, page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/vehicles', {
          params: {
            query: {
              ...(q ? { q } : {}),
              ...(kind ? { kind } : {}),
              ...(availability ? { availability } : {}),
              includeArchived: true,
              page,
              size: 20,
            },
          },
        }),
      ),
  });

  const vehicleTypesQuery = useQuery({
    queryKey: ['vehicle-types'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/vehicle-types')),
  });

  const docTypesQuery = useQuery({
    queryKey: ['compliance-doc-types'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/compliance-document-types')),
  });

  const vtOptions = (vehicleTypesQuery.data ?? []).map((vt) => ({
    value: vt.id ?? '',
    label: `${vt.code ?? ''} — ${vt.name ?? ''}`,
  }));
  const vtNameMap = new Map(
    (vehicleTypesQuery.data ?? []).map((vt) => [vt.id ?? '', vt.name ?? vt.code ?? '']),
  );
  const updateFilter = (next: {
    q?: string | undefined;
    kind?: string | undefined;
    availability?: string | undefined;
    page?: number;
  }) => {
    void navigate({
      to: '/vehicles',
      search: {
        q: 'q' in next ? next.q : q,
        kind: 'kind' in next ? next.kind : kind,
        availability: 'availability' in next ? next.availability : availability,
        page: next.page ?? 0,
      },
    });
  };

  return (
    <Card
      title={<PageTitle icon={<CarOutlined />}>{FLEET_VI.vehicles.title}</PageTitle>}
      extra={
        <Space>
          <Button
            onClick={() => {
              setDocTypesOpen(true);
            }}
          >
            {FLEET_VI.vehicles.docTypesButton}
          </Button>
          <Can permission="fleet.write">
            <Button
              type="primary"
              icon={<PlusOutlined aria-hidden />}
              onClick={() => {
                setEditing(null);
                setModalOpen(true);
              }}
            >
              {FLEET_VI.common.create}
            </Button>
          </Can>
        </Space>
      }
    >
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search
          allowClear
          defaultValue={q ?? ''}
          placeholder={FLEET_VI.vehicles.searchPlaceholder}
          style={{ width: 220 }}
          onSearch={(val) => {
            updateFilter({ q: val.trim() || undefined, page: 0 });
          }}
        />
        <Select
          allowClear
          placeholder={FLEET_VI.vehicles.allKinds}
          value={kind}
          style={{ width: 200 }}
          options={Object.entries(FLEET_VI.vehicles.kinds).map(([value, label]) => ({
            value,
            label,
          }))}
          onChange={(v: string | undefined) => {
            updateFilter({ kind: v, page: 0 });
          }}
        />
        <Select
          allowClear
          placeholder={FLEET_VI.vehicles.allAvailability}
          value={availability}
          style={{ width: 180 }}
          options={Object.entries(VEHICLE_AVAILABILITY).map(([value, meta]) => ({
            value,
            label: meta.label,
          }))}
          onChange={(v: string | undefined) => {
            updateFilter({ availability: v, page: 0 });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[vehiclesQuery]} />
      <Table<VehicleDto>
        rowKey={(r) => r.id ?? ''}
        loading={vehiclesQuery.isLoading}
        dataSource={vehiclesQuery.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: vehiclesQuery.data?.total ?? 0,
          onChange: (p) => {
            updateFilter({ page: p - 1 });
          },
        }}
        columns={[
          { title: FLEET_VI.vehicles.plate, render: (_, row) => <PlateBadge plate={row.plate} /> },
          {
            title: FLEET_VI.vehicles.kind,
            dataIndex: 'kind',
            render: (k: string | undefined) => (k ? (FLEET_VI.vehicles.kinds[k] ?? k) : '—'),
          },
          {
            title: FLEET_VI.vehicles.vehicleType,
            dataIndex: 'vehicleTypeId',
            render: (id: string | undefined) => (id ? (vtNameMap.get(id) ?? '—') : '—'),
          },
          {
            title: FLEET_VI.vehicles.payloadKg,
            dataIndex: 'payloadKg',
            render: (v: number | undefined) => formatWeightKg(v),
          },
          {
            title: FLEET_VI.vehicles.grossWeightKg,
            dataIndex: 'grossWeightKg',
            render: (v: number | undefined) => formatWeightKg(v),
          },
          {
            title: FLEET_VI.vehicles.availability,
            dataIndex: 'availability',
            render: (v: string | undefined) => {
              const meta = getStatusMeta(VEHICLE_AVAILABILITY, v);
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
                    setModalOpen(true);
                  },
                  permission: 'fleet.write',
                }}
                more={[
                  {
                    label: FLEET_VI.vehicles.documents,
                    onClick: () => {
                      setDocsTarget(row);
                    },
                  },
                  {
                    label: FLEET_VI.vehicles.changeAvailability,
                    onClick: () => {
                      setAvailTarget(row);
                    },
                    permission: 'fleet.status',
                  },
                ]}
              />
            ),
          },
        ]}
      />

      <VehicleFormDialog
        open={modalOpen}
        vehicle={editing}
        vehicleTypeOptions={vtOptions}
        onClose={() => {
          setModalOpen(false);
        }}
        onSaved={() => {
          setModalOpen(false);
          setEditing(null);
        }}
        onConflict={() => {
          setConflictOpen(true);
        }}
      />
      <VehicleAvailabilityDialog
        vehicle={availTarget}
        onClose={() => {
          setAvailTarget(null);
        }}
        onConflict={() => {
          setConflictOpen(true);
        }}
      />
      <VehicleDocumentsDrawer
        vehicle={docsTarget}
        docTypes={docTypesQuery.data ?? []}
        onClose={() => {
          setDocsTarget(null);
        }}
      />
      <DocumentTypesDrawer
        open={docTypesOpen}
        loading={docTypesQuery.isLoading}
        docTypes={docTypesQuery.data ?? []}
        onClose={() => {
          setDocTypesOpen(false);
        }}
      />

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setModalOpen(false);
          setAvailTarget(null);
          void qc.invalidateQueries({ queryKey: ['vehicles'] });
        }}
      />
    </Card>
  );
}
