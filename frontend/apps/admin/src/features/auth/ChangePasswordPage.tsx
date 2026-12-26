import { zodResolver } from '@hookform/resolvers/zod';
import { onlineManager, useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, App as AntdApp, Button, Card, Form, Input, Typography } from 'antd';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { useMe } from './useMe';
import { AUTH_VI } from './vi';

export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, AUTH_VI.passwordRequired),
    newPassword: z.string().min(1, AUTH_VI.newPasswordRequired).min(8, AUTH_VI.newPasswordMin),
    confirmPassword: z.string().min(1, AUTH_VI.passwordRequired),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    error: AUTH_VI.confirmPasswordMismatch,
    path: ['confirmPassword'],
  });

export type ChangePasswordValues = z.infer<typeof changePasswordSchema>;

/** Mất kết nối, hoặc proxy hay máy chủ lỗi (5xx): có thể máy chủ đã đổi xong (EP-008-R08). */
const isUnclear = (error: unknown) => !(error instanceof ApiError) || error.status >= 500;

export function ChangePasswordPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const { data: me, refetch: refetchMe } = useMe();

  const {
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<ChangePasswordValues>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  });

  const mutation = useMutation({
    mutationFn: async (values: ChangePasswordValues) => {
      try {
        const res = await api.POST('/api/v1/me/password', {
          body: {
            currentPassword: values.currentPassword,
            newPassword: values.newPassword,
          },
        });
        unwrapResponse(res);
      } catch (error) {
        // Chỉ khi buộc đổi thì cờ ở `me` mới cho biết đã đổi xong chưa
        const changed =
          isUnclear(error) &&
          me?.mustChangePassword === true &&
          // đang mất mạng thì `refetch` treo tới khi có mạng
          onlineManager.isOnline() &&
          (await refetchMe()).data?.mustChangePassword === false;
        if (!changed) {
          throw error;
        }
      }
    },
    onSuccess: async () => {
      void message.success(AUTH_VI.passwordChangedSuccess);
      await qc.invalidateQueries({ queryKey: ['me'] });
      void navigate({ to: '/' });
    },
  });

  const unclear = mutation.isError && isUnclear(mutation.error);
  const problem = !unclear && mutation.error instanceof ApiError ? mutation.error.problem : null;

  return (
    <div style={{ maxWidth: 460, margin: '32px auto', padding: 16 }}>
      <Card>
        <Typography.Title level={4}>{AUTH_VI.changePasswordTitle}</Typography.Title>
        {me?.mustChangePassword && (
          <Alert
            type="warning"
            showIcon
            title={AUTH_VI.mustChangePasswordNotice}
            style={{ marginBottom: 16 }}
          />
        )}
        <FieldErrorsAlert problem={problem} />
        {unclear && (
          <Alert
            type="error"
            showIcon
            title={AUTH_VI.passwordChangeUnclear}
            style={{ marginBottom: 16 }}
          />
        )}
        <Form
          layout="vertical"
          onFinish={() => {
            void handleSubmit((values) => {
              mutation.mutate(values);
            })();
          }}
        >
          <Form.Item
            label={AUTH_VI.currentPasswordLabel}
            htmlFor="currentPassword"
            validateStatus={errors.currentPassword ? 'error' : ''}
            help={errors.currentPassword?.message}
          >
            <Controller
              name="currentPassword"
              control={control}
              render={({ field }) => (
                <Input.Password id="currentPassword" {...field} autoComplete="current-password" />
              )}
            />
          </Form.Item>
          <Form.Item
            label={AUTH_VI.newPasswordLabel}
            htmlFor="newPassword"
            validateStatus={errors.newPassword ? 'error' : ''}
            help={errors.newPassword?.message}
          >
            <Controller
              name="newPassword"
              control={control}
              render={({ field }) => (
                <Input.Password id="newPassword" {...field} autoComplete="new-password" />
              )}
            />
          </Form.Item>
          <Form.Item
            label={AUTH_VI.confirmPasswordLabel}
            htmlFor="confirmPassword"
            validateStatus={errors.confirmPassword ? 'error' : ''}
            help={errors.confirmPassword?.message}
          >
            <Controller
              name="confirmPassword"
              control={control}
              render={({ field }) => (
                <Input.Password id="confirmPassword" {...field} autoComplete="new-password" />
              )}
            />
          </Form.Item>
          <Typography.Paragraph type="secondary">{AUTH_VI.otherDevicesNotice}</Typography.Paragraph>
          <Button type="primary" htmlType="submit" block loading={mutation.isPending}>
            {AUTH_VI.savePasswordButton}
          </Button>
        </Form>
      </Card>
    </div>
  );
}
