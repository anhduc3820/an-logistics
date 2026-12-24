import { type components } from '@tms/api-client';
import { DISPATCH_VI } from './vi';

/** Gọi ai khi có SOS (Đ-66): ngoài ca không có chuyến để lần ra tài xế. */
export function DriverContact({ item }: { item: components['schemas']['WorkItemView'] }) {
  if (item.driverName) {
    return (
      <div>
        {item.driverName}
        {item.driverPhone ? (
          <>
            {' · '}
            <a href={`tel:${item.driverPhone}`}>{item.driverPhone}</a>
          </>
        ) : null}
      </div>
    );
  }
  return item.type === 'SOS' ? <div>{DISPATCH_VI.driverUnknown}</div> : null;
}
