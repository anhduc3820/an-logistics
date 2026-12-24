import { useLiveQuery } from 'dexie-react-hooks';
import { type TmsDriverDb } from '../db/driverDb.js';
import { Icon } from '../icons.js';
import { confirmSos, readSosNotice, sosText } from '../trips/sosNotice.js';
import { vi } from '../vi.js';

/** Bản quá cũ. SOS vẫn được gửi ở nền, nên màn hình này phải có số trực khi còn SOS hoặc chưa bấm "Đã hiểu" (Đ-19). */
export function UpdateRequiredScreen({ db }: { db: TmsDriverDb }) {
  const sos = useLiveQuery(() => readSosNotice(db), [db]);
  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>
      <main className="driver-main">
        {sos && (sos.onPhone || sos.unconfirmed) && (
          <section className="card">
            <p role="alert">{sosText(sos.unsent ? 'offline' : 'received', sos.hotline)}</p>
            {sos.hotline && (
              <a className="btn-primary" href={`tel:${sos.hotline}`}>
                <Icon name="phone" />
                {vi.emergency.call}
              </a>
            )}
            {!sos.onPhone && (
              <button type="button" className="btn-secondary" onClick={() => void confirmSos(db)}>
                {vi.actions.dismiss}
              </button>
            )}
          </section>
        )}
        <section className="card">
          <h2>{vi.upgrade.title}</h2>
          <p>{vi.upgrade.description}</p>
        </section>
      </main>
      <div className="sticky-bottom">
        <button
          type="button"
          className="btn-primary"
          onClick={() => {
            window.location.reload();
          }}
        >
          {vi.upgrade.reloadButton}
        </button>
      </div>
    </div>
  );
}
