import {
  AccountBookOutlined,
  AuditOutlined,
  BarChartOutlined,
  ClockCircleOutlined,
  CarOutlined,
  ContactsOutlined,
  EditOutlined,
  EnvironmentOutlined,
  FileTextOutlined,
  HomeOutlined,
  IdcardOutlined,
  KeyOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuOutlined,
  MenuUnfoldOutlined,
  SafetyOutlined,
  ScheduleOutlined,
  SettingOutlined,
  ShoppingOutlined,
  SyncOutlined,
  TagsOutlined,
  TeamOutlined,
  TruckOutlined,
  UserOutlined,
  WarningOutlined,
} from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Outlet, useNavigate, useRouterState } from '@tanstack/react-router';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { PermissionsProvider } from '@tms/ui';
import { App as AntdApp, Button, Dropdown, Layout, Menu, Result, Spin, type MenuProps } from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { useMe } from '../features/auth/useMe';
import { loadFailed } from '../lib/LoadErrorAlert';
import { useLiveStream } from '../lib/liveStream';
import { api } from '../lib/api';
import { LAYOUT_VI } from './vi';

const { Header, Sider, Content } = Layout;

interface NavItemDef {
  readonly key: string;
  readonly label: string;
  readonly icon: React.ReactNode;
  readonly permission?: string;
  readonly anyOf?: readonly string[];
}

const PLATFORM_ITEMS: readonly NavItemDef[] = [
  { key: '/users', label: LAYOUT_VI.nav.users, icon: <UserOutlined />, permission: 'user.manage' },
  {
    key: '/roles',
    label: LAYOUT_VI.nav.roles,
    icon: <SafetyOutlined />,
    permission: 'user.manage',
  },
  { key: '/settings', label: LAYOUT_VI.nav.settings, icon: <SettingOutlined /> },
  { key: '/reason-codes', label: LAYOUT_VI.nav.reasonCodes, icon: <TagsOutlined /> },
  {
    key: '/audit-log',
    label: LAYOUT_VI.nav.auditLog,
    icon: <AuditOutlined />,
    anyOf: ['audit.read', 'audit.read.settlement'],
  },
];

const OPERATION_ITEMS: readonly NavItemDef[] = [
  {
    key: '/orders',
    label: LAYOUT_VI.nav.orders,
    icon: <ShoppingOutlined />,
    permission: 'order.read',
  },
  {
    key: '/recurring-orders',
    label: LAYOUT_VI.nav.recurringOrders,
    icon: <SyncOutlined />,
    permission: 'order.read',
  },
  {
    key: '/dispatch',
    label: LAYOUT_VI.nav.dispatch,
    icon: <ScheduleOutlined />,
    permission: 'trip.read',
  },
  {
    key: '/fleet-map',
    label: LAYOUT_VI.nav.fleetMap,
    icon: <EnvironmentOutlined />,
    permission: 'map.view',
  },
  {
    key: '/paperwork',
    label: LAYOUT_VI.nav.paperwork,
    icon: <FileTextOutlined />,
    permission: 'paperwork.read',
  },
  {
    key: '/settlement',
    label: LAYOUT_VI.nav.settlement,
    icon: <AccountBookOutlined />,
    permission: 'statement.read',
  },
  {
    key: '/reports',
    label: LAYOUT_VI.nav.reports,
    icon: <BarChartOutlined />,
    permission: 'report.read',
  },
  {
    key: '/reports/shift-hours',
    label: LAYOUT_VI.nav.shiftHours,
    icon: <ClockCircleOutlined />,
    permission: 'report.read',
  },
  {
    key: '/corrections',
    label: LAYOUT_VI.nav.corrections,
    icon: <EditOutlined />,
    anyOf: ['trip.edit_completed', 'edit.approve'],
  },
];

const MASTERDATA_ITEMS: readonly NavItemDef[] = [
  {
    key: '/vehicle-types',
    label: LAYOUT_VI.nav.vehicleTypes,
    icon: <CarOutlined />,
    permission: 'masterdata.read',
  },
  {
    key: '/customers',
    label: LAYOUT_VI.nav.customers,
    icon: <ContactsOutlined />,
    permission: 'masterdata.read',
  },
  {
    key: '/contracts',
    label: LAYOUT_VI.nav.contracts,
    icon: <FileTextOutlined />,
    permission: 'masterdata.read',
  },
  {
    key: '/locations',
    label: LAYOUT_VI.nav.locations,
    icon: <EnvironmentOutlined />,
    permission: 'masterdata.read',
  },
  {
    key: '/carriers',
    label: LAYOUT_VI.nav.carriers,
    icon: <TeamOutlined />,
    permission: 'masterdata.read',
  },
];

