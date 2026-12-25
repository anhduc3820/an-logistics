import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { DRIVER_STATUS } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Form, Input, Modal, Select, Switch } from 'antd';
import { useEffect } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { FLEET_VI } from './vi';

type DriverDto = components['schemas']['DriverDto'];

const editDriverSchema = z.object({
  employeeCode: z.string().max(40).optional(),
  status: z.enum(['ACTIVE', 'SUSPENDED']),
  statusNote: z.string().max(300).optional(),
  archived: z.boolean(),
});

interface EditDriverDialogProps {
  readonly driver: DriverDto | null;
  readonly onClose: () => void;
  readonly onConflict: () => void;
}

/** Sửa hồ sơ, tình trạng và lưu trữ tài xế (MDM-03). */
export function EditDriverDialog({ driver, onClose, onConflict }: EditDriverDialogProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const editForm = useForm<z.infer<typeof editDriverSchema>>({
    resolver: zodResolver(editDriverSchema),
    defaultValues: { status: 'ACTIVE', archived: false },
  });
  const updateMutation = useMutation({
    mutationFn: async (values: z.infer<typeof editDriverSchema>) =>
      unwrapResponse(
        await api.PUT('/api/v1/drivers/{id}', {
          params: { path: { id: driver?.id ?? '' } },
          body: {
            ...(values.employeeCode ? { employeeCode: values.employeeCode } : {}),
            status: values.status,
            ...(values.statusNote ? { statusNote: values.statusNote } : {}),
            archived: values.archived,
            version: driver?.version ?? 0,
          },
        }),
      ),
    onSuccess: async (_, values) => {
      void message.success(FLEET_VI.common.savedSuccess);
      if (
        (values.status !== 'ACTIVE' || values.archived) &&
        driver?.status === 'ACTIVE' &&
        !driver.archivedAt
      ) {
        void message.warning(FLEET_VI.drivers.openTripsWarning, 8);
      }
      onClose();
      await qc.invalidateQueries({ queryKey: ['drivers'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        onConflict();
      }
    },
  });

  const { reset: resetForm } = editForm;
  const { reset: clearError } = updateMutation;
  useEffect(() => {
    if (driver) {
      clearError();
      resetForm({
        ...(driver.employeeCode ? { employeeCode: driver.employeeCode } : {}),
        status: driver.status === 'SUSPENDED' ? 'SUSPENDED' : 'ACTIVE',
        ...(driver.statusNote ? { statusNote: driver.statusNote } : {}),
        archived: Boolean(driver.archivedAt),
      });
    }
  }, [driver, resetForm, clearError]);

  return (
    <Modal
      open={driver !== null}
      title={FLEET_VI.drivers.editTitle}
      okText={FLEET_VI.common.save}
      cancelText={FLEET_VI.common.cancel}
      confirmLoading={updateMutation.isPending}
      onCancel={() => {
        onClose();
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
  );
}
