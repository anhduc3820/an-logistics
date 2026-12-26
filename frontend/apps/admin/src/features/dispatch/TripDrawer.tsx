import { useMutation, useQueries, useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import {
  assignmentReasonLabel,
  fromVietnamInput,
  getStatusMeta,
  STOP_STATUS,
  toVietnamInput,
  TRIP_STATUS,
} from '@tms/domain';
import { Can, PlateBadge, usePermissions, VersionConflictModal } from '@tms/ui';
import { Alert, Button, Drawer, Input, Modal, Select, Space, Spin, Tag, Typography } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useReasonOptions } from '../orders/useOrderCatalogs';
import { useMe } from '../auth/useMe';
import { AssignDialog } from './AssignDialog';
import { BackfillDialog } from './BackfillDialog';
import {
  OutsourceFields,
  outsourceBody,
  outsourceComplete,
  type OutsourceDraft,
} from './OutsourceFields';
import {
  activeOrderIds,
  canMoveStop,
  lockedOrderIds,
  swapStops,
  type TripDetail,
} from './tripEdit';
import { DISPATCH_VI } from './vi';
import { WaybillButton } from './WaybillButton';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

const EDITABLE = ['DRAFT', 'DISPATCHED', 'ACCEPTED', 'IN_PROGRESS'];
const CANCELLABLE = ['DRAFT', 'DISPATCHED', 'ACCEPTED', 'IN_PROGRESS'];
/** Chỉ chuyến đang chạy mới chuyển chuyến được (BR-26). */
const TRANSFERABLE = ['IN_PROGRESS'];
const RECALLABLE = ['DISPATCHED'];
const BACKFILLABLE = ['DISPATCHED', 'ACCEPTED', 'IN_PROGRESS', 'TRANSFERRED'];

export interface OrderChoice {
  readonly value: string;
  readonly label: string;
}

export interface TripDrawerProps {
  readonly tripId: string;
  readonly waitingOrders: readonly OrderChoice[];
  readonly onClose: () => void;
  /** Có thay đổi: màn hình điều phối tải lại. */
  readonly onChanged: () => void;
}

export function TripDrawer({ tripId, waitingOrders, onClose, onChanged }: TripDrawerProps) {
  const trip = useQuery({
    queryKey: ['trip', tripId],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/trips/{id}', { params: { path: { id: tripId } } })),
  });

  return (
    <Drawer
      open
      size={720}
      title={`${DISPATCH_VI.tripTitle} ${trip.data?.code ?? ''}`}
      onClose={onClose}
      extra={
        trip.data ? <WaybillButton tripId={tripId} tripCode={trip.data.code ?? tripId} /> : null
      }
    >
      <LoadErrorAlert queries={[trip]} />
      {trip.data ? (
        <TripEditor
          // phiên bản mới thì bỏ bản nháp đang sửa
          key={trip.data.version}
          trip={trip.data}
          waitingOrders={waitingOrders}
          onChanged={() => {
            void trip.refetch();
            onChanged();
          }}
        />
      ) : (
        <Spin />
      )}
    </Drawer>
  );
}

interface TripEditorProps {
  readonly trip: TripDetail;
  readonly waitingOrders: readonly OrderChoice[];
  readonly onChanged: () => void;
}