const FLEET_ITEMS: readonly NavItemDef[] = [
  {
    key: '/vehicles',
    label: LAYOUT_VI.nav.vehicles,
    icon: <CarOutlined />,
    permission: 'fleet.read',
  },
  {
    key: '/drivers',
    label: LAYOUT_VI.nav.drivers,
    icon: <IdcardOutlined />,
    permission: 'fleet.read',
  },
  {
    key: '/device-mappings',
    label: LAYOUT_VI.nav.deviceMappings,
    icon: <EnvironmentOutlined />,
    permission: 'fleet.write',
  },
  {
    key: '/expiring-documents',
    label: LAYOUT_VI.nav.expiringDocuments,
    icon: <WarningOutlined />,
    permission: 'fleet.read',
  },
];

function isVisible(item: NavItemDef, perms: ReadonlySet<string>): boolean {
  if (item.permission && !perms.has(item.permission)) {
    return false;
  }
  if (item.anyOf && item.anyOf.length > 0 && !item.anyOf.some((p) => perms.has(p))) {
    return false;
  }
  return true;
}

/** Trang chỉ để nhập hoặc sửa: người chỉ xem mở vào sẽ điền xong mới bị máy chủ từ chối (BUG-006). */
const WRITE_PATHS: readonly { readonly path: RegExp; readonly permission: string }[] = [
  { path: /^\/(recurring-)?orders\/new\/?$/, permission: 'order.write' },
  { path: /^\/orders\/[^/]+\/edit\/?$/, permission: 'order.write' },
];

/** Trang (kể cả trang con) người dùng được mở, theo cùng quyền với mục menu; máy chủ vẫn là nơi chặn thật. */
export function canOpenPath(pathname: string, perms: ReadonlySet<string>): boolean {
  if (WRITE_PATHS.some((w) => w.path.test(pathname) && !perms.has(w.permission))) {
    return false;
  }
  const item = [...OPERATION_ITEMS, ...MASTERDATA_ITEMS, ...FLEET_ITEMS, ...PLATFORM_ITEMS]
    .filter((d) => pathname === d.key || pathname.startsWith(`${d.key}/`))
    .sort((a, b) => b.key.length - a.key.length)[0];
  return item === undefined || isVisible(item, perms);
}

