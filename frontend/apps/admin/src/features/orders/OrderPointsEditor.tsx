/* eslint-disable @typescript-eslint/restrict-template-expressions -- đường dẫn trường của React Hook Form cần chỉ số kiểu số */
import { useQuery } from '@tanstack/react-query';
import { unwrapResponse } from '@tms/api-client';
import { Alert, Button, Card, Col, Row } from 'antd';
import { useFieldArray, type UseFormReturn } from 'react-hook-form';
import { api } from '../../lib/api';
import { emptyPoint, type OrderFormValues } from './orderForm';
import { options, SelectField, TextField } from './OrderFormFields';
import { PointPin } from './PointPin';
import { ORDERS_VI } from './vi';

interface OrderPointsEditorProps {
  readonly form: UseFormReturn<OrderFormValues>;
  readonly customerId: string;
  /** Đơn đã vào chuyến thì điểm không sửa được (Đ-35). */
  readonly locked: boolean;
  readonly error: string | undefined;
}

/** Danh sách điểm lấy, giao của biểu mẫu đơn (ORD-01). */
export function OrderPointsEditor({ form, customerId, locked, error }: OrderPointsEditorProps) {
  const { control } = form;
  const points = useFieldArray({ control, name: 'points' });

  const partiesQuery = useQuery({
    queryKey: ['customer-parties', customerId],
    enabled: Boolean(customerId),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/customers/{id}/parties', { params: { path: { id: customerId } } }),
      ),
  });
  const locationsQuery = useQuery({
    queryKey: ['locations', 'options'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/locations', { params: { query: { page: 0, size: 200 } } }),
      ),
  });
  const locations = locationsQuery.data?.items ?? [];

  const fillFromLocation = (index: number, locationId: string) => {
    const location = locations.find((l) => l.id === locationId);
    form.setValue(`points.${index}.lat`, location?.lat ?? null);
    form.setValue(`points.${index}.lng`, location?.lng ?? null);
    if (location) {
      form.setValue(`points.${index}.addressText`, location.addressText ?? '');
      form.setValue(`points.${index}.contactName`, location.contactName ?? '');
      form.setValue(`points.${index}.contactPhone`, location.contactPhone ?? '');
    }
  };

  return (
    <Card size="small" title={ORDERS_VI.points} style={{ marginBottom: 16 }}>
      {error ? <Alert type="error" title={error} style={{ marginBottom: 12 }} /> : null}
      {points.fields.map((point, index) => (
        <Card
          size="small"
          type="inner"
          key={point.id}
          title={`${ORDERS_VI.points} ${index + 1}`}
          data-testid={`point-${index}`}
          style={{ marginBottom: 12 }}
          extra={
            <Button
              size="small"
              disabled={locked}
              onClick={() => {
                points.remove(index);
              }}
            >
              {ORDERS_VI.remove}
            </Button>
          }
        >
          <Row gutter={12}>
            <Col span={4}>
              <SelectField
                control={control}
                required
                name={`points.${index}.type`}
                label={ORDERS_VI.pointType}
                choices={options(ORDERS_VI.pointTypes)}
                disabled={locked}
              />
            </Col>
            <Col span={8}>
              <SelectField
                control={control}
                name={`points.${index}.partyId`}
                label={ORDERS_VI.party}
                disabled={locked}
                choices={(partiesQuery.data ?? []).map((p) => ({
                  value: p.id ?? '',
                  label: p.name ?? '',
                }))}
              />
            </Col>
            <Col span={12}>
              <SelectField
                control={control}
                name={`points.${index}.locationId`}
                label={ORDERS_VI.location}
                disabled={locked}
                choices={locations.map((l) => ({ value: l.id ?? '', label: l.name ?? '' }))}
                onPick={(id) => {
                  fillFromLocation(index, id);
                }}
              />
            </Col>
            <Col span={24}>
              <TextField
                control={control}
                name={`points.${index}.addressText`}
                label={ORDERS_VI.address}
                disabled={locked}
              />
              <PointPin form={form} index={index} disabled={locked} />
            </Col>
            <Col span={6}>
              <TextField
                control={control}
                name={`points.${index}.contactName`}
                label={ORDERS_VI.contactName}
                disabled={locked}
              />
            </Col>
            <Col span={6}>
              <TextField
                control={control}
                name={`points.${index}.contactPhone`}
                label={ORDERS_VI.contactPhone}
                disabled={locked}
              />
            </Col>
            <Col span={6}>
              <TextField
                control={control}
                name={`points.${index}.windowFrom`}
                label={ORDERS_VI.windowFrom}
                type="datetime-local"
                disabled={locked}
              />
            </Col>
            <Col span={6}>
              <TextField
                control={control}
                name={`points.${index}.windowTo`}
                label={ORDERS_VI.windowTo}
                type="datetime-local"
                disabled={locked}
              />
            </Col>
          </Row>
        </Card>
      ))}
      <Button
        disabled={locked}
        onClick={() => {
          points.append(emptyPoint('DELIVERY'));
        }}
      >
        {ORDERS_VI.addPoint}
      </Button>
    </Card>
  );
}
