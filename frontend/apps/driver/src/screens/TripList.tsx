import { formatDateTime, getStatusMeta, TRIP_STATUS } from '@tms/domain';
import { useLiveQuery } from 'dexie-react-hooks';
import { type LocalTrip, type TmsDriverDb } from '../db/driverDb.js';
import { vi } from '../vi.js';

const FINISHED = new Set(['COMPLETED', 'CANCELLED', 'TRANSFERRED']);

interface TripListProps {
  db: TmsDriverDb;
  onOpen: (tripId: string) => void;
}

export function TripList({ db, onOpen }: TripListProps) {
  const trips = useLiveQuery(() => db.trips.toArray(), [db]);
  if (!trips) {
    return null;
  }
  const byStart = trips
    .filter((t) => !t.rejected)
    .sort((a, b) => (a.data.plannedStartAt ?? '').localeCompare(b.data.plannedStartAt ?? ''));
  const current = byStart.filter((t) => !FINISHED.has(t.status));
  const history = byStart.filter((t) => FINISHED.has(t.status)).reverse();

  const card = (trip: LocalTrip) => (
    <button
      key={trip.id}
      type="button"
      className="trip-item"
      onClick={() => {
        onOpen(trip.id);
      }}
    >
      <span className="trip-item-head">
        <strong>{trip.data.code}</strong>
        <span className="badge">{getStatusMeta(TRIP_STATUS, trip.status).label}</span>
      </span>
      {trip.data.waybillVersion > trip.ackedWaybillVersion && (
        <span className="badge">{vi.actions.changedBadge}</span>
      )}
      <span className="muted">
        {vi.trips.plannedStart}: {formatDateTime(trip.data.plannedStartAt)}
      </span>
      {trip.data.vehiclePlate && (
        <span className="muted">
          {vi.trips.vehicle}: {trip.data.vehiclePlate}
        </span>
      )}
    </button>
  );

  return (
    <>
      <section className="card">
        <h2>{vi.trips.current}</h2>
        {current.length === 0 ? <p className="muted">{vi.trips.empty}</p> : current.map(card)}
      </section>
      {history.length > 0 && (
        <section className="card">
          <h2>{vi.trips.history}</h2>
          {history.map(card)}
        </section>
      )}
    </>
  );
}