export function AppLayout() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const pathname = useRouterState({ select: (s) => s.location.pathname });
  // `location` đổi trước, `Outlet` vẫn vẽ trang cũ: kiểm quyền phải theo trang đang được vẽ, nếu không
  // rời trang bị cấm sẽ mount trang đó trong chốc lát và gọi API của nó (BUG-RBAC-01)
  const renderedPath = useRouterState({ select: (s) => s.matches.at(-1)?.pathname }) ?? pathname;
  const session = useMe();
  const { data: me, isLoading } = session;
  // Màn hẹp: menu mở đè lên chỗ của nội dung, nên đóng lại sau khi chọn mục
  const [narrow, setNarrow] = useState(false);
  const [menuClosed, setMenuClosed] = useState(false);

  const { message } = AntdApp.useApp();
  const logoutMutation = useMutation({
    mutationFn: async () => {
      try {
        unwrapResponse(await api.POST('/api/v1/auth/logout'));
      } catch (error) {
        // phiên đã hết sẵn thì coi như xong
        if (!(error instanceof ApiError && error.status === 401)) {
          throw error;
        }
      }
    },
    // Phiên ở máy chủ còn sống: về trang đăng nhập lúc này là để người sau vào tiếp được bằng tài khoản này
    onError: () => {
      void message.error(LAYOUT_VI.logoutFailed);
    },
    onSuccess: () => {
      qc.setQueryData(['me'], null);
      qc.clear();
      void navigate({ to: '/login', search: { reason: undefined } });
    },
  });

  useEffect(() => {
    if (!isLoading && me === null) {
      void navigate({ to: '/login', search: { reason: undefined } });
    } else if (!isLoading && me?.mustChangePassword && pathname !== '/change-password') {
      void navigate({ to: '/change-password' });
    }
  }, [isLoading, me, pathname, navigate]);

  const permissions = useMemo(() => me?.permissions ?? [], [me?.permissions]);
  // một kết nối SSE cho cả ứng dụng (ADR-12); người không có quyền xem thì không mở, tránh nối lại liên tục
  // Còn phải đổi mật khẩu thì máy chủ trả 403 và trình duyệt không tự nối lại (EP-008-V06)
  useLiveStream(
    me?.mustChangePassword === false &&
      (permissions.includes('map.view') || permissions.includes('trip.read')),
  );

  const menuItems = useMemo<NonNullable<MenuProps['items']>>(() => {
    const permSet = new Set(permissions);
    const items: NonNullable<MenuProps['items']> = [
      { key: '/', label: LAYOUT_VI.nav.home, icon: <HomeOutlined /> },
    ];
    const addGroup = (key: string, label: string, defs: readonly NavItemDef[]) => {
      const visible = defs.filter((d) => isVisible(d, permSet));
      if (visible.length > 0) {
        items.push({
          type: 'group',
          key,
          label,
          children: visible.map((v) => ({ key: v.key, label: v.label, icon: v.icon })),
        });
      }
    };
    addGroup('g-operations', LAYOUT_VI.groups.operations, OPERATION_ITEMS);
    addGroup('g-masterdata', LAYOUT_VI.groups.masterdata, MASTERDATA_ITEMS);
    addGroup('g-fleet', LAYOUT_VI.groups.fleet, FLEET_ITEMS);
    addGroup('g-platform', LAYOUT_VI.groups.platform, PLATFORM_ITEMS);
    return items;
  }, [permissions]);

  // Chưa biết ai đang đăng nhập mà máy chủ không trả lời: báo lỗi thay vì quay mãi (BUG-013)
  if (me === undefined && loadFailed(session)) {
    return (
      <Result
        status="warning"
        title={LAYOUT_VI.sessionError.title}
        subTitle={LAYOUT_VI.sessionError.hint}
        extra={
          <Button
            type="primary"
            loading={session.isFetching}
            onClick={() => {
              void session.refetch();
            }}
          >
            {LAYOUT_VI.sessionError.retry}
          </Button>
        }
      />
    );
  }

  if (isLoading || !me) {
    return (
      <div
        style={{
          minHeight: '100vh',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <Spin size="large" description={LAYOUT_VI.loadingSession} />
      </div>
    );
  }

  return (
    <PermissionsProvider permissions={permissions}>
      <Layout style={{ minHeight: '100vh' }}>
        <Sider
          width={232}
          theme="light"
          breakpoint="lg"
          collapsible
          trigger={null}
          collapsed={menuClosed}
          onBreakpoint={(broken) => {
            setNarrow(broken);
            setMenuClosed(broken);
          }}
          collapsedWidth={narrow ? 0 : 64}
          className="app-sider"
        >
          <div className="app-brand">
            <span className="app-brand-mark" aria-hidden="true">
              <TruckOutlined />
            </span>
            {menuClosed && !narrow ? null : <span>{LAYOUT_VI.brand}</span>}
          </div>
          <Menu
            theme="light"
            mode="inline"
            selectedKeys={[
              pathname.startsWith('/orders')
                ? '/orders'
                : pathname.startsWith('/recurring-orders')
                  ? '/recurring-orders'
                  : pathname,
            ]}
            items={menuItems}
            onClick={({ key }) => {
              void navigate({ to: key });
              if (narrow) setMenuClosed(true);
            }}
          />
        </Sider>
        {/* minWidth 0 để bảng rộng cuộn trong khung thay vì kéo giãn cả cột nội dung */}
        <Layout style={{ minWidth: 0 }}>
          <Header className="app-header">
            <Button
              type="text"
              aria-label={LAYOUT_VI.toggleMenu}
              icon={
                narrow ? (
                  <MenuOutlined />
                ) : menuClosed ? (
                  <MenuUnfoldOutlined />
                ) : (
                  <MenuFoldOutlined />
                )
              }
              onClick={() => {
                setMenuClosed((closed) => !closed);
              }}
            />
            <Dropdown
              trigger={['click']}
              menu={{
                items: [
                  { key: 'password', label: LAYOUT_VI.changePassword, icon: <KeyOutlined /> },
                  { key: 'logout', label: LAYOUT_VI.logout, icon: <LogoutOutlined /> },
                ],
                onClick: ({ key }) => {
                  if (key === 'logout') logoutMutation.mutate();
                  else void navigate({ to: '/change-password' });
                },
              }}
            >
              <Button type="text" icon={<UserOutlined />} loading={logoutMutation.isPending}>
                {me.fullName ?? me.phone}
              </Button>
            </Dropdown>
          </Header>
          <Content className="app-content">
            {canOpenPath(renderedPath, new Set(permissions)) ? (
              <Outlet />
            ) : (
              <Result
                status="403"
                title={LAYOUT_VI.forbidden}
                subTitle={LAYOUT_VI.forbiddenHint}
                extra={
                  <Button
                    type="primary"
                    onClick={() => {
                      void navigate({ to: '/' });
                    }}
                  >
                    {LAYOUT_VI.backHome}
                  </Button>
                }
              />
            )}
          </Content>
        </Layout>
      </Layout>
    </PermissionsProvider>
  );
}
