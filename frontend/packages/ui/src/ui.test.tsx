import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  Can,
  PermissionsProvider,
  TmsThemeProvider,
  UI_VI,
  VersionConflictModal,
} from './index.js';

afterEach(() => {
  cleanup();
});

describe('@tms/ui', () => {
  it('renders children inside <Can> only when user holds required permission', () => {
    render(
      <PermissionsProvider permissions={['fleet.read', 'masterdata.read']}>
        <Can permission="fleet.read">
          <span>Được xem đội xe</span>
        </Can>
        <Can permission="fleet.write" fallback={<span>Không có quyền sửa</span>}>
          <span>Được sửa đội xe</span>
        </Can>
        <Can anyOf={['audit.read', 'masterdata.read']}>
          <span>Đủ một trong các quyền</span>
        </Can>
      </PermissionsProvider>,
    );

    expect(screen.getByText('Được xem đội xe')).toBeInTheDocument();
    expect(screen.queryByText('Được sửa đội xe')).not.toBeInTheDocument();
    expect(screen.getByText('Không có quyền sửa')).toBeInTheDocument();
    expect(screen.getByText('Đủ một trong các quyền')).toBeInTheDocument();
  });

  it('invokes reload callback from VersionConflictModal', () => {
    const onReload = vi.fn();
    const onCancel = vi.fn();
    render(
      <TmsThemeProvider>
        <VersionConflictModal open onReload={onReload} onCancel={onCancel} />
      </TmsThemeProvider>,
    );

    expect(screen.getByText(UI_VI.versionConflictTitle)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: UI_VI.reloadLatest }));
    expect(onReload).toHaveBeenCalledTimes(1);
  });
});
