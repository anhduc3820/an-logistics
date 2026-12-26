import { BellOutlined } from '@ant-design/icons';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime, getStatusMeta, WORK_ITEM_SEVERITY, WORK_ITEM_STATUS } from '@tms/domain';
import { Can } from '@tms/ui';
import { Button, Card, Input, Modal, Popconfirm, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useMe } from '../auth/useMe';
import { DriverContact } from './DriverContact';
import { UndeliveredEventDialog } from './UndeliveredEventDialog';
import { DISPATCH_VI } from './vi';
import { formatWorkItemTitle } from './workItemText';
import { PageTitle } from '../../lib/PageTitle';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

type WorkItem = components['schemas']['WorkItemView'];

const RETURN_MODES = ['ATTACH_TO_TRIP', 'REDELIVER', 'MANUAL'] as const;
type ReturnMode = (typeof RETURN_MODES)[number];
/** Việc này chỉ đóng khi thao tác của tài xế được nhập bù hoặc bỏ qua (Đ-62). */
const UNDELIVERED = 'UndeliveredEvent';

const PAGE_SIZE = 20;

interface WorkItemsPanelProps {
  readonly onOpenTrip?: (tripId: string) => void;
}

export function WorkItemsPanel({ onOpenTrip }: WorkItemsPanelProps) {
  const me = useMe().data;
  const queryClient = useQueryClient();
  const [closing, setClosing] = useState<WorkItem>();
  const [note, setNote] = useState('');
  const [undeliveredId, setUndeliveredId] = useState<string>();
  const [page, setPage] = useState(0);
  const query = useQuery({
    queryKey: ['work-items', 'page', page],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/work-items', { params: { query: { page, size: PAGE_SIZE } } }),
      ),
    placeholderData: keepPreviousData,
  });
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['work-items'] });
  };
  // Đóng hết việc của trang cuối thì lùi về trang trước, không để bảng trống
  if (page > 0 && !query.isPlaceholderData && query.data?.items?.length === 0) {
    setPage(page - 1);
  }
  const take = useMutation({
    mutationFn: async (item: WorkItem) =>
      unwrapResponse(
        await api.POST('/api/v1/work-items/{id}/assign', {
          params: { path: { id: item.id ?? '' } },
          body: { version: item.version ?? 0 },
        }),
      ),
    onSettled: refresh,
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
    onSettled: refresh,
  });
  const resolve = useMutation({
    mutationFn: async ({ item, mode }: { item: WorkItem; mode: ReturnMode }) =>
      unwrapResponse(
        await api.POST('/api/v1/work-items/{id}/resolve-return', {
          params: { path: { id: item.id ?? '' } },
          body: { mode, version: item.version ?? 0 },
        }),
      ),
    onSettled: refresh,
  });
  const failed = take.error ?? resolve.error;

  return (
    <Card title={<PageTitle icon={<BellOutlined />}>{DISPATCH_VI.workItemsTitle}</PageTitle>}>
      <SaveErrorAlert error={failed} />
      <LoadErrorAlert queries={[query]} />
      <Table<WorkItem>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: query.data?.total ?? 0,
          hideOnSinglePage: true,
          showSizeChanger: false,
          onChange: (next) => {
            setPage(next - 1);
          },
        }}
        locale={{ emptyText: DISPATCH_VI.noWorkItems }}
        columns={[
          {
            title: DISPATCH_VI.severity,
            render: (_, row) => {
              const meta = getStatusMeta(WORK_ITEM_SEVERITY, row.severity);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          {
            title: DISPATCH_VI.workItem,
            render: (_, row) => (
              <>
                {formatWorkItemTitle(row.title)}
                <DriverContact item={row} />
                {onOpenTrip && row.tripId ? (
                  <Button
                    type="link"
                    size="small"
                    onClick={() => {
                      onOpenTrip(row.tripId ?? '');
                    }}
                  >
                    {DISPATCH_VI.openTrip}
                  </Button>
                ) : null}
                {row.orderId ? (
                  <Link to="/orders/$orderId" params={{ orderId: row.orderId }}>
                    {DISPATCH_VI.openOrder}
                  </Link>
                ) : null}
              </>
            ),
          },
          {
            title: DISPATCH_VI.openedAt,
            className: 'nowrap',
            render: (_, row) => formatDateTime(row.openedAt),
          },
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
                  {row.type === 'STOP_ISSUE' &&
                    row.status !== 'CLOSED' &&
                    RETURN_MODES.map((mode) => {
                      const run = () => {
                        resolve.mutate({ item: row, mode });
                      };
                      const button = (
                        <Button
                          key={mode}
                          size="small"
                          loading={resolve.isPending}
                          onClick={mode === 'MANUAL' ? undefined : run}
                        >
                          {DISPATCH_VI.returnModes[mode]}
                        </Button>
                      );
                      return mode === 'MANUAL' ? (
                        <Popconfirm
                          key={mode}
                          title={DISPATCH_VI.returnManualConfirm.text}
                          okText={DISPATCH_VI.confirm}
                          cancelText={DISPATCH_VI.close}
                          onConfirm={run}
                        >
                          {button}
                        </Popconfirm>
                      ) : (
                        button
                      );
                    })}
                  {row.sourceRefType === UNDELIVERED ? (
                    <Can permission="trip.backfill">
                      <Button
                        size="small"
                        onClick={() => {
                          setUndeliveredId(row.sourceRefId);
                        }}
                      >
                        {DISPATCH_VI.undelivered.open}
                      </Button>
                    </Can>
                  ) : (
                    <Button
                      size="small"
                      onClick={() => {
                        setClosing(row);
                      }}
                    >
                      {DISPATCH_VI.closeItem}
                    </Button>
                  )}
                </Space>
              </Can>
            ),
          },
        ]}
      />
      {undeliveredId ? (
        <UndeliveredEventDialog
          eventId={undeliveredId}
          onClose={() => {
            setUndeliveredId(undefined);
          }}
        />
      ) : null}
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
          close.reset();
          setClosing(undefined);
        }}
      >
        <SaveErrorAlert error={close.error} />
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
