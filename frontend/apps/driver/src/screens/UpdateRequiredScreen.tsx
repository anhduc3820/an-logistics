import { type TmsDriverDb } from '../db/driverDb.js';
import { vi } from '../vi.js';
import { SosNoticeCard } from './SosNoticeCard.js';

/** Bản quá cũ. SOS vẫn được gửi ở nền. */
export function UpdateRequiredScreen({ db }: { db: TmsDriverDb }) {
  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>
      <main className="driver-main">
        <SosNoticeCard db={db} />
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
