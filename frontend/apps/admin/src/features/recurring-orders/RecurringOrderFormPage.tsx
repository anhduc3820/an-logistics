import { SaveOutlined } from '@ant-design/icons';
/* eslint-disable @typescript-eslint/restrict-template-expressions -- đường dẫn trường của React Hook Form cần chỉ số kiểu số */
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { FieldErrorsAlert, usePermissions, VersionConflictModal } from '@tms/ui';
import {
  Alert,
  App as AntdApp,
  Button,
  Card,
  Checkbox,
  Col,
  Form,
  Input,
  InputNumber,
  Row,
  Select,
  Space,
  Spin,
  Tag,
} from 'antd';
import { useState } from 'react';
import {
  type Control,
  Controller,
  type FieldPath,
  useFieldArray,
  useForm,
  useWatch,
} from 'react-hook-form';
import { api } from '../../lib/api';
import { LoadErrorAlert, loadFailed } from '../../lib/LoadErrorAlert';
import { parseVietnamNumber } from '../orders/orderForm';
import { useCustomerOptions } from '../orders/useOrderCatalogs';
import { ORDERS_VI } from '../orders/vi';
import {
  emptyPoint,
  fromOrderDetail,
  recurringDefaults,
  recurringFormSchema,
  type RecurringFormValues,
  toFormValues,
  toRequest,
} from './recurringForm';
import { errorLabel } from './RecurringOrdersPage';
import { RECURRING_VI } from './vi';

const todayYmd = () =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date());

interface FieldProps {
  readonly control: Control<RecurringFormValues>;
  readonly name: FieldPath<RecurringFormValues>;
  readonly label: string;
}

function TextField({ control, name, label, type = 'text' }: FieldProps & { type?: string }) {
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <Form.Item
          label={label}
          htmlFor={name}
          validateStatus={fieldState.error ? 'error' : ''}
          help={fieldState.error?.message}
        >
          <Input
            id={name}
            type={type}
            value={typeof field.value === 'string' ? field.value : ''}
            onChange={field.onChange}
            onBlur={field.onBlur}
          />
        </Form.Item>
      )}
    />
  );
}

function NumberField({
  control,
  name,
  label,
  integer = false,
}: FieldProps & { integer?: boolean }) {
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <Form.Item
          label={label}
          htmlFor={name}
          validateStatus={fieldState.error ? 'error' : ''}
          help={fieldState.error?.message}
        >
          <InputNumber<number>
            id={name}
            decimalSeparator=","
            parser={parseVietnamNumber}
            {...(integer ? { precision: 0 } : {})}
            style={{ width: '100%' }}
            value={typeof field.value === 'number' ? field.value : null}
            onChange={(v) => {
              field.onChange(v);
            }}
          />
        </Form.Item>
      )}
    />
  );
}

function SelectField({
  control,
  name,
  label,
  choices,
  required = false,
  onPick,
}: FieldProps & {
  readonly choices: readonly { value: string; label: string }[];
  readonly required?: boolean;
  readonly onPick?: () => void;
}) {
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <Form.Item
          label={label}
          htmlFor={name}
          validateStatus={fieldState.error ? 'error' : ''}
          help={fieldState.error?.message}
        >
          <Select
            id={name}
            allowClear={!required}
            showSearch={{ optionFilterProp: 'label' }}
            options={[...choices]}
            value={typeof field.value === 'string' && field.value ? field.value : null}
            onChange={(v: string | null | undefined) => {
              field.onChange(v ?? '');
              onPick?.();
            }}
          />
        </Form.Item>
      )}
    />
  );
}

const CHANNELS = Object.entries(ORDERS_VI.channels).map(([value, label]) => ({ value, label }));

