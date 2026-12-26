import { FileTextOutlined, PlusOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDate, previewNextPeriods } from '@tms/domain';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  Alert,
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
  Space,
  Switch,
  Table,
  Tag,
} from 'antd';
import { useState } from 'react';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { MASTERDATA_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type ContractView = components['schemas']['ContractView'];

export const contractFormSchema = z.object({
  customerId: z.string().min(1, MASTERDATA_VI.contracts.customerRequired),
  code: z.string().trim().min(1, MASTERDATA_VI.common.codeRequired).max(60),
  validFrom: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  validTo: z.string().optional(),
  periodType: z.enum(['WEEK', 'SEMI_MONTH', 'MONTH']),
  periodAnchorDay: z.number().int().min(1).max(28),
  assignmentRule: z.enum(['LAST_DELIVERY_DONE', 'FIRST_PICKUP_DONE', 'PAPERWORK_RECEIVED']),
  statementTemplate: z.string().max(40).optional(),
  notes: z.string().max(1000).optional(),
  archived: z.boolean(),
});

export type ContractFormValues = z.infer<typeof contractFormSchema>;

const PERIOD_OPTIONS = Object.entries(MASTERDATA_VI.contracts.periodTypes).map(
  ([value, label]) => ({ value, label }),
);
const TEMPLATE_OPTIONS = Object.entries(MASTERDATA_VI.contracts.statementTemplates).map(
  ([value, label]) => ({ value, label }),
);
const RULE_OPTIONS = Object.entries(MASTERDATA_VI.contracts.assignmentRules).map(
  ([value, label]) => ({ value, label }),
);

export interface ContractsPageProps {
  readonly customerId?: string | undefined;
}

export function ContractsPage({ customerId }: ContractsPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<ContractView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const contractsQuery = useQuery({
    queryKey: ['contracts', { customerId }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/contracts', {
          params: { query: { ...(customerId ? { customerId } : {}), includeArchived: true } },
        }),
      ),
  });

  const customersQuery = useQuery({
    queryKey: ['customers-select'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/customers', { params: { query: { page: 0, size: 200 } } }),
      ),
  });

  const form = useForm<ContractFormValues>({
    resolver: zodResolver(contractFormSchema),
    defaultValues: {
      customerId: customerId ?? '',
      code: '',
      validFrom: '2026-01-01',
      periodType: 'MONTH',
      periodAnchorDay: 1,
      assignmentRule: 'LAST_DELIVERY_DONE',
      statementTemplate: 'STANDARD',
      archived: false,
    },
  });

  const watchedPeriodType = useWatch({ control: form.control, name: 'periodType' });
  const watchedAnchorDay = useWatch({ control: form.control, name: 'periodAnchorDay' });
  const watchedValidFrom = useWatch({ control: form.control, name: 'validFrom' });

  const previewPeriods = /^\d{4}-\d{2}-\d{2}$/.test(watchedValidFrom)
    ? previewNextPeriods(watchedPeriodType, watchedAnchorDay, watchedValidFrom, 3)
    : [];

  const saveMutation = useMutation({
    mutationFn: async (values: ContractFormValues) => {
      if (editing?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/contracts/{id}', {
            params: { path: { id: editing.id } },
            body: {
              code: values.code,
              validFrom: values.validFrom,
              ...(values.validTo ? { validTo: values.validTo } : {}),
              periodType: values.periodType,
              periodAnchorDay: values.periodAnchorDay,
              assignmentRule: values.assignmentRule,
              ...(values.statementTemplate ? { statementTemplate: values.statementTemplate } : {}),
              ...(values.notes ? { notes: values.notes } : {}),
              archived: values.archived,
              version: editing.version ?? 0,
            },
          }),
        );
      }
      return unwrapResponse(
        await api.POST('/api/v1/contracts', {
          body: {
            customerId: values.customerId,
            code: values.code,
            validFrom: values.validFrom,
            ...(values.validTo ? { validTo: values.validTo } : {}),
            periodType: values.periodType,
            periodAnchorDay: values.periodAnchorDay,
            assignmentRule: values.assignmentRule,
            ...(values.statementTemplate ? { statementTemplate: values.statementTemplate } : {}),
            ...(values.notes ? { notes: values.notes } : {}),
          },
        }),
      );
    },
    onSuccess: async () => {
      void message.success(
        editing ? MASTERDATA_VI.common.savedSuccess : MASTERDATA_VI.common.createdSuccess,
      );
      setModalOpen(false);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['contracts'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const customerOptions = (customersQuery.data?.items ?? []).map((c) => ({
    value: c.id ?? '',
    label: `${c.code ?? ''} — ${c.name ?? ''}`,
  }));
  const customerMap = new Map(customerOptions.map((c) => [c.value, c.label]));

  return (
    <Card
      title={<PageTitle icon={<FileTextOutlined />}>{MASTERDATA_VI.contracts.title}</PageTitle>}
      extra={
        <Can permission="contract.write">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              saveMutation.reset();
              setEditing(null);
              form.reset({
                customerId: customerId ?? '',
                code: '',
                validFrom: '2026-01-01',
                periodType: 'MONTH',
                periodAnchorDay: 1,
                assignmentRule: 'LAST_DELIVERY_DONE',
                statementTemplate: 'STANDARD',
                archived: false,
              });
              setModalOpen(true);
            }}
          >
            {MASTERDATA_VI.common.create}
          </Button>
        </Can>
      }
    >
      <Space style={{ marginBottom: 16 }}>
        <Select
          allowClear
          showSearch={{ optionFilterProp: 'label' }}
          placeholder={MASTERDATA_VI.contracts.allCustomers}
          value={customerId}
          style={{ width: 320 }}
          options={customerOptions}
          onChange={(val: string | undefined) => {
            void navigate({ to: '/contracts', search: { customerId: val } });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[contractsQuery]} />
      <Table<ContractView>
        rowKey={(r) => r.id ?? ''}
        loading={contractsQuery.isLoading}
        dataSource={contractsQuery.data ?? []}
        pagination={{ pageSize: 20 }}
        columns={[
          { title: MASTERDATA_VI.common.code, dataIndex: 'code' },
          {
            title: MASTERDATA_VI.contracts.customer,
            dataIndex: 'customerId',
            render: (id: string | undefined) => (id ? (customerMap.get(id) ?? '—') : '—'),
          },
          {
            title: MASTERDATA_VI.contracts.validFrom,
            dataIndex: 'validFrom',
            render: (v: string | undefined) => formatDate(v),
          },
          {
            title: MASTERDATA_VI.contracts.validTo,
            dataIndex: 'validTo',
            render: (v: string | undefined) => formatDate(v),
          },
          {
            title: MASTERDATA_VI.contracts.periodType,
            dataIndex: 'periodType',
            render: (v: keyof typeof MASTERDATA_VI.contracts.periodTypes) =>
              MASTERDATA_VI.contracts.periodTypes[v],
          },
          { title: MASTERDATA_VI.contracts.periodAnchorDay, dataIndex: 'periodAnchorDay' },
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
              <Can permission="contract.write">
                <Button
                  size="small"
                  onClick={() => {
                    saveMutation.reset();
                    setEditing(row);
                    form.reset({
                      customerId: row.customerId ?? '',
                      code: row.code ?? '',
                      validFrom: row.validFrom ?? '2026-01-01',
                      ...(row.validTo ? { validTo: row.validTo } : {}),
                      periodType:
                        row.periodType === 'WEEK' || row.periodType === 'SEMI_MONTH'
                          ? row.periodType
                          : 'MONTH',
                      periodAnchorDay: row.periodAnchorDay ?? 1,
                      assignmentRule:
                        row.assignmentRule === 'FIRST_PICKUP_DONE' ||
                        row.assignmentRule === 'PAPERWORK_RECEIVED'
                          ? row.assignmentRule
                          : 'LAST_DELIVERY_DONE',
                      ...(row.statementTemplate
                        ? { statementTemplate: row.statementTemplate }
                        : {}),
                      ...(row.notes ? { notes: row.notes } : {}),
                      archived: Boolean(row.archivedAt),
                    });
                    setModalOpen(true);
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
        width={640}
        title={editing ? MASTERDATA_VI.contracts.editTitle : MASTERDATA_VI.contracts.createTitle}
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
        <FieldErrorsAlert
          problem={saveMutation.error instanceof ApiError ? saveMutation.error.problem : null}
        />
        <Form layout="vertical">
          {!editing && (
            <Form.Item
              label={MASTERDATA_VI.contracts.customer}
              validateStatus={form.formState.errors.customerId ? 'error' : ''}
              help={form.formState.errors.customerId?.message}
            >
              <Controller
                name="customerId"
                control={form.control}
                render={({ field }) => (
                  <Select
                    {...field}
                    showSearch={{ optionFilterProp: 'label' }}
                    options={customerOptions}
                  />
                )}
              />
            </Form.Item>
          )}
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
            <Col span={7}>
              <Form.Item label={MASTERDATA_VI.contracts.validFrom}>
                <Controller
                  name="validFrom"
                  control={form.control}
                  render={({ field }) => <Input {...field} type="date" />}
                />
              </Form.Item>
            </Col>
            <Col span={7}>
              <Form.Item label={MASTERDATA_VI.contracts.validTo}>
                <Controller
                  name="validTo"
                  control={form.control}
                  render={({ field }) => <Input {...field} value={field.value ?? ''} type="date" />}
                />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col span={14}>
              <Form.Item label={MASTERDATA_VI.contracts.periodType}>
                <Controller
                  name="periodType"
                  control={form.control}
                  render={({ field }) => <Select {...field} options={PERIOD_OPTIONS} />}
                />
              </Form.Item>
            </Col>
            <Col span={10}>
              <Form.Item label={MASTERDATA_VI.contracts.periodAnchorDay}>
                <Controller
                  name="periodAnchorDay"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      min={1}
                      max={watchedPeriodType === 'WEEK' ? 7 : 28}
                      disabled={watchedPeriodType === 'SEMI_MONTH'}
                      value={field.value}
                      onChange={(v) => {
                        field.onChange(v ?? 1);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label={MASTERDATA_VI.contracts.assignmentRule}>
            <Controller
              name="assignmentRule"
              control={form.control}
              render={({ field }) => <Select {...field} options={RULE_OPTIONS} />}
            />
          </Form.Item>
          <Form.Item label={MASTERDATA_VI.contracts.statementTemplate} htmlFor="contract-template">
            <Controller
              name="statementTemplate"
              control={form.control}
              render={({ field }) => (
                <Select {...field} id="contract-template" options={TEMPLATE_OPTIONS} />
              )}
            />
          </Form.Item>

          {previewPeriods.length > 0 && (
            <Alert
              type="info"
              title={MASTERDATA_VI.contracts.previewTitle}
              description={
                <Space wrap>
                  {previewPeriods.map((p) => (
                    <Tag key={p.from} color="blue">
                      {formatDate(p.from)} → {formatDate(p.to)}
                    </Tag>
                  ))}
                </Space>
              }
              style={{ marginBottom: 16 }}
            />
          )}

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
          void qc.invalidateQueries({ queryKey: ['contracts'] });
        }}
      />
    </Card>
  );
}
