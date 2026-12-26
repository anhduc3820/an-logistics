import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { ChangePasswordPage } from './features/auth/ChangePasswordPage';
import { CorrectionsPage } from './features/corrections/CorrectionsPage';
import { LoginPage } from './features/auth/LoginPage';
import { HomePage } from './features/home/HomePage';
import { DispatchBoardPage } from './features/dispatch/DispatchBoardPage';
import { PaperworkPage } from './features/documents/PaperworkPage';
import { DeviceMappingsPage } from './features/fleet/DeviceMappingsPage';
import { DriversPage } from './features/fleet/DriversPage';
import { ExpiringDocumentsPage } from './features/fleet/ExpiringDocumentsPage';
import { VehiclesPage } from './features/fleet/VehiclesPage';
import { CarriersPage } from './features/masterdata/CarriersPage';
import { ContractsPage } from './features/masterdata/ContractsPage';
import { CustomersPage } from './features/masterdata/CustomersPage';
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
import { lazyPage } from './lib/lazyPage';
import { PageLoadError, PageLoading, PageNotFound } from './layout/PageLoadStates';

// Trang kéo theo thư viện lớn (bản đồ, bảng kê, báo cáo) chỉ tải khi mở (ENG-607)
const SettlementPage = lazyPage(
  async () => (await import('./features/settlement/SettlementPage')).SettlementPage,
);
const ReportsPage = lazyPage(
  async () => (await import('./features/reports/ReportsPage')).ReportsPage,
);
const ShiftHoursPage = lazyPage(
  async () => (await import('./features/reports/ShiftHoursPage')).ShiftHoursPage,
);
const FleetMapPage = lazyPage(
  async () => (await import('./features/map/FleetMapPage')).FleetMapPage,
);
const LocationsPage = lazyPage(
  async () => (await import('./features/masterdata/LocationsPage')).LocationsPage,
);

const text = (value: unknown) =>
  typeof value === 'string' && value.length > 0
    ? value
    : typeof value === 'number'
      ? String(value)
      : undefined;

const pageNum = (value: unknown) => Math.max(0, Math.trunc(Number(value ?? 0)) || 0);

export function parseSearch(searchStr: string): Record<string, string> {
  const raw = searchStr.startsWith('?') ? searchStr.slice(1) : searchStr;
  const out: Record<string, string> = {};
  for (const [key, value] of new URLSearchParams(raw)) {
    out[key] = value;
  }
  return out;
}

export function stringifySearch(searchObj: Record<string, unknown>): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(searchObj)) {
    if (value !== undefined && value !== null && value !== '') {
      params.set(
        key,
        typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean'
          ? String(value)
          : JSON.stringify(value),
      );
    }
  }
  const str = params.toString();
  return str ? `?${str}` : '';
}

const rootRoute = createRootRoute({
  component: () => <Outlet />,
});

const loginRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/login',
  validateSearch: (search: Record<string, unknown>) => ({
    reason: text(search['reason']),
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
  component: HomePage,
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
    search: text(search['search']),
    status: text(search['status']),
    page: pageNum(search['page']),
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
    group: text(search['group']),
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
    entityType: text(search['entityType']),
    entityId: text(search['entityId']),
    actorUserId: text(search['actorUserId']),
    action: text(search['action']),
    from: text(search['from']),
    to: text(search['to']),
    page: pageNum(search['page']),
  }),
  component: function AuditLogRouteComponent() {
    const { entityType, entityId, actorUserId, action, from, to, page } = auditLogRoute.useSearch();
    return (
      <AuditLogPage
        entityType={entityType}
        entityId={entityId}
        actorUserId={actorUserId}
        action={action}
        from={from}
        to={to}
        page={page}
      />
    );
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
    search: text(search['search']),
    page: pageNum(search['page']),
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
    customerId: text(search['customerId']),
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
    search: text(search['search']),
    page: pageNum(search['page']),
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
    q: text(search['q']),
    kind: text(search['kind']),
    availability: text(search['availability']),
    page: pageNum(search['page']),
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
    q: text(search['q']),
    status: text(search['status']),
    page: pageNum(search['page']),
  }),
  component: function DriversRouteComponent() {
    const { q, status, page } = driversRoute.useSearch();
    return <DriversPage q={q} status={status} page={page} />;
  },
});

const ordersRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '/orders',
  validateSearch: (search: Record<string, unknown>) => ({
    q: text(search['q']),
    status: text(search['status']),
    customerId: text(search['customerId']),
    page: pageNum(search['page']),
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

// Nằm trong khung ứng dụng để người dùng còn menu (BUG-016)
const notFoundRoute = createRoute({
  getParentRoute: () => appLayoutRoute,
  path: '$',
  component: PageNotFound,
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
    notFoundRoute,
  ]),
]);

export const router = createRouter({
  routeTree,
  parseSearch,
  stringifySearch,
  defaultErrorComponent: PageLoadError,
  defaultPendingComponent: PageLoading,
});

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
