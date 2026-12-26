import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { errorMessageOf, formatDateTime } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Button, Descriptions, Input, Modal, Space, Spin } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useMe } from '../auth/useMe';
import { BackfillDialog } from './BackfillDialog';
import { fitsTrip, type UndeliveredEvent } from './backfillForm';
import { photoGroups, UndeliveredIssue } from './UndeliveredContent';
import { DISPATCH_VI } from './vi';

const VI = DISPATCH_VI.undelivered;
const ACTIONS: Readonly<Record<string, string>> = DISPATCH_VI.driverActions;
const REASONS: Readonly<Record<string, string>> = VI.reasons;
const FIELDS: Readonly<Record<string, string>> = VI.fields;
/** Hiện riêng ở phần ảnh và phần ngoại lệ. */
const SHOWN_ELSEWHERE = new Set([
  'photoKeys',
  'documentPhotoKeys',
  'signatureKey',
  'odometerPhotoKey',
  'items',
]);

const valueOf = (value: unknown): string => {
  if (typeof value === 'boolean') {
    return value ? VI.yes : VI.no;
  }
  return typeof value === 'string' ? value : JSON.stringify(value);
};

/** Mọi nội dung đều hiện, kể cả trường lạ: văn phòng phải đủ thông tin để nhập hoặc bỏ qua. */
function contentOf(event: UndeliveredEvent) {
  const payload = event.payload ?? {};
  const rows = Object.entries(payload)
    .filter(([key]) => !SHOWN_ELSEWHERE.has(key))
    .map(([key, value]) => ({ key, label: FIELDS[key] ?? key, children: valueOf(value) }));
  return event.type === 'TASK_ISSUE_REPORTED'
    ? [
        ...rows.filter((row) => row.key !== 'issueType' && row.key !== 'reasonCode'),
        { key: 'issue', label: VI.issue, children: <UndeliveredIssue payload={payload} /> },
      ]
    : rows;
}

export interface UndeliveredEventDialogProps {
  readonly eventId: string;
  readonly onClose: () => void;
}

/** Xem một thao tác điện thoại không gửi được, rồi nhập bù hoặc bỏ qua (Đ-62). */
export function UndeliveredEventDialog({ eventId, onClose }: UndeliveredEventDialogProps) {
  const queryClient = useQueryClient();
  const me = useMe().data;
  const [note, setNote] = useState('');
  const [entering, setEntering] = useState(false);
  const query = useQuery({
    queryKey: ['undelivered-event', eventId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/undelivered-events/{id}', { params: { path: { id: eventId } } }),
      ),
  });
  const event = query.data;
  const tripId = event?.tripId ?? '';
  const trip = useQuery({
    queryKey: ['trip', tripId],
    enabled: Boolean(tripId),
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/trips/{id}', { params: { path: { id: tripId } } })),
  });

  const finish = () => {
    void queryClient.invalidateQueries({ queryKey: ['work-items'] });
    void queryClient.invalidateQueries({ queryKey: ['undelivered-event', eventId] });
    void queryClient.invalidateQueries({ queryKey: ['trip', tripId] });
    onClose();
  };
  const dismiss = useMutation({
    mutationFn: async () => {
      unwrapResponse(
        await api.POST('/api/v1/undelivered-events/{id}/resolve', {
          params: { path: { id: eventId } },
          body: { resolution: 'DISMISSED', note: note.trim(), version: event?.version ?? 0 },
        }),
      );
    },
    onSuccess: finish,
    // người khác vừa xử lý: hiện trạng thái mới
    onError: () => query.refetch(),
  });

  if (entering && event && trip.data && me) {
    return (
      <BackfillDialog
        trip={trip.data}
        companyId={me.companyId ?? ''}
        original={event}
        onClose={() => {
          setEntering(false);
        }}
        onDone={finish}
      />
    );
  }

  const open = event?.resolution === 'OPEN';
  const fits = Boolean(event && trip.data && fitsTrip(trip.data, event));
  const stop = trip.data?.stops?.find((s) => s.id && s.id === event?.stopId);
  const { uploaded, missing, unchecked } = photoGroups(event?.photos ?? []);
  const reason = event?.reasonCode ?? '';

  return (
    <Modal
      open
      width={640}
      title={VI.title}
      onCancel={onClose}
      footer={
        <Space>
          <Button onClick={onClose}>{DISPATCH_VI.close}</Button>
          {open ? (
            <Button
              danger
              disabled={!note.trim()}
              loading={dismiss.isPending}
              onClick={() => {
                dismiss.mutate();
              }}
            >
              {VI.dismiss}
            </Button>
          ) : null}
          {event?.canEnter && fits ? (
            <Button
              type="primary"
              onClick={() => {
                setEntering(true);
              }}
            >
              {VI.enter}
            </Button>
          ) : null}
        </Space>
      }
    >
      <LoadErrorAlert queries={[query, trip]} />
      <FieldErrorsAlert
        problem={dismiss.error instanceof ApiError ? dismiss.error.problem : null}
      />
      {event ? (
        <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
          {open ? null : (
            <Alert type="info" title={VI.resolved} description={event.resolutionNote} />
          )}
          {event.canEnter && trip.data && !fits ? (
            <Alert type="warning" title={VI.notInTrip} />
          ) : null}
          <Descriptions
            size="small"
            column={1}
            items={[
              {
                key: 'action',
                label: VI.action,
                children: event.type ? (ACTIONS[event.type] ?? event.type) : VI.unknownAction,
              },
              { key: 'time', label: VI.time, children: formatDateTime(event.deviceTime) },
              {
                key: 'receivedAt',
                label: VI.receivedAt,
                children: formatDateTime(event.receivedAt),
              },
              { key: 'stop', label: VI.stop, children: stop?.addressText ?? '—' },
              {
                key: 'reason',
                label: VI.reason,
                children: REASONS[reason] ?? errorMessageOf(reason, reason),
              },
              ...contentOf(event),
              ...(uploaded.length > 0
                ? [{ key: 'uploaded', label: VI.photosHere, children: uploaded.join(', ') }]
                : []),
              ...(missing.length > 0
                ? [{ key: 'missing', label: VI.photosMissing, children: missing.join(', ') }]
                : []),
              ...(unchecked.length > 0
                ? [{ key: 'unchecked', label: VI.photosUnchecked, children: unchecked.join(', ') }]
                : []),
            ]}
          />
          {open ? (
            <Input.TextArea
              aria-label={VI.note}
              placeholder={VI.note}
              value={note}
              maxLength={500}
              onChange={(e) => {
                setNote(e.target.value);
              }}
            />
          ) : null}
        </Space>
      ) : query.isLoading ? (
        <Spin />
      ) : null}
    </Modal>
  );
}
