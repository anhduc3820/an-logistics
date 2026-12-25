import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import {
  CORRECTION_FIELD,
  formatNumber,
  fromVietnamInput,
  HANDLED_BY,
  type CorrectionField,
} from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Input, Modal, Select, Space } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { useReasonOptions } from '../orders/useOrderCatalogs';
import { CORRECTIONS_VI } from './vi';

const TRIP_FIELDS: readonly string[] = ['ODOMETER_START', 'ODOMETER_END'];

/** Sửa số liệu sau khi chuyến hoàn thành (BR-22): bắt buộc lý do, vượt ngưỡng thì chờ Kế toán duyệt. */
export function CorrectionDialog({
  tripId,
  onClose,
}: {
  readonly tripId: string;
  readonly onClose: () => void;
}) {
  const trip = useQuery({
    queryKey: ['trip', tripId],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/trips/{id}', { params: { path: { id: tripId } } })),
  });
  const reasons = useReasonOptions('EDIT');
  const [field, setField] = useState<CorrectionField>('ODOMETER_END');
  const [stopId, setStopId] = useState<string>();
  const [value, setValue] = useState('');
  const [reasonCode, setReasonCode] = useState<string>();
  const [note, setNote] = useState('');

  const atStop = !TRIP_FIELDS.includes(field);
  const isTime = field.endsWith('_AT');
  const needsNote = reasons.some((r) => r.value === reasonCode && r.requiresNote);
  const incomplete = !value || !reasonCode || (atStop && !stopId) || (needsNote && !note.trim());

  const save = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/trips/{id}/corrections', {
          params: { path: { id: tripId } },
          body: {
            field,
            newValue: isTime ? (fromVietnamInput(value) ?? '') : value,
            reasonCode: reasonCode ?? '',
            ...(atStop && stopId ? { stopId } : {}),
            ...(note.trim() ? { reasonText: note.trim() } : {}),
          },
        }),
      ),
  });
  const pending = save.data?.status === 'PENDING_APPROVAL';

  return (
    <Modal
      open
      title={`${CORRECTIONS_VI.edit} ${trip.data?.code ?? ''}`}
      okText={CORRECTIONS_VI.confirm}
      cancelText={CORRECTIONS_VI.cancel}
      confirmLoading={save.isPending}
      okButtonProps={{ disabled: incomplete || save.isSuccess }}
      onOk={() => {
        save.mutate();
      }}
      onCancel={onClose}
    >
      <FieldErrorsAlert problem={save.error instanceof ApiError ? save.error.problem : null} />
      {save.data ? (
        <Alert
          type={pending ? 'warning' : 'success'}
          title={pending ? CORRECTIONS_VI.needsApproval : CORRECTIONS_VI.applied}
          description={
            save.data.baseValue === undefined
              ? null
              : `${CORRECTIONS_VI.baseValue}: ${formatNumber(save.data.baseValue, 1)} · ${CORRECTIONS_VI.totalDeviation}: ${formatNumber(save.data.totalDeviationPct, 1)}`
          }
          style={{ marginBottom: 12 }}
        />
      ) : null}
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Select<CorrectionField>
          aria-label={CORRECTIONS_VI.field}
          style={{ width: '100%' }}
          value={field}
          options={Object.entries(CORRECTION_FIELD).map(([code, label]) => ({
            value: code as CorrectionField,
            label,
          }))}
          onChange={(next) => {
            setField(next);
            setValue('');
          }}
        />
        {atStop ? (
          <Select
            aria-label={CORRECTIONS_VI.stop}
            placeholder={CORRECTIONS_VI.stop}
            style={{ width: '100%' }}
            value={stopId ?? null}
            onChange={setStopId}
            options={(trip.data?.stops ?? []).map((s) => ({
              value: s.id ?? '',
              label: `${String(s.seq ?? '')}. ${s.addressText ?? ''}`,
            }))}
          />
        ) : null}
        {field === 'HANDLED_BY' ? (
          <Select
            aria-label={CORRECTIONS_VI.newValue}
            placeholder={CORRECTIONS_VI.newValue}
            style={{ width: '100%' }}
            value={value || null}
            onChange={setValue}
            options={Object.entries(HANDLED_BY).map(([code, label]) => ({ value: code, label }))}
          />
        ) : (
          <Input
            type={isTime ? 'datetime-local' : 'number'}
            aria-label={CORRECTIONS_VI.newValue}
            placeholder={CORRECTIONS_VI.newValue}
            value={value}
            onChange={(e) => {
              setValue(e.target.value);
            }}
          />
        )}
        <Select
          aria-label={CORRECTIONS_VI.reason}
          placeholder={CORRECTIONS_VI.reason}
          style={{ width: '100%' }}
          value={reasonCode ?? null}
          onChange={setReasonCode}
          options={reasons}
        />
        <Input
          aria-label={CORRECTIONS_VI.note}
          placeholder={CORRECTIONS_VI.note}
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
