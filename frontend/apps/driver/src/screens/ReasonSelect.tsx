import { vi } from '../vi.js';
import { type RejectReason } from './TripActions.js';

interface ReasonSelectProps {
  id: string;
  reasons: RejectReason[];
  value: string;
  onChange: (code: string) => void;
}

export function ReasonSelect({ id, reasons, value, onChange }: ReasonSelectProps) {
  return (
    <div className="field">
      <label htmlFor={id}>{vi.exception.reason}</label>
      <select
        id={id}
        value={value}
        onChange={(e) => {
          onChange(e.target.value);
        }}
      >
        <option value="">{vi.stops.chooseReason}</option>
        {reasons.map((r) => (
          <option key={r.code} value={r.code}>
            {r.label}
          </option>
        ))}
      </select>
    </div>
  );
}
