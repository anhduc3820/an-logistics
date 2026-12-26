import { ContactsOutlined, PlusOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Col,
  Divider,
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
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { MASTERDATA_VI } from './vi';
import { NotificationSettingsDrawer } from './NotificationSettingsDrawer';
import { RowActions } from '../../lib/RowActions';
import { PageTitle } from '../../lib/PageTitle';

type CustomerView = components['schemas']['CustomerView'];
type PartyView = components['schemas']['PartyView'];

/** Cùng dạng với máy chủ (`EmailAddress`). */
const EMAIL_FORMAT = /^[^@\s,;<>]+@[^@\s,;<>]+\.[^@\s,;<>]{2,}$/;

export const customerFormSchema = z.object({
  code: z.string().trim().min(1, MASTERDATA_VI.common.codeRequired).max(40),
  name: z.string().trim().min(1, MASTERDATA_VI.common.nameRequired).max(200),
  taxCode: z.string().max(40).optional(),
  contactName: z.string().max(120).optional(),
  contactPhone: z.string().max(30).optional(),
  contactEmail: z
    .string()
    .trim()
    .max(120)
    .refine((v) => v === '' || EMAIL_FORMAT.test(v), MASTERDATA_VI.customers.emailInvalid)
    .optional(),
  billingAddressText: z.string().max(300).optional(),
  pickupMinPhotos: z.number().int().min(0).max(10),
  deliveryMinPhotos: z.number().int().min(0).max(10),
  signatureRequired: z.boolean(),
  documentPhotoRequired: z.boolean(),
  recipientNameRequired: z.boolean(),
  paperworkRequired: z.boolean(),
  paperworkReturnRequired: z.boolean(),
  palletReturnRequired: z.boolean(),
  noShare: z.boolean(),
  archived: z.boolean(),
});

export type CustomerFormValues = z.infer<typeof customerFormSchema>;

const partySchema = z.object({
  code: z.string().max(40).optional(),
  name: z.string().trim().min(1, MASTERDATA_VI.common.nameRequired).max(200),
  kind: z.enum(['WAREHOUSE', 'FACTORY', 'DEALER', 'STORE', 'PORT', 'OTHER']),
  contactName: z.string().max(120).optional(),
  contactPhone: z.string().max(30).optional(),
});

const PARTY_KIND_OPTIONS = Object.entries(MASTERDATA_VI.customers.partyKinds).map(
  ([value, label]) => ({
    value,
    label,
  }),
);

export interface CustomersPageProps {
  readonly search?: string | undefined;
  readonly page: number;
}

export function CustomersPage({ search, page }: CustomersPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<CustomerView | null>(null);
  const [partiesCustomer, setPartiesCustomer] = useState<CustomerView | null>(null);
  const [notifyCustomer, setNotifyCustomer] = useState<CustomerView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const query = useQuery({
    queryKey: ['customers', { search, page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/customers', {
          params: {
            query: {
              ...(search ? { search } : {}),
              includeArchived: true,
              page,
              size: 20,
            },
          },
        }),
      ),
  });

  const partiesQuery = useQuery({
    queryKey: ['customer-parties', partiesCustomer?.id],
    enabled: Boolean(partiesCustomer?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/customers/{id}/parties', {
          params: { path: { id: partiesCustomer?.id ?? '' }, query: { includeArchived: true } },
        }),
      ),
  });

  const form = useForm<CustomerFormValues>({
    resolver: zodResolver(customerFormSchema),
    defaultValues: {
      code: '',
      name: '',
      pickupMinPhotos: 0,
      deliveryMinPhotos: 1,
      signatureRequired: false,
      documentPhotoRequired: false,
      recipientNameRequired: true,
      paperworkRequired: false,
      paperworkReturnRequired: false,
      palletReturnRequired: false,
      noShare: false,
      archived: false,
    },
  });

  const partyForm = useForm<z.infer<typeof partySchema>>({
    resolver: zodResolver(partySchema),
    defaultValues: { name: '', kind: 'WAREHOUSE' },
  });

  const saveMutation = useMutation({
    mutationFn: async (values: CustomerFormValues) => {
      const base = {
        code: values.code,
        name: values.name,
        ...(values.taxCode ? { taxCode: values.taxCode } : {}),
        ...(values.contactName ? { contactName: values.contactName } : {}),
        ...(values.contactPhone ? { contactPhone: values.contactPhone } : {}),
        ...(values.contactEmail ? { contactEmail: values.contactEmail } : {}),
        ...(values.billingAddressText ? { billingAddressText: values.billingAddressText } : {}),
        pickupMinPhotos: values.pickupMinPhotos,
        deliveryMinPhotos: values.deliveryMinPhotos,
        signatureRequired: values.signatureRequired,
        documentPhotoRequired: values.documentPhotoRequired,
        recipientNameRequired: values.recipientNameRequired,
        paperworkRequired: values.paperworkRequired,
        paperworkReturnRequired: values.paperworkReturnRequired,
        palletReturnRequired: values.palletReturnRequired,
        noShare: values.noShare,
      };
      if (editing?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/customers/{id}', {
            params: { path: { id: editing.id } },
            body: { ...base, archived: values.archived, version: editing.version ?? 0 },
          }),
        );
      }
      return unwrapResponse(await api.POST('/api/v1/customers', { body: base }));
    },
    onSuccess: async () => {
      void message.success(
        editing ? MASTERDATA_VI.common.savedSuccess : MASTERDATA_VI.common.createdSuccess,
      );
      setModalOpen(false);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['customers'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const addPartyMutation = useMutation({
    mutationFn: async (values: z.infer<typeof partySchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/customers/{id}/parties', {
          params: { path: { id: partiesCustomer?.id ?? '' } },
          body: {
            ...(values.code ? { code: values.code } : {}),
            name: values.name,
            kind: values.kind,
            ...(values.contactName ? { contactName: values.contactName } : {}),
            ...(values.contactPhone ? { contactPhone: values.contactPhone } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(MASTERDATA_VI.common.createdSuccess);
      partyForm.reset({ name: '', kind: 'WAREHOUSE' });
      await qc.invalidateQueries({ queryKey: ['customer-parties', partiesCustomer?.id] });
    },
  });

  const openCreate = () => {
    saveMutation.reset();
    setEditing(null);
    form.reset({
      code: '',
      name: '',
      pickupMinPhotos: 0,
      deliveryMinPhotos: 1,
      signatureRequired: false,
      documentPhotoRequired: false,
      recipientNameRequired: true,
      paperworkRequired: false,
      paperworkReturnRequired: false,
      palletReturnRequired: false,
      noShare: false,
      archived: false,
    });
    setModalOpen(true);
  };

  const openEdit = (row: CustomerView) => {
    saveMutation.reset();
    setEditing(row);
    form.reset({
      code: row.code ?? '',
      name: row.name ?? '',
      ...(row.taxCode ? { taxCode: row.taxCode } : {}),
      ...(row.contactName ? { contactName: row.contactName } : {}),
      ...(row.contactPhone ? { contactPhone: row.contactPhone } : {}),
      ...(row.contactEmail ? { contactEmail: row.contactEmail } : {}),
      ...(row.billingAddressText ? { billingAddressText: row.billingAddressText } : {}),
      pickupMinPhotos: row.pickupMinPhotos ?? 0,
      deliveryMinPhotos: row.deliveryMinPhotos ?? 1,
      signatureRequired: Boolean(row.signatureRequired),
      documentPhotoRequired: Boolean(row.documentPhotoRequired),
      recipientNameRequired: row.recipientNameRequired ?? true,
      paperworkRequired: Boolean(row.paperworkRequired),
      paperworkReturnRequired: Boolean(row.paperworkReturnRequired),
      palletReturnRequired: Boolean(row.palletReturnRequired),
      noShare: Boolean(row.noShare),
      archived: Boolean(row.archivedAt),
    });
    setModalOpen(true);
  };

  return (
    <Card
      title={<PageTitle icon={<ContactsOutlined />}>{MASTERDATA_VI.customers.title}</PageTitle>}
      extra={
        <Can permission="masterdata.write">
          <Button type="primary" icon={<PlusOutlined aria-hidden />} onClick={openCreate}>
            {MASTERDATA_VI.common.create}
          </Button>
        </Can>
      }
    >
      <Space style={{ marginBottom: 16 }}>
        <Input.Search
          allowClear
          defaultValue={search ?? ''}
          placeholder={MASTERDATA_VI.customers.searchPlaceholder}
          style={{ width: 320 }}
          onSearch={(val) => {
            void navigate({
              to: '/customers',
              search: { search: val.trim() || undefined, page: 0 },
            });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[query]} />
      <Table<CustomerView>
        rowKey={(r) => r.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: query.data?.total ?? 0,
          onChange: (p) => {
            void navigate({ to: '/customers', search: { search, page: p - 1 } });
          },
        }}
        columns={[
          { title: MASTERDATA_VI.common.code, dataIndex: 'code' },
          { title: MASTERDATA_VI.common.name, dataIndex: 'name' },
          {
            title: MASTERDATA_VI.customers.taxCode,
            dataIndex: 'taxCode',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: MASTERDATA_VI.customers.contactPhone,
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
              <RowActions
                primary={{
                  label: MASTERDATA_VI.common.edit,
                  onClick: () => {
                    openEdit(row);
                  },
                  permission: 'masterdata.write',
                }}
                more={[
                  {
                    label: MASTERDATA_VI.customers.contractsButton,
                    onClick: () => {
                      void navigate({ to: '/contracts', search: { customerId: row.id } });
                    },
                  },
                  {
                    label: MASTERDATA_VI.customers.parties,
                    onClick: () => {
                      setPartiesCustomer(row);
                    },
                  },
                  {
                    label: MASTERDATA_VI.customers.notifications.button,
                    onClick: () => {
                      setNotifyCustomer(row);
                    },
                  },
                ]}
              />
            ),
          },
        ]}
      />

      <Modal
        open={modalOpen}
        width={680}
        title={editing ? MASTERDATA_VI.customers.editTitle : MASTERDATA_VI.customers.createTitle}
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
          <Row gutter={12}>
            <Col span={8}>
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
            <Col span={16}>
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
            <Col span={8}>
              <Form.Item label={MASTERDATA_VI.customers.taxCode}>
                <Controller
                  name="taxCode"
                  control={form.control}
                  render={({ field }) => <Input {...field} value={field.value ?? ''} />}
                />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label={MASTERDATA_VI.customers.contactName}>
                <Controller
                  name="contactName"
                  control={form.control}
                  render={({ field }) => <Input {...field} value={field.value ?? ''} />}
                />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label={MASTERDATA_VI.customers.contactPhone}>
                <Controller
                  name="contactPhone"
                  control={form.control}
                  render={({ field }) => <Input {...field} value={field.value ?? ''} />}
                />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item
                label={MASTERDATA_VI.customers.contactEmail}
                htmlFor="customer-email"
                validateStatus={form.formState.errors.contactEmail ? 'error' : ''}
                help={form.formState.errors.contactEmail?.message}
              >
                <Controller
                  name="contactEmail"
                  control={form.control}
                  render={({ field }) => (
                    <Input {...field} id="customer-email" value={field.value ?? ''} />
                  )}
                />
              </Form.Item>
            </Col>
          </Row>

          <Divider titlePlacement="left">{MASTERDATA_VI.customers.proofSection}</Divider>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.pickupMinPhotos}>
                <Controller
                  name="pickupMinPhotos"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      min={0}
                      max={10}
                      value={field.value}
                      onChange={(v) => {
                        field.onChange(v ?? 0);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.deliveryMinPhotos}>
                <Controller
                  name="deliveryMinPhotos"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      min={0}
                      max={10}
                      value={field.value}
                      onChange={(v) => {
                        field.onChange(v ?? 0);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={[12, 4]}>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.signatureRequired}>
                <Controller
                  name="signatureRequired"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.documentPhotoRequired}>
                <Controller
                  name="documentPhotoRequired"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.recipientNameRequired}>
                <Controller
                  name="recipientNameRequired"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.paperworkRequired}>
                <Controller
                  name="paperworkRequired"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.paperworkReturnRequired}>
                <Controller
                  name="paperworkReturnRequired"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.palletReturnRequired}>
                <Controller
                  name="palletReturnRequired"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label={MASTERDATA_VI.customers.noShare}>
                <Controller
                  name="noShare"
                  control={form.control}
                  render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
                />
              </Form.Item>
            </Col>
          </Row>
        </Form>
      </Modal>

      <Drawer
        open={partiesCustomer !== null}
        title={`${MASTERDATA_VI.customers.partiesTitle}: ${partiesCustomer?.name ?? ''}`}
        size="large"
        onClose={() => {
          setPartiesCustomer(null);
        }}
      >
        <Can permission="masterdata.write">
          <Card
            size="small"
            title={MASTERDATA_VI.customers.addPartyTitle}
            style={{ marginBottom: 16 }}
          >
            <FieldErrorsAlert
              problem={
                addPartyMutation.error instanceof ApiError ? addPartyMutation.error.problem : null
              }
            />
            <Form
              layout="inline"
              onFinish={() => {
                void partyForm.handleSubmit((v) => {
                  addPartyMutation.mutate(v);
                })();
              }}
            >
              <Form.Item>
                <Controller
                  name="name"
                  control={partyForm.control}
                  render={({ field }) => (
                    <Input {...field} placeholder={MASTERDATA_VI.common.name} />
                  )}
                />
              </Form.Item>
              <Form.Item>
                <Controller
                  name="kind"
                  control={partyForm.control}
                  render={({ field }) => (
                    <Select {...field} style={{ width: 150 }} options={PARTY_KIND_OPTIONS} />
                  )}
                />
              </Form.Item>
              <Form.Item>
                <Button type="primary" htmlType="submit" loading={addPartyMutation.isPending}>
                  {MASTERDATA_VI.common.create}
                </Button>
              </Form.Item>
            </Form>
          </Card>
        </Can>
        <LoadErrorAlert queries={[partiesQuery]} />
        <Table<PartyView>
          rowKey={(r) => r.id ?? ''}
          loading={partiesQuery.isLoading}
          dataSource={partiesQuery.data ?? []}
          pagination={false}
          columns={[
            {
              title: MASTERDATA_VI.common.code,
              dataIndex: 'code',
              render: (v: string | undefined) => v ?? '—',
            },
            { title: MASTERDATA_VI.common.name, dataIndex: 'name' },
            {
              title: MASTERDATA_VI.customers.partyKind,
              dataIndex: 'kind',
              render: (v: string | undefined) =>
                v && v in MASTERDATA_VI.customers.partyKinds
                  ? MASTERDATA_VI.customers.partyKinds[
                      v as keyof typeof MASTERDATA_VI.customers.partyKinds
                    ]
                  : (v ?? '—'),
            },
            {
              title: MASTERDATA_VI.customers.contactPhone,
              dataIndex: 'contactPhone',
              render: (v: string | undefined) => v ?? '—',
            },
          ]}
        />
      </Drawer>

      <NotificationSettingsDrawer
        customerId={notifyCustomer?.id ?? null}
        customerName={notifyCustomer?.name ?? ''}
        onClose={() => {
          setNotifyCustomer(null);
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
          void qc.invalidateQueries({ queryKey: ['customers'] });
        }}
      />
    </Card>
  );
}
