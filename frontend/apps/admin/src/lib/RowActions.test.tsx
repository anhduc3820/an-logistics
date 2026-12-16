import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { RowActions } from './RowActions';
import { ROW_ACTIONS_VI } from './vi';

afterEach(cleanup);

const show = (permissions: string[], edit = vi.fn(), docs = vi.fn()) => {
  render(
    <PermissionsProvider permissions={permissions}>
      <RowActions
        primary={{ label: 'Sửa', onClick: edit, permission: 'fleet.write' }}
        more={[{ label: 'Giấy tờ', onClick: docs }]}
      />
    </PermissionsProvider>,
  );
  return { edit, docs };
};

describe('thao tác trên một dòng', () => {
  it('thao tác chính là nút, thao tác khác nằm trong menu', async () => {
    const { docs } = show(['fleet.write']);
    expect(screen.getByRole('button', { name: 'Sửa' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: ROW_ACTIONS_VI.more }));
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Giấy tờ' }));
    expect(docs).toHaveBeenCalledOnce();
  });

  it('không có quyền thì ẩn thao tác đó, thao tác còn lại lên làm nút', () => {
    show([]);
    expect(screen.queryByRole('button', { name: 'Sửa' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Giấy tờ' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: ROW_ACTIONS_VI.more })).not.toBeInTheDocument();
  });
});
