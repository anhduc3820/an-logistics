import { EllipsisOutlined } from '@ant-design/icons';
import { usePermissions } from '@tms/ui';
import { Button, Dropdown, Space } from 'antd';
import { ROW_ACTIONS_VI } from './vi';

export interface RowAction {
  readonly label: string;
  readonly onClick: () => void;
  /** Không có quyền thì ẩn hẳn; máy chủ vẫn là nơi chặn thật. */
  readonly permission?: string;
}

/**
 * Thao tác của một dòng: `primary` hiện thành nút, phần còn lại nằm trong menu "Thêm" để bảng đỡ rối.
 * Không có quyền làm thao tác chính thì thao tác đầu tiên còn lại lên thay.
 */
export function RowActions({
  primary,
  more,
}: {
  readonly primary: RowAction;
  readonly more: readonly RowAction[];
}) {
  const { hasPermission } = usePermissions();
  const [first, ...rest] = [primary, ...more].filter(
    (action) => action.permission === undefined || hasPermission(action.permission),
  );
  if (!first) return null;
  return (
    <Space>
      <Button size="small" onClick={first.onClick}>
        {first.label}
      </Button>
      {rest.length > 0 && (
        <Dropdown
          trigger={['click']}
          menu={{
            items: rest.map((action, index) => ({ key: String(index), label: action.label })),
            onClick: ({ key }) => {
              rest[Number(key)]?.onClick();
            },
          }}
        >
          <Button size="small" icon={<EllipsisOutlined />} aria-label={ROW_ACTIONS_VI.more} />
        </Dropdown>
      )}
    </Space>
  );
}
