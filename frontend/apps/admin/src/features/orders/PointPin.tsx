/* eslint-disable @typescript-eslint/restrict-template-expressions -- đường dẫn trường của React Hook Form cần chỉ số kiểu số */
import { EnvironmentOutlined } from '@ant-design/icons';
import { Button, Space, Tag, Typography } from 'antd';
import { useState } from 'react';
import { type UseFormReturn, useWatch } from 'react-hook-form';
import type { OrderFormValues } from './orderForm';
import { type PinPosition, PointPinDialog } from './PointPinDialog';
import { ORDERS_VI } from './vi';

interface PointPinProps {
  readonly form: UseFormReturn<OrderFormValues>;
  readonly index: number;
  readonly disabled: boolean;
}

/** Ghim bản đồ của một địa chỉ nhập tay (ORD-01, ENG-209). Địa điểm trong danh mục đã có toạ độ riêng. */
export function PointPin({ form, index, disabled }: PointPinProps) {
  const { control } = form;
  const locationId = useWatch({ control, name: `points.${index}.locationId` });
  const address = useWatch({ control, name: `points.${index}.addressText` });
  const lat = useWatch({ control, name: `points.${index}.lat` });
  const lng = useWatch({ control, name: `points.${index}.lng` });
  const [open, setOpen] = useState(false);
  const [pinnedAddress, setPinnedAddress] = useState(address);

  if (locationId) {
    return null;
  }
  const position: PinPosition | null = lat !== null && lng !== null ? { lat, lng } : null;

  const save = (next: PinPosition | null) => {
    form.setValue(`points.${index}.lat`, next?.lat ?? null, { shouldDirty: true });
    form.setValue(`points.${index}.lng`, next?.lng ?? null, { shouldDirty: true });
    setPinnedAddress(address);
    setOpen(false);
  };

  return (
    <Space wrap style={{ marginBottom: 12 }}>
      <Button
        size="small"
        icon={<EnvironmentOutlined aria-hidden />}
        disabled={disabled}
        onClick={() => {
          setOpen(true);
        }}
      >
        {position ? ORDERS_VI.pin.edit : ORDERS_VI.pin.set}
      </Button>
      {position ? (
        <Tag color="success">{ORDERS_VI.pin.done}</Tag>
      ) : (
        <Typography.Text type="secondary">{ORDERS_VI.pin.missing}</Typography.Text>
      )}
      {position && address.trim() !== pinnedAddress.trim() ? (
        <Typography.Text type="warning">{ORDERS_VI.pin.addressChanged}</Typography.Text>
      ) : null}
      {open ? (
        <PointPinDialog
          address={address}
          position={position}
          onSave={save}
          onCancel={() => {
            setOpen(false);
          }}
        />
      ) : null}
    </Space>
  );
}
