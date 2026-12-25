import { SaveOutlined } from '@ant-design/icons';
/* eslint-disable @typescript-eslint/restrict-template-expressions -- đường dẫn trường của React Hook Form cần chỉ số kiểu số */
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  Alert,
  App as AntdApp,
  Button,
  Card,
  Col,
  Form,
  Input,
  Row,
  Select,
  Space,
  Spin,
} from 'antd';
import { useState } from 'react';
import { useFieldArray, useForm, useWatch } from 'react-hook-form';
import { api } from '../../lib/api';
import {
  copyFormValues,
  headerRequest,
  itemRequests,
  type OrderDetail,
  orderFormDefaults,
  orderFormSchema,
  type OrderFormValues,
  pointRequests,
  storedItemRequests,
  storedPointRequests,
  toFormValues,
} from './orderForm';
import { NumberField, options, SelectField, TextField } from './OrderFormFields';
import { OrderPointsEditor } from './OrderPointsEditor';
import { useCustomerOptions, useReasonOptions } from './useOrderCatalogs';
import { ORDERS_VI } from './vi';

function OrderForm({
  detail,
  initial,
  onReload,
}: {
  readonly detail: OrderDetail | null;
  /** Giá trị đầu của biểu mẫu tạo ("Tạo đơn tương tự"). */
  readonly initial?: OrderFormValues;
  readonly onReload?: () => void;
}) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const order = detail?.order;
  const contentLocked = Boolean(order && order.status !== 'UNASSIGNED');
  const [reasonCode, setReasonCode] = useState('');
  const [reasonNote, setReasonNote] = useState('');
  const [reasonMissing, setReasonMissing] = useState(false);
  const [conflictOpen, setConflictOpen] = useState(false);
  const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());

  const form = useForm<OrderFormValues>({
    resolver: zodResolver(orderFormSchema),
    defaultValues: detail ? toFormValues(detail) : (initial ?? orderFormDefaults()),
  });
  const { control } = form;
  const items = useFieldArray({ control, name: 'items' });
  const customerId = useWatch({ control, name: 'customerId' });

  const customers = useCustomerOptions();
  const reasons = useReasonOptions('ORDER_EDIT');

  const contractsQuery = useQuery({
    queryKey: ['contracts', 'options', customerId],
    enabled: Boolean(customerId),
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/contracts', { params: { query: { customerId } } })),
  });
  const vehicleTypesQuery = useQuery({
    queryKey: ['vehicle-types', 'options'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/vehicle-types')),
  });

  const save = useMutation({
    mutationFn: async (values: OrderFormValues) => {
      const header = headerRequest(values);
      if (detail && order?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/orders/{id}', {
            params: { path: { id: order.id } },
            body: {
              ...header,
              ...(order.branchId ? { branchId: order.branchId } : {}),
              ...(detail.requestedAt ? { requestedAt: detail.requestedAt } : {}),
              points: contentLocked
                ? storedPointRequests(detail.points ?? [])
                : pointRequests(values.points),
              items: contentLocked
                ? storedItemRequests(detail.items ?? [])
                : itemRequests(values.items),
              reasonCode,
              ...(reasonNote ? { reasonNote } : {}),
              version: order.version ?? 0,
            },
          }),
        );
      }
      return unwrapResponse(
        await api.POST('/api/v1/orders', {
          headers: { 'Idempotency-Key': idempotencyKey },
          body: {
            ...header,
            type: values.type,
            customerId: values.customerId,
            points: pointRequests(values.points),
            items: itemRequests(values.items),
          },
        }),
      );
    },
    onSuccess: async (saved) => {
      void message.success(ORDERS_VI.saved);
      await qc.invalidateQueries({ queryKey: ['orders'] });
      qc.removeQueries({ queryKey: ['order', saved.order?.id] });
      await navigate({ to: '/orders/$orderId', params: { orderId: saved.order?.id ?? '' } });
    },
    onError: (error) => {
      if (error instanceof ApiError) {
        // Máy chủ đã trả lời: lần gửi sau là một yêu cầu mới
        setIdempotencyKey(crypto.randomUUID());
        setConflictOpen(error.code === 'VERSION_CONFLICT');
      }
    },
  });

  const submit = form.handleSubmit((values) => {
    if (detail && !reasonCode) {
      setReasonMissing(true);
      return;
    }
    save.mutate(values);
  });

  const pointsError =
    form.formState.errors.points?.root?.message ?? form.formState.errors.points?.message;

  return (
    <Card title={detail ? `${ORDERS_VI.editTitle} ${order?.code ?? ''}` : ORDERS_VI.createTitle}>
      <FieldErrorsAlert problem={save.error instanceof ApiError ? save.error.problem : null} />
      <Form
        layout="vertical"
        onFinish={() => {
          void submit();
        }}
      >
        <Row gutter={12}>
          <Col span={8}>
            <SelectField
              control={control}
              onPick={() => {
                form.setValue('contractId', '');
                form.getValues('points').forEach((_, index) => {
                  form.setValue(`points.${index}.partyId`, '');
                });
              }}
              name="customerId"
              label={ORDERS_VI.customer}
              choices={customers}
              disabled={Boolean(detail)}
            />
          </Col>
          <Col span={8}>
            <TextField control={control} name="customerRef" label={ORDERS_VI.customerRef} />
          </Col>
          <Col span={8}>
            <SelectField
              control={control}
              name="contractId"
              label={ORDERS_VI.contract}
              choices={(contractsQuery.data ?? []).map((c) => ({
                value: c.id ?? '',
                label: c.code ?? '',
              }))}
            />
          </Col>
          <Col span={8}>
            <SelectField
              control={control}
              required
              name="type"
              label={ORDERS_VI.type}
              choices={options(ORDERS_VI.types)}
              disabled={Boolean(detail)}
            />
          </Col>
          <Col span={8}>
            <SelectField
              control={control}
              required
              name="sourceChannel"
              label={ORDERS_VI.sourceChannel}
              choices={options(ORDERS_VI.channels)}
            />
          </Col>
          <Col span={8}>
            <TextField control={control} name="requestedBy" label={ORDERS_VI.requestedBy} />
          </Col>
          <Col span={8}>
            <SelectField
              control={control}
              name="requiredVehicleTypeId"
              label={ORDERS_VI.vehicleType}
              choices={(vehicleTypesQuery.data ?? []).map((v) => ({
                value: v.id ?? '',
                label: v.name ?? '',
              }))}
            />
          </Col>
          <Col span={8}>
            <TextField control={control} name="requiredBodyType" label={ORDERS_VI.bodyType} />
          </Col>
          <Col span={8}>
            <TextField control={control} name="cargoDescription" label={ORDERS_VI.cargo} />
          </Col>
          <Col span={6}>
            <NumberField control={control} name="totalWeightKg" label={ORDERS_VI.weight} />
          </Col>
          <Col span={6}>
            <NumberField control={control} name="totalVolumeM3" label={ORDERS_VI.volume} />
          </Col>
          <Col span={6}>
            <NumberField control={control} name="totalPackages" label={ORDERS_VI.packages} />
          </Col>
          <Col span={6}>
            <NumberField control={control} name="totalPallets" label={ORDERS_VI.pallets} />
          </Col>
          <Col span={24}>
            <TextField control={control} name="notes" label={ORDERS_VI.notes} />
          </Col>
        </Row>

        {contentLocked ? (
          <Alert
            type="info"
            showIcon
            title={ORDERS_VI.lockedContent}
            style={{ marginBottom: 16 }}
          />
        ) : null}

        <OrderPointsEditor
          form={form}
          customerId={customerId}
          locked={contentLocked}
          error={pointsError}
        />

        <Card size="small" title={ORDERS_VI.items} style={{ marginBottom: 16 }}>
          {items.fields.map((item, index) => (
            <Row gutter={8} key={item.id}>
              <Col span={3}>
                <TextField
                  control={control}
                  name={`items.${index}.sku`}
                  label={ORDERS_VI.sku}
                  disabled={contentLocked}
                />
              </Col>
              <Col span={6}>
                <TextField
                  control={control}
                  name={`items.${index}.name`}
                  label={ORDERS_VI.itemName}
                  disabled={contentLocked}
                />
              </Col>
              <Col span={3}>
                <TextField
                  control={control}
                  name={`items.${index}.unit`}
                  label={ORDERS_VI.unit}
                  disabled={contentLocked}
                />
              </Col>
              <Col span={3}>
                <NumberField
                  control={control}
                  name={`items.${index}.quantity`}
                  label={ORDERS_VI.quantity}
                  disabled={contentLocked}
                />
              </Col>
              <Col span={3}>
                <NumberField
                  control={control}
                  name={`items.${index}.weightKg`}
                  label={ORDERS_VI.weight}
                  disabled={contentLocked}
                />
              </Col>
              <Col span={3}>
                <NumberField
                  control={control}
                  name={`items.${index}.volumeM3`}
                  label={ORDERS_VI.volume}
                  disabled={contentLocked}
                />
              </Col>
              <Col span={3}>
                <Form.Item label=" ">
                  <Button
                    disabled={contentLocked}
                    onClick={() => {
                      items.remove(index);
                    }}
                  >
                    {ORDERS_VI.remove}
                  </Button>
                </Form.Item>
              </Col>
            </Row>
          ))}
          <Button
            disabled={contentLocked}
            onClick={() => {
              items.append({
                sku: '',
                name: '',
                unit: '',
                quantity: 1,
                weightKg: null,
                volumeM3: null,
              });
            }}
          >
            {ORDERS_VI.addItem}
          </Button>
        </Card>

        {detail ? (
          <Row gutter={12}>
            <Col span={8}>
              <Form.Item
                label={ORDERS_VI.reason}
                required
                validateStatus={reasonMissing && !reasonCode ? 'error' : ''}
                help={reasonMissing && !reasonCode ? ORDERS_VI.errors.reasonRequired : undefined}
              >
                <Select options={reasons} value={reasonCode || null} onChange={setReasonCode} />
              </Form.Item>
            </Col>
            <Col span={16}>
              <Form.Item label={ORDERS_VI.reasonNote}>
                <Input
                  value={reasonNote}
                  onChange={(e) => {
                    setReasonNote(e.target.value);
                  }}
                />
              </Form.Item>
            </Col>
          </Row>
        ) : null}

        <div className="form-actions">
          <Space>
            <Button
              type="primary"
              htmlType="submit"
              loading={save.isPending}
              icon={<SaveOutlined aria-hidden />}
            >
              {ORDERS_VI.save}
            </Button>
            <Button
              onClick={() => {
                void navigate({
                  to: '/orders',
                  search: { q: undefined, status: undefined, customerId: undefined, page: 0 },
                });
              }}
            >
              {ORDERS_VI.back}
            </Button>
          </Space>
        </div>
      </Form>

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          onReload?.();
        }}
      />
    </Card>
  );
}

