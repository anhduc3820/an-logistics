import { IdcardOutlined, PlusOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { DRIVER_STATUS, formatDate, getStatusMeta } from '@tms/domain';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Drawer,
  Form,
  Input,
  Modal,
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
import { driverAccountOptions } from './driverAccounts';
import { FLEET_VI } from './vi';
import { RowActions } from '../../lib/RowActions';
import { PageTitle } from '../../lib/PageTitle';

type DriverDto = components['schemas']['DriverDto'];
type ComplianceDocumentDto = components['schemas']['ComplianceDocumentDto'];
type DriverLeaveDto = components['schemas']['DriverLeaveDto'];

const createDriverSchema = z.object({
  userId: z.string().trim().min(1, FLEET_VI.drivers.userIdRequired),
  employeeCode: z.string().max(40).optional(),
});

const editDriverSchema = z.object({
  employeeCode: z.string().max(40).optional(),
  status: z.enum(['ACTIVE', 'SUSPENDED']),
  statusNote: z.string().max(300).optional(),
  archived: z.boolean(),
});

const licenseSchema = z.object({
  docNo: z.string().optional(),
  expiresOn: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  licenseScheme: z.enum(['LAW_2024', 'LEGACY_2017']),
  licenseClasses: z.array(z.string()).min(1),
});

const leaveSchema = z.object({
  fromDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  toDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  note: z.string().max(300).optional(),
});

const LICENSE_CLASS_OPTIONS = ['B', 'B2', 'C1', 'C', 'BE', 'C1E', 'CE', 'FB2', 'FC'].map((c) => ({
  value: c,
  label: c,
}));

export interface DriversPageProps {
  readonly q?: string | undefined;
  readonly status?: string | undefined;
  readonly page: number;
}

export function DriversPage({ q, status, page }: DriversPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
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

  const docsQuery = useQuery({
    queryKey: ['driver-docs', docsTarget?.id],
    enabled: Boolean(docsTarget?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers/{id}/documents', {
          params: { path: { id: docsTarget?.id ?? '' } },
        }),
      ),
  });

  const leavesQuery = useQuery({
    queryKey: ['driver-leaves', leavesTarget?.id],
    enabled: Boolean(leavesTarget?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers/{id}/leaves', {
          params: { path: { id: leavesTarget?.id ?? '' } },
        }),
      ),
  });

  const accountsQuery = useQuery({
    queryKey: ['users', 'driver-accounts'],
    enabled: createOpen,
    queryFn: async () => {
      const [users, drivers] = await Promise.all([
        api.GET('/api/v1/users', { params: { query: { status: 'ACTIVE', size: 200 } } }),
        api.GET('/api/v1/drivers', { params: { query: { includeArchived: true, size: 200 } } }),
      ]);
      return driverAccountOptions(
        unwrapResponse(users).items ?? [],
        unwrapResponse(drivers).items ?? [],
      );
    },
  });

  const createForm = useForm<z.infer<typeof createDriverSchema>>({
    resolver: zodResolver(createDriverSchema),
    defaultValues: { userId: '' },
  });
  const editForm = useForm<z.infer<typeof editDriverSchema>>({
    resolver: zodResolver(editDriverSchema),
    defaultValues: { status: 'ACTIVE', archived: false },
  });
  const licenseForm = useForm<z.infer<typeof licenseSchema>>({
    resolver: zodResolver(licenseSchema),
    defaultValues: { expiresOn: '2030-01-01', licenseScheme: 'LAW_2024', licenseClasses: ['C1'] },
  });
  const leaveForm = useForm<z.infer<typeof leaveSchema>>({
    resolver: zodResolver(leaveSchema),
    defaultValues: { fromDate: '2026-07-01', toDate: '2026-07-02' },
  });

  const createMutation = useMutation({
    mutationFn: async (values: z.infer<typeof createDriverSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/drivers', {
          body: {
            userId: values.userId,
            ...(values.employeeCode ? { employeeCode: values.employeeCode } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      setCreateOpen(false);
      createForm.reset();
      await qc.invalidateQueries({ queryKey: ['drivers'] });
    },
  });

  const updateMutation = useMutation({
    mutationFn: async (values: z.infer<typeof editDriverSchema>) =>
      unwrapResponse(
        await api.PUT('/api/v1/drivers/{id}', {
          params: { path: { id: editing?.id ?? '' } },
          body: {
            ...(values.employeeCode ? { employeeCode: values.employeeCode } : {}),
            status: values.status,
            ...(values.statusNote ? { statusNote: values.statusNote } : {}),
            archived: values.archived,
            version: editing?.version ?? 0,
          },
        }),
      ),
    onSuccess: async (_, values) => {
      void message.success(FLEET_VI.common.savedSuccess);
      if (
        (values.status !== 'ACTIVE' || values.archived) &&
        editing?.status === 'ACTIVE' &&
        !editing.archivedAt
      ) {
        void message.warning(FLEET_VI.drivers.openTripsWarning, 8);
      }
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['drivers'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const addLicenseMutation = useMutation({
    mutationFn: async (values: z.infer<typeof licenseSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/drivers/{id}/documents', {
          params: { path: { id: docsTarget?.id ?? '' } },
          body: {
            docType: 'DRIVER_LICENSE',
            ...(values.docNo ? { docNo: values.docNo } : {}),
            expiresOn: values.expiresOn,
            licenseScheme: values.licenseScheme,
            licenseClasses: values.licenseClasses,
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      await qc.invalidateQueries({ queryKey: ['driver-docs', docsTarget?.id] });
    },
  });

  const addLeaveMutation = useMutation({
    mutationFn: async (values: z.infer<typeof leaveSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/drivers/{id}/leaves', {
          params: { path: { id: leavesTarget?.id ?? '' } },
          body: {
            fromDate: values.fromDate,
            toDate: values.toDate,
            ...(values.note ? { note: values.note } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      await qc.invalidateQueries({ queryKey: ['driver-leaves', leavesTarget?.id] });
    },
  });

  return (
    <Card
      title={<PageTitle icon={<IdcardOutlined />}>{FLEET_VI.drivers.title}</PageTitle>}
      extra={
        <Can permission="fleet.write">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              createMutation.reset();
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
                    updateMutation.reset();
                    setEditing(row);
                    editForm.reset({
                      ...(row.employeeCode ? { employeeCode: row.employeeCode } : {}),
                      status: row.status === 'SUSPENDED' ? 'SUSPENDED' : 'ACTIVE',
                      ...(row.statusNote ? { statusNote: row.statusNote } : {}),
                      archived: Boolean(row.archivedAt),
                    });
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

      <Modal
        open={createOpen}
        title={FLEET_VI.drivers.createTitle}
        okText={FLEET_VI.common.create}
        cancelText={FLEET_VI.common.cancel}
        confirmLoading={createMutation.isPending}
        onCancel={() => {
          setCreateOpen(false);
        }}
        onOk={() => {
          void createForm.handleSubmit((v) => {
            createMutation.mutate(v);
          })();
        }}
      >
        <FieldErrorsAlert
          problem={createMutation.error instanceof ApiError ? createMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item
            label={FLEET_VI.drivers.userId}
            validateStatus={createForm.formState.errors.userId ? 'error' : ''}
            help={createForm.formState.errors.userId?.message}
          >
            <Controller
              name="userId"
              control={createForm.control}
              render={({ field }) => (
                <Select
                  showSearch={{ optionFilterProp: 'label' }}
                  value={field.value || null}
                  loading={accountsQuery.isLoading}
                  options={accountsQuery.data ?? []}
                  placeholder={FLEET_VI.drivers.userIdPlaceholder}
                  notFoundContent={
                    accountsQuery.isError
                      ? FLEET_VI.drivers.accountsForbidden
                      : FLEET_VI.drivers.noAccounts
                  }
                  onChange={(v: string) => {
                    field.onChange(v);
                  }}
                />
              )}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.drivers.employeeCode}>
            <Controller
              name="employeeCode"
              control={createForm.control}
              render={({ field }) => <Input {...field} value={field.value ?? ''} />}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={editing !== null}
        title={FLEET_VI.drivers.editTitle}
        okText={FLEET_VI.common.save}
        cancelText={FLEET_VI.common.cancel}
        confirmLoading={updateMutation.isPending}
        onCancel={() => {
          setEditing(null);
        }}
        onOk={() => {
          void editForm.handleSubmit((v) => {
            updateMutation.mutate(v);
          })();
        }}
      >
        <FieldErrorsAlert
          problem={updateMutation.error instanceof ApiError ? updateMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item label={FLEET_VI.drivers.employeeCode}>
            <Controller
              name="employeeCode"
              control={editForm.control}
              render={({ field }) => <Input {...field} value={field.value ?? ''} />}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.common.status}>
            <Controller
              name="status"
              control={editForm.control}
              render={({ field }) => (
                <Select
                  {...field}
                  options={Object.entries(DRIVER_STATUS).map(([value, meta]) => ({
                    value,
                    label: meta.label,
                  }))}
                />
              )}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.drivers.statusNote}>
            <Controller
              name="statusNote"
              control={editForm.control}
              render={({ field }) => <Input {...field} value={field.value ?? ''} />}
            />
          </Form.Item>
          <Form.Item label={FLEET_VI.common.archived}>
            <Controller
              name="archived"
              control={editForm.control}
              render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer
        open={docsTarget !== null}
        size="large"
        title={`${FLEET_VI.drivers.documentsTitle}: ${docsTarget?.fullName ?? ''}`}
        onClose={() => {
          setDocsTarget(null);
        }}
      >
        <Can permission="fleet.write">
          <Card size="small" style={{ marginBottom: 16 }}>
            <FieldErrorsAlert
              problem={
                addLicenseMutation.error instanceof ApiError
                  ? addLicenseMutation.error.problem
                  : null
              }
            />
            <Form
              layout="vertical"
              onFinish={() => {
                void licenseForm.handleSubmit((v) => {
                  addLicenseMutation.mutate(v);
                })();
              }}
            >
              <Form.Item label={FLEET_VI.drivers.licenseScheme}>
                <Controller
                  name="licenseScheme"
                  control={licenseForm.control}
                  render={({ field }) => (
                    <Select
                      {...field}
                      options={Object.entries(FLEET_VI.drivers.schemes).map(([value, label]) => ({
                        value,
                        label,
                      }))}
                    />
                  )}
                />
              </Form.Item>
              <Form.Item label={FLEET_VI.drivers.licenseClasses}>
                <Controller
                  name="licenseClasses"
                  control={licenseForm.control}
                  render={({ field }) => (
                    <Select {...field} mode="multiple" options={LICENSE_CLASS_OPTIONS} />
                  )}
                />
              </Form.Item>
              <Space>
                <Form.Item label={FLEET_VI.vehicles.docNo}>
                  <Controller
                    name="docNo"
                    control={licenseForm.control}
                    render={({ field }) => <Input {...field} value={field.value ?? ''} />}
                  />
                </Form.Item>
                <Form.Item label={FLEET_VI.vehicles.expiresOn}>
                  <Controller
                    name="expiresOn"
                    control={licenseForm.control}
                    render={({ field }) => <Input {...field} type="date" />}
                  />
                </Form.Item>
              </Space>
              <Button type="primary" htmlType="submit" loading={addLicenseMutation.isPending}>
                {FLEET_VI.vehicles.addDocument}
              </Button>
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
              render: (v: string | undefined) =>
                v === 'DRIVER_LICENSE' ? FLEET_VI.drivers.driverLicenseLabel : (v ?? '—'),
            },
            {
              title: FLEET_VI.drivers.licenseScheme,
              dataIndex: 'licenseScheme',
              render: (v: string | undefined) =>
                v && v in FLEET_VI.drivers.schemes
                  ? FLEET_VI.drivers.schemes[v as keyof typeof FLEET_VI.drivers.schemes]
                  : (v ?? '—'),
            },
            {
              title: FLEET_VI.drivers.licenseClasses,
              dataIndex: 'licenseClasses',
              render: (arr: string[] | undefined) => (
                <Space>
                  {(arr ?? []).map((c) => (
                    <Tag key={c} color="blue">
                      {c}
                    </Tag>
                  ))}
                </Space>
              ),
            },
            {
              title: FLEET_VI.vehicles.expiresOn,
              dataIndex: 'expiresOn',
              render: (v: string | undefined) => formatDate(v),
            },
          ]}
        />
      </Drawer>

      <Drawer
        open={leavesTarget !== null}
        size="large"
        title={`${FLEET_VI.drivers.leavesTitle}: ${leavesTarget?.fullName ?? ''}`}
        onClose={() => {
          setLeavesTarget(null);
        }}
      >
        <Can permission="fleet.status">
          <Card size="small" title={FLEET_VI.drivers.addLeave} style={{ marginBottom: 16 }}>
            <FieldErrorsAlert
              problem={
                addLeaveMutation.error instanceof ApiError ? addLeaveMutation.error.problem : null
              }
            />
            <Form
              layout="inline"
              onFinish={() => {
                void leaveForm.handleSubmit((v) => {
                  addLeaveMutation.mutate(v);
                })();
              }}
            >
              <Form.Item label={FLEET_VI.drivers.fromDate}>
                <Controller
                  name="fromDate"
                  control={leaveForm.control}
                  render={({ field }) => <Input {...field} type="date" style={{ width: 160 }} />}
                />
              </Form.Item>
              <Form.Item label={FLEET_VI.drivers.toDate}>
                <Controller
                  name="toDate"
                  control={leaveForm.control}
                  render={({ field }) => <Input {...field} type="date" style={{ width: 160 }} />}
                />
              </Form.Item>
              <Form.Item>
                <Controller
                  name="note"
                  control={leaveForm.control}
                  render={({ field }) => (
                    <Input
                      {...field}
                      value={field.value ?? ''}
                      placeholder={FLEET_VI.vehicles.note}
                    />
                  )}
                />
              </Form.Item>
              <Form.Item>
                <Button type="primary" htmlType="submit" loading={addLeaveMutation.isPending}>
                  {FLEET_VI.common.create}
                </Button>
              </Form.Item>
            </Form>
          </Card>
        </Can>
        <Table<DriverLeaveDto>
          rowKey={(r) => r.id ?? ''}
          loading={leavesQuery.isLoading}
          dataSource={leavesQuery.data ?? []}
          pagination={false}
          columns={[
            {
              title: FLEET_VI.drivers.fromDate,
              dataIndex: 'fromDate',
              render: (v: string | undefined) => formatDate(v),
            },
            {
              title: FLEET_VI.drivers.toDate,
              dataIndex: 'toDate',
              render: (v: string | undefined) => formatDate(v),
            },
            {
              title: FLEET_VI.vehicles.note,
              dataIndex: 'note',
              render: (v: string | undefined) => v ?? '—',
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
          setEditing(null);
          void qc.invalidateQueries({ queryKey: ['drivers'] });
        }}
      />
    </Card>
  );
}
