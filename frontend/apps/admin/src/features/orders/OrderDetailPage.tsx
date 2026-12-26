import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { type components, unwrapResponse } from '@tms/api-client';
import {
  formatDateTime,
  formatNumber,
  formatVolumeM3,
  formatWeightKg,
  getStatusMeta,
  ORDER_POINT_STATUS,
  ORDER_STATUS,
  TRIP_STATUS,
} from '@tms/domain';
import { Can, usePermissions } from '@tms/ui';
import { App as AntdApp, Button, Card, Descriptions, Space, Spin, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert, loadFailed } from '../../lib/LoadErrorAlert';
import { WaybillButton } from '../dispatch/WaybillButton';
import { CopyTrackingLinkButton } from './CopyTrackingLinkButton';
import { OrderNotificationsCard } from './OrderNotificationsCard';
import { CancelDialog, RescheduleDialog, ReturnDialog, SplitDialog } from './OrderDialogs';
import { latestAttempts, reschedulablePoints, type OrderItem, type OrderPoint } from './orderForm';
import { useCustomerOptions } from './useOrderCatalogs';
import { ORDERS_VI } from './vi';

type Dialog = 'cancel' | 'reschedule' | 'split' | 'return' | null;

const FINISHED = ['DONE', 'DONE_WITH_ISSUES', 'FAILED', 'CANCELLED'];

function statusTag(map: Parameters<typeof getStatusMeta>[0], status: string | undefined) {
  const meta = getStatusMeta(map, status);
  return <Tag color={meta.color}>{meta.label}</Tag>;
}

function orderLink(id: string, text: string) {
  return (
    <Link to="/orders/$orderId" params={{ orderId: id }}>
      {text}
    </Link>
  );
}

