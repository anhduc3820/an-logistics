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
  MenuOutlined,
  SafetyOutlined,
  ScheduleOutlined,
  SettingOutlined,
  ShoppingOutlined,
  SyncOutlined,
  TagsOutlined,
  TeamOutlined,
  UserOutlined,
  WarningOutlined,
} from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Outlet, useNavigate, useRouterState } from '@tanstack/react-router';
import { PermissionsProvider } from '@tms/ui';
import { Button, Layout, Menu, Result, Space, Spin, Typography, type MenuProps } from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { useMe } from '../features/auth/useMe';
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

/** Trang (kể cả trang con) người dùng được mở, theo cùng quyền với mục menu; máy chủ vẫn là nơi chặn thật. */
export function canOpenPath(pathname: string, perms: ReadonlySet<string>): boolean {
  const item = [...OPERATION_ITEMS, ...MASTERDATA_ITEMS, ...FLEET_ITEMS, ...PLATFORM_ITEMS]
    .filter((d) => pathname === d.key || pathname.startsWith(`${d.key}/`))
    .sort((a, b) => b.key.length - a.key.length)[0];
  return item === undefined || isVisible(item, perms);
}

export function AppLayout() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const pathname = useRouterState({ select: (s) => s.location.pathname });
  const { data: me, isLoading } = useMe();
  // Màn hẹp: menu mở đè lên chỗ của nội dung, nên đóng lại sau khi chọn mục
  const [narrow, setNarrow] = useState(false);
  const [menuClosed, setMenuClosed] = useState(false);

  const logoutMutation = useMutation({
    mutationFn: async () => {
      await api.POST('/api/v1/auth/logout');
    },
    onSettled: () => {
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
  useLiveStream(permissions.includes('map.view') || permissions.includes('trip.read'));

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
          width={240}
          theme="light"
          breakpoint="lg"
          collapsible
          trigger={null}
          collapsed={menuClosed}
          onBreakpoint={(broken) => {
            setNarrow(broken);
            setMenuClosed(broken);
          }}
          collapsedWidth={0}
          style={{ borderRight: '1px solid #f0f0f0' }}
        >
          <div
            style={{
              padding: '16px 20px',
              fontWeight: 700,
              fontSize: 16,
              borderBottom: '1px solid #f0f0f0',
            }}
          >
            {LAYOUT_VI.brand}
          </div>
          <Menu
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
          <Header
            className="app-header"
            style={{
              background: '#fff',
              padding: '0 24px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'flex-end',
              borderBottom: '1px solid #f0f0f0',
            }}
          >
            {narrow && (
              <Button
                type="text"
                style={{ marginRight: 'auto' }}
                aria-label={LAYOUT_VI.toggleMenu}
                icon={<MenuOutlined />}
                onClick={() => {
                  setMenuClosed((closed) => !closed);
                }}
              />
            )}
            <Space>
              <Typography.Text strong>{me.fullName ?? me.phone}</Typography.Text>
              <Button
                type="text"
                className="app-header-action"
                aria-label={LAYOUT_VI.changePassword}
                icon={<KeyOutlined />}
                onClick={() => {
                  void navigate({ to: '/change-password' });
                }}
              >
                {LAYOUT_VI.changePassword}
              </Button>
              <Button
                type="text"
                className="app-header-action"
                aria-label={LAYOUT_VI.logout}
                icon={<LogoutOutlined />}
                loading={logoutMutation.isPending}
                onClick={() => {
                  logoutMutation.mutate();
                }}
              >
                {LAYOUT_VI.logout}
              </Button>
            </Space>
          </Header>
          <Content className="app-content" style={{ padding: 24, background: '#f5f7fa' }}>
            {canOpenPath(pathname, new Set(permissions)) ? (
              <Outlet />
            ) : (
              <Result status="403" title={LAYOUT_VI.forbidden} />
            )}
          </Content>
        </Layout>
      </Layout>
    </PermissionsProvider>
  );
}