function TripEditor({ trip, waitingOrders, onChanged }: TripEditorProps) {
  const id = trip.id ?? '';
  const version = trip.version ?? 0;
  const status = trip.status ?? 'DRAFT';
  const stops = trip.stops ?? [];
  const savedSequence = stops.map((s) => s.id ?? '');
  const savedOrders = activeOrderIds(trip);

  const [sequence, setSequence] = useState(savedSequence);
  const [orderIds, setOrderIds] = useState(savedOrders);
  const [start, setStart] = useState(() => toVietnamInput(trip.plannedStartAt));
  const [end, setEnd] = useState(() => toVietnamInput(trip.plannedEndAt));
  const [assigning, setAssigning] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [transferring, setTransferring] = useState(false);
  const [backfilling, setBackfilling] = useState(false);
  const { data: me } = useMe();
  const outsourced = trip.kind === 'OUTSOURCED';
  const [outsource, setOutsource] = useState<OutsourceDraft>(() => ({
    carrierId: trip.outsource?.carrierId ?? '',
    carrierPlate: trip.outsource?.carrierPlate ?? '',
    driverName: trip.outsource?.driverName ?? '',
    driverPhone: trip.outsource?.driverPhone ?? '',
  }));

  const save = useMutation({
    mutationFn: async (acknowledgedWarnings: string[]) =>
      unwrapResponse(
        await api.PUT('/api/v1/trips/{id}', {
          params: { path: { id } },
          body: {
            orderIds,
            ...(sequence.join() === savedSequence.join() ? {} : { stopSequence: sequence }),
            ...(start ? { plannedStartAt: fromVietnamInput(start) ?? '' } : {}),
            ...(end ? { plannedEndAt: fromVietnamInput(end) ?? '' } : {}),
            acknowledgedWarnings,
            ...(outsourced && status === 'DRAFT' ? { outsource: outsourceBody(outsource) } : {}),
            version,
          },
        }),
      ),
    onSuccess: onChanged,
  });
  const send = useMutation({
    mutationFn: async (acknowledgedWarnings: string[]) =>
      unwrapResponse(
        await api.POST('/api/v1/trips/{id}/dispatch', {
          params: { path: { id } },
          body: { acknowledgedWarnings, version },
        }),
      ),
    onSuccess: onChanged,
  });
  const recall = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/trips/{id}/recall', {
          params: { path: { id } },
          body: { version },
        }),
      ),
    onSuccess: onChanged,
  });
  // Mỗi lúc chỉ giữ lỗi của lần gọi cuối, để nút xác nhận gửi lại đúng lần gọi đó
  const resetErrors = () => {
    save.reset();
    send.reset();
    recall.reset();
  };
  const saveTrip = (acknowledgedWarnings: string[]) => {
    resetErrors();
    save.mutate(acknowledgedWarnings);
  };
  const sendTrip = (acknowledgedWarnings: string[]) => {
    resetErrors();
    send.mutate(acknowledgedWarnings);
  };

  const failed = save.error ?? send.error ?? recall.error;
  const problem = failed instanceof ApiError ? failed.problem : null;
  const warnings = problem?.code === 'WARNINGS_NOT_ACKNOWLEDGED' ? (problem.warnings ?? []) : [];
  const editable = EDITABLE.includes(status);
  const { hasPermission } = usePermissions();
  const canReadOrders = hasPermission('order.read');
  const waitingLabelMap = new Map(waitingOrders.map((o) => [o.value, o.label]));
  const missingOrderIds = savedOrders.filter((oid) => !waitingLabelMap.has(oid));
  const savedOrderQueries = useQueries({
    queries: missingOrderIds.map((oid) => ({
      queryKey: ['order', oid],
      enabled: editable && canReadOrders,
      staleTime: 60_000,
      queryFn: async () =>
        unwrapResponse(await api.GET('/api/v1/orders/{id}', { params: { path: { id: oid } } })),
    })),
  });
  const orderLabel = new Map(waitingLabelMap);
  missingOrderIds.forEach((oid, idx) => {
    const code = savedOrderQueries[idx]?.data?.order?.code;
    if (code) {
      orderLabel.set(oid, code);
    }
  });
  const lockedOrders = lockedOrderIds(trip);
  // Điểm đã huỷ không hiện nhưng vẫn nằm trong `sequence`: máy chủ đòi đủ mọi điểm (STOP_SEQUENCE_INVALID)
  const orderedStops = sequence
    .flatMap((stopId) => stops.filter((s) => s.id === stopId))
    .filter((s) => s.status !== 'CANCELLED');
  const move = (index: number, step: -1 | 1) => {
    setSequence(swapStops(sequence, orderedStops[index]?.id, orderedStops[index + step]?.id));
  };
  // Theo giờ đã lưu, không theo ô đang gõ: máy chủ chỉ biết giờ đã lưu (Đ-38)
  const missingTime = !trip.plannedStartAt || !trip.plannedEndAt;
  const unassigned = !trip.vehicleId || !trip.driverId;
  const ownDraft = !outsourced && status === 'DRAFT';

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Tag color={getStatusMeta(TRIP_STATUS, status).color}>
        {getStatusMeta(TRIP_STATUS, status).label}
      </Tag>
      {warnings.length > 0 ? (
        <Alert
          type="warning"
          showIcon
          title={DISPATCH_VI.warningsTitle}
          description={warnings.map((w) => assignmentReasonLabel(w.code)).join(', ')}
          action={
            <Button
              onClick={() => {
                const codes = [...new Set(warnings.map((w) => w.code))];
                if (send.error) {
                  sendTrip(codes);
                } else {
                  saveTrip(codes);
                }
              }}
            >
              {DISPATCH_VI.acknowledge}
            </Button>
          }
        />
      ) : (
        <SaveErrorAlert error={failed} />
      )}

      <Space wrap>
        <label>
          {DISPATCH_VI.plannedStart}
          <Input
            type="datetime-local"
            disabled={!editable}
            value={start}
            onChange={(e) => {
              setStart(e.target.value);
            }}
          />
        </label>
        <label>
          {DISPATCH_VI.plannedEnd}
          <Input
            type="datetime-local"
            disabled={!editable}
            value={end}
            onChange={(e) => {
              setEnd(e.target.value);
            }}
          />
        </label>
      </Space>

      {!outsourced && trip.vehicleId ? <Assignment trip={trip} /> : null}

      {outsourced && status === 'DRAFT' ? (
        <OutsourceFields value={outsource} onChange={setOutsource} />
      ) : null}
      {outsourced && status !== 'DRAFT' ? (
        <span>
          {DISPATCH_VI.outsourcedTrip}: {trip.outsource?.carrierPlate} ·{' '}
          {trip.outsource?.driverName}
        </span>
      ) : null}

      <div className="stop-list">
        <div className="stop-list-header">{DISPATCH_VI.stops}</div>
        {orderedStops.map((stop, index) => (
          <div
            key={stop.id ?? `${String(stop.seq ?? 0)}-${stop.addressText ?? ''}`}
            className="stop-list-item"
          >
            <Space wrap>
              <span>{index + 1}.</span>
              <span>{stop.addressText ?? '—'}</span>
              <Tag color={getStatusMeta(STOP_STATUS, stop.status).color}>
                {getStatusMeta(STOP_STATUS, stop.status).label}
              </Tag>
            </Space>
            {editable ? (
              <Space size={6}>
                <Button
                  size="small"
                  disabled={!canMoveStop(orderedStops, index, -1)}
                  onClick={() => {
                    move(index, -1);
                  }}
                >
                  {DISPATCH_VI.moveUp}
                </Button>
                <Button
                  size="small"
                  disabled={!canMoveStop(orderedStops, index, 1)}
                  onClick={() => {
                    move(index, 1);
                  }}
                >
                  {DISPATCH_VI.moveDown}
                </Button>
              </Space>
            ) : null}
          </div>
        ))}
      </div>

      {editable ? (
        <div>
          <Typography.Text strong style={{ display: 'block', marginBottom: 6 }}>
            {DISPATCH_VI.tripOrders}
          </Typography.Text>
          <Select
            mode="multiple"
            aria-label={DISPATCH_VI.addOrders}
            placeholder={DISPATCH_VI.addOrdersPlaceholder}
            style={{ width: '100%' }}
            value={orderIds}
            onChange={(next) => {
              const preserved = savedOrders.filter((oid) => lockedOrders.has(oid));
              setOrderIds([...new Set([...preserved, ...next])]);
            }}
            options={[
              ...savedOrders.map((orderId) => ({
                value: orderId,
                label: orderLabel.get(orderId) ?? orderId.slice(-8),
                disabled: lockedOrders.has(orderId),
              })),
              ...waitingOrders.filter((o) => !savedOrders.includes(o.value)),
            ]}
          />
        </div>
      ) : null}

      <Can permission="trip.dispatch">
        <Space wrap>
          {editable ? (
            <Button
              disabled={
                orderIds.length === 0 ||
                (outsourced && status === 'DRAFT' && !outsourceComplete(outsource))
              }
              loading={save.isPending}
              onClick={() => {
                saveTrip([]);
              }}
            >
              {DISPATCH_VI.save}
            </Button>
          ) : null}
          {status === 'DRAFT' ? (
            <>
              {outsourced ? null : (
                <Button
                  disabled={missingTime}
                  onClick={() => {
                    setAssigning(true);
                  }}
                >
                  {DISPATCH_VI.assign}
                </Button>
              )}
              <Button
                type="primary"
                disabled={ownDraft && unassigned}
                loading={send.isPending}
                onClick={() => {
                  sendTrip([]);
                }}
              >
                {outsourced ? DISPATCH_VI.startOutsourced : DISPATCH_VI.dispatch}
              </Button>
            </>
          ) : null}
          {RECALLABLE.includes(status) ? (
            <Button
              onClick={() => {
                resetErrors();
                recall.mutate();
              }}
            >
              {DISPATCH_VI.recall}
            </Button>
          ) : null}
          {TRANSFERABLE.includes(status) ? (
            <Button
              onClick={() => {
                setTransferring(true);
              }}
            >
              {DISPATCH_VI.transferTrip}
            </Button>
          ) : null}
          {CANCELLABLE.includes(status) ? (
            <Button
              danger
              onClick={() => {
                setCancelling(true);
              }}
            >
              {DISPATCH_VI.cancelTrip}
            </Button>
          ) : null}
        </Space>
      </Can>

      {ownDraft && (missingTime || unassigned) ? (
        <Can permission="trip.dispatch">
          <Typography.Text type="secondary">
            {missingTime ? DISPATCH_VI.needTimeToAssign : DISPATCH_VI.needAssignToSend}
          </Typography.Text>
        </Can>
      ) : null}

      {BACKFILLABLE.includes(status) ? (
        <Can permission="trip.backfill">
          <Button
            onClick={() => {
              setBackfilling(true);
            }}
          >
            {DISPATCH_VI.backfill}
          </Button>
        </Can>
      ) : null}
      {backfilling && me ? (
        <BackfillDialog
          trip={trip}
          companyId={me.companyId ?? ''}
          onClose={() => {
            setBackfilling(false);
          }}
          onDone={() => {
            setBackfilling(false);
            onChanged();
          }}
        />
      ) : null}

      {assigning ? (
        <AssignDialog
          tripId={id}
          version={version}
          onClose={() => {
            setAssigning(false);
          }}
          onDone={() => {
            setAssigning(false);
            onChanged();
          }}
          onReload={() => {
            setAssigning(false);
            onChanged();
          }}
        />
      ) : null}
      {transferring ? (
        <TripReasonDialog
          mode="transfer"
          tripId={id}
          version={version}
          onClose={() => {
            setTransferring(false);
          }}
          onDone={() => {
            setTransferring(false);
            onChanged();
          }}
        />
      ) : null}
      {cancelling ? (
        <TripReasonDialog
          mode="cancel"
          tripId={id}
          version={version}
          onClose={() => {
            setCancelling(false);
          }}
          onDone={() => {
            setCancelling(false);
            onChanged();
          }}
        />
      ) : null}
      <VersionConflictModal
        open={problem?.code === 'VERSION_CONFLICT'}
        onCancel={resetErrors}
        onReload={onChanged}
      />
    </Space>
  );
}

