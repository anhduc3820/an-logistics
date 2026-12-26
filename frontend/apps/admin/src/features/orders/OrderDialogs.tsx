import { useMutation } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { formatNumber, fromVietnamInput } from '@tms/domain';
import { VersionConflictModal } from '@tms/ui';
import { Alert, Button, Descriptions, Form, Input, InputNumber, Modal, Select, Space } from 'antd';
import { type ReactNode, useState } from 'react';
import { api } from '../../lib/api';
import {
  reschedulablePoints,
  type OrderDetail,
  parseVietnamNumber,
  remainingQuantities,
  type SplitRow,
} from './orderForm';
import { useReasonOptions } from './useOrderCatalogs';
import { ORDERS_VI } from './vi';
import { UserMessageError } from '../../lib/UserMessageError';
import { UPLOAD_LIMIT_MS } from '../../lib/timeLimit';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

export interface DialogProps {
  readonly detail: OrderDetail;
  readonly onClose: () => void;
  /** Gọi sau khi máy chủ nhận thao tác. */
  readonly onDone: (newOrderId?: string) => void;
  /** Xung đột phiên bản: đóng và tải lại, không báo thành công. */
  readonly onReload: () => void;
}

/** Khớp `OrderLifecyclePolicy.isLateCancel` ở máy chủ (BR-04). */
function isLateCancel(points: NonNullable<OrderDetail['points']>): boolean {
  return points.some(
    (p) =>
      p.status === 'IN_PROGRESS' ||
      (p.type === 'PICKUP' && ['DONE', 'DONE_WITH_ISSUES', 'FAILED'].includes(p.status ?? '')),
  );
}

/** Khoá chống gửi trùng (tab 4): giữ khi mất mạng, đổi sau khi máy chủ đã trả lời lỗi. */
function useIdempotencyKey() {
  const [key, setKey] = useState(() => crypto.randomUUID());
  return {
    headers: { 'Idempotency-Key': key },
    renewAfter: (error: Error) => {
      if (error instanceof ApiError) {
        setKey(crypto.randomUUID());
      }
    },
  };
}

function useReason(group: string) {
  const choices = useReasonOptions(group);
  const [code, setCode] = useState('');
  const [note, setNote] = useState('');
  const needsNote = choices.some((c) => c.value === code && c.requiresNote);
  return {
    complete: Boolean(code) && (!needsNote || Boolean(note.trim())),
    body: { reasonCode: code, ...(note.trim() ? { reasonNote: note.trim() } : {}) },
    fields: (
      <>
        <Form.Item label={ORDERS_VI.reason} htmlFor="reasonCode" required>
          <Select id="reasonCode" options={choices} value={code || null} onChange={setCode} />
        </Form.Item>
        <Form.Item label={ORDERS_VI.reasonNote} htmlFor="reasonNote" required={needsNote}>
          <Input
            id="reasonNote"
            value={note}
            onChange={(e) => {
              setNote(e.target.value);
            }}
          />
        </Form.Item>
      </>
    ),
  };
}

interface ActionModalProps {
  readonly title: string;
  readonly error: Error | null;
  readonly pending: boolean;
  readonly disabled: boolean;
  readonly onOk: () => void;
  readonly onClose: () => void;
  readonly onReload: () => void;
  readonly children: ReactNode;
}

function ActionModal({
  title,
  error,
  pending,
  disabled,
  onOk,
  onClose,
  onReload,
  children,
}: ActionModalProps) {
  const problem = error instanceof ApiError ? error.problem : null;
  return (
    <>
      <Modal
        open
        width={720}
        title={title}
        okText={ORDERS_VI.confirm}
        cancelText={ORDERS_VI.close}
        confirmLoading={pending}
        okButtonProps={{ disabled }}
        onOk={onOk}
        onCancel={onClose}
      >
        <SaveErrorAlert error={error} />
        <Form layout="vertical">{children}</Form>
      </Modal>
      <VersionConflictModal
        open={problem?.code === 'VERSION_CONFLICT'}
        onCancel={onClose}
        onReload={onReload}
      />
    </>
  );
}