export function OrderDetailPage({ orderId }: { readonly orderId: string }) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const { hasPermission } = usePermissions();
  const canReadTrip = hasPermission('trip.read');
  const [dialog, setDialog] = useState<Dialog>(null);
  const customers = useCustomerOptions();
  const query = useQuery({
    queryKey: ['order', orderId],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/orders/{id}', { params: { path: { id: orderId } } })),
  });

  const pointTripIds = [
    ...new Set(
      (query.data?.points ?? []).map((p) => p.tripId).filter((id): id is string => Boolean(id)),
    ),
  ];
  const tripQueries = useQueries({
    queries: pointTripIds.map((tid) => ({
      queryKey: ['trip', tid],
      enabled: canReadTrip,
      staleTime: 30_000,
      queryFn: async () =>
        unwrapResponse(await api.GET('/api/v1/trips/{id}', { params: { path: { id: tid } } })),
    })),
  });
  const linkedTrips = tripQueries
    .map((q) => q.data)
    .filter((t): t is components['schemas']['TripDetailView'] => Boolean(t));
  const tripCodeMap = new Map(linkedTrips.map((t) => [t.id ?? '', t.code ?? '']));

  if (!query.data && loadFailed(query)) {
    return <LoadErrorAlert queries={[query]} />;
  }
  const detail = query.data;
  const order = detail?.order;
  if (!detail || !order) {
    return <Spin />;
  }

  const children = detail.children ?? [];
  const status = order.status ?? 'UNASSIGNED';
  const open = !FINISHED.includes(status);
  const points = detail.points ?? [];
  // Khớp OrderReturnService ở máy chủ (BR-06); lượt đã hẹn giao lại không còn hàng để trả
  const latest = latestAttempts(points);
  const deliveries = latest.filter((p) => p.type === 'DELIVERY');
  const pickedUp = latest.some(
    (p) => p.type === 'PICKUP' && (p.status === 'DONE' || p.status === 'DONE_WITH_ISSUES'),
  );
  const canReturn =
    status === 'CANCELLED'
      ? Boolean(order.lateCancel) && pickedUp && deliveries.some((p) => p.status !== 'DONE')
      : deliveries.some((p) => p.status === 'FAILED' || p.status === 'DONE_WITH_ISSUES');
  const actions: readonly { key: Exclude<Dialog, null>; label: string; visible: boolean }[] = [
    {
      key: 'split',
      label: ORDERS_VI.split,
      visible: status === 'UNASSIGNED' && !order.parentOrderId,
    },
    {
      key: 'reschedule',
      label: ORDERS_VI.reschedule,
      visible:
        status !== 'CANCELLED' &&
        status !== 'DONE' &&
        children.length === 0 &&
        reschedulablePoints(points).length > 0,
    },
    { key: 'cancel', label: ORDERS_VI.cancelOrder, visible: open },
    { key: 'return', label: ORDERS_VI.returnOrder, visible: canReturn },
  ];

  const finish = (newOrderId?: string) => {
    setDialog(null);
    void message.success(newOrderId ? ORDERS_VI.openReturn : ORDERS_VI.done);
    void qc.invalidateQueries({ queryKey: ['orders'] });
    void qc.invalidateQueries({ queryKey: ['order', orderId] });
    if (newOrderId) {
      void navigate({ to: '/orders/$orderId', params: { orderId: newOrderId } });
    }
  };
  const dialogProps = {
    detail,
    onClose: () => {
      setDialog(null);
    },
    onDone: finish,
    onReload: () => {
      setDialog(null);
      void qc.invalidateQueries({ queryKey: ['order', orderId] });
    },
  };

  return (
    <Card
      title={
        <Space>
          {order.code}
          {statusTag(ORDER_STATUS, status)}
          {order.lateCancel ? <Tag color="warning">{ORDERS_VI.lateCancel}</Tag> : null}
          {order.recurringOrderId ? (
            <Link to="/recurring-orders/$id" params={{ id: order.recurringOrderId }}>
              <Tag>{ORDERS_VI.recurringBadge}</Tag>
            </Link>
          ) : null}
        </Space>
      }
      extra={
        <Space wrap>
          <CopyTrackingLinkButton orderId={orderId} orderCode={order.code ?? ''} />
          <Can permission="audit.read">
            <Button
              onClick={() => {
                void navigate({
                  to: '/audit-log',
                  search: {
                    entityType: 'Order',
                    entityId: orderId,
                    actorUserId: undefined,
                    action: undefined,
                    from: undefined,
                    to: undefined,
                    page: 0,
                  },
                });
              }}
            >
              {ORDERS_VI.viewAuditLog}
            </Button>
          </Can>
          <Can permission="order.write">
            <Space>
              <Button
                onClick={() => {
                  void navigate({ to: '/orders/new', search: { from: orderId } });
                }}
              >
                {ORDERS_VI.createSimilar}
              </Button>
              <Button
                onClick={() => {
                  void navigate({ to: '/recurring-orders/new', search: { fromOrder: orderId } });
                }}
              >
                {ORDERS_VI.saveAsRecurring}
              </Button>
              {open && children.length === 0 ? (
                <Button
                  onClick={() => {
                    void navigate({ to: '/orders/$orderId/edit', params: { orderId } });
                  }}
                >
                  {ORDERS_VI.edit}
                </Button>
              ) : null}
              {actions
                .filter((a) => a.visible)
                .map((a) => (
                  <Button
                    key={a.key}
                    danger={a.key === 'cancel'}
                    onClick={() => {
                      setDialog(a.key);
                    }}
                  >
                    {a.label}
                  </Button>
                ))}
            </Space>
          </Can>
        </Space>
      }
    >
      <Descriptions
        size="small"
        column={3}
        style={{ marginBottom: 16 }}
        items={[
          {
            key: 'customer',
            label: ORDERS_VI.customer,
            children: customers.find((c) => c.value === order.customerId)?.label ?? '—',
          },
          { key: 'ref', label: ORDERS_VI.customerRef, children: order.customerRef ?? '—' },
          {
            key: 'type',
            label: ORDERS_VI.type,
            children: order.type ? ORDERS_VI.types[order.type] : '—',
          },
          { key: 'weight', label: ORDERS_VI.weight, children: formatWeightKg(order.totalWeightKg) },
          { key: 'volume', label: ORDERS_VI.volume, children: formatVolumeM3(order.totalVolumeM3) },
          {
            key: 'packages',
            label: ORDERS_VI.packages,
            children: formatNumber(order.totalPackages),
          },
          { key: 'created', label: ORDERS_VI.createdAt, children: formatDateTime(order.createdAt) },
          { key: 'cargo', label: ORDERS_VI.cargo, children: detail.cargoDescription ?? '—' },
          { key: 'notes', label: ORDERS_VI.notes, children: detail.notes ?? '—' },
          ...(order.parentOrderId
            ? [
                {
                  key: 'parent',
                  label: ORDERS_VI.parentOrder,
                  children: orderLink(order.parentOrderId, ORDERS_VI.viewOrder),
                },
              ]
            : []),
          ...(order.returnOfOrderId
            ? [
                {
                  key: 'returnOf',
                  label: ORDERS_VI.returnOf,
                  children: orderLink(order.returnOfOrderId, ORDERS_VI.viewOrder),
                },
              ]
            : []),
        ]}
      />

      <Table<OrderPoint>
        title={() => ORDERS_VI.points}
        rowKey={(r) => r.id ?? ''}
        dataSource={points}
        pagination={false}
        size="small"
        columns={[
          { title: '#', dataIndex: 'seq' },
          {
            title: ORDERS_VI.pointType,
            render: (_, p) => (p.type ? ORDERS_VI.pointTypes[p.type] : '—'),
          },
          { title: ORDERS_VI.attempt, dataIndex: 'attemptNo' },
          { title: ORDERS_VI.address, render: (_, p) => p.addressText ?? '—' },
          { title: ORDERS_VI.windowFrom, render: (_, p) => formatDateTime(p.windowFrom) },
          { title: ORDERS_VI.windowTo, render: (_, p) => formatDateTime(p.windowTo) },
          {
            title: ORDERS_VI.tripCode,
            render: (_, p) =>
              p.tripId ? (tripCodeMap.get(p.tripId) ?? p.tripId.slice(0, 8)) : '—',
          },
          { title: ORDERS_VI.status, render: (_, p) => statusTag(ORDER_POINT_STATUS, p.status) },
        ]}
      />

      {linkedTrips.length > 0 ? (
        <Table<components['schemas']['TripDetailView']>
          title={() => (
            <Space style={{ width: '100%', justifyContent: 'space-between' }}>
              <span>{ORDERS_VI.linkedTrips}</span>
              <Link to="/dispatch">{ORDERS_VI.openDispatch}</Link>
            </Space>
          )}
          style={{ marginTop: 16 }}
          rowKey={(t) => t.id ?? ''}
          dataSource={linkedTrips}
          pagination={false}
          size="small"
          columns={[
            { title: ORDERS_VI.tripCode, dataIndex: 'code' },
            {
              title: ORDERS_VI.status,
              render: (_, t) => statusTag(TRIP_STATUS, t.status),
            },
            {
              title: ORDERS_VI.plannedStart,
              render: (_, t) => formatDateTime(t.plannedStartAt),
            },
            {
              title: ORDERS_VI.plannedEnd,
              render: (_, t) => formatDateTime(t.plannedEndAt),
            },
            {
              title: '',
              render: (_, t) =>
                t.id ? <WaybillButton tripId={t.id} tripCode={t.code ?? t.id} /> : null,
            },
          ]}
        />
      ) : null}

      {(detail.items ?? []).length > 0 ? (
        <Table<OrderItem>
          title={() => ORDERS_VI.items}
          rowKey={(r) => r.id ?? ''}
          dataSource={detail.items ?? []}
          pagination={false}
          size="small"
          columns={[
            { title: ORDERS_VI.sku, render: (_, i) => i.sku ?? '—' },
            { title: ORDERS_VI.itemName, dataIndex: 'name' },
            {
              title: ORDERS_VI.quantity,
              render: (_, i) => `${formatNumber(i.quantity, 3)} ${i.unit ?? ''}`,
            },
            { title: ORDERS_VI.weight, render: (_, i) => formatWeightKg(i.weightKg) },
          ]}
        />
      ) : null}

      <OrderNotificationsCard orderId={orderId} />

      {children.length > 0 ? (
        <Table
          title={() => ORDERS_VI.children}
          rowKey={(r) => r.id ?? ''}
          dataSource={children}
          pagination={false}
          size="small"
          columns={[
            { title: ORDERS_VI.code, render: (_, c) => orderLink(c.id ?? '', c.code ?? '') },
            { title: ORDERS_VI.weight, render: (_, c) => formatWeightKg(c.totalWeightKg) },
            { title: ORDERS_VI.packages, render: (_, c) => formatNumber(c.totalPackages) },
            { title: ORDERS_VI.status, render: (_, c) => statusTag(ORDER_STATUS, c.status) },
          ]}
        />
      ) : null}

      {dialog === 'cancel' ? <CancelDialog {...dialogProps} /> : null}
      {dialog === 'reschedule' ? <RescheduleDialog {...dialogProps} /> : null}
      {dialog === 'split' ? <SplitDialog {...dialogProps} /> : null}
      {dialog === 'return' ? <ReturnDialog {...dialogProps} /> : null}
    </Card>
  );
}
