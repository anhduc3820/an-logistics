import { PlusOutlined, TagsOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Switch,
  Table,
  Tag,
} from 'antd';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { PLATFORM_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type ReasonCodeView = components['schemas']['ReasonCodeView'];

const REASON_GROUPS = Object.entries(PLATFORM_VI.reasonCodes.groups).map(([value, label]) => ({
  value,
  label,
}));

const createSchema = z.object({
  groupCode: z.string().min(1),
  code: z.string().trim().min(1, PLATFORM_VI.reasonCodes.codeRequired).max(40),
  label: z.string().trim().min(1, PLATFORM_VI.reasonCodes.labelRequired).max(160),
  requiresPhoto: z.boolean(),
  requiresNote: z.boolean(),
  sortOrder: z.number().int().min(0).max(999),
});

const editSchema = z.object({
  label: z.string().trim().min(1, PLATFORM_VI.reasonCodes.labelRequired).max(160),
  requiresPhoto: z.boolean(),
  requiresNote: z.boolean(),
  sortOrder: z.number().int().min(0).max(999),
  archived: z.boolean(),
});

export interface ReasonCodesPageProps {
  readonly group?: string | undefined;
}

export function ReasonCodesPage({ group }: ReasonCodesPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState<ReasonCodeView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const query = useQuery({
    queryKey: ['reason-codes', { group }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/reason-codes', {
          params: { query: { ...(group ? { group } : {}), includeArchived: true } },
        }),
      ),
  });

  const createForm = useForm<z.infer<typeof createSchema>>({
    resolver: zodResolver(createSchema),
    defaultValues: {
      groupCode: group ?? 'CANCEL',
      code: '',
      label: '',
      requiresPhoto: false,
      requiresNote: false,
      sortOrder: 10,
    },
  });

  const editForm = useForm<z.infer<typeof editSchema>>({
    resolver: zodResolver(editSchema),
    defaultValues: {
      label: '',
      requiresPhoto: false,
      requiresNote: false,
      sortOrder: 10,
      archived: false,
    },
  });

  const createMutation = useMutation({
    mutationFn: async (values: z.infer<typeof createSchema>) =>
      unwrapResponse(await api.POST('/api/v1/reason-codes', { body: values })),
    onSuccess: async () => {
      void message.success(PLATFORM_VI.common.createdSuccess);
      setCreateOpen(false);
      createForm.reset();
      await qc.invalidateQueries({ queryKey: ['reason-codes'] });
    },
  });

  const updateMutation = useMutation({
    mutationFn: async (values: z.infer<typeof editSchema>) =>
      unwrapResponse(
        await api.PUT('/api/v1/reason-codes/{id}', {
          params: { path: { id: editing?.id ?? '' } },
          body: { ...values, version: editing?.version ?? 0 },
        }),
      ),
    onSuccess: async () => {
      void message.success(PLATFORM_VI.common.savedSuccess);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['reason-codes'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  return (
    <Card
      title={<PageTitle icon={<TagsOutlined />}>{PLATFORM_VI.reasonCodes.title}</PageTitle>}
      extra={
        <Can permission="settings.manage">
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
      <Space style={{ marginBottom: 16 }}>
        <Select
          allowClear
          placeholder={PLATFORM_VI.reasonCodes.allGroups}
          value={group}
          style={{ width: 260 }}
          options={REASON_GROUPS}
          onChange={(val: string | undefined) => {
            void navigate({ to: '/reason-codes', search: { group: val } });
          }}
        />
      </Space>

      <LoadErrorAlert queries={[query]} />
      <Table<ReasonCodeView>
        rowKey={(r) => r.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data ?? []}
        pagination={{ pageSize: 25 }}
        columns={[
          {
            title: PLATFORM_VI.reasonCodes.group,
            dataIndex: 'groupCode',
            render: (v: keyof typeof PLATFORM_VI.reasonCodes.groups) =>
              PLATFORM_VI.reasonCodes.groups[v],
          },
          { title: PLATFORM_VI.reasonCodes.code, dataIndex: 'code' },
          { title: PLATFORM_VI.reasonCodes.label, dataIndex: 'label' },
          {
            title: PLATFORM_VI.reasonCodes.requiresPhoto,
            dataIndex: 'requiresPhoto',
            render: (v: boolean | undefined) =>
              v ? PLATFORM_VI.common.yes : PLATFORM_VI.common.no,
          },
          {
            title: PLATFORM_VI.reasonCodes.requiresNote,
            dataIndex: 'requiresNote',
            render: (v: boolean | undefined) =>
              v ? PLATFORM_VI.common.yes : PLATFORM_VI.common.no,
          },
          { title: PLATFORM_VI.reasonCodes.sortOrder, dataIndex: 'sortOrder' },
          {
            title: PLATFORM_VI.common.status,
            dataIndex: 'archivedAt',
            render: (v: string | undefined) => (
              <Tag color={v ? 'default' : 'success'}>
                {v ? PLATFORM_VI.common.archived : PLATFORM_VI.common.active}
              </Tag>
            ),
          },
          {
            title: PLATFORM_VI.common.actions,
            render: (_, record) => (
              <Can permission="settings.manage">
                <Button
                  size="small"
                  onClick={() => {
                    updateMutation.reset();
                    setEditing(record);
                    editForm.reset({
                      label: record.label ?? '',
                      requiresPhoto: Boolean(record.requiresPhoto),
                      requiresNote: Boolean(record.requiresNote),
                      sortOrder: record.sortOrder ?? 0,
                      archived: Boolean(record.archivedAt),
                    });
                  }}
                >
                  {PLATFORM_VI.common.edit}
                </Button>
              </Can>
            ),
          },
        ]}
      />

      <Modal
        open={createOpen}
        title={PLATFORM_VI.reasonCodes.createTitle}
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
        <FieldErrorsAlert
          problem={createMutation.error instanceof ApiError ? createMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item label={PLATFORM_VI.reasonCodes.group}>
            <Controller
              name="groupCode"
              control={createForm.control}
              render={({ field }) => <Select {...field} options={REASON_GROUPS} />}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.reasonCodes.code}
            validateStatus={createForm.formState.errors.code ? 'error' : ''}
            help={createForm.formState.errors.code?.message}
          >
            <Controller
              name="code"
              control={createForm.control}
              render={({ field }) => <Input {...field} />}
            />
          </Form.Item>
          <Form.Item
            label={PLATFORM_VI.reasonCodes.label}
            validateStatus={createForm.formState.errors.label ? 'error' : ''}
            help={createForm.formState.errors.label?.message}
          >
            <Controller
              name="label"
              control={createForm.control}
              render={({ field }) => <Input {...field} />}
            />
          </Form.Item>
          <Form.Item label={PLATFORM_VI.reasonCodes.sortOrder}>
            <Controller
              name="sortOrder"
              control={createForm.control}
              render={({ field }) => (
                <InputNumber
                  min={0}
                  max={999}
                  value={field.value}
                  onChange={(v) => {
                    field.onChange(v ?? 0);
                  }}
                />
              )}
            />
          </Form.Item>
          <Space size="large">
            <Form.Item label={PLATFORM_VI.reasonCodes.requiresPhoto}>
              <Controller
                name="requiresPhoto"
                control={createForm.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
            <Form.Item label={PLATFORM_VI.reasonCodes.requiresNote}>
              <Controller
                name="requiresNote"
                control={createForm.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
          </Space>
        </Form>
      </Modal>

      <Modal
        open={editing !== null}
        title={PLATFORM_VI.reasonCodes.editTitle}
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
        <FieldErrorsAlert
          problem={updateMutation.error instanceof ApiError ? updateMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item
            label={PLATFORM_VI.reasonCodes.label}
            validateStatus={editForm.formState.errors.label ? 'error' : ''}
            help={editForm.formState.errors.label?.message}
          >
            <Controller
              name="label"
              control={editForm.control}
              render={({ field }) => <Input {...field} />}
            />
          </Form.Item>
          <Form.Item label={PLATFORM_VI.reasonCodes.sortOrder}>
            <Controller
              name="sortOrder"
              control={editForm.control}
              render={({ field }) => (
                <InputNumber
                  min={0}
                  max={999}
                  value={field.value}
                  onChange={(v) => {
                    field.onChange(v ?? 0);
                  }}
                />
              )}
            />
          </Form.Item>
          <Space size="large">
            <Form.Item label={PLATFORM_VI.reasonCodes.requiresPhoto}>
              <Controller
                name="requiresPhoto"
                control={editForm.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
            <Form.Item label={PLATFORM_VI.reasonCodes.requiresNote}>
              <Controller
                name="requiresNote"
                control={editForm.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
            <Form.Item label={PLATFORM_VI.common.archived}>
              <Controller
                name="archived"
                control={editForm.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
          </Space>
        </Form>
      </Modal>

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setEditing(null);
          void qc.invalidateQueries({ queryKey: ['reason-codes'] });
        }}
      />
    </Card>
  );
}
