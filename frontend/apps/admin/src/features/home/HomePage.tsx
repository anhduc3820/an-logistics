import {
  CarOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  InboxOutlined,
  ScheduleOutlined,
  WarningOutlined,
} from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { unwrapResponse } from '@tms/api-client';
import { formatDateTime, getStatusMeta, toVietnamInput, WORK_ITEM_SEVERITY } from '@tms/domain';
import { usePermissions } from '@tms/ui';
import { Card, Col, Row, Space, Spin, Tag, Typography } from 'antd';
import { type ReactNode, useState } from 'react';
import { api } from '../../lib/api';
import { LAYOUT_VI } from '../../layout/vi';
import { DriverContact } from '../dispatch/DriverContact';
import { formatWorkItemTitle } from '../dispatch/workItemText';
import { percentText } from '../reports/KpiCards';
import { fetchKpis } from '../reports/reportsApi';
import { HOME_VI } from './vi';

interface StatProps {
  readonly title: string;
  readonly value: ReactNode;
  readonly to: string;
  readonly loading: boolean;
  readonly failed: boolean;
  readonly icon: ReactNode;
  readonly tone?: 'warning';
}

// Khoá cache riêng (vẫn cùng tiền tố để luồng trực tiếp làm mới): nếu dùng chung khoá với trang chi
// tiết thì trang đó hiện lại số tải lúc đăng nhập, thiếu dữ liệu vừa tạo.

/** Một con số dẫn tới đúng trang xử lý nó. Khối lỗi chỉ báo ở khối đó. */
function Stat({ title, value, to, loading, failed, icon, tone }: StatProps) {
  return (
    <Col xs={12} xl={8}>
      <Link to={to} className="stat-link">
        <Card className={tone ? `stat-card ${tone}` : 'stat-card'}>
          <div className="stat-body">
            <span className="stat-icon" aria-hidden="true">
              {icon}
            </span>
            <div>
              <div className="stat-value">{loading ? <Spin /> : failed ? '—' : value}</div>
              <div className="stat-title">{title}</div>
              {failed && <Typography.Text type="danger">{HOME_VI.loadFailed}</Typography.Text>}
            </div>
          </div>
        </Card>
      </Link>
    </Col>
  );
}

function TripStats() {
  const [date] = useState(() => toVietnamInput(new Date().toISOString()).slice(0, 10));
  const board = useQuery({
    queryKey: ['dispatch-board', 'home', date],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/dispatch-board', { params: { query: { date } } })),
  });
  const trips = board.data?.trips ?? [];
  const state = { to: '/dispatch', loading: board.isLoading, failed: board.isError };
  return (
    <>
      <Stat
        {...state}
        icon={<InboxOutlined />}
        title={HOME_VI.waitingOrders}
        value={board.data?.waitingTotal ?? 0}
      />
      <Stat
        {...state}
        icon={<CarOutlined />}
        title={HOME_VI.runningTrips}
        value={trips.filter((t) => t.status === 'IN_PROGRESS').length}
      />
      <Stat
        {...state}
        icon={<ScheduleOutlined />}
        title={HOME_VI.tripsToday}
        value={trips.length}
      />
    </>
  );
}

function ExpiringStat() {
  const query = useQuery({
    queryKey: ['expiring-documents', 'home'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/fleet/expiring-documents', {})),
  });
  return (
    <Stat
      icon={<WarningOutlined />}
      {...((query.data?.length ?? 0) > 0 ? { tone: 'warning' as const } : {})}
      title={HOME_VI.expiring}
      value={query.data?.length ?? 0}
      to="/expiring-documents"
      loading={query.isLoading}
      failed={query.isError}
    />
  );
}

function KpiStats() {
  const kpis = useQuery({
    queryKey: ['home-kpis'],
    queryFn: () => fetchKpis({ from: '', to: '', groupBy: 'DAY' }),
  });
  const state = { to: '/reports', loading: kpis.isLoading, failed: kpis.isError };
  return (
    <>
      <Stat
        {...state}
        icon={<CheckCircleOutlined />}
        title={HOME_VI.completedTrips}
        value={kpis.data?.completedTrips ?? 0}
      />
      <Stat
        {...state}
        icon={<ClockCircleOutlined />}
        title={HOME_VI.onTime}
        value={percentText(kpis.data?.onTime?.value?.percent)}
      />
    </>
  );
}

const TOP_WORK_ITEMS = 8;

function WorkItemList() {
  const query = useQuery({
    queryKey: ['work-items', 'home'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/work-items', { params: { query: { size: TOP_WORK_ITEMS } } }),
      ),
  });
  // Máy chủ chỉ trả việc chưa đóng khi không lọc trạng thái (Đ-38)
  const items = query.data?.items ?? [];
  const total = query.data?.total ?? items.length;
  return (
    <Card
      title={`${HOME_VI.workItems} (${String(total)})`}
      loading={query.isLoading}
      extra={<Link to="/dispatch">{HOME_VI.openDispatch}</Link>}
    >
      {query.isError ? (
        <Typography.Text type="danger">{HOME_VI.loadFailed}</Typography.Text>
      ) : items.length === 0 ? (
        <Typography.Text type="secondary">{HOME_VI.noWorkItems}</Typography.Text>
      ) : (
        <>
          <ul className="work-list">
            {items.map((item) => {
              const meta = getStatusMeta(WORK_ITEM_SEVERITY, item.severity);
              return (
                <li key={item.id}>
                  <Tag color={meta.color}>{meta.label}</Tag>
                  <div className="work-title">
                    {formatWorkItemTitle(item.title)}
                    <DriverContact item={item} />
                  </div>
                  <Typography.Text type="secondary">
                    {formatDateTime(item.openedAt)}
                  </Typography.Text>
                </li>
              );
            })}
          </ul>
          {total > items.length ? (
            <div
              style={{
                marginTop: 10,
                display: 'flex',
                justifyContent: 'space-between',
                flexWrap: 'wrap',
                gap: 8,
              }}
            >
              <Typography.Text type="secondary">
                {HOME_VI.showingTopWorkItems(items.length, total)}
              </Typography.Text>
              <Link to="/dispatch">{HOME_VI.viewAllWorkItems(total)}</Link>
            </div>
          ) : null}
        </>
      )}
    </Card>
  );
}

/** Trang chủ: mỗi khối chỉ hiện (và chỉ gọi API) khi người dùng có quyền đọc dữ liệu đó. */
export function HomePage() {
  const { permissions } = usePermissions();
  const can = (permission: string) => permissions.has(permission);
  const nothing = !can('trip.read') && !can('fleet.read') && !can('report.read');

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Typography.Title level={4} style={{ margin: 0 }}>
        {LAYOUT_VI.dashboardTitle}
      </Typography.Title>
      {nothing && <Typography.Paragraph>{LAYOUT_VI.dashboardWelcome}</Typography.Paragraph>}
      <Row gutter={[12, 12]}>
        {can('trip.read') && <TripStats />}
        {can('fleet.read') && <ExpiringStat />}
        {can('report.read') && <KpiStats />}
      </Row>
      {can('trip.read') && <WorkItemList />}
    </Space>
  );
}
