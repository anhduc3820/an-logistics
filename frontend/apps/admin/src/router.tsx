import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { Card, Typography } from 'antd';
import { ChangePasswordPage } from './features/auth/ChangePasswordPage';
import { LoginPage } from './features/auth/LoginPage';
import { AuditLogPage } from './features/platform/AuditLogPage';
import { ReasonCodesPage } from './features/platform/ReasonCodesPage';
import { RolesPage } from './features/platform/RolesPage';
import { SettingsPage } from './features/platform/SettingsPage';
import { UsersPage } from './features/platform/UsersPage';
import { AppLayout } from './layout/AppLayout';
import { LAYOUT_VI } from './layout/vi';

const rootRoute = createRootRoute({
  component: () => <Outlet />,
});

const loginRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/login',
  validateSearch: (search: Record<string, unknown>) => ({
    reason: typeof search['reason'] === 'string' ? search['reason'] : undefined,
  }),
  component: function LoginRouteComponent() {
    const { reason } = loginRoute.useSearch();
    return <LoginPage reason={reason} />;
  },
});

const appLayoutRoute = createRoute({
  getParentRoute: () => rootRoute,
  id: 'app-layout',
  component: AppLayout,
});

const homeRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/',
  component: function HomePage() {
    return (
      <Card>
        <Typography.Title level={4}>{LAYOUT_VI.dashboardTitle}</Typography.Title>
        <Typography.Paragraph>{LAYOUT_VI.dashboardWelcome}</Typography.Paragraph>
      </Card>
    );
  },
});

const changePasswordRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/change-password',
  component: ChangePasswordPage,
});

const usersRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/users',
  validateSearch: (search: Record<string, unknown>) => ({
    search: typeof search['search'] === 'string' ? search['search'] : undefined,
    status: typeof search['status'] === 'string' ? search['status'] : undefined,
    page: typeof search['page'] === 'number' ? search['page'] : Number(search['page'] ?? 0) || 0,
  }),
  component: function UsersRouteComponent() {
    const { search, status, page } = usersRoute.useSearch();
    return <UsersPage search={search} status={status} page={page} />;
  },
});

const rolesRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/roles',
  component: RolesPage,
});

const settingsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/settings',
  component: SettingsPage,
});

const reasonCodesRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/reason-codes',
  validateSearch: (search: Record<string, unknown>) => ({
    group: typeof search['group'] === 'string' ? search['group'] : undefined,
  }),
  component: function ReasonCodesRouteComponent() {
    const { group } = reasonCodesRoute.useSearch();
    return <ReasonCodesPage group={group} />;
  },
});

const auditLogRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/audit-log',
  validateSearch: (search: Record<string, unknown>) => ({
    entityType: typeof search['entityType'] === 'string' ? search['entityType'] : undefined,
    entityId: typeof search['entityId'] === 'string' ? search['entityId'] : undefined,
    page: typeof search['page'] === 'number' ? search['page'] : Number(search['page'] ?? 0) || 0,
  }),
  component: function AuditLogRouteComponent() {
    const { entityType, entityId, page } = auditLogRoute.useSearch();
    return <AuditLogPage entityType={entityType} entityId={entityId} page={page} />;
  },
});

const routeTree = rootRoute.addChildren([
  loginRoute,
  appLayoutRoute.addChildren([
    homeRoute,
    changePasswordRoute,
    usersRoute,
    rolesRoute,
    settingsRoute,
    reasonCodesRoute,
    auditLogRoute,
  ]),
]);

export const router = createRouter({ routeTree });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
