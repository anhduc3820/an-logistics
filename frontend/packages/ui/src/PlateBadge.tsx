/** Biển số hiển thị như biển thật; không có biển thì hiện dấu gạch. */
export function PlateBadge({ plate }: { readonly plate: string | null | undefined }) {
  return plate ? <span className="tms-plate">{plate}</span> : <span>—</span>;
}
