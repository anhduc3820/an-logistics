import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { assignmentReasonLabel } from '@tms/domain';
import { FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import { Alert, Form, Modal, Select } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { DISPATCH_VI } from './vi';

export interface AssignDialogProps {
  readonly tripId: string;
  readonly version: number;
  readonly onClose: () => void;
  readonly onDone: () => void;
  readonly onReload: () => void;
}

/** Lý do phụ thuộc rơ-moóc: đầu kéo chưa chọn rơ-moóc thì chưa kết luận được (Đ-14). */
const TRAILER_DEPENDENT = ['OVER_CAPACITY', 'OVER_VOLUME', 'BODY_TYPE_MISMATCH'];

interface Candidate {
  readonly reasons?: readonly string[] | undefined;
  readonly warnings?: readonly string[] | undefined;
}

/** Xe hoặc tài xế bị loại vẫn hiện, kèm lý do, nhưng không chọn được. */
function toOption(value: string, name: string, candidate: Candidate, needsTrailer = false) {
  const reasons = (candidate.reasons ?? []).filter(
    (reason) => !needsTrailer || !TRAILER_DEPENDENT.includes(reason),
  );
  const notes = [...reasons, ...(candidate.warnings ?? [])].map(assignmentReasonLabel);
  return {
    value,
    label: notes.length > 0 ? `${name} (${notes.join(', ')})` : name,
    disabled: reasons.length > 0,
  };
}

export function AssignDialog({ tripId, version, onClose, onDone, onReload }: AssignDialogProps) {
  const [vehicleId, setVehicleId] = useState<string>();
  const [trailerId, setTrailerId] = useState<string>();
  const [driverId, setDriverId] = useState<string>();

  const vehicles = useQuery({
    queryKey: ['eligible-vehicles', tripId, trailerId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/trips/{id}/eligible-vehicles', {
          params: { path: { id: tripId }, query: trailerId ? { trailerId } : {} },
        }),
      ),
  });
  const drivers = useQuery({
    queryKey: ['eligible-drivers', tripId, vehicleId, trailerId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/trips/{id}/eligible-drivers', {
          params: {
            path: { id: tripId },
            query: { ...(vehicleId ? { vehicleId } : {}), ...(trailerId ? { trailerId } : {}) },
          },
        }),
      ),
  });

  /** DSP-02: gợi ý tài xế mặc định của xe, chỉ khi họ đủ điều kiện và không nghỉ. */
  const suggested = drivers.data?.find(
    (d) => d.defaultForVehicle && !d.reasons?.length && !d.warnings?.includes('DRIVER_ON_LEAVE'),
  );
  const chosenDriverId = driverId ?? suggested?.driverId;

  const assign = useMutation({
    mutationFn: async (acknowledgedWarnings: string[]) =>
      unwrapResponse(
        await api.POST('/api/v1/trips/{id}/assign', {
          params: { path: { id: tripId } },
          body: {
            vehicleId: vehicleId ?? '',
            driverId: chosenDriverId ?? '',
            ...(trailerId ? { trailerId } : {}),
            acknowledgedWarnings,
            version,
          },
        }),
      ),
    onSuccess: onDone,
  });

  const problem = assign.error instanceof ApiError ? assign.error.problem : null;
  const warnings = problem?.code === 'WARNINGS_NOT_ACKNOWLEDGED' ? (problem.warnings ?? []) : [];
  const listError =
    vehicles.error instanceof ApiError
      ? vehicles.error.problem
      : drivers.error instanceof ApiError
        ? drivers.error.problem
        : null;

  const carriers = (vehicles.data ?? []).filter((v) => v.kind !== 'TRAILER');
  const isTractor = carriers.some((v) => v.vehicleId === vehicleId && v.kind === 'TRACTOR');

  /** Đổi lựa chọn thì cảnh báo cũ không còn đúng. */
  const choose = (set: (value: string | undefined) => void) => (value: string | undefined) => {
    assign.reset();
    set(value);
  };

  return (
    <>
      <Modal
        open
        width={640}
        title={DISPATCH_VI.assignTitle}
        okText={warnings.length > 0 ? DISPATCH_VI.acknowledge : DISPATCH_VI.confirm}
        cancelText={DISPATCH_VI.close}
        confirmLoading={assign.isPending}
        okButtonProps={{ disabled: !vehicleId || !chosenDriverId }}
        onOk={() => {
          assign.mutate(warnings.map((w) => w.code));
        }}
        onCancel={onClose}
      >
        <FieldErrorsAlert problem={listError} />
        {warnings.length > 0 ? (
          <Alert
            type="warning"
            showIcon
            title={DISPATCH_VI.warningsTitle}
            description={
              <ul>
                {warnings.map((w) => (
                  <li key={`${w.field}-${w.code}`}>{assignmentReasonLabel(w.code)}</li>
                ))}
              </ul>
            }
          />
        ) : (
          <FieldErrorsAlert problem={problem} />
        )}
        <Form layout="vertical">
          <Form.Item label={DISPATCH_VI.vehicle} htmlFor="assign-vehicle" required>
            <Select
              id="assign-vehicle"
              showSearch={{ optionFilterProp: 'label' }}
              loading={vehicles.isLoading}
              value={vehicleId ?? null}
              onChange={(value: string) => {
                assign.reset();
                setVehicleId(value);
                setDriverId(undefined);
              }}
              options={carriers.map((v) =>
                toOption(v.vehicleId ?? '', v.plate ?? '', v, v.kind === 'TRACTOR' && !trailerId),
              )}
            />
          </Form.Item>
          {isTractor || trailerId ? (
            <Form.Item label={DISPATCH_VI.trailer} htmlFor="assign-trailer">
              <Select
                id="assign-trailer"
                allowClear
                value={trailerId ?? null}
                onChange={choose(setTrailerId)}
                options={(vehicles.data ?? [])
                  .filter((v) => v.kind === 'TRAILER')
                  .map((v) => ({ value: v.vehicleId ?? '', label: v.plate ?? '' }))}
              />
            </Form.Item>
          ) : null}
          <Form.Item label={DISPATCH_VI.driver} htmlFor="assign-driver" required>
            <Select
              id="assign-driver"
              showSearch={{ optionFilterProp: 'label' }}
              loading={drivers.isLoading}
              value={chosenDriverId ?? null}
              onChange={choose(setDriverId)}
              options={(drivers.data ?? []).map((d) =>
                toOption(d.driverId ?? '', d.fullName ?? '', d),
              )}
            />
          </Form.Item>
        </Form>
      </Modal>
      <VersionConflictModal
        open={problem?.code === 'VERSION_CONFLICT'}
        onCancel={onClose}
        onReload={onReload}
      />
    </>
  );
}
