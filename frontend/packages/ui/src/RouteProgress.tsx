interface RouteProgressProps {
  readonly done: number;
  readonly total: number;
  /** Câu đọc cho trình đọc màn hình, ví dụ "1/3 điểm đã xong". */
  readonly label: string;
}

/** Trục điểm dừng của một chuyến: `done` điểm đầu đã xong, điểm kế tiếp được tô màu biển số. */
export function RouteProgress({ done, total, label }: RouteProgressProps) {
  if (total <= 0) return null;
  return (
    <div className="tms-route" role="img" aria-label={label}>
      {Array.from({ length: total }, (_, i) => (
        <span key={i} style={{ display: 'contents' }}>
          {i > 0 && <span className={`tms-route-line${i < done ? ' done' : ''}`} />}
          <span className={`tms-route-dot${i < done ? ' done' : i === done ? ' current' : ''}`} />
        </span>
      ))}
    </div>
  );
}
