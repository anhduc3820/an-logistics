import { useMutation } from '@tanstack/react-query';
import { unwrapResponse } from '@tms/api-client';
import { Can } from '@tms/ui';
import { App as AntdApp, Button } from 'antd';
import { api } from '../../lib/api';
import { ORDERS_VI } from './vi';
import { saveErrorText } from '../../lib/SaveErrorAlert';

/**
 * TRK-04: sao chép câu thông báo ngắn kèm đường dẫn theo dõi để dán vào Zalo/WeChat của khách (P22-T03). Chưa có đường
 * dẫn thì máy chủ tạo (POST là idempotent).
 */
export function CopyTrackingLinkButton({
  orderId,
  orderCode,
  size,
}: {
  readonly orderId: string;
  readonly orderCode: string;
  readonly size?: 'small';
}) {
  const { message, modal } = AntdApp.useApp();
  const copy = useMutation({
    mutationFn: async () => {
      const link = unwrapResponse(
        await api.POST('/api/v1/tracking-links', { params: { query: { orderId } } }),
      );
      return ORDERS_VI.trackingMessage(orderCode, link.url ?? '');
    },
    onSuccess: async (text) => {
      try {
        await navigator.clipboard.writeText(text);
        void message.success(ORDERS_VI.trackingCopied);
      } catch {
        // trình duyệt chặn clipboard: để người dùng tự chép
        modal.info({ title: ORDERS_VI.trackingCopyManually, content: text });
      }
    },
    onError: (err) => {
      void message.error(saveErrorText(err));
    },
  });
  return (
    <Can permission="order.write">
      <Button
        {...(size ? { size } : {})}
        loading={copy.isPending}
        onClick={() => {
          copy.mutate();
        }}
      >
        {ORDERS_VI.copyTrackingLink}
      </Button>
    </Can>
  );
}
