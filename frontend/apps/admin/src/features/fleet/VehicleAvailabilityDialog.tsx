import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { VEHICLE_AVAILABILITY } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Form, Input, Modal, Select } from 'antd';
import { useEffect } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { FLEET_VI } from './vi';

type VehicleDto = components['schemas']['VehicleDto'];

const availabilitySchema = z.object({
  availability: z.enum(['AVAILABLE', 'MAINTENANCE', 'SUSPENDED']),
  note: z.string().max(300).optional(),
});

interface VehicleAvailabilityDialogProps {
  readonly vehicle: VehicleDto | null;
  readonly onClose: () => void;
  readonly onConflict: () => void;
}

/** Đổi tình trạng xe (MDM-02). */
export function VehicleAvailabilityDialog({
  vehicle,
  onClose,
  onConflict,
}: VehicleAvailabilityDialogProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const availForm = useForm<z.infer<typeof availabilitySchema>>({
    resolver: zodResolver(availabilitySchema),
    defaultValues: { availability: 'AVAILABLE' },
  });

  const availMutation = useMutation({
    mutationFn: async (values: z.infer<typeof availabilitySchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/vehicles/{id}/availability', {
          params: { path: { id: vehicle?.id ?? '' } },
          body: {
            availability: values.availability,
            ...(values.note ? { note: values.note } : {}),
            version: vehicle?.version ?? 0,
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.savedSuccess);
      onClose();
      await qc.invalidateQueries({ queryKey: ['vehicles'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        onConflict();
      }
    },
  });

  const { reset: resetForm } = availForm;
  const { reset: clearError } = availMutation;
  useEffect(() => {
    if (vehicle) {
      clearError();
      resetForm({
        availability:
          vehicle.availability === 'MAINTENANCE' || vehicle.availability === 'SUSPENDED'
            ? vehicle.availability
            : 'AVAILABLE',
        ...(vehicle.availabilityNote ? { note: vehicle.availabilityNote } : {}),
      });
    }
  }, [vehicle, resetForm, clearError]);

  return (
    <Modal
      open={vehicle !== null}
      title={`${FLEET_VI.vehicles.availabilityTitle}: ${vehicle?.plate ?? ''}`}
      okText={FLEET_VI.common.save}
      cancelText={FLEET_VI.common.cancel}
      confirmLoading={availMutation.isPending}
      onCancel={() => {
        onClose();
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
            render={({ field }) => <Input.TextArea {...field} value={field.value ?? ''} rows={3} />}
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
