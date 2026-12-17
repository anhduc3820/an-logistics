import { WarningOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Button, Card, Input, Select, Space, Table, Tag } from 'antd';
import { useMemo, useState } from 'react';
import { api } from '../../lib/api';
import { PageTitle } from '../../lib/PageTitle';
import { FLEET_VI } from './vi';

type ExpiringDocument = components['schemas']['ExpiringDocumentView'];
type WindowFilter = 'EXPIRED' | '7' | '15' | '30';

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
  const navigate = useNavigate();
  const [searchText, setSearchText] = useState('');
  const [ownerTypeFilter, setOwnerTypeFilter] = useState<string>();
  const [docTypeFilter, setDocTypeFilter] = useState<string>();
  const [windowFilter, setWindowFilter] = useState<WindowFilter>();

  const query = useQuery({
    queryKey: ['expiring-documents'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/fleet/expiring-documents', {})),
  });

  const docTypeOptions = useMemo(() => {
    const names = new Set<string>();
    for (const row of query.data ?? []) {
      if (row.docTypeName) {
        names.add(row.docTypeName);
      }
    }
    return [...names].map((name) => ({ value: name, label: name }));
  }, [query.data]);

  const filtered = useMemo(() => {
    const q = searchText.trim().toLowerCase();
    return (query.data ?? []).filter((row) => {
      if (ownerTypeFilter && row.ownerType !== ownerTypeFilter) {
        return false;
      }
      if (docTypeFilter && row.docTypeName !== docTypeFilter) {
        return false;
      }
      const days = row.daysLeft ?? 0;
      if (windowFilter === 'EXPIRED' && days >= 0) {
        return false;
      }
      if (windowFilter === '7' && days > 7) {
        return false;
      }
      if (windowFilter === '15' && days > 15) {
        return false;
      }
      if (windowFilter === '30' && days > 30) {
        return false;
      }
      if (q) {
        const hay = `${row.ownerLabel ?? ''} ${row.docTypeName ?? ''}`.toLowerCase();
        if (!hay.includes(q)) {
          return false;
        }
      }
      return true;
    });
  }, [query.data, searchText, ownerTypeFilter, docTypeFilter, windowFilter]);

  const F = FLEET_VI.expiringFilters;

  return (
    <Card title={<PageTitle icon={<WarningOutlined />}>{FLEET_VI.expiringTitle}</PageTitle>}>
      <Space wrap style={{ marginBottom: 16 }}>
        <Input.Search
          allowClear
          value={searchText}
          placeholder={F.searchPlaceholder}
          style={{ width: 250 }}
          onChange={(e) => {
            setSearchText(e.target.value);
          }}
        />
        <Select
          allowClear
          placeholder={F.allOwners}
          style={{ width: 160 }}
          value={ownerTypeFilter}
          options={[
            { value: 'VEHICLE', label: FLEET_VI.ownerVehicle },
            { value: 'DRIVER', label: FLEET_VI.ownerDriver },
          ]}
          onChange={(val: string | undefined) => {
            setOwnerTypeFilter(val);
          }}
        />
        <Select
          allowClear
          placeholder={F.allDocTypes}
          style={{ width: 190 }}
          value={docTypeFilter}
          options={docTypeOptions}
          onChange={(val: string | undefined) => {
            setDocTypeFilter(val);
          }}
        />
        <Select<WindowFilter>
          allowClear
          placeholder={F.allWindows}
          style={{ width: 250 }}
          value={windowFilter ?? null}
          options={[
            { value: 'EXPIRED', label: F.windowExpired },
            { value: '7', label: F.window7 },
            { value: '15', label: F.window15 },
            { value: '30', label: F.window30 },
          ]}
          onChange={(val?: WindowFilter | null) => {
            setWindowFilter(val ?? undefined);
          }}
        />
      </Space>
      <FieldErrorsAlert problem={query.error instanceof ApiError ? query.error.problem : null} />
      <Table<ExpiringDocument>
        rowKey={(row) => row.documentId ?? ''}
        loading={query.isLoading}
        dataSource={filtered}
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
          {
            title: FLEET_VI.common.actions,
            render: (_, row) => (
              <Button
                size="small"
                onClick={() => {
                  if (row.ownerType === 'DRIVER') {
                    void navigate({
                      to: '/drivers',
                      search: { q: row.ownerLabel, status: undefined, page: 0 },
                    });
                  } else {
                    void navigate({
                      to: '/vehicles',
                      search: {
                        q: row.ownerLabel,
                        kind: undefined,
                        availability: undefined,
                        page: 0,
                      },
                    });
                  }
                }}
              >
                {F.openRecord}
              </Button>
            ),
          },
        ]}
      />
    </Card>
  );
}
