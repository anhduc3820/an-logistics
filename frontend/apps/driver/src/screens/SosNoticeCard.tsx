import { useLiveQuery } from 'dexie-react-hooks';
import { type TmsDriverDb } from '../db/driverDb.js';
import { Icon } from '../icons.js';
import { confirmSos, readSosNotice, sosText } from '../trips/sosNotice.js';
import { vi } from '../vi.js';

/**
 * Cho màn hình không có thanh SOS mà ứng dụng vẫn gửi SOS ở nền: phải có số trực khi còn SOS trên máy hoặc tài xế chưa
 * bấm "Đã hiểu" (Đ-19).
 */
export function SosNoticeCard({ db }: { db: TmsDriverDb }) {
  const sos = useLiveQuery(() => readSosNotice(db), [db]);
  if (!sos || !(sos.onPhone || sos.unconfirmed)) {
    return null;
  }
  return (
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
  );
}