/** Xe, rơ-moóc, tài xế đang gán. Tên lấy từ bảng điều phối đúng ngày của chuyến, có thể khác ngày đang xem. */
function Assignment({ trip }: { readonly trip: TripDetail }) {
  const date = toVietnamInput(trip.plannedStartAt).slice(0, 10);
  const board = useQuery({
    queryKey: ['trip-assignment', trip.id, trip.version],
    enabled: date !== '',
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/dispatch-board', { params: { query: { date } } })),
  });
  const plate = (vehicleId: string | undefined) =>
    board.data?.vehicles?.find((v) => v.id === vehicleId)?.plate;
  const driverName = board.data?.trips?.find((t) => t.id === trip.id)?.driverName;
  return (
    <Space wrap>
      <span>{DISPATCH_VI.vehicle}:</span>
      <PlateBadge plate={plate(trip.vehicleId)} />
      {trip.trailerId ? (
        <>
          <span>{DISPATCH_VI.trailer}:</span>
          <PlateBadge plate={plate(trip.trailerId)} />
        </>
      ) : null}
      {/* Bảng điều phối không trả chuyến đã huỷ: không có tên thì không hiện dòng tài xế */}
      {driverName ? (
        <span>
          {DISPATCH_VI.driver}: {driverName}
        </span>
      ) : null}
    </Space>
  );
}

