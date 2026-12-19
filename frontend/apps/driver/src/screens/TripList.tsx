import { formatDateTime, formatWeightKg, getStatusMeta, TRIP_STATUS } from '@tms/domain';
import { PlateBadge } from '@tms/ui/plate';
import { RouteProgress } from '@tms/ui/route';
import { useLiveQuery } from 'dexie-react-hooks';
import { type LocalTrip, type TmsDriverDb } from '../db/driverDb.js';
import { sortStopsForRoute, visibleStops } from '../trips/localEffects.js';
import { activeStop, directionsUrl, nextStopStep } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { Icon } from '../icons.js';

const FINISHED = new Set(['COMPLETED', 'CANCELLED', 'TRANSFERRED']);

interface TripListProps {
  db: TmsDriverDb;
  onOpen: (tripId: string) => void;
}

export function TripList({ db, onOpen }: TripListProps) {
  const trips = useLiveQuery(() => db.trips.toArray(), [db]);
  const stops = useLiveQuery(() => db.stops.toArray(), [db]);
  const tasks = useLiveQuery(() => db.tasks.toArray(), [db]);
  if (!trips) {
    return null;
  }
  const byStart = trips
    .filter((t) => !t.rejected)
    .sort((a, b) => (a.data.plannedStartAt ?? '').localeCompare(b.data.plannedStartAt ?? ''));
  const current = byStart.filter((t) => !FINISHED.has(t.status));
  const history = byStart.filter((t) => FINISHED.has(t.status)).reverse();

  const routeOf = (tripId: string) => {
    const route = sortStopsForRoute(
      visibleStops((stops ?? []).filter((stop) => stop.tripId === tripId)),
    );
    const open = route.filter((stop) => stop.status !== 'SKIPPED' && nextStopStep(stop) !== 'NONE');
    return { total: route.length, done: route.length - open.length, next: activeStop(route) };
  };

  // Việc còn phải làm tại một điểm; việc đã huỷ hoặc chuyển xe không tính
  const tasksAt = (stopId: string) =>
    (tasks ?? [])
      .filter((t) => t.stopId === stopId && t.status !== 'CANCELLED' && t.status !== 'TRANSFERRED')
      .sort((a, b) => Number(b.status === 'PENDING') - Number(a.status === 'PENDING'));

  const workLine = (trip: LocalTrip, stopId: string) =>
    tasksAt(stopId)
      .map((task) => {
        const order = trip.data.orders.find((o) => o.id === task.data.orderId);
        return [
          task.data.type ? vi.trips.taskType[task.data.type] : vi.trips.taskOther,
          order?.cargoDescription,
          order?.totalWeightKg == null ? null : formatWeightKg(order.totalWeightKg),
        ]
          .filter(Boolean)
          .join(' · ');
      })
      .join('; ');

  const card = (trip: LocalTrip, finished: boolean) => {
    const route = routeOf(trip.id);
    return (
      <button
        key={trip.id}
        type="button"
        className={trip.status === 'IN_PROGRESS' ? 'trip-item running' : 'trip-item'}
        onClick={() => {
          onOpen(trip.id);
        }}
      >
        <span className="trip-item-head">
          <strong>{trip.data.code}</strong>
          <span className="badge">{getStatusMeta(TRIP_STATUS, trip.status).label}</span>
        </span>
        {trip.data.waybillVersion > trip.ackedWaybillVersion && (
          <span className="badge warning">{vi.actions.changedBadge}</span>
        )}
        {trip.data.vehiclePlate && <PlateBadge plate={trip.data.vehiclePlate} />}
        <span className="muted">
          {vi.trips.plannedStart}: {formatDateTime(trip.data.plannedStartAt)}
        </span>
        {!finished && route.total > 0 && (
          <>
            <RouteProgress
              done={route.done}
              total={route.total}
              label={vi.trips.progress(route.done, route.total)}
            />
            {route.next && (
              <span className="next-stop">
                <span className="muted">{vi.trips.nextStop}</span>
                <strong>{route.next.data.addressText}</strong>
                <span>{workLine(trip, route.next.id)}</span>
              </span>
            )}
          </>
        )}
      </button>
    );
  };

  // Chuyến đang chạy: dẫn đường và gọi liên hệ ngay từ màn đầu (DRV-03)
  const running = current.find((t) => t.status === 'IN_PROGRESS');
  const nextStop = running ? routeOf(running.id).next : undefined;
  const contact = nextStop
    ? tasksAt(nextStop.id).find((task) => task.data.contactPhone)?.data
    : undefined;

  return (
    <>
      <section className="trip-section">
        <h2>{vi.trips.current}</h2>
        {current.length === 0 ? (
          <p className="muted">{vi.trips.empty}</p>
        ) : (
          current.map((trip) => card(trip, false))
        )}
        {nextStop && (
          <div className="quick-actions">
            {nextStop.data.lat !== null && nextStop.data.lng !== null && (
              <a
                className="btn-primary"
                href={directionsUrl(nextStop.data.lat, nextStop.data.lng)}
                target="_blank"
                rel="noopener noreferrer"
              >
                <Icon name="navigate" />
                {vi.stops.navigate}
              </a>
            )}
            {contact?.contactPhone && (
              <a className="btn-secondary" href={`tel:${contact.contactPhone}`}>
                <Icon name="phone" />
                {vi.trips.call(contact.contactName ?? '')}
              </a>
            )}
          </div>
        )}
      </section>
      {history.length > 0 && (
        <section className="trip-section">
          <h2>{vi.trips.history}</h2>
          {history.map((trip) => card(trip, true))}
        </section>
      )}
    </>
  );
}
