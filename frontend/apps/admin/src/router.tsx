import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { Card, Typography } from 'antd';
import { ChangePasswordPage } from './features/auth/ChangePasswordPage';
import { CorrectionsPage } from './features/corrections/CorrectionsPage';
import { SettlementPage } from './features/settlement/SettlementPage';
import { ReportsPage } from './features/reports/ReportsPage';
import { ShiftHoursPage } from './features/reports/ShiftHoursPage';
import { LoginPage } from './features/auth/LoginPage';
import { DispatchBoardPage } from './features/dispatch/DispatchBoardPage';
import { FleetMapPage } from './features/map/FleetMapPage';
import { PaperworkPage } from './features/documents/PaperworkPage';
import { DeviceMappingsPage } from './features/fleet/DeviceMappingsPage';
import { DriversPage } from './features/fleet/DriversPage';
import { ExpiringDocumentsPage } from './features/fleet/ExpiringDocumentsPage';
import { VehiclesPage } from './features/fleet/VehiclesPage';
import { CarriersPage } from './features/masterdata/CarriersPage';
import { ContractsPage } from './features/masterdata/ContractsPage';
import { CustomersPage } from './features/masterdata/CustomersPage';
import { LocationsPage } from './features/masterdata/LocationsPage';
import { VehicleTypesPage } from './features/masterdata/VehicleTypesPage';
import { OrderDetailPage } from './features/orders/OrderDetailPage';
import { EditOrderPage, NewOrderPage } from './features/orders/OrderFormPage';
import { OrdersPage } from './features/orders/OrdersPage';
import {
  EditRecurringOrderPage,
  NewRecurringOrderPage,
} from './features/recurring-orders/RecurringOrderFormPage';
import { RecurringOrdersPage } from './features/recurring-orders/RecurringOrdersPage';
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

const vehicleTypesRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/vehicle-types',
  component: VehicleTypesPage,
});

const customersRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/customers',
  validateSearch: (search: Record<string, unknown>) => ({
    search: typeof search['search'] === 'string' ? search['search'] : undefined,
    page: typeof search['page'] === 'number' ? search['page'] : Number(search['page'] ?? 0) || 0,
  }),
  component: function CustomersRouteComponent() {
    const { search, page } = customersRoute.useSearch();
    return <CustomersPage search={search} page={page} />;
  },
});

const contractsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/contracts',
  validateSearch: (search: Record<string, unknown>) => ({
    customerId: typeof search['customerId'] === 'string' ? search['customerId'] : undefined,
  }),
  component: function ContractsRouteComponent() {
    const { customerId } = contractsRoute.useSearch();
    return <ContractsPage customerId={customerId} />;
  },
});

const locationsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/locations',
  validateSearch: (search: Record<string, unknown>) => ({
    search: typeof search['search'] === 'string' ? search['search'] : undefined,
    page: typeof search['page'] === 'number' ? search['page'] : Number(search['page'] ?? 0) || 0,
  }),
  component: function LocationsRouteComponent() {
    const { search, page } = locationsRoute.useSearch();
    return <LocationsPage search={search} page={page} />;
  },
});

const carriersRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/carriers',
  component: CarriersPage,
});

const vehiclesRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/vehicles',
  validateSearch: (search: Record<string, unknown>) => ({
    q: typeof search['q'] === 'string' ? search['q'] : undefined,
    kind: typeof search['kind'] === 'string' ? search['kind'] : undefined,
    availability: typeof search['availability'] === 'string' ? search['availability'] : undefined,
    page: typeof search['page'] === 'number' ? search['page'] : Number(search['page'] ?? 0) || 0,
  }),
  component: function VehiclesRouteComponent() {
    const { q, kind, availability, page } = vehiclesRoute.useSearch();
    return <VehiclesPage q={q} kind={kind} availability={availability} page={page} />;
  },
});

const driversRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/drivers',
  validateSearch: (search: Record<string, unknown>) => ({
    status: typeof search['status'] === 'string' ? search['status'] : undefined,
    page: typeof search['page'] === 'number' ? search['page'] : Number(search['page'] ?? 0) || 0,
  }),
  component: function DriversRouteComponent() {
    const { status, page } = driversRoute.useSearch();
    return <DriversPage status={status} page={page} />;
  },
});

const text = (value: unknown) => (typeof value === 'string' ? value : undefined);

const ordersRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/orders',
  validateSearch: (search: Record<string, unknown>) => ({
    q: text(search['q']),
    status: text(search['status']),
    customerId: text(search['customerId']),
    page: Number(search['page'] ?? 0) || 0,
  }),
  component: function OrdersRouteComponent() {
    const { q, status, customerId, page } = ordersRoute.useSearch();
    return <OrdersPage q={q} status={status} customerId={customerId} page={page} />;
  },
});

const newOrderRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/orders/new',
  validateSearch: (search: Record<string, unknown>) => ({ from: text(search['from']) }),
  component: function NewOrderRouteComponent() {
    const { from } = newOrderRoute.useSearch();
    return <NewOrderPage from={from} />;
  },
});

const orderDetailRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/orders/$orderId',
  component: function OrderDetailRouteComponent() {
    const { orderId } = orderDetailRoute.useParams();
    return <OrderDetailPage key={orderId} orderId={orderId} />;
  },
});

const editOrderRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/orders/$orderId/edit',
  component: function EditOrderRouteComponent() {
    const { orderId } = editOrderRoute.useParams();
    return <EditOrderPage key={orderId} orderId={orderId} />;
  },
});

const recurringOrdersRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/recurring-orders',
  component: RecurringOrdersPage,
});

const newRecurringOrderRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/recurring-orders/new',
  validateSearch: (search: Record<string, unknown>) => ({ fromOrder: text(search['fromOrder']) }),
  component: function NewRecurringOrderRouteComponent() {
    const { fromOrder } = newRecurringOrderRoute.useSearch();
    return <NewRecurringOrderPage fromOrder={fromOrder} />;
  },
});

const editRecurringOrderRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/recurring-orders/$id',
  component: function EditRecurringOrderRouteComponent() {
    const { id } = editRecurringOrderRoute.useParams();
    return <EditRecurringOrderPage key={id} id={id} />;
  },
});

const dispatchRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/dispatch',
  component: DispatchBoardPage,
});

const fleetMapRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/fleet-map',
  component: FleetMapPage,
});

const expiringDocumentsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/expiring-documents',
  component: ExpiringDocumentsPage,
});

const paperworkRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/paperwork',
  component: PaperworkPage,
});

const deviceMappingsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/device-mappings',
  component: DeviceMappingsPage,
});

const settlementRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/settlement',
  component: SettlementPage,
});

const reportsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/reports',
  component: ReportsPage,
});

const shiftHoursRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/reports/shift-hours',
  component: ShiftHoursPage,
});

const correctionsRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/corrections',
  component: CorrectionsPage,
});

const routeTree = rootRoute.addChildren([
  loginRoute,
  appLayoutRoute.addChildren([
    homeRoute,
    dispatchRoute,
    fleetMapRoute,
    expiringDocumentsRoute,
    ordersRoute,
    newOrderRoute,
    orderDetailRoute,
    editOrderRoute,
    recurringOrdersRoute,
    newRecurringOrderRoute,
    editRecurringOrderRoute,
    changePasswordRoute,
    usersRoute,
    rolesRoute,
    settingsRoute,
    reasonCodesRoute,
    auditLogRoute,
    vehicleTypesRoute,
    customersRoute,
    contractsRoute,
    locationsRoute,
    carriersRoute,
    vehiclesRoute,
    driversRoute,
    paperworkRoute,
    settlementRoute,
    correctionsRoute,
    reportsRoute,
    shiftHoursRoute,
    deviceMappingsRoute,
  ]),
]);

export const router = createRouter({ routeTree });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
