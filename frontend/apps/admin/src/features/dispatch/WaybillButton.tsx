import { useMutation } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { Button, Space } from 'antd';
import { api } from '../../lib/api';
import { DISPATCH_VI } from './vi';

/** Tải giấy vận tải PDF của chuyến (Đ-18). */
export function WaybillButton({
  tripId,
  tripCode,
}: {
  readonly tripId: string;
  readonly tripCode: string;
}) {
  const print = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/trips/{id}/waybill.pdf', {
          params: { path: { id: tripId } },
          parseAs: 'blob',
        }),
      ),
    onSuccess: (file) => {
      const url = URL.createObjectURL(file);
      const link = document.createElement('a');
      link.href = url;
      link.download = `${tripCode}.pdf`;
      link.click();
      URL.revokeObjectURL(url);
    },
  });

  return (
    <Space orientation="vertical">
      <Button
        loading={print.isPending}
        onClick={() => {
          print.mutate();
        }}
      >
        {DISPATCH_VI.printWaybill}
      </Button>
      <FieldErrorsAlert problem={print.error instanceof ApiError ? print.error.problem : null} />
    </Space>
  );
}
