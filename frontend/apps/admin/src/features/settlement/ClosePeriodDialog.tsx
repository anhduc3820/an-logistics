import { useMutation, useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { Alert, Checkbox, Modal, Space, Spin, Typography } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { READINESS, SETTLEMENT_VI } from './vi';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

type Finding = components['schemas']['Finding'];

function describe(finding: Finding): string {
  const label = READINESS[finding.code ?? ''] ?? finding.code ?? '';
  return finding.periodEnd
    ? `${label} (${formatDate(finding.periodEnd)})`
    : `${label}: ${String(finding.count ?? 0)}`;
}

/** Đơn dính vướng mắc, mở ở thẻ mới để không mất hộp chốt kỳ. */
function Orders({ finding }: { readonly finding: Finding }) {
  const orders = finding.orders ?? [];
  const more = (finding.count ?? 0) - orders.length;
  if (orders.length === 0) {
    return null;
  }
  return (
    <Space size={8} wrap style={{ paddingInlineStart: 24 }}>
      {orders.map((o) => (
        <Link
          key={o.orderId}
          to="/orders/$orderId"
          params={{ orderId: o.orderId ?? '' }}
          target="_blank"
        >
          {o.orderCode}
        </Link>
      ))}
      {more > 0 ? (
        <Typography.Text type="secondary">
          {SETTLEMENT_VI.moreOrders.replace('{n}', String(more))}
        </Typography.Text>
      ) : null}
    </Space>
  );
}

/** Chốt kỳ (BR-24, Đ-71): nêu việc còn dở, bắt xác nhận từng loại; kỳ sạch vẫn chỉ hai lần bấm. */
export function ClosePeriodDialog({
  periodId,
  version,
  onClose,
  onDone,
  onConflict,
}: {
  readonly periodId: string;
  readonly version: number;
  readonly onClose: () => void;
  readonly onDone: () => void;
  readonly onConflict: () => void;
}) {
  const [accepted, setAccepted] = useState<readonly string[]>([]);
  const readiness = useQuery({
    queryKey: ['settlement-readiness', periodId],
    // mở hộp là phải thấy tình hình lúc này, không dùng lại kết quả lần trước
    gcTime: 0,
    queryFn: async () => {
      try {
        return unwrapResponse(
          await api.GET('/api/v1/settlement/periods/{id}/readiness', {
            params: { path: { id: periodId } },
          }),
        );
      } catch (error) {
        // máy chủ bản cũ chưa có báo cáo này: chốt như trước
        if (error instanceof ApiError && error.problem.status === 404) {
          return { findings: [] };
        }
        throw error;
      }
    },
  });
  const findings = readiness.data?.findings ?? [];
  const blockers = findings.filter((f) => f.severity === 'BLOCKER');
  const warnings = findings.filter((f) => f.severity !== 'BLOCKER');
  const codes = warnings.map((f) => f.code ?? '');

  const close = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/settlement/periods/{id}/close', {
          params: { path: { id: periodId } },
          body: { version, acknowledgedWarnings: codes },
        }),
      ),
    onSuccess: onDone,
    onError: (error) => {
      if (error instanceof ApiError && error.problem.code === 'VERSION_CONFLICT') {
        onConflict();
        return;
      }
      void readiness.refetch();
    },
  });
  const problem = close.error instanceof ApiError ? close.error.problem : null;
  const changed =
    problem?.code === 'WARNINGS_NOT_ACKNOWLEDGED' || problem?.code === 'PERIOD_NOT_READY';

  return (
    <Modal
      open
      title={SETTLEMENT_VI.close}
      okText={SETTLEMENT_VI.confirm}
      cancelText={SETTLEMENT_VI.cancel}
      confirmLoading={close.isPending}
      okButtonProps={{
        disabled:
          !readiness.isSuccess ||
          readiness.isFetching ||
          blockers.length > 0 ||
          codes.some((code) => !accepted.includes(code)),
      }}
      onOk={() => {
        close.mutate();
      }}
      onCancel={onClose}
    >
      <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
        {changed ? (
          <Alert type="info" showIcon title={SETTLEMENT_VI.readinessChanged} />
        ) : (
          <SaveErrorAlert error={close.error} />
        )}
        <LoadErrorAlert queries={[readiness]} />
        <span>{SETTLEMENT_VI.closeConfirm}</span>
        {readiness.isLoading ? <Spin /> : null}
        {blockers.length > 0 ? (
          <Alert
            type="error"
            showIcon
            title={SETTLEMENT_VI.blockers}
            description={blockers.map((f) => (
              <div key={f.code}>{describe(f)}</div>
            ))}
          />
        ) : null}
        {warnings.length > 0 ? (
          <Alert
            type="warning"
            showIcon
            title={SETTLEMENT_VI.warnings}
            description={
              <Space orientation="vertical" style={{ width: '100%' }}>
                {warnings.map((f) => (
                  <div key={f.code}>
                    <Checkbox
                      checked={accepted.includes(f.code ?? '')}
                      onChange={(e) => {
                        const code = f.code ?? '';
                        setAccepted(
                          e.target.checked
                            ? [...accepted, code]
                            : accepted.filter((c) => c !== code),
                        );
                      }}
                    >
                      {describe(f)}
                    </Checkbox>
                    <Orders finding={f} />
                  </div>
                ))}
              </Space>
            }
          />
        ) : null}
      </Space>
    </Modal>
  );
}
