import { useMutation } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { STOP_TASK_STATUS, getStatusMeta } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Card, Checkbox, Input, Modal, Select, Space, Tag } from 'antd';
import { useState } from 'react';
import { v7 as uuidv7 } from 'uuid';
import { api } from '../../lib/api';
import { useReasonOptions } from '../orders/useOrderCatalogs';
import {
  type BackfillDraft,
  buildEvents,
  draftFromEvent,
  EMPTY_DRAFT,
  EMPTY_STOP,
  EMPTY_TASK,
  stableIds,
  type StopEntry,
  stopsMissingHandledBy,
  type TaskEntry,
  type UndeliveredEvent,
} from './backfillForm';
import type { TripDetail } from './tripEdit';
import { photoGroups, photoName, UndeliveredIssue } from './UndeliveredContent';
import { DISPATCH_VI } from './vi';

const VI = DISPATCH_VI.backfillForm;
const MAX_BYTES = 2 * 1024 * 1024;
const MAX_EDGE = 2000;
const MAX_DOCUMENTS = 10;

async function sha256Hex(file: Blob): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', await file.arrayBuffer());
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, '0')).join('');
}

/** Máy chủ chỉ nhận tệp tới 2 MB: ảnh chụp lớn hơn thì thu nhỏ trước khi tải. */
async function shrink(file: File): Promise<Blob> {
  if (file.size <= MAX_BYTES) {
    return file;
  }
  const image = await createImageBitmap(file);
  const scale = Math.min(1, MAX_EDGE / Math.max(image.width, image.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(image.width * scale);
  canvas.height = Math.round(image.height * scale);
  canvas.getContext('2d')?.drawImage(image, 0, 0, canvas.width, canvas.height);
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => {
        if (blob) {
          resolve(blob);
        } else {
          reject(new Error(VI.uploadFailed));
        }
      },
      'image/jpeg',
      0.8,
    );
  });
}

/** Tải ảnh chứng từ thẳng lên S3 bằng URL ký sẵn; khoá theo cùng mẫu với ảnh của tài xế. */
async function uploadDocument(tripId: string, companyId: string, file: File): Promise<string> {
  const photo = await shrink(file);
  const now = new Date();
  const month = String(now.getUTCMonth() + 1).padStart(2, '0');
  const key = `proofs/${companyId}/${String(now.getUTCFullYear())}/${month}/${uuidv7()}.jpg`;
  const upload = unwrapResponse(
    await api.POST('/api/v1/trips/{id}/backfill-uploads', {
      params: { path: { id: tripId } },
      body: {
        key,
        contentType: 'image/jpeg',
        contentLength: photo.size,
        sha256: await sha256Hex(photo),
      },
    }),
  );
  const response = await fetch(upload.url ?? '', {
    method: 'PUT',
    headers: upload.headers ?? {},
    body: photo,
  });
  if (!response.ok) {
    throw new Error(VI.uploadFailed);
  }
  return key;
}

function TimeInput({
  label,
  value,
  onChange,
}: {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
}) {
  return (
    <label>
      {label}
      <Input
        type="datetime-local"
        aria-label={label}
        value={value}
        onChange={(e) => {
          onChange(e.target.value);
        }}
      />
    </label>
  );
}

export interface BackfillDialogProps {
  readonly trip: TripDetail;
  readonly companyId: string;
  /** Thao tác của tài xế cần nhập thay: điền sẵn và gửi lại đúng mã gốc (Đ-62). */
  readonly original?: UndeliveredEvent;
  readonly onClose: () => void;
  readonly onDone: () => void;
}

