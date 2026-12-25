import { type components } from '@tms/api-client';
import { Drawer, Table } from 'antd';
import { FLEET_VI } from './vi';

type ComplianceDocumentTypeDto = components['schemas']['ComplianceDocumentTypeDto'];

interface DocumentTypesDrawerProps {
  readonly open: boolean;
  readonly loading: boolean;
  readonly docTypes: readonly ComplianceDocumentTypeDto[];
  readonly onClose: () => void;
}

/** Danh mục loại giấy tờ, chỉ xem (MDM-02). */
export function DocumentTypesDrawer({
  open,
  loading,
  docTypes,
  onClose,
}: DocumentTypesDrawerProps) {
  return (
    <Drawer
      open={open}
      size="large"
      title={FLEET_VI.vehicles.docTypesTitle}
      onClose={() => {
        onClose();
      }}
    >
      <Table<ComplianceDocumentTypeDto>
        rowKey={(r) => r.id ?? ''}
        loading={loading}
        dataSource={docTypes}
        pagination={false}
        columns={[
          { title: FLEET_VI.vehicles.docType, dataIndex: 'code' },
          { title: FLEET_VI.vehicles.note, dataIndex: 'name' },
          {
            title: FLEET_VI.ownerType,
            dataIndex: 'ownerType',
            render: (v: string | undefined) =>
              v === 'DRIVER'
                ? FLEET_VI.ownerDriver
                : v === 'VEHICLE'
                  ? FLEET_VI.ownerVehicle
                  : (v ?? '—'),
          },
        ]}
      />
    </Drawer>
  );
}
