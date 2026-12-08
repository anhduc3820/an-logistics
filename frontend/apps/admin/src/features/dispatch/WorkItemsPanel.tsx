import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime, getStatusMeta, WORK_ITEM_SEVERITY, WORK_ITEM_STATUS } from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { Button, Card, Input, Modal, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { useMe } from '../auth/useMe';
import { DISPATCH_VI } from './vi';

type WorkItem = components['schemas']['WorkItemView'];

export function WorkItemsPanel() {
  const me = useMe().data;
  const [closing, setClosing] = useState<WorkItem>();
  const [note, setNote] = useState('');
  const query = useQuery({
    queryKey: ['work-items'],
    refetchInterval: 30_000,
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/work-items', { params: { query: { size: 100 } } })),
  });
  const take = useMutation({
    mutationFn: async (item: WorkItem) =>
      unwrapResponse(
        await api.POST('/api/v1/work-items/{id}/assign', {
          params: { path: { id: item.id ?? '' } },
          body: { version: item.version ?? 0 },
        }),
      ),
    onSettled: () => query.refetch(),
  });
  const close = useMutation({
    mutationFn: async (item: WorkItem) =>
      unwrapResponse(
        await api.POST('/api/v1/work-items/{id}/close', {
          params: { path: { id: item.id ?? '' } },
          body: { resolutionNote: note.trim(), version: item.version ?? 0 },
        }),
      ),
    onSuccess: () => {
      setClosing(undefined);
      setNote('');
    },
    onSettled: () => query.refetch(),
  });
  const failed = query.error ?? take.error ?? close.error;

  return (
    <Card title={DISPATCH_VI.workItemsTitle}>
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <Table<WorkItem>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data?.items ?? []}
        pagination={false}
        locale={{ emptyText: DISPATCH_VI.noWorkItems }}
        columns={[
          {
            title: DISPATCH_VI.severity,
            render: (_, row) => {
              const meta = getStatusMeta(WORK_ITEM_SEVERITY, row.severity);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          { title: DISPATCH_VI.workItem, dataIndex: 'title' },
          { title: DISPATCH_VI.openedAt, render: (_, row) => formatDateTime(row.openedAt) },
          {
            title: DISPATCH_VI.status,
            render: (_, row) => (
              <Space>
                <Tag color={getStatusMeta(WORK_ITEM_STATUS, row.status).color}>
                  {getStatusMeta(WORK_ITEM_STATUS, row.status).label}
                </Tag>
                {row.assigneeUserId && row.assigneeUserId === me?.id ? DISPATCH_VI.mine : null}
              </Space>
            ),
          },
          {
            title: '',
            render: (_, row) => (
              <Can permission="workitem.handle">
                <Space>
                  <Button
                    size="small"
                    onClick={() => {
                      take.mutate(row);
                    }}
                  >
                    {DISPATCH_VI.take}
                  </Button>
                  <Button
                    size="small"
                    onClick={() => {
                      setClosing(row);
                    }}
                  >
                    {DISPATCH_VI.closeItem}
                  </Button>
                </Space>
              </Can>
            ),
          },
        ]}
      />
      <Modal
        open={Boolean(closing)}
        title={DISPATCH_VI.closeItem}
        okText={DISPATCH_VI.confirm}
        cancelText={DISPATCH_VI.close}
        confirmLoading={close.isPending}
        okButtonProps={{ disabled: !note.trim() }}
        onOk={() => {
          if (closing) {
            close.mutate(closing);
          }
        }}
        onCancel={() => {
          setClosing(undefined);
        }}
      >
        <Input.TextArea
          aria-label={DISPATCH_VI.resolution}
          placeholder={DISPATCH_VI.resolution}
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </Modal>
    </Card>
  );
}
