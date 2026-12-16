import { WarningOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Card, Table, Tag } from 'antd';
import { api } from '../../lib/api';
import { FLEET_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type ExpiringDocument = components['schemas']['ExpiringDocumentView'];

/** Màu theo mức: đã hết hạn, còn tối đa 7 ngày, còn xa hơn. */
export function expiryLevel(daysLeft: number): { color: string; label: string } {
  if (daysLeft < 0) {
    return { color: 'error', label: FLEET_VI.expired };
  }
  return {
    color: daysLeft <= 7 ? 'warning' : 'gold',
    label: `${FLEET_VI.daysLeftPrefix} ${String(daysLeft)} ${FLEET_VI.daysLeftSuffix}`,
  };
}

export function ExpiringDocumentsPage() {
  const query = useQuery({
    queryKey: ['expiring-documents'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/fleet/expiring-documents', {})),
  });

  return (
    <Card title={<PageTitle icon={<WarningOutlined />}>{FLEET_VI.expiringTitle}</PageTitle>}>
      <FieldErrorsAlert problem={query.error instanceof ApiError ? query.error.problem : null} />
      <Table<ExpiringDocument>
        rowKey={(row) => row.documentId ?? ''}
        loading={query.isLoading}
        dataSource={query.data ?? []}
        pagination={{ pageSize: 20, hideOnSinglePage: true }}
        columns={[
          {
            title: FLEET_VI.ownerType,
            render: (_, row) =>
              row.ownerType === 'DRIVER' ? FLEET_VI.ownerDriver : FLEET_VI.ownerVehicle,
          },
          { title: FLEET_VI.owner, dataIndex: 'ownerLabel' },
          { title: FLEET_VI.documentType, dataIndex: 'docTypeName' },
          { title: FLEET_VI.expiresOn, render: (_, row) => formatDate(row.expiresOn) },
          {
            title: FLEET_VI.expiryStatus,
            render: (_, row) => {
              const level = expiryLevel(row.daysLeft ?? 0);
              return <Tag color={level.color}>{level.label}</Tag>;
            },
          },
        ]}
      />
    </Card>
  );
}
