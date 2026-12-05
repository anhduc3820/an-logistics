import { Modal, Typography } from 'antd';
import { UI_VI } from './vi.js';

export interface VersionConflictModalProps {
  readonly open: boolean;
  readonly onReload: () => void;
  readonly onCancel: () => void;
}

/** Hộp thoại xử lý 409 VERSION_CONFLICT: nhắc người dùng tải lại bản mới nhất (P06-T02). */
export function VersionConflictModal({ open, onReload, onCancel }: VersionConflictModalProps) {
  return (
    <Modal
      open={open}
      title={UI_VI.versionConflictTitle}
      okText={UI_VI.reloadLatest}
      cancelText={UI_VI.close}
      onOk={onReload}
      onCancel={onCancel}
    >
      <Typography.Paragraph style={{ marginBottom: 0 }}>
        {UI_VI.versionConflictDescription}
      </Typography.Paragraph>
    </Modal>
  );
}
