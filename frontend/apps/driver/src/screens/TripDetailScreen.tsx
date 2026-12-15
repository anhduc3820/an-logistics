import {
  buildWaybill,
  formatDateTime,
  formatNumber,
  formatVolumeM3,
  formatWeightKg,
  getStatusMeta,
  STOP_STATUS,
  STOP_TASK_STATUS,
  TRIP_STATUS,
} from '@tms/domain';
import { useLiveQuery } from 'dexie-react-hooks';
import { useEffect, useState } from 'react';
import { type DriverTripOrder, type DriverTripTask } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';
import { sortStopsForRoute } from '../trips/localEffects.js';
import { directionsUrl } from '../trips/stopActions.js';
import { markTripSeen } from '../trips/tripActions.js';
import { vi } from '../vi.js';
import { EmergencyBar } from './EmergencyBar.js';
import { type SyncStatus, SyncStatusBar } from './SyncStatusBar.js';
import { StopExecution } from './StopExecution.js';
import { type TripActionProps, TripActions } from './TripActions.js';
import { WaybillView } from './WaybillView.js';

const WITH_WAYBILL = new Set(['ACCEPTED', 'IN_PROGRESS', 'TRANSFERRED', 'COMPLETED']);

interface TripDetailScreenProps extends TripActionProps {
  db: TmsDriverDb;
  tripId: string;
  onBack: () => void;
  sync: SyncStatus;
  issueReasons?: TripActionProps['rejectReasons'];
  failReasons?: TripActionProps['rejectReasons'];
  incidentReasons?: TripActionProps['rejectReasons'];
  hotline?: string;
  hasOpenShift?: boolean;
}

function cargoLine(order: DriverTripOrder): string {
  return [
    order.cargoDescription,
    order.totalPackages === null ? null : vi.trips.packages(formatNumber(order.totalPackages)),
    order.totalWeightKg === null ? null : formatWeightKg(order.totalWeightKg),
    order.totalVolumeM3 === null ? null : formatVolumeM3(order.totalVolumeM3),
  ]
    .filter(Boolean)
    .join(' · ');
}

function proofLine(task: DriverTripTask): string {
  return [
    task.requiredPhotos > 0 ? vi.trips.proofPhotos(task.requiredPhotos) : null,
    task.signatureRequired ? vi.trips.proofSignature : null,
    task.documentPhotoRequired ? vi.trips.proofDocument : null,
    task.recipientNameRequired ? vi.trips.proofRecipient : null,
    task.paperworkCollectRequired ? vi.trips.proofPaperwork : null,
    task.palletReturnRequired ? vi.trips.proofPallets : null,
  ]
    .filter(Boolean)
    .join(', ');
}

function TaskBlock({ task, order }: { task: DriverTripTask; order: DriverTripOrder | undefined }) {
  const proofs = proofLine(task);
  return (
    <div className="task-block">
      <p className="trip-item-head">
        <strong>
          {task.type ? vi.trips.taskType[task.type] : vi.trips.taskOther}
          {order ? ` · ${order.code}` : ''}
        </strong>
        <span className="badge">{getStatusMeta(STOP_TASK_STATUS, task.status).label}</span>
      </p>
      {order && (
        <>
          <p>{order.customerName}</p>
          <p>{cargoLine(order)}</p>
        </>
      )}
      {(task.windowFrom ?? task.windowTo) && (
        <p className="muted">
          {vi.trips.window}: {formatDateTime(task.windowFrom)} – {formatDateTime(task.windowTo)}
        </p>
      )}
      {(task.contactName ?? task.contactPhone) && (
        <p>
          {vi.trips.contact}: {task.contactName}{' '}
          {task.contactPhone && <a href={`tel:${task.contactPhone}`}>{task.contactPhone}</a>}
        </p>
      )}
      {proofs && (
        <p className="muted">
          {vi.trips.proofs}: {proofs}
        </p>
      )}
    </div>
  );
}