function PreviewPanel({ id }: { readonly id: string }) {
  const preview = useQuery({
    queryKey: ['recurring-orders', id, 'preview'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/recurring-orders/{id}/preview', {
          params: { path: { id }, query: { days: 14 } },
        }),
      ),
  });
  const days = preview.data?.days ?? [];
  const errors = preview.data?.recentErrors ?? [];
  return (
    <Card size="small" title={RECURRING_VI.preview} style={{ marginBottom: 16 }}>
      {errors.length > 0 ? (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 12 }}
          title={RECURRING_VI.recentErrors}
          description={
            <>
              {errors.map((e) => (
                <div key={e.pickupDate}>
                  {formatDate(e.pickupDate)}: {errorLabel(e.errorCode)}
                </div>
              ))}
              <div>{RECURRING_VI.errorHint}</div>
            </>
          }
        />
      ) : null}
      {days.length === 0 ? <span>{RECURRING_VI.previewEmpty}</span> : null}
      <Space wrap>
        {days.map((d) => (
          <Tag key={d.pickupDate} color={d.orderId ? 'green' : d.errorCode ? 'red' : 'default'}>
            {formatDate(d.pickupDate)}
            {' · '}
            {d.orderId ? (
              <Link to="/orders/$orderId" params={{ orderId: d.orderId }}>
                {RECURRING_VI.openOrder}
              </Link>
            ) : d.errorCode ? (
              errorLabel(d.errorCode)
            ) : (
              RECURRING_VI.pending
            )}
          </Tag>
        ))}
      </Space>
    </Card>
  );
}

