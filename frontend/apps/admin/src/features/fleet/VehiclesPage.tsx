import { CarOutlined, PlusOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  daysUntilDate,
  formatDate,
  formatWeightKg,
  getStatusMeta,
  VEHICLE_AVAILABILITY,
} from '@tms/domain';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Col,
  Drawer,
  Form,
  Input,
  InputNumber,
  Modal,
  Row,
  Select,
  Space,
  Switch,
  Table,
  Tag,
} from 'antd';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { FLEET_VI } from './vi';
import { PlateBadge } from '@tms/ui';
import { RowActions } from '../../lib/RowActions';
import { PageTitle } from '../../lib/PageTitle';

type VehicleDto = components['schemas']['VehicleDto'];
type ComplianceDocumentDto = components['schemas']['ComplianceDocumentDto'];
type ComplianceDocumentTypeDto = components['schemas']['ComplianceDocumentTypeDto'];

export const vehicleFormSchema = z.object({
  plate: z.string().trim().min(1, FLEET_VI.vehicles.plateRequired).max(30),
  vehicleTypeId: z.string().min(1, FLEET_VI.vehicles.vehicleTypeRequired),
  ownership: z.enum(['OWNED', 'LEASED']),
  payloadKg: z.number().positive().optional(),
  grossWeightKg: z.number().positive().optional(),
  defaultDriverId: z.string().optional(),
  archived: z.boolean(),
});

export type VehicleFormValues = z.infer<typeof vehicleFormSchema>;

export function toVehicleFormValues(row: VehicleDto): VehicleFormValues {
  return {
    plate: row.plate ?? '',
    vehicleTypeId: row.vehicleTypeId ?? '',
    ownership: row.ownership === 'LEASED' ? 'LEASED' : 'OWNED',
    ...(typeof row.payloadKg === 'number' ? { payloadKg: row.payloadKg } : {}),
    ...(typeof row.grossWeightKg === 'number' ? { grossWeightKg: row.grossWeightKg } : {}),
    ...(row.defaultDriverId ? { defaultDriverId: row.defaultDriverId } : {}),
    archived: Boolean(row.archivedAt),
  };
}

export function toVehicleBody(values: VehicleFormValues) {
  return {
    plate: values.plate,
    vehicleTypeId: values.vehicleTypeId,
    ownership: values.ownership,
    ...(values.payloadKg !== undefined ? { payloadKg: values.payloadKg } : {}),
    ...(values.grossWeightKg !== undefined ? { grossWeightKg: values.grossWeightKg } : {}),
    ...(values.defaultDriverId ? { defaultDriverId: values.defaultDriverId } : {}),
  };
}

const availabilitySchema = z.object({
  availability: z.enum(['AVAILABLE', 'MAINTENANCE', 'SUSPENDED']),
  note: z.string().max(300).optional(),
});

const docSchema = z.object({
  docType: z.string().min(1),
  docNo: z.string().optional(),
  issuedOn: z.string().optional(),
  expiresOn: z.string().optional(),
});

function expiryTag(expiresOn: string | undefined) {
  if (!expiresOn) {
    return null;
  }
  const days = daysUntilDate(expiresOn);
  if (days < 0) {
    return <Tag color="error">{FLEET_VI.vehicles.expiryExpired}</Tag>;
  }
  if (days <= 15) {
    return <Tag color="orange">{FLEET_VI.vehicles.expirySoon}</Tag>;
  }
  if (days <= 30) {
    return <Tag color="gold">{FLEET_VI.vehicles.expirySoon}</Tag>;
  }
  return <Tag color="success">{FLEET_VI.vehicles.expiryValid}</Tag>;
}

export interface VehiclesPageProps {
  readonly q?: string | undefined;
  readonly kind?: string | undefined;
  readonly availability?: string | undefined;
  readonly page: number;
}