export function CancelDialog({ detail, onClose, onDone, onReload }: DialogProps) {
  const reason = useReason('CANCEL');
  const order = detail.order;
  const cancel = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/orders/{id}/cancel', {
          params: { path: { id: order?.id ?? '' } },
          body: { ...reason.body, version: order?.version ?? 0 },
        }),
      ),
    onSuccess: () => {
      onDone();
    },
  });
  return (
    <ActionModal
      title={ORDERS_VI.cancelOrder}
      error={cancel.error}
      pending={cancel.isPending}
      disabled={!reason.complete}
      onOk={() => {
        cancel.mutate();
      }}
      onClose={onClose}
      onReload={onReload}
    >
      {isLateCancel(detail.points ?? []) ? (
        <Alert
          type="warning"
          showIcon
          title={ORDERS_VI.lateCancelWarning}
          style={{ marginBottom: 16 }}
        />
      ) : null}
      {reason.fields}
    </ActionModal>
  );
}

export function RescheduleDialog({ detail, onClose, onDone, onReload }: DialogProps) {
  const reason = useReason('RESCHEDULE');
  const order = detail.order;
  const candidates = reschedulablePoints(detail.points ?? []);
  const [pointId, setPointId] = useState(candidates[0]?.id ?? '');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const windowInvalid = Boolean(from && to && from >= to);
  const reschedule = useMutation({
    mutationFn: async () => {
      const windowFrom = fromVietnamInput(from);
      const windowTo = fromVietnamInput(to);
      return unwrapResponse(
        await api.POST('/api/v1/orders/{id}/reschedule', {
          params: { path: { id: order?.id ?? '' } },
          body: {
            pointId,
            ...(windowFrom ? { windowFrom } : {}),
            ...(windowTo ? { windowTo } : {}),
            ...reason.body,
            version: order?.version ?? 0,
          },
        }),
      );
    },
    onSuccess: () => {
      onDone();
    },
  });
  return (
    <ActionModal
      title={ORDERS_VI.reschedule}
      error={reschedule.error}
      pending={reschedule.isPending}
      disabled={!reason.complete || !pointId || windowInvalid}
      onOk={() => {
        reschedule.mutate();
      }}
      onClose={onClose}
      onReload={onReload}
    >
      <Form.Item label={ORDERS_VI.pointToReschedule} htmlFor="pointId" required>
        <Select
          id="pointId"
          value={pointId || null}
          onChange={setPointId}
          options={candidates.map((p) => ({
            value: p.id ?? '',
            label: `${String(p.seq ?? '')}. ${p.type ? ORDERS_VI.pointTypes[p.type] : ''}: ${p.addressText ?? ''}`,
          }))}
        />
      </Form.Item>
      <Space>
        <Form.Item label={ORDERS_VI.windowFrom} htmlFor="windowFrom">
          <Input
            id="windowFrom"
            type="datetime-local"
            value={from}
            onChange={(e) => {
              setFrom(e.target.value);
            }}
          />
        </Form.Item>
        <Form.Item
          label={ORDERS_VI.windowTo}
          htmlFor="windowTo"
          validateStatus={windowInvalid ? 'error' : ''}
          help={windowInvalid ? ORDERS_VI.errors.window : undefined}
        >
          <Input
            id="windowTo"
            type="datetime-local"
            value={to}
            onChange={(e) => {
              setTo(e.target.value);
            }}
          />
        </Form.Item>
      </Space>
      {reason.fields}
    </ActionModal>
  );
}

const EMPTY_ROW: SplitRow = { weightKg: null, volumeM3: null, packages: null, pallets: null };

const SPLIT_FIELDS = [
  ['weightKg', ORDERS_VI.weight],
  ['volumeM3', ORDERS_VI.volume],
  ['packages', ORDERS_VI.packages],
  ['pallets', ORDERS_VI.pallets],
] as const;