/** Nhập bù thay tài xế hoặc cho xe thuê ngoài (DSP-05, DSP-06, BR-18). */
export function BackfillDialog({
  trip,
  companyId,
  original,
  onClose,
  onDone,
}: BackfillDialogProps) {
  const tripId = trip.id ?? '';
  const outsourced = trip.kind === 'OUTSOURCED';
  const backfillReasons = useReasonOptions('BACKFILL');
  const skipReasons = useReasonOptions('SKIP');
  const failedReasons = useReasonOptions('FAILED');
  const [draft, setDraft] = useState<BackfillDraft>(() =>
    original ? draftFromEvent(original) : EMPTY_DRAFT,
  );
  const [reasonCode, setReasonCode] = useState<string | undefined>(
    outsourced ? 'OUTSOURCED' : undefined,
  );
  const [note, setNote] = useState('');
  const [files, setFiles] = useState<File[]>([]);

  const driverPhotos = original?.photos ?? [];
  const usablePhotos = driverPhotos.filter((p) => p.usableAsDocument).map((p) => p.key ?? '');
  const { missing: missingPhotos, unchecked: uncheckedPhotos } = photoGroups(driverPhotos);
  const [driverKeys, setDriverKeys] = useState(() => usablePhotos.slice(0, MAX_DOCUMENTS));

  const [idFor] = useState(() => stableIds(original));
  const events = buildEvents(trip, draft, idFor, original);
  const documents = files.length + driverKeys.length;
  const needsNote = backfillReasons.some((r) => r.value === reasonCode && r.requiresNote);
  const missingHandledBy = stopsMissingHandledBy(trip, draft);
  const complete =
    missingHandledBy.size === 0 &&
    Boolean(reasonCode) &&
    (!needsNote || Boolean(note.trim())) &&
    documents > 0 &&
    documents <= MAX_DOCUMENTS &&
    events.length > 0 &&
    (!original || events.some((e) => e.eventId === original.id));

  const submit = useMutation({
    mutationFn: async () => {
      const documentPhotoKeys: string[] = [...driverKeys];
      for (const file of files) {
        documentPhotoKeys.push(await uploadDocument(tripId, companyId, file));
      }
      return unwrapResponse(
        await api.POST('/api/v1/trips/{id}/backfill-events', {
          params: { path: { id: tripId } },
          body: {
            reasonCode: reasonCode ?? '',
            ...(note.trim() ? { note: note.trim() } : {}),
            documentPhotoKeys,
            events,
          },
        }),
      );
    },
    onSuccess: (result) => {
      if ((result.results ?? []).every((r) => r.result !== 'REJECTED' && r.result !== 'CONFLICT')) {
        onDone();
      }
    },
  });
  const rejected = (submit.data?.results ?? []).filter(
    (r) => r.result === 'REJECTED' || r.result === 'CONFLICT',
  );

  const setStop = (id: string, patch: Partial<StopEntry>) => {
    setDraft((d) => ({
      ...d,
      stops: { ...d.stops, [id]: { ...(d.stops[id] ?? EMPTY_STOP), ...patch } },
    }));
  };
  const setTask = (id: string, patch: Partial<TaskEntry>) => {
    setDraft((d) => ({
      ...d,
      tasks: { ...d.tasks, [id]: { ...(d.tasks[id] ?? EMPTY_TASK), ...patch } },
    }));
  };

  return (
    <Modal
      open
      width={760}
      title={VI.title}
      okText={VI.submit}
      cancelText={DISPATCH_VI.close}
      confirmLoading={submit.isPending}
      okButtonProps={{ disabled: !complete }}
      onOk={() => {
        submit.mutate();
      }}
      onCancel={() => {
        // đã ghi được một phần thì tải lại chuyến
        if (submit.data) {
          onDone();
        } else {
          onClose();
        }
      }}
    >
      <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
        <FieldErrorsAlert
          problem={submit.error instanceof ApiError ? submit.error.problem : null}
        />
        {submit.error && !(submit.error instanceof ApiError) ? (
          <Alert type="error" title={submit.error.message} />
        ) : null}
        {rejected.length > 0 ? (
          <Alert
            type="warning"
            title={VI.partlyRejected}
            description={rejected
              .map(
                (r) =>
                  `${events.find((e) => e.eventId === r.eventId)?.type ?? ''}: ${r.reasonCode ?? r.result ?? ''}`,
              )
              .join(', ')}
          />
        ) : null}

        {trip.status === 'DISPATCHED' ||
        trip.status === 'ACCEPTED' ||
        original?.type === 'TRIP_STARTED' ? (
          <Space wrap>
            <TimeInput
              label={VI.startedAt}
              value={draft.startedAt}
              onChange={(startedAt) => {
                setDraft((d) => ({ ...d, startedAt }));
              }}
            />
            <Input
              aria-label={VI.startKm}
              placeholder={VI.startKm}
              value={draft.startKm}
              onChange={(e) => {
                setDraft((d) => ({ ...d, startKm: e.target.value }));
              }}
            />
          </Space>
        ) : null}

        {(trip.stops ?? []).map((stop, index) => {
          const stopId = stop.id ?? '';
          const entry = draft.stops[stopId] ?? EMPTY_STOP;
          return (
            <Card
              key={stopId}
              size="small"
              title={`${String(index + 1)}. ${stop.addressText ?? '—'}`}
            >
              <Space orientation="vertical" style={{ width: '100%' }}>
                <Space wrap>
                  <TimeInput
                    label={VI.arrivedAt}
                    value={entry.arrivedAt}
                    onChange={(arrivedAt) => {
                      setStop(stopId, { arrivedAt });
                    }}
                  />
                  <TimeInput
                    label={VI.workStartedAt}
                    value={entry.workStartedAt}
                    onChange={(workStartedAt) => {
                      setStop(stopId, { workStartedAt });
                    }}
                  />
                  <Select
                    aria-label={VI.handledBy}
                    style={{ width: 150 }}
                    placeholder={VI.handledBy}
                    status={missingHandledBy.has(stopId) ? 'error' : ''}
                    value={entry.handledBy || null}
                    options={Object.entries(VI.handledByOptions).map(([value, label]) => ({
                      value: value as StopEntry['handledBy'],
                      label,
                    }))}
                    onChange={(handledBy) => {
                      setStop(stopId, { handledBy });
                    }}
                  />
                  <TimeInput
                    label={VI.departedAt}
                    value={entry.departedAt}
                    onChange={(departedAt) => {
                      setStop(stopId, { departedAt });
                    }}
                  />
                </Space>
                {missingHandledBy.has(stopId) ? (
                  <Alert type="error" title={VI.handledByRequired} />
                ) : null}
                <Space wrap>
                  <TimeInput
                    label={VI.skippedAt}
                    value={entry.skippedAt}
                    onChange={(skippedAt) => {
                      setStop(stopId, { skippedAt });
                    }}
                  />
                  {entry.skippedAt ? (
                    <Select
                      aria-label={VI.skipReason}
                      placeholder={VI.skipReason}
                      style={{ minWidth: 200 }}
                      value={entry.skipReasonCode ?? null}
                      options={skipReasons}
                      onChange={(skipReasonCode: string) => {
                        setStop(stopId, { skipReasonCode });
                      }}
                    />
                  ) : null}
                </Space>
                {(stop.tasks ?? []).map((task) => {
                  const taskId = task.id ?? '';
                  const done = draft.tasks[taskId] ?? EMPTY_TASK;
                  const status = getStatusMeta(STOP_TASK_STATUS, task.status);
                  return (
                    <Space wrap key={taskId}>
                      <Tag color={status.color}>{status.label}</Tag>
                      <TimeInput
                        label={VI.taskAt}
                        value={done.at}
                        onChange={(at) => {
                          setTask(taskId, { at });
                        }}
                      />
                      {done.result === 'ISSUE' ? (
                        <UndeliveredIssue payload={original?.payload ?? {}} />
                      ) : (
                        <Select
                          aria-label={VI.result}
                          style={{ width: 140 }}
                          value={done.result}
                          options={[
                            { value: 'DONE' as const, label: VI.done },
                            { value: 'FAILED' as const, label: VI.failed },
                          ]}
                          onChange={(result) => {
                            setTask(taskId, { result });
                          }}
                        />
                      )}
                      <Input
                        aria-label={VI.recipientName}
                        placeholder={VI.recipientName}
                        value={done.recipientName}
                        onChange={(e) => {
                          setTask(taskId, { recipientName: e.target.value });
                        }}
                      />
                      {done.result === 'DONE' ? (
                        <>
                          <Input
                            aria-label={VI.palletsDelivered}
                            placeholder={VI.palletsDelivered}
                            style={{ width: 130 }}
                            value={done.palletsDelivered ?? ''}
                            onChange={(e) => {
                              setTask(taskId, { palletsDelivered: e.target.value });
                            }}
                          />
                          <Input
                            aria-label={VI.palletsReturned}
                            placeholder={VI.palletsReturned}
                            style={{ width: 130 }}
                            value={done.palletsReturned ?? ''}
                            onChange={(e) => {
                              setTask(taskId, { palletsReturned: e.target.value });
                            }}
                          />
                        </>
                      ) : null}
                      {done.result === 'FAILED' ? (
                        <>
                          <Select
                            aria-label={VI.failedReason}
                            placeholder={VI.failedReason}
                            style={{ minWidth: 180 }}
                            value={done.reasonCode ?? null}
                            options={failedReasons}
                            onChange={(code: string) => {
                              setTask(taskId, { reasonCode: code });
                            }}
                          />
                          <Select
                            aria-label={VI.failureParty}
                            placeholder={VI.failureParty}
                            style={{ minWidth: 160 }}
                            value={done.failureParty ?? null}
                            options={Object.entries(VI.failurePartyOptions).map(
                              ([value, label]) => ({
                                value: value as NonNullable<TaskEntry['failureParty']>,
                                label,
                              }),
                            )}
                            onChange={(failureParty: NonNullable<TaskEntry['failureParty']>) => {
                              setTask(taskId, { failureParty });
                            }}
                          />
                        </>
                      ) : null}
                      {done.result === 'DONE' ? (
                        <Checkbox
                          checked={done.paperworkCollected}
                          onChange={(e) => {
                            setTask(taskId, { paperworkCollected: e.target.checked });
                          }}
                        >
                          {VI.paperworkCollected}
                        </Checkbox>
                      ) : null}
                    </Space>
                  );
                })}
              </Space>
            </Card>
          );
        })}

        <Space wrap>
          <TimeInput
            label={VI.completedAt}
            value={draft.completedAt}
            onChange={(completedAt) => {
              setDraft((d) => ({ ...d, completedAt }));
            }}
          />
          <Input
            aria-label={VI.endKm}
            placeholder={outsourced ? VI.endKmOptional : VI.endKm}
            value={draft.endKm}
            onChange={(e) => {
              setDraft((d) => ({ ...d, endKm: e.target.value }));
            }}
          />
        </Space>

        <Select
          aria-label={VI.reason}
          placeholder={VI.reason}
          style={{ width: '100%' }}
          value={reasonCode ?? null}
          options={backfillReasons}
          onChange={setReasonCode}
        />
        <Input
          aria-label={DISPATCH_VI.reasonNote}
          placeholder={DISPATCH_VI.reasonNote}
          value={note}
          maxLength={500}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
        {missingPhotos.length > 0 ? (
          <Alert
            type="warning"
            title={DISPATCH_VI.undelivered.photosMissing}
            description={missingPhotos.join(', ')}
          />
        ) : null}
        {uncheckedPhotos.length > 0 ? (
          <Alert
            type="warning"
            title={DISPATCH_VI.undelivered.photosUnchecked}
            description={uncheckedPhotos.join(', ')}
          />
        ) : null}
        {usablePhotos.length > 0 ? (
          <div>
            {DISPATCH_VI.undelivered.driverPhotos}
            <Checkbox.Group
              value={driverKeys}
              options={driverPhotos
                .filter((p) => p.usableAsDocument)
                .map((p) => ({ value: p.key ?? '', label: photoName(p) }))}
              onChange={setDriverKeys}
            />
          </div>
        ) : null}
        {documents > MAX_DOCUMENTS ? (
          <Alert type="error" title={DISPATCH_VI.undelivered.tooManyPhotos} />
        ) : null}
        <label>
          {VI.documents}
          <input
            type="file"
            accept="image/jpeg"
            multiple
            aria-label={VI.documents}
            onChange={(e) => {
              setFiles(Array.from(e.target.files ?? []));
            }}
          />
        </label>
      </Space>
    </Modal>
  );
}
