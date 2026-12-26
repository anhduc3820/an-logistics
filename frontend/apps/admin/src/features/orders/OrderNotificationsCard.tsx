import { useQuery } from '@tanstack/react-query';
import { unwrapResponse, type components } from '@tms/api-client';
import { formatDateTime } from '@tms/domain';
import { Table, Tag } from 'antd';
import { api } from '../../lib/api';
import { LoadErrorAlert, loadFailed } from '../../lib/LoadErrorAlert';
import { ORDERS_VI } from './vi';

type Message = components['schemas']['OutboundMessageView'];

const STATUS_COLOR: Record<string, string> = {
  SENT: 'success',
  FAILED: 'error',
  PENDING: 'processing',
};

/** PLT-07: các tin đã gửi cho khách về đơn này; địa chỉ nhận đã được máy chủ che. */
export function OrderNotificationsCard({ orderId }: { readonly orderId: string }) {
  const query = useQuery({
    queryKey: ['order-messages', orderId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/outbound-messages', { params: { query: { orderId } } }),
      ),
  });
  const rows = query.data ?? [];
  if (loadFailed(query)) {
    return <LoadErrorAlert queries={[query]} />;
  }
  if (!query.isLoading && rows.length === 0) {
    return null;
  }
  return (
    <Table<Message>
      title={() => ORDERS_VI.notifications.title}
      rowKey={(r) => r.id ?? ''}
      loading={query.isLoading}
      dataSource={rows}
      pagination={false}
      size="small"
      columns={[
        { title: ORDERS_VI.notifications.at, render: (_, m) => formatDateTime(m.createdAt) },
        { title: ORDERS_VI.notifications.recipient, dataIndex: 'recipient' },
        {
          title: ORDERS_VI.notifications.status,
          render: (_, m) => (
            <Tag color={STATUS_COLOR[m.status ?? ''] ?? 'default'}>
              {ORDERS_VI.notifications.statuses[m.status ?? ''] ?? m.status}
            </Tag>
          ),
        },
        { title: ORDERS_VI.notifications.error, render: (_, m) => m.errorCode ?? '—' },
      ]}
    />
  );
}
