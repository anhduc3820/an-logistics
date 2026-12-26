import { Button, Popconfirm } from 'antd';
import type { ReactNode } from 'react';
import { LIB_VI } from './vi';

interface ConfirmButtonProps {
  /** Nêu hậu quả của thao tác, không chỉ hỏi "có chắc không". */
  readonly question: string;
  readonly onConfirm: () => void;
  readonly danger?: boolean;
  readonly children: ReactNode;
}

/** Nút trong bảng cho thao tác không lùi lại được: chỉ chạy sau khi người dùng xác nhận (Đ-77). */
export function ConfirmButton({
  question,
  onConfirm,
  danger = false,
  children,
}: ConfirmButtonProps) {
  return (
    <Popconfirm
      title={question}
      okText={LIB_VI.confirm}
      cancelText={LIB_VI.close}
      onConfirm={onConfirm}
    >
      <Button size="small" danger={danger}>
        {children}
      </Button>
    </Popconfirm>
  );
}