function RecurringForm({
  id,
  version,
  initial,
}: {
  readonly id?: string;
  readonly version?: number;
  readonly initial: RecurringFormValues;
}) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const canWrite = usePermissions().hasPermission('order.write');
  const [conflictOpen, setConflictOpen] = useState(false);
  const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());
  const form = useForm<RecurringFormValues>({
    resolver: zodResolver(recurringFormSchema),
    defaultValues: initial,
  });
  const { control } = form;
  const points = useFieldArray({ control, name: 'points' });
  const items = useFieldArray({ control, name: 'items' });
  const customerId = useWatch({ control, name: 'customerId' });
  const customers = useCustomerOptions();

  const contractsQuery = useQuery({
    queryKey: ['contracts', 'options', customerId],
    enabled: Boolean(customerId),
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/contracts', { params: { query: { customerId } } })),
  });

  const save = useMutation({
    mutationFn: async (values: RecurringFormValues) => {
      if (id) {
        return unwrapResponse(
          await api.PUT('/api/v1/recurring-orders/{id}', {
            params: { path: { id } },
            body: toRequest(values, version ?? 0),
          }),
        );
      }
      return unwrapResponse(
        await api.POST('/api/v1/recurring-orders', {
          headers: { 'Idempotency-Key': idempotencyKey },
          body: toRequest(values),
        }),
      );
    },
    onSuccess: async () => {
      void message.success(RECURRING_VI.saved);
      await qc.invalidateQueries({ queryKey: ['recurring-orders'] });
      await navigate({ to: '/recurring-orders' });
    },
    onError: (error) => {
      if (error instanceof ApiError) {
        setIdempotencyKey(crypto.randomUUID());
        setConflictOpen(error.code === 'VERSION_CONFLICT');
      }
    },
  });

  const submit = form.handleSubmit((values) => {
    save.mutate(values);
  });
  const pointsError =
    form.formState.errors.points?.root?.message ?? form.formState.errors.points?.message;

  return (
    <Card title={id ? RECURRING_VI.editTitle : RECURRING_VI.createTitle}>
      <FieldErrorsAlert problem={save.error instanceof ApiError ? save.error.problem : null} />
      {id ? <PreviewPanel id={id} /> : null}
      <Form
        layout="vertical"
        disabled={!canWrite}
        onFinish={() => {
          void submit();
        }}
      >
        <Row gutter={12}>
          <Col span={8}>
            <TextField control={control} name="name" label={RECURRING_VI.name} />
          </Col>
          <Col span={8}>
            <SelectField
              control={control}
              required
              name="customerId"
              label={RECURRING_VI.customer}
              choices={customers}
              onPick={() => {
                form.setValue('contractId', '');
              }}
            />
          </Col>
          <Col span={8}>
            <SelectField
              control={control}
              name="contractId"
              label={RECURRING_VI.contract}
              choices={(contractsQuery.data ?? []).map((c) => ({
                value: c.id ?? '',
                label: c.code ?? '',
              }))}
            />
          </Col>
          <Col span={24}>
            <Controller
              control={control}
              name="weekdays"
              render={({ field, fieldState }) => (
                <Form.Item
                  label={RECURRING_VI.weekdays}
                  validateStatus={fieldState.error ? 'error' : ''}
                  help={fieldState.error?.message}
                >
                  <Checkbox.Group
                    value={field.value}
                    options={RECURRING_VI.weekdayLabels.map((label, index) => ({
                      label,
                      value: index + 1,
                    }))}
                    onChange={(v) => {
                      field.onChange(v);
                    }}
                  />
                </Form.Item>
              )}
            />
          </Col>
          <Col span={6}>
            <TextField
              control={control}
              name="validFrom"
              type="date"
              label={RECURRING_VI.validFrom}
            />
          </Col>
          <Col span={6}>
            <TextField control={control} name="validTo" type="date" label={RECURRING_VI.validTo} />
          </Col>
          <Col span={12}>
            <Controller
              control={control}
              name="skipDates"
              render={({ field, fieldState }) => (
                <Form.Item
                  label={RECURRING_VI.skipDates}
                  extra={RECURRING_VI.skipDatesHint}
                  validateStatus={fieldState.error ? 'error' : ''}
                  help={fieldState.error ? RECURRING_VI.errors.skipDate : undefined}
                >
                  <Select
                    mode="tags"
                    tokenSeparators={[',', ' ']}
                    open={false}
                    value={field.value}
                    onChange={(v: string[]) => {
                      field.onChange(v);
                    }}
                  />
                </Form.Item>
              )}
            />
          </Col>
        </Row>

        <Card size="small" title={RECURRING_VI.template} style={{ marginBottom: 16 }}>
          <Row gutter={12}>
            <Col span={8}>
              <SelectField
                control={control}
                required
                name="sourceChannel"
                label={RECURRING_VI.sourceChannel}
                choices={CHANNELS}
              />
            </Col>
            <Col span={8}>
              <TextField control={control} name="customerRef" label={RECURRING_VI.customerRef} />
            </Col>
            <Col span={8}>
              <TextField control={control} name="requestedBy" label={RECURRING_VI.requestedBy} />
            </Col>
            <Col span={12}>
              <TextField control={control} name="cargoDescription" label={RECURRING_VI.cargo} />
            </Col>
            <Col span={12}>
              <TextField control={control} name="notes" label={RECURRING_VI.notes} />
            </Col>
            <Col span={6}>
              <NumberField control={control} name="totalWeightKg" label={RECURRING_VI.weight} />
            </Col>
            <Col span={6}>
              <NumberField control={control} name="totalVolumeM3" label={RECURRING_VI.volume} />
            </Col>
            <Col span={6}>
              <NumberField
                integer
                control={control}
                name="totalPackages"
                label={RECURRING_VI.packages}
              />
            </Col>
            <Col span={6}>
              <NumberField
                integer
                control={control}
                name="totalPallets"
                label={RECURRING_VI.pallets}
              />
            </Col>
          </Row>
        </Card>

        <Card size="small" title={RECURRING_VI.points} style={{ marginBottom: 16 }}>
          {pointsError ? (
            <Alert type="error" title={pointsError} style={{ marginBottom: 12 }} />
          ) : null}
          {points.fields.map((point, index) => (
            <Card
              size="small"
              type="inner"
              key={point.id}
              title={`${RECURRING_VI.point} ${index + 1}`}
              data-testid={`point-${index}`}
              style={{ marginBottom: 12 }}
              extra={
                <Button
                  size="small"
                  onClick={() => {
                    points.remove(index);
                  }}
                >
                  {RECURRING_VI.remove}
                </Button>
              }
            >
              <Row gutter={12}>
                <Col span={6}>
                  <SelectField
                    control={control}
                    required
                    name={`points.${index}.type`}
                    label={RECURRING_VI.pointType}
                    choices={Object.entries(RECURRING_VI.pointTypes).map(([value, label]) => ({
                      value,
                      label,
                    }))}
                  />
                </Col>
                <Col span={18}>
                  <TextField
                    control={control}
                    name={`points.${index}.addressText`}
                    label={RECURRING_VI.address}
                  />
                </Col>
                <Col span={6}>
                  <TextField
                    control={control}
                    name={`points.${index}.contactName`}
                    label={RECURRING_VI.contactName}
                  />
                </Col>
                <Col span={6}>
                  <TextField
                    control={control}
                    name={`points.${index}.contactPhone`}
                    label={RECURRING_VI.contactPhone}
                  />
                </Col>
                <Col span={3}>
                  <TextField
                    control={control}
                    type="time"
                    name={`points.${index}.fromTime`}
                    label={RECURRING_VI.fromTime}
                  />
                </Col>
                <Col span={3}>
                  <NumberField
                    integer
                    control={control}
                    name={`points.${index}.fromOffset`}
                    label={RECURRING_VI.dayOffset}
                  />
                </Col>
                <Col span={3}>
                  <TextField
                    control={control}
                    type="time"
                    name={`points.${index}.toTime`}
                    label={RECURRING_VI.toTime}
                  />
                </Col>
                <Col span={3}>
                  <NumberField
                    integer
                    control={control}
                    name={`points.${index}.toOffset`}
                    label={RECURRING_VI.dayOffset}
                  />
                </Col>
              </Row>
            </Card>
          ))}
          <Space>
            <Button
              onClick={() => {
                points.append(emptyPoint('DELIVERY'));
              }}
            >
              {RECURRING_VI.addPoint}
            </Button>
            <span>{RECURRING_VI.dayOffsetHint}</span>
          </Space>
        </Card>

        <Card size="small" title={RECURRING_VI.items} style={{ marginBottom: 16 }}>
          {items.fields.map((item, index) => (
            <Row gutter={12} key={item.id} data-testid={`item-${index}`}>
              <Col span={9}>
                <TextField
                  control={control}
                  name={`items.${index}.name`}
                  label={RECURRING_VI.itemName}
                />
              </Col>
              <Col span={4}>
                <TextField
                  control={control}
                  name={`items.${index}.unit`}
                  label={RECURRING_VI.unit}
                />
              </Col>
              <Col span={5}>
                <NumberField
                  control={control}
                  name={`items.${index}.quantity`}
                  label={RECURRING_VI.quantity}
                />
              </Col>
              <Col span={4}>
                <NumberField
                  control={control}
                  name={`items.${index}.weightKg`}
                  label={RECURRING_VI.weight}
                />
              </Col>
              <Col span={2}>
                <Form.Item label=" ">
                  <Button
                    onClick={() => {
                      items.remove(index);
                    }}
                  >
                    {RECURRING_VI.remove}
                  </Button>
                </Form.Item>
              </Col>
            </Row>
          ))}
          <Button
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
            {RECURRING_VI.addItem}
          </Button>
        </Card>

        {canWrite ? (
          <div className="form-actions">
            <Button
              type="primary"
              htmlType="submit"
              loading={save.isPending}
              icon={<SaveOutlined aria-hidden />}
            >
              {RECURRING_VI.save}
            </Button>
          </div>
        ) : null}
      </Form>
      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          void qc.invalidateQueries({ queryKey: ['recurring-orders'] });
        }}
      />
    </Card>
  );
}

export function NewRecurringOrderPage({ fromOrder }: { readonly fromOrder?: string | undefined }) {
  const source = useQuery({
    queryKey: ['order', fromOrder],
    enabled: Boolean(fromOrder),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/orders/{id}', { params: { path: { id: fromOrder ?? '' } } }),
      ),
  });
  if (fromOrder && !source.data) {
    return loadFailed(source) ? <LoadErrorAlert queries={[source]} /> : <Spin />;
  }
  const today = todayYmd();
  const initial = source.data ? fromOrderDetail(source.data, today) : recurringDefaults(today);
  return <RecurringForm key={fromOrder ?? 'new'} initial={initial} />;
}

export function EditRecurringOrderPage({ id }: { readonly id: string }) {
  const query = useQuery({
    queryKey: ['recurring-orders', id],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/recurring-orders/{id}', { params: { path: { id } } })),
  });
  if (query.isLoading || !query.data) {
    return loadFailed(query) ? <LoadErrorAlert queries={[query]} /> : <Spin />;
  }
  return (
    <RecurringForm
      key={`${id}-${query.data.version ?? 0}`}
      id={id}
      version={query.data.version ?? 0}
      initial={toFormValues(query.data)}
    />
  );
}
