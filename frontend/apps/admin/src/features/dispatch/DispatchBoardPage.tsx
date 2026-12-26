import {
  BellOutlined,
  CarOutlined,
  InboxOutlined,
  NodeIndexOutlined,
  PlusOutlined,
  ScheduleOutlined,
} from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  formatDateTime,
  formatNumber,
  formatWeightKg,
  fromVietnamInput,
  getStatusMeta,
  toVietnamInput,
  TRIP_STATUS,
  VEHICLE_AVAILABILITY,
} from '@tms/domain';
import { Can, FieldErrorsAlert, PlateBadge, RouteProgress } from '@tms/ui';
import { Alert, Button, Card, Empty, Input, Segmented, Space, Table, Tag } from 'antd';
import { useState, type ReactNode } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import {
  EMPTY_OUTSOURCE,
  OutsourceFields,
  outsourceBody,
  outsourceComplete,
} from './OutsourceFields';
import { TripDrawer } from './TripDrawer';
import { CopyTrackingLinkButton } from '../orders/CopyTrackingLinkButton';
import { DISPATCH_VI } from './vi';
import { WorkItemsPanel } from './WorkItemsPanel';
import { PageTitle } from '../../lib/PageTitle';

type WaitingOrder = components['schemas']['WaitingOrderView'];
type BoardVehicle = components['schemas']['BoardVehicleView'];

/** Hôm nay theo giờ Việt Nam, dạng `YYYY-MM-DD`. */
const today = () => toVietnamInput(new Date().toISOString()).slice(0, 10);

