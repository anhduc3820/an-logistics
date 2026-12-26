import { TruckOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Button, Card, Form, Input, Typography } from 'antd';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LIB_VI } from '../../lib/vi';
import { AUTH_VI } from './vi';

const PHONE_REGEX = /^(\+84|0)\d{8,11}$/;

export const loginSchema = z.object({
  phone: z
    .string()
    .trim()
    .min(1, AUTH_VI.phoneRequired)
    .refine((val) => PHONE_REGEX.test(val.replace(/[\s.-]/g, '')), AUTH_VI.phoneInvalid),
  password: z.string().min(1, AUTH_VI.passwordRequired),
});

export type LoginFormValues = z.infer<typeof loginSchema>;

export interface LoginPageProps {
  readonly reason?: string | undefined;
}

export function LoginPage({ reason }: LoginPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();

  const {
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { phone: '', password: '' },
  });

  const loginMutation = useMutation({
    mutationFn: async (values: LoginFormValues) => {
      const res = await api.POST('/api/v1/auth/login', {
        body: {
          phone: values.phone,
          password: values.password,
          client: 'WEB',
        },
      });
      return unwrapResponse(res);
    },
    onSuccess: (user) => {
      // Phiên trước hết hạn thì cache của người đó còn trong tab: người đăng nhập sau không được thấy
      qc.clear();
      qc.setQueryData(['me'], user);
      if (user.mustChangePassword) {
        void navigate({ to: '/change-password' });
      } else {
        void navigate({ to: '/' });
      }
    },
  });

  const { error } = loginMutation;
  const problem = error instanceof ApiError ? error.problem : null;
  // Ở trang này 401 nghĩa là sai thông tin, không phải phiên hết hạn như bảng mã lỗi chung (BUG-003)
  const failure =
    error === null
      ? null
      : problem === null
        ? LIB_VI.loadFailedNetwork
        : problem.status === 401
          ? AUTH_VI.wrongCredentials
          : null;

  return (
    <div className="login-page">
      <div className="login-brand">
        <TruckOutlined className="login-brand-icon" aria-hidden />
        <h1>{AUTH_VI.appTitle}</h1>
        <p>{AUTH_VI.companyName}</p>
      </div>
      <div className="login-form">
        <Card style={{ width: '100%', maxWidth: 400 }}>
          <Typography.Title level={4} style={{ marginBottom: 24 }}>
            {AUTH_VI.loginButton}
          </Typography.Title>

          {reason === 'SESSION_REVOKED' && !failure && (
            <Alert
              type="warning"
              showIcon
              title={AUTH_VI.sessionRevokedBanner}
              style={{ marginBottom: 16 }}
            />
          )}
          {reason === 'UNAUTHENTICATED' && !failure && (
            <Alert
              type="info"
              showIcon
              title={AUTH_VI.sessionExpiredBanner}
              style={{ marginBottom: 16 }}
            />
          )}

          {failure ? (
            <Alert type="error" showIcon title={failure} style={{ marginBottom: 16 }} />
          ) : (
            <FieldErrorsAlert problem={problem} />
          )}

          <Form
            layout="vertical"
            onFinish={() => {
              void handleSubmit((values) => {
                loginMutation.mutate(values);
              })();
            }}
          >
            <Form.Item
              label={AUTH_VI.phoneLabel}
              htmlFor="phone"
              validateStatus={errors.phone ? 'error' : ''}
              help={errors.phone?.message}
            >
              <Controller
                name="phone"
                control={control}
                render={({ field }) => (
                  <Input
                    id="phone"
                    {...field}
                    placeholder={AUTH_VI.phonePlaceholder}
                    autoComplete="username"
                  />
                )}
              />
            </Form.Item>

            <Form.Item
              label={AUTH_VI.passwordLabel}
              htmlFor="password"
              validateStatus={errors.password ? 'error' : ''}
              help={errors.password?.message}
            >
              <Controller
                name="password"
                control={control}
                render={({ field }) => (
                  <Input.Password
                    id="password"
                    {...field}
                    placeholder={AUTH_VI.passwordPlaceholder}
                    autoComplete="current-password"
                  />
                )}
              />
            </Form.Item>

            <Button type="primary" htmlType="submit" block loading={loginMutation.isPending}>
              {AUTH_VI.loginButton}
            </Button>
          </Form>
        </Card>
      </div>
    </div>
  );
}