export function SplitDialog({ detail, onClose, onDone, onReload }: DialogProps) {
  const [rows, setRows] = useState<SplitRow[]>([EMPTY_ROW, EMPTY_ROW]);
  const remaining = remainingQuantities(detail.order ?? {}, detail.children ?? [], rows);
  const exceeds = Object.values(remaining).some((v) => v !== null && v < 0);
  const emptyRow = rows.some((row) => Object.values(row).every((v) => v === null));
  const idempotency = useIdempotencyKey();
  const split = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/orders/{id}/split', {
          headers: idempotency.headers,
          params: { path: { id: detail.order?.id ?? '' } },
          body: {
            children: rows.map((row) =>
              Object.fromEntries(Object.entries(row).filter(([, v]) => v !== null)),
            ),
          },
        }),
      ),
    onError: idempotency.renewAfter,
    onSuccess: () => {
      onDone();
    },
  });
  return (
    <ActionModal
      title={ORDERS_VI.split}
      error={split.error}
      pending={split.isPending}
      disabled={exceeds || emptyRow}
      onOk={() => {
        split.mutate();
      }}
      onClose={onClose}
      onReload={onReload}
    >
      <Descriptions
        size="small"
        column={4}
        title={ORDERS_VI.splitRemaining}
        items={SPLIT_FIELDS.map(([field, label]) => ({
          key: field,
          label,
          children: formatNumber(remaining[field], 3),
        }))}
      />
      {rows.map((row, index) => (
        // eslint-disable-next-line @eslint-react/no-array-index-key -- mọi ô đều nhận giá trị từ state, bỏ dòng không lệch số
        <Space key={index} align="end" wrap style={{ display: 'flex' }}>
          {SPLIT_FIELDS.map(([field, label]) => (
            <Form.Item key={field} label={label} htmlFor={`child-${String(index)}-${field}`}>
              <InputNumber<number>
                id={`child-${String(index)}-${field}`}
                min={0}
                decimalSeparator=","
                parser={parseVietnamNumber}
                {...(field === 'packages' || field === 'pallets' ? { precision: 0 } : {})}
                value={row[field]}
                onChange={(value) => {
                  setRows((current) =>
                    current.map((r, i) => (i === index ? { ...r, [field]: value } : r)),
                  );
                }}
              />
            </Form.Item>
          ))}
          {rows.length > 1 ? (
            <Form.Item>
              <Button
                onClick={() => {
                  setRows((current) => current.filter((_, i) => i !== index));
                }}
              >
                {ORDERS_VI.removeChild}
              </Button>
            </Form.Item>
          ) : null}
        </Space>
      ))}
      <Button
        onClick={() => {
          setRows((current) => [...current, EMPTY_ROW]);
        }}
      >
        {ORDERS_VI.addChild}
      </Button>
    </ActionModal>
  );
}

export function ReturnDialog({ detail, onClose, onDone, onReload }: DialogProps) {
  const reason = useReason('FAILED');
  const orderId = detail.order?.id ?? '';
  const [files, setFiles] = useState<File[]>([]);
  const idempotency = useIdempotencyKey();
  const create = useMutation({
    mutationFn: async () => {
      const photoKeys: string[] = [];
      for (const file of files) {
        const upload = unwrapResponse(
          await api.POST('/api/v1/orders/{id}/uploads', {
            params: { path: { id: orderId } },
            body: { contentType: file.type, contentLength: file.size },
          }),
        );
        // Tải thẳng lên S3 bằng URL ký sẵn, không qua API của hệ thống
        const uploaded = await fetch(upload.url ?? '', {
          method: 'PUT',
          headers: upload.headers ?? {},
          body: file,
          signal: AbortSignal.timeout(UPLOAD_LIMIT_MS),
        }).then(
          (response) => response.ok,
          () => false,
        );
        if (!uploaded) {
          throw new UserMessageError(ORDERS_VI.uploadFailed);
        }
        photoKeys.push(upload.key ?? '');
      }
      return unwrapResponse(
        await api.POST('/api/v1/orders/{id}/return', {
          headers: idempotency.headers,
          params: { path: { id: orderId } },
          body: { ...reason.body, photoKeys },
        }),
      );
    },
    onError: idempotency.renewAfter,
    onSuccess: (created) => {
      onDone(created.order?.id);
    },
  });
  return (
    <ActionModal
      title={ORDERS_VI.returnOrder}
      error={create.error}
      pending={create.isPending}
      disabled={!reason.complete || files.length === 0}
      onOk={() => {
        create.mutate();
      }}
      onClose={onClose}
      onReload={onReload}
    >
      {reason.fields}
      <Form.Item
        label={ORDERS_VI.photo}
        htmlFor="photos"
        required
        help={files.length === 0 ? ORDERS_VI.photoRequired : undefined}
      >
        <input
          id="photos"
          type="file"
          accept="image/jpeg,image/png"
          multiple
          onChange={(e) => {
            setFiles(Array.from(e.target.files ?? []));
          }}
        />
      </Form.Item>
    </ActionModal>
  );
}
