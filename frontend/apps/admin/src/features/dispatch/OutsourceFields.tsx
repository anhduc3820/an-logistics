import { useQuery } from '@tanstack/react-query';
import { unwrapResponse } from '@tms/api-client';
import { AutoComplete, Input, Select, Space } from 'antd';
import { api } from '../../lib/api';
import { DISPATCH_VI } from './vi';

export interface OutsourceDraft {
  readonly carrierId: string;
  readonly carrierPlate: string;
  readonly driverName: string;
  readonly driverPhone: string;
}

export const EMPTY_OUTSOURCE: OutsourceDraft = {
  carrierId: '',
  carrierPlate: '',
  driverName: '',
  driverPhone: '',
};

export const outsourceComplete = (v: OutsourceDraft) =>
  Boolean(v.carrierId && v.carrierPlate.trim() && v.driverName.trim());

export const outsourceBody = (v: OutsourceDraft) => ({
  carrierId: v.carrierId,
  carrierPlate: v.carrierPlate.trim(),
  driverName: v.driverName.trim(),
  ...(v.driverPhone.trim() ? { driverPhone: v.driverPhone.trim() } : {}),
});

/** Nhà xe thuê ngoài: gợi ý biển số và tài xế của nhà xe, vẫn gõ tay được (DSP-05). */
export function OutsourceFields({
  value,
  onChange,
}: {
  readonly value: OutsourceDraft;
  readonly onChange: (value: OutsourceDraft) => void;
}) {
  const carriers = useQuery({
    queryKey: ['carriers', 'active'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/carriers')),
  });
  const carrier = useQuery({
    queryKey: ['carrier-detail', value.carrierId],
    enabled: Boolean(value.carrierId),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/carriers/{id}', { params: { path: { id: value.carrierId } } }),
      ),
  });

  return (
    <Space wrap>
      <Select
        aria-label={DISPATCH_VI.carrier}
        placeholder={DISPATCH_VI.carrier}
        style={{ minWidth: 200 }}
        value={value.carrierId || null}
        options={(carriers.data ?? []).map((c) => ({ value: c.id ?? '', label: c.name ?? '' }))}
        onChange={(carrierId: string) => {
          onChange({ ...value, carrierId });
        }}
      />
      <AutoComplete
        aria-label={DISPATCH_VI.carrierPlate}
        placeholder={DISPATCH_VI.carrierPlate}
        style={{ width: 140 }}
        value={value.carrierPlate}
        options={(carrier.data?.vehicles ?? []).map((v) => ({ value: v.plate ?? '' }))}
        onChange={(carrierPlate: string) => {
          onChange({ ...value, carrierPlate });
        }}
      />
      <AutoComplete
        aria-label={DISPATCH_VI.carrierDriver}
        placeholder={DISPATCH_VI.carrierDriver}
        style={{ width: 180 }}
        value={value.driverName}
        options={(carrier.data?.drivers ?? []).map((d) => ({ value: d.fullName ?? '' }))}
        onChange={(driverName: string) => {
          const phone = carrier.data?.drivers?.find((d) => d.fullName === driverName)?.phone;
          onChange({ ...value, driverName, driverPhone: phone ?? value.driverPhone });
        }}
      />
      <Input
        aria-label={DISPATCH_VI.carrierPhone}
        placeholder={DISPATCH_VI.carrierPhone}
        style={{ width: 150 }}
        value={value.driverPhone}
        onChange={(e) => {
          onChange({ ...value, driverPhone: e.target.value });
        }}
      />
    </Space>
  );
}