export function NewOrderPage({ from }: { readonly from?: string | undefined }) {
  return from ? <CopyOrderForm key={from} from={from} /> : <OrderForm detail={null} />;
}

function CopyOrderForm({ from }: { readonly from: string }) {
  const query = useQuery({
    queryKey: ['order', from],
    refetchOnWindowFocus: false,
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/orders/{id}', { params: { path: { id: from } } })),
  });
  if (!query.data) {
    return query.error instanceof ApiError ? (
      <FieldErrorsAlert problem={query.error.problem} />
    ) : (
      <Spin />
    );
  }
  return <OrderForm detail={null} initial={copyFormValues(query.data)} />;
}

export function EditOrderPage({ orderId }: { readonly orderId: string }) {
  // Giữ bản đã tải lúc mở biểu mẫu: người khác đổi đơn thì lưu sẽ nhận 409, không mất chữ đang gõ
  const [snapshot, setSnapshot] = useState<OrderDetail | null>(null);
  const query = useQuery({
    queryKey: ['order', orderId],
    refetchOnMount: 'always',
    refetchOnWindowFocus: false,
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/orders/{id}', { params: { path: { id: orderId } } })),
  });
  if (!snapshot && query.isFetchedAfterMount && query.data) {
    setSnapshot(query.data);
  }
  if (!snapshot) {
    return query.error instanceof ApiError ? (
      <FieldErrorsAlert problem={query.error.problem} />
    ) : (
      <Spin />
    );
  }
  return (
    <OrderForm
      key={snapshot.order?.version}
      detail={snapshot}
      onReload={() => {
        void query.refetch().then((result) => {
          setSnapshot(result.data ?? null);
        });
      }}
    />
  );
}
