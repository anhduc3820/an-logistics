import { type Waybill, type WaybillRow } from '@tms/domain';
import { vi } from '../vi.js';

function Rows({ rows }: { rows: WaybillRow[] }) {
  return (
    <dl className="waybill-rows">
      {rows.map((row) => (
        <div key={row.label}>
          <dt>{row.label}</dt>
          <dd>{row.value}</dd>
        </div>
      ))}
    </dl>
  );
}

/** Giấy vận tải chỉ đọc, dựng từ dữ liệu chuyến đã lưu trên máy nên xem được khi mất sóng (Đ-18). */
export function WaybillView({ waybill }: { waybill: Waybill }) {
  return (
    <>
      <section className="card">
        <h2>{vi.waybill.title}</h2>
        <p>
          <span className="badge">{vi.waybill.version(waybill.version)}</span>
        </p>
        <Rows rows={waybill.rows} />
      </section>
      <section className="card">
        <h2>{vi.waybill.route}</h2>
        <ol>
          {waybill.route.map((address, index) => (
            <li key={`${String(index)}-${address}`}>{address}</li>
          ))}
        </ol>
      </section>
      {waybill.orders.map((order) => (
        <section key={order.code} className="card">
          <h2>{order.code}</h2>
          <Rows rows={order.rows} />
        </section>
      ))}
    </>
  );
}