export function VehiclesPage({ q, kind, availability, page }: VehiclesPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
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

  const docsQuery = useQuery({
    queryKey: ['vehicle-docs', docsTarget?.id],
    enabled: Boolean(docsTarget?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/vehicles/{id}/documents', {
          params: { path: { id: docsTarget?.id ?? '' } },
        }),
      ),
  });

  const form = useForm<VehicleFormValues>({
    resolver: zodResolver(vehicleFormSchema),
    defaultValues: { plate: '', vehicleTypeId: '', ownership: 'OWNED', archived: false },
  });

  const availForm = useForm<z.infer<typeof availabilitySchema>>({
    resolver: zodResolver(availabilitySchema),
    defaultValues: { availability: 'AVAILABLE' },
  });

  const docForm = useForm<z.infer<typeof docSchema>>({
    resolver: zodResolver(docSchema),
    defaultValues: { docType: 'INSPECTION' },
  });

  const saveMutation = useMutation({
    mutationFn: async (values: VehicleFormValues) => {
      const base = toVehicleBody(values);
      if (editing?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/vehicles/{id}', {
            params: { path: { id: editing.id } },
            body: {
              ...base,
              // PUT ghi đè cả bản ghi: giữ chi nhánh mà biểu mẫu không sửa.
              ...(editing.branchId ? { branchId: editing.branchId } : {}),
              archived: values.archived,
              version: editing.version ?? 0,
            },
          }),
        );
      }
      return unwrapResponse(await api.POST('/api/v1/vehicles', { body: base }));
    },
    onSuccess: async () => {
      void message.success(editing ? FLEET_VI.common.savedSuccess : FLEET_VI.common.createdSuccess);
      setModalOpen(false);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['vehicles'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const availMutation = useMutation({
    mutationFn: async (values: z.infer<typeof availabilitySchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/vehicles/{id}/availability', {
          params: { path: { id: availTarget?.id ?? '' } },
          body: {
            availability: values.availability,
            ...(values.note ? { note: values.note } : {}),
            version: availTarget?.version ?? 0,
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.savedSuccess);
      setAvailTarget(null);
      await qc.invalidateQueries({ queryKey: ['vehicles'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const addDocMutation = useMutation({
    mutationFn: async (values: z.infer<typeof docSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/vehicles/{id}/documents', {
          params: { path: { id: docsTarget?.id ?? '' } },
          body: {
            docType: values.docType,
            ...(values.docNo ? { docNo: values.docNo } : {}),
            ...(values.issuedOn ? { issuedOn: values.issuedOn } : {}),
            ...(values.expiresOn ? { expiresOn: values.expiresOn } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      docForm.reset({ docType: 'INSPECTION' });
      await qc.invalidateQueries({ queryKey: ['vehicle-docs', docsTarget?.id] });
    },
  });

  const driversQuery = useQuery({
    queryKey: ['drivers', 'options'],
    enabled: modalOpen,
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers', { params: { query: { page: 0, size: 200 } } }),
      ),
  });

  const driverOptions = (driversQuery.data?.items ?? []).map((d) => ({
    value: d.id ?? '',
    label: d.fullName ?? d.employeeCode ?? '',
  }));

  const vtOptions = (vehicleTypesQuery.data ?? []).map((vt) => ({
    value: vt.id ?? '',
    label: `${vt.code ?? ''} — ${vt.name ?? ''}`,
  }));
  const vtNameMap = new Map(
    (vehicleTypesQuery.data ?? []).map((vt) => [vt.id ?? '', vt.name ?? vt.code ?? '']),
  );
  const docTypeNameMap = new Map(
    (docTypesQuery.data ?? []).map((t) => [t.code ?? '', t.name ?? t.code ?? '']),
  );

  const vehicleDocTypeOptions = (docTypesQuery.data ?? [])
    .filter((t) => t.ownerType === 'VEHICLE' && !t.archivedAt)
    .map((t) => ({ value: t.code ?? '', label: t.name ?? t.code ?? '' }));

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
                saveMutation.reset();
                setEditing(null);
                form.reset({ plate: '', vehicleTypeId: '', ownership: 'OWNED', archived: false });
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
                    saveMutation.reset();
                    setEditing(row);
                    form.reset(toVehicleFormValues(row));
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
                      availMutation.reset();
                      setAvailTarget(row);
                      availForm.reset({
                        availability:
                          row.availability === 'MAINTENANCE' || row.availability === 'SUSPENDED'
                            ? row.availability
                            : 'AVAILABLE',
                        ...(row.availabilityNote ? { note: row.availabilityNote } : {}),
                      });
                    },
                    permission: 'fleet.status',
                  },
                ]}
              />
            ),
          },
        ]}
      />

      <Modal
        open={modalOpen}
        title={editing ? FLEET_VI.vehicles.editTitle : FLEET_VI.vehicles.createTitle}
        okText={editing ? FLEET_VI.common.save : FLEET_VI.common.create}
        cancelText={FLEET_VI.common.cancel}
        confirmLoading={saveMutation.isPending}
        onCancel={() => {
          setModalOpen(false);
        }}
        onOk={() => {
          void form.handleSubmit((v) => {
            saveMutation.mutate(v);
          })();
        }}
      >
        <FieldErrorsAlert
          problem={saveMutation.error instanceof ApiError ? saveMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item
            label={FLEET_VI.vehicles.plate}
            validateStatus={form.formState.errors.plate ? 'error' : ''}
            help={form.formState.errors.plate?.message}
          >
            <Controller
              name="plate"
              control={form.control}
              render={({ field }) => <Input {...field} />}
            />
          </Form.Item>
          <Form.Item
            label={FLEET_VI.vehicles.vehicleType}
            validateStatus={form.formState.errors.vehicleTypeId ? 'error' : ''}
            help={form.formState.errors.vehicleTypeId?.message}
          >
            <Controller
              name="vehicleTypeId"
              control={form.control}
              render={({ field }) => <Select {...field} options={vtOptions} />}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.vehicles.ownership}>
            <Controller
              name="ownership"
              control={form.control}
              render={({ field }) => (
                <Select
                  {...field}
                  options={Object.entries(FLEET_VI.vehicles.ownerships).map(([value, label]) => ({
                    value,
                    label,
                  }))}
                />
              )}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.vehicles.defaultDriver} htmlFor="vehicle-default-driver">
            <Controller
              name="defaultDriverId"
              control={form.control}
              render={({ field }) => (
                <Select
                  id="vehicle-default-driver"
                  allowClear
                  showSearch={{ optionFilterProp: 'label' }}
                  loading={driversQuery.isLoading}
                  value={field.value ?? null}
                  onChange={(value: string | undefined) => {
                    field.onChange(value);
                  }}
                  options={driverOptions}
                />
              )}
            />
          </Form.Item>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item
                label={FLEET_VI.vehicles.payloadKg}
                validateStatus={form.formState.errors.payloadKg ? 'error' : ''}
                help={form.formState.errors.payloadKg ? FLEET_VI.common.invalidNumber : undefined}
              >
                <Controller
                  name="payloadKg"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      min={1}
                      value={field.value ?? null}
                      onChange={(v) => {
                        field.onChange(v ?? undefined);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item
                label={FLEET_VI.vehicles.grossWeightKg}
                validateStatus={form.formState.errors.grossWeightKg ? 'error' : ''}
                help={
                  form.formState.errors.grossWeightKg ? FLEET_VI.common.invalidNumber : undefined
                }
              >
                <Controller
                  name="grossWeightKg"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      min={1}
                      value={field.value ?? null}
                      onChange={(v) => {
                        field.onChange(v ?? undefined);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
          </Row>
          {editing && (
            <Form.Item label={FLEET_VI.common.archived}>
              <Controller
                name="archived"
                control={form.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
          )}
        </Form>
      </Modal>

      <Modal
        open={availTarget !== null}
        title={`${FLEET_VI.vehicles.availabilityTitle}: ${availTarget?.plate ?? ''}`}
        okText={FLEET_VI.common.save}
        cancelText={FLEET_VI.common.cancel}
        confirmLoading={availMutation.isPending}
        onCancel={() => {
          setAvailTarget(null);
        }}
        onOk={() => {
          void availForm.handleSubmit((v) => {
            availMutation.mutate(v);
          })();
        }}
      >
        <FieldErrorsAlert
          problem={availMutation.error instanceof ApiError ? availMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item label={FLEET_VI.vehicles.availability}>
            <Controller
              name="availability"
              control={availForm.control}
              render={({ field }) => (
                <Select
                  {...field}
                  options={Object.entries(VEHICLE_AVAILABILITY).map(([value, meta]) => ({
                    value,
                    label: meta.label,
                  }))}
                />
              )}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.vehicles.note}>
            <Controller
              name="note"
              control={availForm.control}
              render={({ field }) => (
                <Input.TextArea {...field} value={field.value ?? ''} rows={3} />
              )}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer
        open={docsTarget !== null}
        size="large"
        title={`${FLEET_VI.vehicles.documentsTitle}: ${docsTarget?.plate ?? ''}`}
        onClose={() => {
          setDocsTarget(null);
        }}
      >
        <Can permission="fleet.write">
          <Card size="small" title={FLEET_VI.vehicles.addDocument} style={{ marginBottom: 16 }}>
            <FieldErrorsAlert
              problem={
                addDocMutation.error instanceof ApiError ? addDocMutation.error.problem : null
              }
            />
            <Form
              layout="inline"
              onFinish={() => {
                void docForm.handleSubmit((v) => {
                  addDocMutation.mutate(v);
                })();
              }}
            >
              <Form.Item>
                <Controller
                  name="docType"
                  control={docForm.control}
                  render={({ field }) => (
                    <Select {...field} style={{ width: 200 }} options={vehicleDocTypeOptions} />
                  )}
                />
              </Form.Item>
              <Form.Item>
                <Controller
                  name="docNo"
                  control={docForm.control}
                  render={({ field }) => (
                    <Input
                      {...field}
                      value={field.value ?? ''}
                      placeholder={FLEET_VI.vehicles.docNo}
                    />
                  )}
                />
              </Form.Item>
              <Form.Item>
                <Controller
                  name="expiresOn"
                  control={docForm.control}
                  render={({ field }) => (
                    <Input
                      {...field}
                      value={field.value ?? ''}
                      type="date"
                      style={{ width: 160 }}
                    />
                  )}
                />
              </Form.Item>
              <Form.Item>
                <Button type="primary" htmlType="submit" loading={addDocMutation.isPending}>
                  {FLEET_VI.common.create}
                </Button>
              </Form.Item>
            </Form>
          </Card>
        </Can>
        <Table<ComplianceDocumentDto>
          rowKey={(r) => r.id ?? ''}
          loading={docsQuery.isLoading}
          dataSource={docsQuery.data ?? []}
          pagination={false}
          columns={[
            {
              title: FLEET_VI.vehicles.docType,
              dataIndex: 'docType',
              render: (v: string | undefined) => (v ? (docTypeNameMap.get(v) ?? v) : '—'),
            },
            {
              title: FLEET_VI.vehicles.docNo,
              dataIndex: 'docNo',
              render: (v: string | undefined) => v ?? '—',
            },
            {
              title: FLEET_VI.vehicles.expiresOn,
              dataIndex: 'expiresOn',
              render: (v: string | undefined) => (
                <Space>
                  <span>{formatDate(v)}</span>
                  {expiryTag(v)}
                </Space>
              ),
            },
          ]}
        />
      </Drawer>

      <Drawer
        open={docTypesOpen}
        size="large"
        title={FLEET_VI.vehicles.docTypesTitle}
        onClose={() => {
          setDocTypesOpen(false);
        }}
      >
        <Table<ComplianceDocumentTypeDto>
          rowKey={(r) => r.id ?? ''}
          loading={docTypesQuery.isLoading}
          dataSource={docTypesQuery.data ?? []}
          pagination={false}
          columns={[
            { title: FLEET_VI.vehicles.docType, dataIndex: 'code' },
            { title: FLEET_VI.vehicles.note, dataIndex: 'name' },
            {
              title: FLEET_VI.ownerType,
              dataIndex: 'ownerType',
              render: (v: string | undefined) =>
                v === 'DRIVER'
                  ? FLEET_VI.ownerDriver
                  : v === 'VEHICLE'
                    ? FLEET_VI.ownerVehicle
                    : (v ?? '—'),
            },
          ]}
        />
      </Drawer>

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
