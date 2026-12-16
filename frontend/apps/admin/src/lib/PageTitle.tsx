import type { ReactNode } from 'react';

/** Tiêu đề trang hoặc khối kèm icon; icon chỉ để nhìn nên trình đọc màn hình bỏ qua. */
export function PageTitle({
  icon,
  children,
}: {
  readonly icon: ReactNode;
  readonly children: ReactNode;
}) {
  return (
    <span className="page-title">
      <span aria-hidden="true">{icon}</span>
      {children}
    </span>
  );
}
