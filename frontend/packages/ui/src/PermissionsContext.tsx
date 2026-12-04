import { createContext, use, useMemo, type ReactNode } from 'react';

interface PermissionsContextValue {
  readonly permissions: ReadonlySet<string>;
  readonly hasPermission: (permission: string) => boolean;
  readonly hasAnyPermission: (permissions: readonly string[]) => boolean;
  readonly hasAllPermissions: (permissions: readonly string[]) => boolean;
}

const EMPTY_SET: ReadonlySet<string> = new Set();

const PermissionsContext = createContext<PermissionsContextValue>({
  permissions: EMPTY_SET,
  hasPermission: () => false,
  hasAnyPermission: () => false,
  hasAllPermissions: () => false,
});

export interface PermissionsProviderProps {
  readonly permissions: readonly string[];
  readonly children: ReactNode;
}

export function PermissionsProvider({ permissions, children }: PermissionsProviderProps) {
  const value = useMemo<PermissionsContextValue>(() => {
    const set = new Set(permissions);
    return {
      permissions: set,
      hasPermission: (perm) => set.has(perm),
      hasAnyPermission: (perms) => perms.some((perm) => set.has(perm)),
      hasAllPermissions: (perms) => perms.every((perm) => set.has(perm)),
    };
  }, [permissions]);

  return <PermissionsContext value={value}>{children}</PermissionsContext>;
}

export function usePermissions(): PermissionsContextValue {
  return use(PermissionsContext);
}

export interface CanProps {
  readonly permission?: string;
  readonly anyOf?: readonly string[];
  readonly allOf?: readonly string[];
  readonly fallback?: ReactNode;
  readonly children: ReactNode;
}

/** Ẩn/hiện thành phần giao diện theo danh sách quyền từ {@code GET /api/v1/me} (tab 9, báo cáo công nghệ § 2.3). */
export function Can({ permission, anyOf, allOf, fallback = null, children }: CanProps) {
  const { hasPermission, hasAnyPermission, hasAllPermissions } = usePermissions();

  const allowed =
    (permission === undefined || hasPermission(permission)) &&
    (anyOf === undefined || anyOf.length === 0 || hasAnyPermission(anyOf)) &&
    (allOf === undefined || allOf.length === 0 || hasAllPermissions(allOf));

  return <>{allowed ? children : fallback}</>;
}
