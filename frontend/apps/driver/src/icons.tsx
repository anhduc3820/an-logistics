/* Icon nét mảnh đóng sẵn trong mã để chạy khi mất mạng; chỉ để nhìn, chữ bên cạnh mới là tên nút. */
const PATHS = {
  navigate: 'M3 11l19-9-9 19-2-8z',
  phone:
    'M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2',
  alert: 'M12 3l10 18H2zM12 10v4M12 17.5v.01',
  sync: 'M20 11a8 8 0 0 0-14-5L4 8M4 4v4h4M4 13a8 8 0 0 0 14 5l2-2M20 20v-4h-4',
  document: 'M6 3h9l4 4v14H6zM14 3v5h5M9 13h7M9 17h7',
  logout: 'M10 4H5v16h5M15 8l4 4-4 4M19 12H9',
  power: 'M12 3v9M7 6a8 8 0 1 0 10 0',
  check: 'M4 12.5l5 5L20 6.5',
  play: 'M7 4l13 8-13 8z',
  clock: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M12 7v5l3 2',
  truck:
    'M3 6h11v10H3zM14 10h4l3 3v3h-7zM7 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4M17 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4',
} as const;

export function Icon({
  name,
  className = 'icon',
}: {
  name: keyof typeof PATHS;
  className?: string;
}) {
  return (
    <svg className={className} viewBox="0 0 24 24" aria-hidden="true">
      <path d={PATHS[name]} />
    </svg>
  );
}