export function TripDetailScreen({
  db,
  tripId,
  onBack,
  sync,
  issueReasons = [],
  failReasons = [],
  incidentReasons = [],
  hotline = '',
  hasOpenShift = false,
  ...actions
}: TripDetailScreenProps) {
  const { onQueued, skipReasons = [], captureLocation } = actions;
  const [showWaybill, setShowWaybill] = useState(false);
  const detail = useLiveQuery(async () => {
    const trip = await db.trips.get(tripId);
    if (!trip) {
      return null;
    }
    const stops = sortStopsForRoute(await db.stops.where('tripId').equals(tripId).toArray());
    const tasks = await db.tasks.where('tripId').equals(tripId).toArray();
    return { trip, stops, tasks };
  }, [db, tripId]);

  const status = detail?.trip.status;
  useEffect(() => {
    if (status === 'DISPATCHED') {
      markTripSeen(db, tripId)
        .then((recorded) => {
          if (recorded) {
            onQueued();
          }
        })
        // Không ghi được thì lần mở sau ghi lại; không để lỗi trôi ra ngoài
        .catch(() => undefined);
    }
  }, [db, tripId, status, onQueued]);

  // Giấy vận tải có từ khi tài xế đã nhận chuyến (Đ-18)
  const hasWaybill =
    detail != null && !detail.trip.rejected && WITH_WAYBILL.has(detail.trip.status);
  const waybill =
    showWaybill && hasWaybill
      ? buildWaybill({
          ...detail.trip.data,
          stops: detail.stops.map((stop) => ({
            ...stop.data,
            tasks: detail.tasks.filter((t) => t.stopId === stop.id).map((t) => t.data),
          })),
        })
      : null;

  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{detail ? detail.trip.data.code : vi.appName}</h1>
        <button
          type="button"
          className="btn-compact"
          onClick={
            waybill
              ? () => {
                  setShowWaybill(false);
                }
              : onBack
          }
        >
          {vi.trips.back}
        </button>
      </header>

      <SyncStatusBar {...sync} />

      <main className="driver-main">
        <EmergencyBar
          db={db}
          hasOpenShift={hasOpenShift}
          hotline={hotline}
          isOnline={sync.isOnline}
          reasons={incidentReasons}
          captureLocation={captureLocation}
          onQueued={onQueued}
        />
        {detail === null && <div className="info-box">{vi.trips.gone}</div>}
        {waybill && <WaybillView waybill={waybill} />}
        {detail && !waybill && (
          <>
            {hasWaybill && (
              <button
                type="button"
                className="btn-primary"
                onClick={() => {
                  setShowWaybill(true);
                }}
              >
                {vi.waybill.open}
              </button>
            )}
            <TripActions db={db} trip={detail.trip} {...actions} />
            <StopExecution
              db={db}
              trip={detail.trip}
              stops={detail.stops}
              tasks={detail.tasks}
              skipReasons={skipReasons}
              issueReasons={issueReasons}
              failReasons={failReasons}
              captureLocation={captureLocation}
              onQueued={onQueued}
            />
            <section className="card">
              <p>
                <span className="badge">
                  {getStatusMeta(TRIP_STATUS, detail.trip.status).label}
                </span>
              </p>
              <p>
                {vi.trips.plannedStart}: {formatDateTime(detail.trip.data.plannedStartAt)}
              </p>
              <p>
                {vi.trips.plannedEnd}: {formatDateTime(detail.trip.data.plannedEndAt)}
              </p>
              <p>
                {vi.trips.vehicle}: {detail.trip.data.vehiclePlate ?? '—'}
                {detail.trip.data.trailerPlate
                  ? ` · ${vi.trips.trailer}: ${detail.trip.data.trailerPlate}`
                  : ''}
              </p>
            </section>
            {detail.stops.map((stop) => (
              <section key={stop.id} className="card">
                <div className="trip-item-head">
                  <h2>{vi.trips.stop(stop.data.actualSeq ?? stop.seq)}</h2>
                  <span className="badge">{getStatusMeta(STOP_STATUS, stop.status).label}</span>
                </div>
                <p>{stop.data.addressText}</p>
                {stop.data.actualSeq != null && stop.data.actualSeq !== stop.seq && (
                  <p className="muted">{vi.stops.plannedOrder(stop.seq)}</p>
                )}
                {stop.data.lat !== null && stop.data.lng !== null ? (
                  <a
                    className="btn-secondary"
                    href={directionsUrl(stop.data.lat, stop.data.lng)}
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    {vi.stops.navigate}
                  </a>
                ) : (
                  <p className="muted">{vi.stops.noCoordinates}</p>
                )}
                {detail.tasks
                  .filter((task) => task.stopId === stop.id)
                  .map((task) => (
                    <TaskBlock
                      key={task.id}
                      task={task.data}
                      order={detail.trip.data.orders.find((o) => o.id === task.data.orderId)}
                    />
                  ))}
              </section>
            ))}
          </>
        )}
      </main>
    </div>
  );
}
