import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { Card, Typography } from 'antd';
import { ChangePasswordPage } from './features/auth/ChangePasswordPage';
import { LoginPage } from './features/auth/LoginPage';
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

const routeTree = rootRoute.addChildren([
  loginRoute,
  appLayoutRoute.addChildren([homeRoute, changePasswordRoute]),
]);

export const router = createRouter({ routeTree });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
