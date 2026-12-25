import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Form, Input, Modal, Select } from 'antd';
import { useEffect } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { driverAccountOptions } from './driverAccounts';
import { FLEET_VI } from './vi';

const createDriverSchema = z.object({
  userId: z.string().trim().min(1, FLEET_VI.drivers.userIdRequired),
  employeeCode: z.string().max(40).optional(),
});

interface CreateDriverDialogProps {
  readonly open: boolean;
  readonly onClose: () => void;
}

/** Tạo hồ sơ tài xế từ một tài khoản đã có (MDM-03). */
export function CreateDriverDialog({ open, onClose }: CreateDriverDialogProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const accountsQuery = useQuery({
    queryKey: ['users', 'driver-accounts'],
    enabled: open,
    queryFn: async () => {
      const [users, drivers] = await Promise.all([
        api.GET('/api/v1/users', { params: { query: { status: 'ACTIVE', size: 200 } } }),
        api.GET('/api/v1/drivers', { params: { query: { includeArchived: true, size: 200 } } }),
      ]);
      return driverAccountOptions(
        unwrapResponse(users).items ?? [],
        unwrapResponse(drivers).items ?? [],
      );
    },
  });

  const createForm = useForm<z.infer<typeof createDriverSchema>>({
    resolver: zodResolver(createDriverSchema),
    defaultValues: { userId: '' },
  });
  const createMutation = useMutation({
    mutationFn: async (values: z.infer<typeof createDriverSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/drivers', {
          body: {
            userId: values.userId,
            ...(values.employeeCode ? { employeeCode: values.employeeCode } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      onClose();
      createForm.reset();
      await qc.invalidateQueries({ queryKey: ['drivers'] });
    },
  });

  const { reset: clearError } = createMutation;
  useEffect(() => {
    if (open) {
      clearError();
    }
  }, [open, clearError]);

  return (
    <Modal
      open={open}
      title={FLEET_VI.drivers.createTitle}
      okText={FLEET_VI.common.create}
      cancelText={FLEET_VI.common.cancel}
      confirmLoading={createMutation.isPending}
      onCancel={() => {
        onClose();
      }}
      onOk={() => {
        void createForm.handleSubmit((v) => {
          createMutation.mutate(v);
        })();
      }}
    >
      <FieldErrorsAlert
        problem={createMutation.error instanceof ApiError ? createMutation.error.problem : null}
      />
      <Form layout="vertical">
        <Form.Item
          label={FLEET_VI.drivers.userId}
          validateStatus={createForm.formState.errors.userId ? 'error' : ''}
          help={createForm.formState.errors.userId?.message}
        >
          <Controller
            name="userId"
            control={createForm.control}
            render={({ field }) => (
              <Select
                showSearch={{ optionFilterProp: 'label' }}
                value={field.value || null}
                loading={accountsQuery.isLoading}
                options={accountsQuery.data ?? []}
                placeholder={FLEET_VI.drivers.userIdPlaceholder}
                notFoundContent={
                  accountsQuery.isError
                    ? FLEET_VI.drivers.accountsForbidden
                    : FLEET_VI.drivers.noAccounts
                }
                onChange={(v: string) => {
                  field.onChange(v);
                }}
              />
            )}
          />
        </Form.Item>
        <Form.Item label={FLEET_VI.drivers.employeeCode}>
          <Controller
            name="employeeCode"
            control={createForm.control}
            render={({ field }) => <Input {...field} value={field.value ?? ''} />}
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