interface TripReasonDialogProps {
  readonly mode: 'cancel' | 'transfer';
  readonly tripId: string;
  readonly version: number;
  readonly onClose: () => void;
  readonly onDone: () => void;
}

/** Huỷ chuyến (nhóm lý do CANCEL) hoặc chuyển chuyến khi xe hỏng (nhóm INCIDENT, BR-26). */
function TripReasonDialog({ mode, tripId, version, onClose, onDone }: TripReasonDialogProps) {
  const choices = useReasonOptions(mode === 'cancel' ? 'CANCEL' : 'INCIDENT');
  const [reasonCode, setReasonCode] = useState<string>();
  const [note, setNote] = useState('');
  const needsNote = choices.some((c) => c.value === reasonCode && c.requiresNote);
  const cancel = useMutation({
    mutationFn: async (acknowledgedWarnings: string[]) => {
      const body = {
        reasonCode: reasonCode ?? '',
        ...(note.trim() ? { reasonNote: note.trim() } : {}),
        version,
      };
      const params = { path: { id: tripId } };
      if (mode === 'transfer') {
        return unwrapResponse(await api.POST('/api/v1/trips/{id}/transfer', { params, body }));
      }
      return unwrapResponse(
        await api.POST('/api/v1/trips/{id}/cancel', {
          params,
          body: { ...body, acknowledgedWarnings },
        }),
      );
    },
    onSuccess: onDone,
  });
  const problem = cancel.error instanceof ApiError ? cancel.error.problem : null;
  // Đ-60 (DEC-07): còn hàng trên xe thì khuyên chuyển chuyến; vẫn huỷ phải xác nhận
  const warnings = problem?.code === 'WARNINGS_NOT_ACKNOWLEDGED' ? (problem.warnings ?? []) : [];

  return (
    <Modal
      open
      title={mode === 'cancel' ? DISPATCH_VI.cancelTrip : DISPATCH_VI.transferTrip}
      okText={warnings.length > 0 ? DISPATCH_VI.cancelWithCargo : DISPATCH_VI.confirm}
      cancelText={DISPATCH_VI.close}
      confirmLoading={cancel.isPending}
      okButtonProps={{ disabled: !reasonCode || (needsNote && !note.trim()) }}
      onOk={() => {
        cancel.mutate([...new Set(warnings.map((w) => w.code))]);
      }}
      onCancel={onClose}
    >
      {warnings.length > 0 ? (
        <Alert
          type="warning"
          showIcon
          title={DISPATCH_VI.cargoOnBoard}
          description={
            <ul>
              {warnings.map((w) => (
                <li key={w.message}>{w.message}</li>
              ))}
            </ul>
          }
        />
      ) : (
        <SaveErrorAlert error={cancel.error} />
      )}
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Select
          aria-label={DISPATCH_VI.reason}
          placeholder={DISPATCH_VI.reason}
          style={{ width: '100%' }}
          value={reasonCode ?? null}
          onChange={setReasonCode}
          options={choices}
        />
        <Input
          aria-label={DISPATCH_VI.reasonNote}
          placeholder={DISPATCH_VI.reasonNote}
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </Space>
    </Modal>
  );
}