export function DispatchBoardPage() {
  const [date, setDate] = useState(today);
  const [selected, setSelected] = useState<string[]>([]);
  const [start, setStart] = useState('');
  const [end, setEnd] = useState('');
  const [openTrip, setOpenTrip] = useState<string>();
  const [outsourced, setOutsourced] = useState(false);
  const [outsource, setOutsource] = useState(EMPTY_OUTSOURCE);

  const board = useQuery({
    queryKey: ['dispatch-board', date],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/dispatch-board', { params: { query: { date } } })),
  });
  const trips = board.data?.trips ?? [];
  const waiting = board.data?.waitingOrders ?? [];
  const waitingTotal = board.data?.waitingTotal ?? waiting.length;
  const vehicles = board.data?.vehicles ?? [];
  const plate = new Map(vehicles.map((v) => [v.id, v.plate]));

  const create = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.POST('/api/v1/trips', {
          body: {
            orderIds: selected,
            ...(outsourced
              ? { kind: 'OUTSOURCED' as const, outsource: outsourceBody(outsource) }
              : {}),
            ...(start ? { plannedStartAt: fromVietnamInput(start) ?? '' } : {}),
            ...(end ? { plannedEndAt: fromVietnamInput(end) ?? '' } : {}),
          },
        }),
      ),
    onSuccess: (trip) => {
      setSelected([]);
      setOutsource(EMPTY_OUTSOURCE);
      setOpenTrip(trip.id);
      void board.refetch();
    },
  });
  const failed = create.error;
  // Cùng khoá với khối "Việc cần xử lý" bên dưới nên chỉ tải một lần
  const workItems = useQuery({
    queryKey: ['work-items'],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/work-items', { params: { query: { size: 100 } } })),
  });
  const openItems = (workItems.data?.items ?? []).filter((i) => i.status !== 'CLOSED').length;
  const running = trips.filter((t) => t.status === 'IN_PROGRESS').length;
  // Chưa có dữ liệu thì hiện gạch, không hiện số 0 như thể không còn việc (BUG-004)
  const count = (icon: ReactNode, label: string, value: number | null, alert = false) => (
    <div className={`board-count${alert && (value ?? 0) > 0 ? ' alert' : ''}`}>
      <strong>{value ?? '—'}</strong>
      <span>
        <span aria-hidden="true">{icon}</span>
        {label}
      </span>
    </div>
  );

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title={<PageTitle icon={<ScheduleOutlined />}>{DISPATCH_VI.title}</PageTitle>}
        extra={
          <Input
            type="date"
            aria-label={DISPATCH_VI.date}
            value={date}
            onChange={(e) => {
              if (e.target.value) {
                setDate(e.target.value);
              }
            }}
          />
        }
      >
        <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
        <LoadErrorAlert queries={[board]} />
        <div className="board-counts" style={{ marginBottom: 16 }}>
          {count(<InboxOutlined />, DISPATCH_VI.waitingTitle, board.data ? waitingTotal : null)}
          {count(<CarOutlined />, DISPATCH_VI.runningTrips, board.data ? running : null)}
          {count(<NodeIndexOutlined />, DISPATCH_VI.tripsTitle, board.data ? trips.length : null)}
          {count(
            <BellOutlined />,
            DISPATCH_VI.workItemsTitle,
            workItems.data ? openItems : null,
            true,
          )}
        </div>
        <div className="board-columns">
          <div>
            <Card
              type="inner"
              title={<PageTitle icon={<InboxOutlined />}>{DISPATCH_VI.waitingTitle}</PageTitle>}
            >
              <Can permission="trip.dispatch">
                <Space wrap style={{ marginBottom: 12 }}>
                  <Segmented
                    aria-label={DISPATCH_VI.tripKind}
                    value={outsourced ? 'OUTSOURCED' : 'OWN'}
                    options={[
                      { value: 'OWN', label: DISPATCH_VI.ownTrip },
                      { value: 'OUTSOURCED', label: DISPATCH_VI.outsourcedTrip },
                    ]}
                    onChange={(kind) => {
                      setOutsourced(kind === 'OUTSOURCED');
                    }}
                  />
                  {outsourced ? (
                    <OutsourceFields value={outsource} onChange={setOutsource} />
                  ) : null}
                  <Input
                    type="datetime-local"
                    aria-label={DISPATCH_VI.plannedStart}
                    value={start}
                    onChange={(e) => {
                      setStart(e.target.value);
                    }}
                  />
                  <Input
                    type="datetime-local"
                    aria-label={DISPATCH_VI.plannedEnd}
                    value={end}
                    onChange={(e) => {
                      setEnd(e.target.value);
                    }}
                  />
                  <Button
                    type="primary"
                    disabled={
                      selected.length === 0 || (outsourced && !outsourceComplete(outsource))
                    }
                    loading={create.isPending}
                    icon={<PlusOutlined aria-hidden />}
                    onClick={() => {
                      create.mutate();
                    }}
                  >
                    {DISPATCH_VI.createTrip}
                  </Button>
                </Space>
              </Can>
              {waitingTotal > waiting.length ? (
                <Alert
                  type="warning"
                  showIcon
                  style={{ marginBottom: 12 }}
                  title={DISPATCH_VI.waitingCut
                    .replace('{shown}', formatNumber(waiting.length, 0))
                    .replace('{total}', formatNumber(waitingTotal, 0))}
                  action={
                    <Link
                      to="/orders"
                      search={{
                        q: undefined,
                        status: 'UNASSIGNED',
                        customerId: undefined,
                        page: 0,
                      }}
                    >
                      {DISPATCH_VI.waitingUnassigned}
                    </Link>
                  }
                />
              ) : null}
              <Table<WaitingOrder>
                size="small"
                scroll={{ x: 'max-content' }}
                rowKey={(row) => row.id ?? ''}
                loading={board.isLoading}
                dataSource={waiting}
                pagination={{ pageSize: 10, hideOnSinglePage: true }}
                rowSelection={{
                  selectedRowKeys: selected,
                  preserveSelectedRowKeys: true,
                  onChange: (keys) => {
                    setSelected(keys.map(String));
                  },
                }}
                columns={[
                  { title: DISPATCH_VI.orderCode, dataIndex: 'code' },
                  { title: DISPATCH_VI.customer, dataIndex: 'customerName' },
                  {
                    title: DISPATCH_VI.weight,
                    render: (_, row) => formatWeightKg(row.totalWeightKg),
                  },
                  {
                    title: DISPATCH_VI.route,
                    render: (_, row) => (
                      <div style={{ minWidth: 180 }}>
                        {row.pickupAddress}
                        <br />→ {row.deliveryAddress}
                      </div>
                    ),
                  },
                  {
                    title: DISPATCH_VI.trackingLink,
                    render: (_, row) => (
                      <CopyTrackingLinkButton
                        size="small"
                        orderId={row.id ?? ''}
                        orderCode={row.code ?? ''}
                      />
                    ),
                  },
                ]}
              />
            </Card>
          </div>
          <div>
            <Card
              type="inner"
              title={<PageTitle icon={<NodeIndexOutlined />}>{DISPATCH_VI.tripsTitle}</PageTitle>}
              loading={board.isLoading}
            >
              {!board.data ? null : trips.length === 0 ? (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={DISPATCH_VI.noTrips} />
              ) : (
                <div className="trip-cards">
                  {trips.map((trip) => {
                    const meta = getStatusMeta(TRIP_STATUS, trip.status);
                    const done = trip.finishedStopCount ?? 0;
                    const total = trip.stopCount ?? 0;
                    const progress = `${String(done)}/${String(total)}`;
                    return (
                      <div key={trip.id} className="trip-card">
                        <div className="trip-card-head">
                          <Button
                            type="link"
                            onClick={() => {
                              setOpenTrip(trip.id);
                            }}
                          >
                            {trip.code}
                          </Button>
                          <span>
                            <Tag color={meta.color}>{meta.label}</Tag>
                            {trip.status === 'DISPATCHED' && !trip.firstSeenAt ? (
                              <Tag color="warning">{DISPATCH_VI.notSeen}</Tag>
                            ) : null}
                          </span>
                        </div>
                        {(plate.get(trip.vehicleId) ?? trip.driverName) ? (
                          <div className="trip-card-head">
                            <PlateBadge plate={plate.get(trip.vehicleId)} />
                            <span>{trip.driverName ?? '—'}</span>
                          </div>
                        ) : null}
                        <RouteProgress
                          done={done}
                          total={total}
                          label={`${DISPATCH_VI.progress}: ${progress}`}
                        />
                        <div>
                          {DISPATCH_VI.progress}: {progress}
                          {trip.nextStopAddress
                            ? ` · ${DISPATCH_VI.nextStop}: ${trip.nextStopAddress}`
                            : ''}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </Card>
          </div>
        </div>
      </Card>

      <div className="board-lower">
        <Card title={<PageTitle icon={<CarOutlined />}>{DISPATCH_VI.scheduleTitle}</PageTitle>}>
          <Table<BoardVehicle>
            size="small"
            scroll={{ x: 'max-content' }}
            rowKey={(row) => row.id ?? ''}
            dataSource={vehicles.filter((v) => v.kind !== 'TRAILER')}
            pagination={{ pageSize: 15, hideOnSinglePage: true }}
            columns={[
              { title: DISPATCH_VI.vehicle, render: (_, row) => <PlateBadge plate={row.plate} /> },
              {
                title: DISPATCH_VI.status,
                render: (_, row) => {
                  const meta = getStatusMeta(VEHICLE_AVAILABILITY, row.availability);
                  return <Tag color={meta.color}>{meta.label}</Tag>;
                },
              },
              {
                title: DISPATCH_VI.time,
                render: (_, row) => {
                  const own = trips.filter((t) => t.vehicleId === row.id);
                  return own.length === 0 ? (
                    DISPATCH_VI.freeAllDay
                  ) : (
                    <Space wrap>
                      {own.map((t) => (
                        <Tag
                          key={t.id}
                          color={getStatusMeta(TRIP_STATUS, t.status).color}
                        >{`${t.code ?? ''}: ${formatDateTime(t.plannedStartAt)} – ${formatDateTime(t.plannedEndAt)}`}</Tag>
                      ))}
                    </Space>
                  );
                },
              },
            ]}
          />
        </Card>

        <WorkItemsPanel onOpenTrip={setOpenTrip} />
      </div>

      {openTrip ? (
        <TripDrawer
          tripId={openTrip}
          waitingOrders={waiting.map((o) => ({ value: o.id ?? '', label: o.code ?? '' }))}
          onClose={() => {
            setOpenTrip(undefined);
          }}
          onChanged={() => {
            void board.refetch();
          }}
        />
      ) : null}
    </Space>
  );
}
