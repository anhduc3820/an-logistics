import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatVolumeM3, formatWeightKg } from '@tms/domain';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Col,
  Form,
  Input,
  InputNumber,
  Modal,
  Row,
  Select,
  Switch,
  Table,
  Tag,
} from 'antd';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { MASTERDATA_VI } from './vi';

type VehicleTypeView = components['schemas']['VehicleTypeView'];

const schema = z.object({
  code: z.string().trim().min(1, MASTERDATA_VI.common.codeRequired).max(40),
  name: z.string().trim().min(1, MASTERDATA_VI.common.nameRequired).max(120),
  kind: z.enum(['TRUCK', 'TRACTOR', 'TRAILER']),
  bodyType: z.string().optional(),
  payloadKg: z.number().positive().optional(),
  grossWeightKg: z.number().positive().optional(),
  volumeM3: z.number().positive().optional(),
  palletCapacity: z.number().int().min(0).optional(),
  archived: z.boolean(),
});

type FormValues = z.infer<typeof schema>;

const KIND_OPTIONS = Object.entries(MASTERDATA_VI.vehicleTypes.kinds).map(([value, label]) => ({
  value,
  label,
}));
const BODY_OPTIONS = Object.entries(MASTERDATA_VI.vehicleTypes.bodyTypes).map(([value, label]) => ({
  value,
  label,
}));

export function VehicleTypesPage() {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<VehicleTypeView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const query = useQuery({
    queryKey: ['vehicle-types'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/vehicle-types', { params: { query: { includeArchived: true } } }),
      ),
  });

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { code: '', name: '', kind: 'TRUCK', archived: false },
  });

  const saveMutation = useMutation({
    mutationFn: async (values: FormValues) => {
      const payload = {
        code: values.code,
        name: values.name,
        kind: values.kind,
        ...(values.bodyType ? { bodyType: values.bodyType } : {}),
        ...(values.payloadKg !== undefined ? { payloadKg: values.payloadKg } : {}),
        ...(values.grossWeightKg !== undefined ? { grossWeightKg: values.grossWeightKg } : {}),
        ...(values.volumeM3 !== undefined ? { volumeM3: values.volumeM3 } : {}),
        ...(values.palletCapacity !== undefined ? { palletCapacity: values.palletCapacity } : {}),
      };
      if (editing?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/vehicle-types/{id}', {
            params: { path: { id: editing.id } },
            body: { ...payload, archived: values.archived, version: editing.version ?? 0 },
          }),
        );
      }
      return unwrapResponse(await api.POST('/api/v1/vehicle-types', { body: payload }));
    },
    onSuccess: async () => {
      void message.success(
        editing ? MASTERDATA_VI.common.savedSuccess : MASTERDATA_VI.common.createdSuccess,
      );
      setModalOpen(false);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['vehicle-types'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const openCreate = () => {
    saveMutation.reset();
    setEditing(null);
    form.reset({ code: '', name: '', kind: 'TRUCK', archived: false });
    setModalOpen(true);
  };

  const openEdit = (row: VehicleTypeView) => {
    saveMutation.reset();
    setEditing(row);
    form.reset({
      code: row.code ?? '',
      name: row.name ?? '',
      kind: row.kind === 'TRACTOR' || row.kind === 'TRAILER' ? row.kind : 'TRUCK',
      ...(row.bodyType ? { bodyType: row.bodyType } : {}),
      ...(row.payloadKg !== undefined ? { payloadKg: row.payloadKg } : {}),
      ...(row.grossWeightKg !== undefined ? { grossWeightKg: row.grossWeightKg } : {}),
      ...(row.volumeM3 !== undefined ? { volumeM3: row.volumeM3 } : {}),
      ...(row.palletCapacity !== undefined ? { palletCapacity: row.palletCapacity } : {}),
      archived: Boolean(row.archivedAt),
    });
    setModalOpen(true);
  };

  return (
    <Card
      title={MASTERDATA_VI.vehicleTypes.title}
      extra={
        <Can permission="fleet.write">
          <Button type="primary" onClick={openCreate}>
            {MASTERDATA_VI.common.create}
          </Button>
        </Can>
      }
    >
      <Table<VehicleTypeView>
        rowKey={(r) => r.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data ?? []}
        pagination={{ pageSize: 20 }}
        columns={[
          { title: MASTERDATA_VI.common.code, dataIndex: 'code' },
          { title: MASTERDATA_VI.common.name, dataIndex: 'name' },
          {
            title: MASTERDATA_VI.vehicleTypes.kind,
            dataIndex: 'kind',
            render: (k: string | undefined) =>
              k && k in MASTERDATA_VI.vehicleTypes.kinds
                ? MASTERDATA_VI.vehicleTypes.kinds[
                    k as keyof typeof MASTERDATA_VI.vehicleTypes.kinds
                  ]
                : (k ?? '—'),
          },
          {
            title: MASTERDATA_VI.vehicleTypes.payloadKg,
            dataIndex: 'payloadKg',
            render: (v: number | undefined) => formatWeightKg(v),
          },
          {
            title: MASTERDATA_VI.vehicleTypes.grossWeightKg,
            dataIndex: 'grossWeightKg',
            render: (v: number | undefined) => formatWeightKg(v),
          },
          {
            title: MASTERDATA_VI.vehicleTypes.volumeM3,
            dataIndex: 'volumeM3',
            render: (v: number | undefined) => formatVolumeM3(v),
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
              <Can permission="fleet.write">
                <Button
                  size="small"
                  onClick={() => {
                    openEdit(row);
                  }}
                >
                  {MASTERDATA_VI.common.edit}
                </Button>
              </Can>
            ),
          },
        ]}
      />

      <Modal
        open={modalOpen}
        title={
          editing ? MASTERDATA_VI.vehicleTypes.editTitle : MASTERDATA_VI.vehicleTypes.createTitle
        }
        okText={MASTERDATA_VI.common.save}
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
        <FieldErrorsAlert
          problem={saveMutation.error instanceof ApiError ? saveMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Row gutter={12}>
            <Col span={10}>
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
            </Col>
            <Col span={14}>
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
            </Col>
          </Row>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.vehicleTypes.kind}>
                <Controller
                  name="kind"
                  control={form.control}
                  render={({ field }) => <Select {...field} options={KIND_OPTIONS} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.vehicleTypes.bodyType}>
                <Controller
                  name="bodyType"
                  control={form.control}
                  render={({ field }) => (
                    <Select
                      allowClear
                      value={field.value}
                      options={BODY_OPTIONS}
                      onChange={(v) => {
                        field.onChange(v);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.vehicleTypes.payloadKg}>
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
              <Form.Item label={MASTERDATA_VI.vehicleTypes.grossWeightKg}>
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
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.vehicleTypes.volumeM3}>
                <Controller
                  name="volumeM3"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      min={0.1}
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
              <Form.Item label={MASTERDATA_VI.vehicleTypes.palletCapacity}>
                <Controller
                  name="palletCapacity"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      min={0}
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

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setModalOpen(false);
          void qc.invalidateQueries({ queryKey: ['vehicle-types'] });
        }}
      />
    </Card>
  );
}
