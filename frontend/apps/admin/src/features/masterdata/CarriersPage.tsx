import { PlusOutlined, TeamOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { Can, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Drawer,
  Form,
  Input,
  Modal,
  Space,
  Switch,
  Table,
  Tabs,
  Tag,
} from 'antd';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { MASTERDATA_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

type CarrierView = components['schemas']['CarrierView'];
type CarrierVehicleView = components['schemas']['CarrierVehicleView'];
type CarrierDriverView = components['schemas']['CarrierDriverView'];

const carrierSchema = z.object({
  code: z.string().trim().min(1, MASTERDATA_VI.common.codeRequired).max(40),
  name: z.string().trim().min(1, MASTERDATA_VI.common.nameRequired).max(200),
  taxCode: z.string().max(40).optional(),
  contactName: z.string().max(120).optional(),
  contactPhone: z.string().max(30).optional(),
  archived: z.boolean(),
});

const vehicleSchema = z.object({
  plate: z.string().trim().min(1, MASTERDATA_VI.carriers.plateRequired).max(30),
});

const driverSchema = z.object({
  fullName: z.string().trim().min(1, MASTERDATA_VI.common.nameRequired).max(120),
  phone: z.string().max(30).optional(),
});

export function CarriersPage() {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<CarrierView | null>(null);
  const [selected, setSelected] = useState<CarrierView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const query = useQuery({
    queryKey: ['carriers'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/carriers', { params: { query: { includeArchived: true } } }),
      ),
  });

  const detailQuery = useQuery({
    queryKey: ['carrier-detail', selected?.id],
    enabled: Boolean(selected?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/carriers/{id}', { params: { path: { id: selected?.id ?? '' } } }),
      ),
  });

  const form = useForm<z.infer<typeof carrierSchema>>({
    resolver: zodResolver(carrierSchema),
    defaultValues: { code: '', name: '', archived: false },
  });
  const vehicleForm = useForm<z.infer<typeof vehicleSchema>>({
    resolver: zodResolver(vehicleSchema),
    defaultValues: { plate: '' },
  });
  const driverForm = useForm<z.infer<typeof driverSchema>>({
    resolver: zodResolver(driverSchema),
    defaultValues: { fullName: '' },
  });

  const saveMutation = useMutation({
    mutationFn: async (values: z.infer<typeof carrierSchema>) => {
      const base = {
        code: values.code,
        name: values.name,
        ...(values.taxCode ? { taxCode: values.taxCode } : {}),
        ...(values.contactName ? { contactName: values.contactName } : {}),
        ...(values.contactPhone ? { contactPhone: values.contactPhone } : {}),
      };
      if (editing?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/carriers/{id}', {
            params: { path: { id: editing.id } },
            body: { ...base, archived: values.archived, version: editing.version ?? 0 },
          }),
        );
      }
      return unwrapResponse(await api.POST('/api/v1/carriers', { body: base }));
    },
    onSuccess: async () => {
      void message.success(
        editing ? MASTERDATA_VI.common.savedSuccess : MASTERDATA_VI.common.createdSuccess,
      );
      setModalOpen(false);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['carriers'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const addVehicleMutation = useMutation({
    mutationFn: async (values: z.infer<typeof vehicleSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/carriers/{id}/vehicles', {
          params: { path: { id: selected?.id ?? '' } },
          body: { plate: values.plate },
        }),
      ),
    onSuccess: async () => {
      void message.success(MASTERDATA_VI.common.createdSuccess);
      vehicleForm.reset({ plate: '' });
      await qc.invalidateQueries({ queryKey: ['carrier-detail', selected?.id] });
    },
  });

  const addDriverMutation = useMutation({
    mutationFn: async (values: z.infer<typeof driverSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/carriers/{id}/drivers', {
          params: { path: { id: selected?.id ?? '' } },
          body: { fullName: values.fullName, ...(values.phone ? { phone: values.phone } : {}) },
        }),
      ),
    onSuccess: async () => {
      void message.success(MASTERDATA_VI.common.createdSuccess);
      driverForm.reset({ fullName: '' });
      await qc.invalidateQueries({ queryKey: ['carrier-detail', selected?.id] });
    },
  });

  return (
    <Card
      title={<PageTitle icon={<TeamOutlined />}>{MASTERDATA_VI.carriers.title}</PageTitle>}
      extra={
        <Can permission="carrier.write">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              saveMutation.reset();
              setEditing(null);
              form.reset({ code: '', name: '', archived: false });
              setModalOpen(true);
            }}
          >
            {MASTERDATA_VI.common.create}
          </Button>
        </Can>
      }
    >
      <LoadErrorAlert queries={[query]} />
      <Table<CarrierView>
        rowKey={(r) => r.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data ?? []}
        pagination={{ pageSize: 20 }}
        columns={[
          { title: MASTERDATA_VI.common.code, dataIndex: 'code' },
          { title: MASTERDATA_VI.common.name, dataIndex: 'name' },
          {
            title: MASTERDATA_VI.carriers.contactName,
            dataIndex: 'contactName',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: MASTERDATA_VI.carriers.contactPhone,
            dataIndex: 'contactPhone',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: MASTERDATA_VI.common.status,
            dataIndex: 'archivedAt',
            render: (v: string | undefined) => (
              <Tag color={v ? 'default' : 'success'}>
                {v ? MASTERDATA_VI.common.archived : MASTERDATA_VI.common.active}
              </Tag>
            ),
          },
          {
            title: MASTERDATA_VI.common.actions,
            render: (_, row) => (
              <Space>
                <Button
                  size="small"
                  onClick={() => {
                    addVehicleMutation.reset();
                    addDriverMutation.reset();
                    setSelected(row);
                  }}
                >
                  {MASTERDATA_VI.carriers.vehiclesAndDrivers}
                </Button>
                <Can permission="carrier.write">
                  <Button
                    size="small"
                    onClick={() => {
                      saveMutation.reset();
                      setEditing(row);
                      form.reset({
                        code: row.code ?? '',
                        name: row.name ?? '',
                        ...(row.taxCode ? { taxCode: row.taxCode } : {}),
                        ...(row.contactName ? { contactName: row.contactName } : {}),
                        ...(row.contactPhone ? { contactPhone: row.contactPhone } : {}),
                        archived: Boolean(row.archivedAt),
                      });
                      setModalOpen(true);
                    }}
                  >
                    {MASTERDATA_VI.common.edit}
                  </Button>
                </Can>
              </Space>
            ),
          },
        ]}
      />

      <Modal
        open={modalOpen}
        title={editing ? MASTERDATA_VI.carriers.editTitle : MASTERDATA_VI.carriers.createTitle}
        okText={editing ? MASTERDATA_VI.common.save : MASTERDATA_VI.common.create}
        cancelText={MASTERDATA_VI.common.cancel}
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
        <SaveErrorAlert error={saveMutation.error} />
        <Form layout="vertical">
          <Form.Item
            label={MASTERDATA_VI.common.code}
            validateStatus={form.formState.errors.code ? 'error' : ''}
            help={form.formState.errors.code?.message}
          >
            <Controller
              name="code"
              control={form.control}
              render={({ field }) => <Input {...field} />}
            />
          </Form.Item>
          <Form.Item
            label={MASTERDATA_VI.common.name}
            validateStatus={form.formState.errors.name ? 'error' : ''}
            help={form.formState.errors.name?.message}
          >
            <Controller
              name="name"
              control={form.control}
              render={({ field }) => <Input {...field} />}
            />
          </Form.Item>
          <Form.Item label={MASTERDATA_VI.carriers.taxCode}>
            <Controller
              name="taxCode"
              control={form.control}
              render={({ field }) => <Input {...field} value={field.value ?? ''} />}
            />
          </Form.Item>
          <Form.Item label={MASTERDATA_VI.carriers.contactName}>
            <Controller
              name="contactName"
              control={form.control}
              render={({ field }) => <Input {...field} value={field.value ?? ''} />}
            />
          </Form.Item>
          <Form.Item label={MASTERDATA_VI.carriers.contactPhone}>
            <Controller
              name="contactPhone"
              control={form.control}
              render={({ field }) => <Input {...field} value={field.value ?? ''} />}
            />
          </Form.Item>
          {editing && (
            <Form.Item label={MASTERDATA_VI.common.archived}>
              <Controller
                name="archived"
                control={form.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
          )}
        </Form>
      </Modal>

      <Drawer
        open={selected !== null}
        size="large"
        title={`${selected?.name ?? ''} — ${MASTERDATA_VI.carriers.vehiclesAndDrivers}`}
        onClose={() => {
          setSelected(null);
        }}
      >
        <Tabs
          items={[
            {
              key: 'vehicles',
              label: MASTERDATA_VI.carriers.vehiclesTab,
              children: (
                <Space orientation="vertical" style={{ width: '100%' }}>
                  <Can permission="carrier.write">
                    <Form
                      layout="inline"
                      onFinish={() => {
                        void vehicleForm.handleSubmit((v) => {
                          addVehicleMutation.mutate(v);
                        })();
                      }}
                    >
                      <Form.Item>
                        <Controller
                          name="plate"
                          control={vehicleForm.control}
                          render={({ field }) => (
                            <Input {...field} placeholder={MASTERDATA_VI.carriers.plate} />
                          )}
                        />
                      </Form.Item>
                      <Form.Item>
                        <Button
                          type="primary"
                          htmlType="submit"
                          loading={addVehicleMutation.isPending}
                        >
                          {MASTERDATA_VI.carriers.addVehicle}
                        </Button>
                      </Form.Item>
                    </Form>
                  </Can>
                  <SaveErrorAlert error={addVehicleMutation.error} />
                  <LoadErrorAlert queries={[detailQuery]} />
                  <Table<CarrierVehicleView>
                    rowKey={(r) => r.id ?? ''}
                    loading={detailQuery.isLoading}
                    dataSource={detailQuery.data?.vehicles ?? []}
                    pagination={false}
                    columns={[{ title: MASTERDATA_VI.carriers.plate, dataIndex: 'plate' }]}
                  />
                </Space>
              ),
            },
            {
              key: 'drivers',
              label: MASTERDATA_VI.carriers.driversTab,
              children: (
                <Space orientation="vertical" style={{ width: '100%' }}>
                  <Can permission="carrier.write">
                    <Form
                      layout="inline"
                      onFinish={() => {
                        void driverForm.handleSubmit((v) => {
                          addDriverMutation.mutate(v);
                        })();
                      }}
                    >
                      <Form.Item>
                        <Controller
                          name="fullName"
                          control={driverForm.control}
                          render={({ field }) => (
                            <Input {...field} placeholder={MASTERDATA_VI.carriers.driverName} />
                          )}
                        />
                      </Form.Item>
                      <Form.Item>
                        <Controller
                          name="phone"
                          control={driverForm.control}
                          render={({ field }) => (
                            <Input
                              {...field}
                              value={field.value ?? ''}
                              placeholder={MASTERDATA_VI.carriers.driverPhone}
                            />
                          )}
                        />
                      </Form.Item>
                      <Form.Item>
                        <Button
                          type="primary"
                          htmlType="submit"
                          loading={addDriverMutation.isPending}
                        >
                          {MASTERDATA_VI.carriers.addDriver}
                        </Button>
                      </Form.Item>
                    </Form>
                  </Can>
                  <SaveErrorAlert error={addDriverMutation.error} />
                  <LoadErrorAlert queries={[detailQuery]} />
                  <Table<CarrierDriverView>
                    rowKey={(r) => r.id ?? ''}
                    loading={detailQuery.isLoading}
                    dataSource={detailQuery.data?.drivers ?? []}
                    pagination={false}
                    columns={[
                      { title: MASTERDATA_VI.carriers.driverName, dataIndex: 'fullName' },
                      {
                        title: MASTERDATA_VI.carriers.driverPhone,
                        dataIndex: 'phone',
                        render: (v: string | undefined) => v ?? '—',
                      },
                    ]}
                  />
                </Space>
              ),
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
          void qc.invalidateQueries({ queryKey: ['carriers'] });
        }}
      />
    </Card>
  );
}
