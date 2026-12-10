import { useMutation } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { Input, Modal, Select, Space } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { useReasonOptions } from '../orders/useOrderCatalogs';
import { SETTLEMENT_VI } from './vi';

type Period = components['schemas']['PeriodView'];

interface DialogProps {
  readonly period: Period;
  readonly onClose: () => void;
  readonly onDone: () => void;
}

/** Đề nghị mở lại kỳ đã chốt (BR-25): bắt buộc lý do, Ban giám đốc duyệt. */
export function ReopenDialog({ period, onClose, onDone }: DialogProps) {
  const reasons = useReasonOptions('REOPEN');
  const [reasonCode, setReasonCode] = useState<string>();
  const [note, setNote] = useState('');
  const needsNote = reasons.some((r) => r.value === reasonCode && r.requiresNote);
  const request = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/settlement/periods/{id}/reopen-requests', {
          params: { path: { id: period.id ?? '' } },
          body: {
            version: period.version ?? 0,
            reasonCode: reasonCode ?? '',
            ...(note.trim() ? { reasonText: note.trim() } : {}),
          },
        }),
      ),
    onSuccess: onDone,
  });

  return (
    <Modal
      open
      title={SETTLEMENT_VI.requestReopen}
      okText={SETTLEMENT_VI.confirm}
      cancelText={SETTLEMENT_VI.cancel}
      confirmLoading={request.isPending}
      okButtonProps={{ disabled: !reasonCode || (needsNote && !note.trim()) }}
      onOk={() => {
        request.mutate();
      }}
      onCancel={onClose}
    >
      <FieldErrorsAlert
        problem={request.error instanceof ApiError ? request.error.problem : null}
      />
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Select
          aria-label={SETTLEMENT_VI.reason}
          placeholder={SETTLEMENT_VI.reason}
          style={{ width: '100%' }}
          value={reasonCode ?? null}
          onChange={setReasonCode}
          options={reasons}
        />
        <Input
          aria-label={SETTLEMENT_VI.note}
          placeholder={SETTLEMENT_VI.note}
          maxLength={500}
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </Space>
    </Modal>
  );
}

/** Ghi ngày khách xác nhận bảng kê (RPT-01). */
export function CustomerConfirmDialog({ period, onClose, onDone }: DialogProps) {
  const [confirmedOn, setConfirmedOn] = useState(period.customerConfirmedOn ?? '');
  const [confirmedBy, setConfirmedBy] = useState(period.customerConfirmedBy ?? '');
  const [note, setNote] = useState(period.customerConfirmationNote ?? '');
  const save = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/settlement/periods/{id}/customer-confirmation', {
          params: { path: { id: period.id ?? '' } },
          body: {
            version: period.version ?? 0,
            confirmedOn,
            ...(confirmedBy.trim() ? { confirmedBy: confirmedBy.trim() } : {}),
            ...(note.trim() ? { note: note.trim() } : {}),
          },
        }),
      ),
    onSuccess: onDone,
  });

  return (
    <Modal
      open
      title={SETTLEMENT_VI.customerConfirm}
      okText={SETTLEMENT_VI.confirm}
      cancelText={SETTLEMENT_VI.cancel}
      confirmLoading={save.isPending}
      okButtonProps={{ disabled: !confirmedOn }}
      onOk={() => {
        save.mutate();
      }}
      onCancel={onClose}
    >
      <FieldErrorsAlert problem={save.error instanceof ApiError ? save.error.problem : null} />
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Input
          type="date"
          aria-label={SETTLEMENT_VI.confirmedOn}
          value={confirmedOn}
          onChange={(e) => {
            setConfirmedOn(e.target.value);
          }}
        />
        <Input
          aria-label={SETTLEMENT_VI.confirmedBy}
          placeholder={SETTLEMENT_VI.confirmedBy}
          maxLength={200}
          value={confirmedBy}
          onChange={(e) => {
            setConfirmedBy(e.target.value);
          }}
        />
        <Input
          aria-label={SETTLEMENT_VI.note}
          placeholder={SETTLEMENT_VI.note}
          maxLength={500}
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </Space>
    </Modal>
  );
}
