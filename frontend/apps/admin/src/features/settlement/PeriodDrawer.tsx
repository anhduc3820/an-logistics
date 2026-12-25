import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { formatDate, getStatusMeta, SETTLEMENT_PERIOD_STATUS } from '@tms/domain';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import { Alert, Button, Drawer, Popconfirm, Space, Spin, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { ExportBar } from './ExportBar';
import { LinesTable } from './LinesTable';
import { CustomerConfirmDialog, ReopenDialog } from './PeriodDialogs';
import { VersionsPanel } from './VersionsPanel';
import { SETTLEMENT_VI } from './vi';

export function PeriodDrawer({
  periodId,
  onClose,
}: {
  readonly periodId: string;
  readonly onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [dialog, setDialog] = useState<'reopen' | 'confirm'>();
  const detail = useQuery({
    queryKey: ['settlement-period', periodId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/periods/{id}/lines', {
          params: { path: { id: periodId } },
        }),
      ),
  });
  const period = detail.data?.period;

  const reload = () => {
    setDialog(undefined);
    for (const key of [
      ['settlement-period', periodId],
      ['settlement-periods'],
      ['settlement-versions', periodId],
      ['reopen-requests'],
      ['settlement-discrepancies'],
    ]) {
      void queryClient.invalidateQueries({ queryKey: key });
    }
  };

  const close = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/settlement/periods/{id}/close', {
          params: { path: { id: periodId } },
          body: { version: period?.version ?? 0 },
        }),
      ),
    onSuccess: reload,
  });
  const failed = close.error ?? detail.error;
  const problem = failed instanceof ApiError ? failed.problem : null;
  const meta = getStatusMeta(SETTLEMENT_PERIOD_STATUS, period?.status);

  return (
    <Drawer
      open
      size={1100}
      title={
        period
          ? `${period.customerName ?? ''} · ${formatDate(period.periodStart)} – ${formatDate(period.periodEnd)}`
          : SETTLEMENT_VI.period
      }
      onClose={onClose}
    >
      <FieldErrorsAlert problem={problem} />
      {period ? (
        <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
          <Space wrap>
            <Tag color={meta.color}>{meta.label}</Tag>
            {period.currentVersion ? (
              <span>
                {SETTLEMENT_VI.version} {period.currentVersion}
              </span>
            ) : null}
            {period.customerConfirmedOn ? (
              <span>
                {SETTLEMENT_VI.confirmedOn}: {formatDate(period.customerConfirmedOn)}
              </span>
            ) : null}
          </Space>
          {period.status === 'OPEN' ? (
            <Alert type="info" showIcon title={SETTLEMENT_VI.draftNote} />
          ) : null}
          <Space wrap>
            {period.status === 'OPEN' ? (
              <Can permission="period.close">
                <Popconfirm
                  title={SETTLEMENT_VI.closeConfirm}
                  okText={SETTLEMENT_VI.confirm}
                  cancelText={SETTLEMENT_VI.cancel}
                  onConfirm={() => {
                    close.mutate();
                  }}
                >
                  <Button type="primary" loading={close.isPending}>
                    {SETTLEMENT_VI.close}
                  </Button>
                </Popconfirm>
              </Can>
            ) : null}
            {period.status === 'CLOSED' ? (
              <Can permission="period.reopen.request">
                <Button
                  onClick={() => {
                    setDialog('reopen');
                  }}
                >
                  {SETTLEMENT_VI.requestReopen}
                </Button>
              </Can>
            ) : null}
            <Can permission="statement.manage">
              <Button
                onClick={() => {
                  setDialog('confirm');
                }}
              >
                {SETTLEMENT_VI.customerConfirm}
              </Button>
            </Can>
          </Space>
          <Can permission="statement.export">
            <ExportBar
              periodId={periodId}
              defaultTemplate={period.statementTemplate ?? 'STANDARD'}
            />
          </Can>
          <LinesTable lines={detail.data?.lines ?? []} loading={detail.isFetching} />
          <VersionsPanel periodId={periodId} />
          {dialog === 'reopen' ? (
            <ReopenDialog
              period={period}
              onClose={() => {
                setDialog(undefined);
              }}
              onDone={reload}
            />
          ) : null}
          {dialog === 'confirm' ? (
            <CustomerConfirmDialog
              period={period}
              onClose={() => {
                setDialog(undefined);
              }}
              onDone={reload}
            />
          ) : null}
        </Space>
      ) : (
        <Spin />
      )}
      <VersionConflictModal
        open={problem?.code === 'VERSION_CONFLICT'}
        onCancel={() => {
          close.reset();
        }}
        onReload={() => {
          close.reset();
          reload();
        }}
      />
    </Drawer>
  );
}
