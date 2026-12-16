import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  formatDateTime,
  formatWeightKg,
  fromVietnamInput,
  getStatusMeta,
  toVietnamInput,
  TRIP_STATUS,
  VEHICLE_AVAILABILITY,
} from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { Button, Card, Col, Input, Row, Segmented, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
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

type BoardTrip = components['schemas']['BoardTripView'];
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
  const failed = create.error ?? board.error;

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title={DISPATCH_VI.title}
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
        <Row gutter={16}>
          <Col xs={24} xl={12}>
            <Card type="inner" title={DISPATCH_VI.waitingTitle}>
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
                    onClick={() => {
                      create.mutate();
                    }}
                  >
                    {DISPATCH_VI.createTrip}
                  </Button>
                </Space>
              </Can>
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
                  { title: DISPATCH_VI.pickup, dataIndex: 'pickupAddress' },
                  { title: DISPATCH_VI.delivery, dataIndex: 'deliveryAddress' },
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
          </Col>
          <Col xs={24} xl={12}>
            <Card type="inner" title={DISPATCH_VI.tripsTitle}>
              <Table<BoardTrip>
                size="small"
                scroll={{ x: 'max-content' }}
                rowKey={(row) => row.id ?? ''}
                loading={board.isLoading}
                dataSource={trips}
                pagination={{ pageSize: 10, hideOnSinglePage: true }}
                columns={[
                  {
                    title: DISPATCH_VI.tripCode,
                    render: (_, row) => (
                      <Button
                        type="link"
                        onClick={() => {
                          setOpenTrip(row.id);
                        }}
                      >
                        {row.code}
                      </Button>
                    ),
                  },
                  {
                    title: DISPATCH_VI.status,
                    render: (_, row) => (
                      <Space>
                        <Tag color={getStatusMeta(TRIP_STATUS, row.status).color}>
                          {getStatusMeta(TRIP_STATUS, row.status).label}
                        </Tag>
                        {row.status === 'DISPATCHED' && !row.firstSeenAt ? (
                          <Tag color="warning">{DISPATCH_VI.notSeen}</Tag>
                        ) : null}
                      </Space>
                    ),
                  },
                  {
                    title: DISPATCH_VI.vehicle,
                    render: (_, row) => plate.get(row.vehicleId) ?? '—',
                  },
                  { title: DISPATCH_VI.driver, render: (_, row) => row.driverName ?? '—' },
                  {
                    title: DISPATCH_VI.progress,
                    render: (_, row) =>
                      `${String(row.finishedStopCount ?? 0)}/${String(row.stopCount ?? 0)}`,
                  },
                  { title: DISPATCH_VI.nextStop, dataIndex: 'nextStopAddress' },
                ]}
              />
            </Card>
          </Col>
        </Row>
      </Card>

      <Card title={DISPATCH_VI.scheduleTitle}>
        <Table<BoardVehicle>
          size="small"
          scroll={{ x: 'max-content' }}
          rowKey={(row) => row.id ?? ''}
          dataSource={vehicles.filter((v) => v.kind !== 'TRAILER')}
          pagination={{ pageSize: 15, hideOnSinglePage: true }}
          columns={[
            { title: DISPATCH_VI.vehicle, dataIndex: 'plate' },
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

      <WorkItemsPanel />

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
