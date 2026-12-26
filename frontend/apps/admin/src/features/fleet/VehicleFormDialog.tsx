import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Col, Form, Input, InputNumber, Modal, Row, Select, Switch } from 'antd';
import { useEffect } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { api } from '../../lib/api';
import {
  toVehicleBody,
  toVehicleFormValues,
  vehicleFormSchema,
  type VehicleFormValues,
} from './vehicleForm';
import { FLEET_VI } from './vi';

type VehicleDto = components['schemas']['VehicleDto'];

interface VehicleFormDialogProps {
  readonly open: boolean;
  readonly vehicle: VehicleDto | null;
  readonly vehicleTypeOptions: { value: string; label: string }[];
  readonly onClose: () => void;
  readonly onSaved: () => void;
  readonly onConflict: () => void;
}

/** Tạo và sửa xe (MDM-02). `vehicle` trống là tạo mới. */
export function VehicleFormDialog({
  open,
  vehicle,
  vehicleTypeOptions,
  onClose,
  onSaved,
  onConflict,
}: VehicleFormDialogProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const form = useForm<VehicleFormValues>({
    resolver: zodResolver(vehicleFormSchema),
    defaultValues: { plate: '', vehicleTypeId: '', ownership: 'OWNED', archived: false },
  });

  const saveMutation = useMutation({
    mutationFn: async (values: VehicleFormValues) => {
      const base = toVehicleBody(values);
      if (vehicle?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/vehicles/{id}', {
            params: { path: { id: vehicle.id } },
            body: {
              ...base,
              // PUT ghi đè cả bản ghi: giữ chi nhánh mà biểu mẫu không sửa.
              ...(vehicle.branchId ? { branchId: vehicle.branchId } : {}),
              archived: values.archived,
              version: vehicle.version ?? 0,
            },
          }),
        );
      }
      return unwrapResponse(await api.POST('/api/v1/vehicles', { body: base }));
    },
    onSuccess: async () => {
      void message.success(vehicle ? FLEET_VI.common.savedSuccess : FLEET_VI.common.createdSuccess);
      onSaved();
      await qc.invalidateQueries({ queryKey: ['vehicles'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        onConflict();
      }
    },
  });

  const driversQuery = useQuery({
    queryKey: ['drivers', 'options'],
    enabled: open,
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers', { params: { query: { page: 0, size: 200 } } }),
      ),
  });

  const driverOptions = (driversQuery.data?.items ?? []).map((d) => ({
    value: d.id ?? '',
    label: d.fullName ?? d.employeeCode ?? '',
  }));

  const { reset: resetForm } = form;
  const { reset: clearError } = saveMutation;
  useEffect(() => {
    if (open) {
      clearError();
      resetForm(
        vehicle
          ? toVehicleFormValues(vehicle)
          : { plate: '', vehicleTypeId: '', ownership: 'OWNED', archived: false },
      );
    }
  }, [open, vehicle, resetForm, clearError]);

  return (
    <Modal
      open={open}
      title={vehicle ? FLEET_VI.vehicles.editTitle : FLEET_VI.vehicles.createTitle}
      okText={vehicle ? FLEET_VI.common.save : FLEET_VI.common.create}
      cancelText={FLEET_VI.common.cancel}
      confirmLoading={saveMutation.isPending}
      onCancel={() => {
        onClose();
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
            render={({ field }) => <Select {...field} options={vehicleTypeOptions} />}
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
              help={form.formState.errors.grossWeightKg ? FLEET_VI.common.invalidNumber : undefined}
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
        {vehicle && (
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
  );
}
