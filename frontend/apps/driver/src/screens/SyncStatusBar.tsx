import { vi } from '../vi.js';

export interface SyncStatus {
  isOnline: boolean;
  pendingCount: number;
  pendingOverdue: boolean;
  warnMinutes: number;
}

/** Số thao tác chờ gửi phải thấy được ở mọi màn hình (tab 5). */
export function SyncStatusBar({ isOnline, pendingCount, pendingOverdue, warnMinutes }: SyncStatus) {
  return (
    <>
      <div className={`status-bar ${isOnline ? 'online' : 'offline'}`} role="status">
        <span>{isOnline ? vi.home.online : vi.home.offline}</span>
        <span>{pendingCount > 0 ? vi.home.pendingSync(pendingCount) : vi.home.allSynced}</span>
      </div>
      {pendingOverdue && (
        <div className="banner" role="alert">
          <span>{vi.home.pendingWarning(warnMinutes)}</span>
        </div>
      )}
    </>
  );
}
