import { PlusOutlined, UserOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime } from '@tms/domain';
import { Can, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Drawer,
  Form,
  Input,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { PLATFORM_VI } from './vi';
import { RowActions } from '../../lib/RowActions';
import { PageTitle } from '../../lib/PageTitle';
import { saveErrorText, SaveErrorAlert } from '../../lib/SaveErrorAlert';

type UserView = components['schemas']['UserView'];
type SessionView = components['schemas']['SessionView'];

const createUserSchema = z.object({
  fullName: z.string().trim().min(1, PLATFORM_VI.users.fullNameRequired).max(120),
  phone: z.string().trim().min(1, PLATFORM_VI.users.phoneRequired).max(30),
  password: z.string().min(8, PLATFORM_VI.users.passwordMin),
  roleCodes: z.array(z.string()).min(1, PLATFORM_VI.users.roleRequired),
});

const editUserSchema = z.object({
  fullName: z.string().trim().min(1, PLATFORM_VI.users.fullNameRequired).max(120),
  phone: z.string().trim().min(1, PLATFORM_VI.users.phoneRequired).max(30),
  status: z.enum(['ACTIVE', 'DISABLED']),
  roleCodes: z.array(z.string()).min(1, PLATFORM_VI.users.roleRequired),
});

const resetPasswordSchema = z.object({
  newPassword: z.string().min(8, PLATFORM_VI.users.passwordMin),
});

export interface UsersPageProps {
  readonly search?: string | undefined;
  readonly status?: string | undefined;
  readonly page: number;
}

export function UsersPage({ search, status, page }: UsersPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState<UserView | null>(null);
  const [resetTarget, setResetTarget] = useState<UserView | null>(null);
  const [sessionsTarget, setSessionsTarget] = useState<UserView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const usersQuery = useQuery({
    queryKey: ['users', { search, status, page }],
    queryFn: async () => {
      const res = await api.GET('/api/v1/users', {
        params: {
          query: {
            ...(search ? { search } : {}),
            ...(status ? { status } : {}),
            page,
            size: 20,
          },
        },
      });
      return unwrapResponse(res);
    },
  });

  const rolesQuery = useQuery({
    queryKey: ['roles'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/roles')),
  });

  const sessionsQuery = useQuery({
    queryKey: ['user-sessions', sessionsTarget?.id],
    enabled: Boolean(sessionsTarget?.id),
    queryFn: async () => {
      const res = await api.GET('/api/v1/users/{id}/sessions', {
        params: { path: { id: sessionsTarget?.id ?? '' } },
      });
      return unwrapResponse(res);
    },
  });

  const createForm = useForm<z.infer<typeof createUserSchema>>({
    resolver: zodResolver(createUserSchema),
    defaultValues: { fullName: '', phone: '', password: '', roleCodes: ['DISPATCHER'] },
  });

  const editForm = useForm<z.infer<typeof editUserSchema>>({
    resolver: zodResolver(editUserSchema),
    defaultValues: { fullName: '', phone: '', status: 'ACTIVE', roleCodes: [] },
  });

  const resetForm = useForm<z.infer<typeof resetPasswordSchema>>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { newPassword: '' },
  });

  const createMutation = useMutation({
    mutationFn: async (values: z.infer<typeof createUserSchema>) =>
      unwrapResponse(await api.POST('/api/v1/users', { body: values })),
    onSuccess: async () => {
      void message.success(PLATFORM_VI.common.createdSuccess);
      setCreateOpen(false);
      createForm.reset();
      await qc.invalidateQueries({ queryKey: ['users'] });
    },
  });

  const updateMutation = useMutation({
    mutationFn: async ({ roleCodes, ...values }: z.infer<typeof editUserSchema>) => {
      // Không đổi thì không gửi: máy chủ giữ nguyên, kể cả vai trò đã lưu trữ mà nó không nhận gán mới
      const unchanged = [...roleCodes].sort().join() === [...(editing?.roles ?? [])].sort().join();
      return unwrapResponse(
        await api.PUT('/api/v1/users/{id}', {
          params: { path: { id: editing?.id ?? '' } },
          body: {
            ...values,
            ...(unchanged ? {} : { roleCodes }),
            version: editing?.version ?? 0,
          },
        }),
      );
    },
    onSuccess: async (_, values) => {
      void message.success(PLATFORM_VI.common.savedSuccess);
      if (values.status === 'DISABLED' && editing?.status !== 'DISABLED') {
        void message.warning(PLATFORM_VI.users.openTripsWarning, 8);
      }
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['users'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const resetMutation = useMutation({
    mutationFn: async (values: z.infer<typeof resetPasswordSchema>) => {
      unwrapResponse(
        await api.POST('/api/v1/users/{id}/reset-password', {
          params: { path: { id: resetTarget?.id ?? '' } },
          body: { newPassword: values.newPassword },
        }),
      );
    },
    onSuccess: () => {
      void message.success(PLATFORM_VI.users.passwordResetSuccess);
      setResetTarget(null);
      resetForm.reset();
    },
  });

  const revokeSingleMutation = useMutation({
    mutationFn: async (sessionId: string) => {
      unwrapResponse(
        await api.POST('/api/v1/users/{id}/sessions/{sessionId}/revoke', {
          params: { path: { id: sessionsTarget?.id ?? '', sessionId } },
        }),
      );
    },
    onSuccess: async () => {
      void message.success(PLATFORM_VI.users.revokedSuccess);
      await qc.invalidateQueries({ queryKey: ['user-sessions', sessionsTarget?.id] });
    },
    onError: (err) => {
      void message.error(saveErrorText(err));
    },
  });

  const revokeAllMutation = useMutation({
    mutationFn: async () => {
      unwrapResponse(
        await api.POST('/api/v1/users/{id}/revoke-sessions', {
          params: { path: { id: sessionsTarget?.id ?? '' } },
        }),
      );
    },
    onSuccess: async () => {
      void message.success(PLATFORM_VI.users.revokedSuccess);
      await qc.invalidateQueries({ queryKey: ['user-sessions', sessionsTarget?.id] });
    },
    onError: (err) => {
      void message.error(saveErrorText(err));
    },
  });

  const roleNameMap = new Map<string, string>(Object.entries(PLATFORM_VI.users.roleNames));
  for (const r of rolesQuery.data ?? []) {
    if (r.code && r.name) {
      roleNameMap.set(r.code, r.name);
    }
  }

  const roleOptions = (rolesQuery.data ?? [])
    .filter((r) => !r.archivedAt)
    .map((r) => ({
      value: r.code ?? '',
      label: roleNameMap.get(r.code ?? '') ?? r.name ?? r.code ?? '',
    }));

  const updateSearch = (next: {
    search?: string | undefined;
    status?: string | undefined;
    page?: number;
  }) => {
    void navigate({
      to: '/users',
      search: {
        search: 'search' in next ? next.search : search,
        status: 'status' in next ? next.status : status,
        page: next.page ?? 0,
      },
    });
  };

  return (
    <Card
      title={<PageTitle icon={<UserOutlined />}>{PLATFORM_VI.users.title}</PageTitle>}
      extra={
        <Can permission="user.manage">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              createMutation.reset();
              setCreateOpen(true);
            }}
          >
            {PLATFORM_VI.common.create}
          </Button>
        </Can>
      }
    >
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search
          allowClear
          defaultValue={search ?? ''}
          placeholder={PLATFORM_VI.users.searchPlaceholder}
          style={{ width: 280 }}
          onSearch={(val) => {
            updateSearch({ search: val.trim() || undefined, page: 0 });
          }}
        />
        <Select
          allowClear
          placeholder={PLATFORM_VI.users.allStatuses}
          value={status}
          style={{ width: 180 }}
          options={[
            { value: 'ACTIVE', label: PLATFORM_VI.common.active },
            { value: 'DISABLED', label: PLATFORM_VI.common.disabled },
          ]}
          onChange={(val: string | undefined) => {
            updateSearch({ status: val, page: 0 });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[usersQuery]} />
      <Table<UserView>
        rowKey={(r) => r.id ?? ''}
        loading={usersQuery.isLoading}
        dataSource={usersQuery.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: usersQuery.data?.total ?? 0,
          onChange: (p) => {
            updateSearch({ page: p - 1 });
          },
        }}
        columns={[
          { title: PLATFORM_VI.users.fullName, dataIndex: 'fullName' },
          { title: PLATFORM_VI.users.phone, dataIndex: 'phone' },
          {
            title: PLATFORM_VI.users.roles,
            dataIndex: 'roles',
            render: (roles: string[] | undefined) => (
              <Space wrap>
                {(roles ?? []).map((r) => (
                  <Tag key={r} color="blue">
                    {roleNameMap.get(r) ?? r}
                  </Tag>
                ))}
              </Space>
            ),
          },
          {
            title: PLATFORM_VI.common.status,
            dataIndex: 'status',
            render: (val: string | undefined) => (
              <Tag color={val === 'ACTIVE' ? 'success' : 'error'}>
                {val === 'ACTIVE' ? PLATFORM_VI.common.active : PLATFORM_VI.common.disabled}
              </Tag>
            ),
          },
          {
            title: PLATFORM_VI.common.actions,
            render: (_, record) => (
              <RowActions
                primary={{
                  label: PLATFORM_VI.common.edit,
                  onClick: () => {
                    updateMutation.reset();
                    setEditing(record);
                    editForm.reset({
                      fullName: record.fullName ?? '',
                      phone: record.phone ?? '',
                      status: record.status === 'DISABLED' ? 'DISABLED' : 'ACTIVE',
                      roleCodes: record.roles ?? [],
                    });
                  },
                  permission: 'user.manage',
                }}
                more={[
                  {
                    label: PLATFORM_VI.users.resetPassword,
                    onClick: () => {
                      resetMutation.reset();
                      setResetTarget(record);
                    },
                    permission: 'user.manage',
                  },
                  {
                    label: PLATFORM_VI.users.sessions,
                    onClick: () => {
                      setSessionsTarget(record);
                    },
                    permission: 'user.manage',
                  },
                ]}
              />
            ),
          },
        ]}
      />

      <Modal
        open={createOpen}
        title={PLATFORM_VI.users.createTitle}
        okText={PLATFORM_VI.common.create}
        cancelText={PLATFORM_VI.common.cancel}
        confirmLoading={createMutation.isPending}
        onCancel={() => {
          setCreateOpen(false);
        }}
        onOk={() => {
          void createForm.handleSubmit((v) => {
            createMutation.mutate(v);
          })();
        }}
      >
        <SaveErrorAlert error={createMutation.error} />
        <Form layout="vertical">
          <Form.Item
            label={PLATFORM_VI.users.fullName}
            htmlFor="createForm-fullName"
            validateStatus={createForm.formState.errors.fullName ? 'error' : ''}
            help={createForm.formState.errors.fullName?.message}
          >
            <Controller
              name="fullName"
              control={createForm.control}
              render={({ field }) => (
                <Input id="createForm-fullName" autoComplete="off" {...field} />
              )}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.users.phone}
            htmlFor="createForm-phone"
            validateStatus={createForm.formState.errors.phone ? 'error' : ''}
            help={createForm.formState.errors.phone?.message}
          >
            <Controller
              name="phone"
              control={createForm.control}
              render={({ field }) => <Input id="createForm-phone" autoComplete="off" {...field} />}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.users.password}
            htmlFor="createForm-password"
            validateStatus={createForm.formState.errors.password ? 'error' : ''}
            help={createForm.formState.errors.password?.message}
          >
            <Controller
              name="password"
              control={createForm.control}
              render={({ field }) => (
                <Input.Password id="createForm-password" autoComplete="new-password" {...field} />
              )}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.users.roles}
            htmlFor="createForm-roles"
            validateStatus={createForm.formState.errors.roleCodes ? 'error' : ''}
            help={createForm.formState.errors.roleCodes?.message}
          >
            <Controller
              name="roleCodes"
              control={createForm.control}
              render={({ field }) => (
                <Select {...field} id="createForm-roles" mode="multiple" options={roleOptions} />
              )}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={editing !== null}
        title={PLATFORM_VI.users.editTitle}
        okText={PLATFORM_VI.common.save}
        cancelText={PLATFORM_VI.common.cancel}
        confirmLoading={updateMutation.isPending}
        onCancel={() => {
          setEditing(null);
        }}
        onOk={() => {
          void editForm.handleSubmit((v) => {
            updateMutation.mutate(v);
          })();
        }}
      >
        <SaveErrorAlert error={updateMutation.error} />
        <Form layout="vertical">
          <Form.Item
            label={PLATFORM_VI.users.fullName}
            htmlFor="editForm-fullName"
            validateStatus={editForm.formState.errors.fullName ? 'error' : ''}
            help={editForm.formState.errors.fullName?.message}
          >
            <Controller
              name="fullName"
              control={editForm.control}
              render={({ field }) => <Input id="editForm-fullName" autoComplete="off" {...field} />}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.users.phone}
            htmlFor="editForm-phone"
            validateStatus={editForm.formState.errors.phone ? 'error' : ''}
            help={editForm.formState.errors.phone?.message}
          >
            <Controller
              name="phone"
              control={editForm.control}
              render={({ field }) => <Input id="editForm-phone" autoComplete="off" {...field} />}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.users.roles}
            htmlFor="editForm-roles"
            validateStatus={editForm.formState.errors.roleCodes ? 'error' : ''}
            help={editForm.formState.errors.roleCodes?.message}
          >
            <Controller
              name="roleCodes"
              control={editForm.control}
              render={({ field }) => (
                <Select {...field} id="editForm-roles" mode="multiple" options={roleOptions} />
              )}
            />
          </Form.Item>
          <Form.Item label={PLATFORM_VI.common.status}>
            <Controller
              name="status"
              control={editForm.control}
              render={({ field }) => (
                <Select
                  {...field}
                  options={[
                    { value: 'ACTIVE', label: PLATFORM_VI.common.active },
                    { value: 'DISABLED', label: PLATFORM_VI.common.disabled },
                  ]}
                />
              )}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={resetTarget !== null}
        title={PLATFORM_VI.users.resetPasswordTitle}
        okText={PLATFORM_VI.common.save}
        cancelText={PLATFORM_VI.common.cancel}
        confirmLoading={resetMutation.isPending}
        onCancel={() => {
          setResetTarget(null);
        }}
        onOk={() => {
          void resetForm.handleSubmit((v) => {
            resetMutation.mutate(v);
          })();
        }}
      >
        <SaveErrorAlert error={resetMutation.error} />
        <Typography.Paragraph>{resetTarget?.fullName}</Typography.Paragraph>
        <Form layout="vertical">
          <Form.Item
            label={PLATFORM_VI.users.newPassword}
            htmlFor="resetForm-newPassword"
            validateStatus={resetForm.formState.errors.newPassword ? 'error' : ''}
            help={resetForm.formState.errors.newPassword?.message}
          >
            <Controller
              name="newPassword"
              control={resetForm.control}
              render={({ field }) => (
                <Input.Password id="resetForm-newPassword" autoComplete="new-password" {...field} />
              )}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer
        open={sessionsTarget !== null}
        title={`${PLATFORM_VI.users.sessionsTitle}: ${sessionsTarget?.fullName ?? ''}`}
        size="large"
        onClose={() => {
          setSessionsTarget(null);
        }}
        extra={
          <Button
            danger
            loading={revokeAllMutation.isPending}
            onClick={() => {
              revokeAllMutation.mutate();
            }}
          >
            {PLATFORM_VI.users.revokeAllSessions}
          </Button>
        }
      >
        <LoadErrorAlert queries={[sessionsQuery]} />
        <Table<SessionView>
          rowKey={(s) => s.id ?? ''}
          loading={sessionsQuery.isLoading}
          dataSource={sessionsQuery.data ?? []}
          pagination={false}
          columns={[
            { title: PLATFORM_VI.users.client, dataIndex: 'client' },
            {
              title: PLATFORM_VI.users.device,
              dataIndex: 'deviceName',
              render: (v: string | undefined) => v ?? '—',
            },
            {
              title: PLATFORM_VI.users.lastSeen,
              dataIndex: 'lastSeenAt',
              render: (v: string | undefined) => formatDateTime(v),
            },
            {
              title: PLATFORM_VI.users.sessionStatus,
              dataIndex: 'revokedAt',
              render: (v: string | undefined) => (
                <Tag color={v ? 'default' : 'success'}>
                  {v ? PLATFORM_VI.users.sessionRevoked : PLATFORM_VI.users.sessionActive}
                </Tag>
              ),
            },
            {
              title: PLATFORM_VI.common.actions,
              render: (_, s) =>
                s.revokedAt ? null : (
                  <Button
                    size="small"
                    danger
                    onClick={() => {
                      if (s.id) {
                        revokeSingleMutation.mutate(s.id);
                      }
                    }}
                  >
                    {PLATFORM_VI.users.revokeSession}
                  </Button>
                ),
            },
          ]}
        />
      </Drawer>

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setEditing(null);
          void qc.invalidateQueries({ queryKey: ['users'] });
        }}
      />
    </Card>
  );
}
