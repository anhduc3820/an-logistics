import { vi } from '../vi.js';

export interface SyncStatus {
  isOnline: boolean;
  pendingCount: number;
  pendingOverdue: boolean;
  warnMinutes: number;
  /** Có sự kiện máy chủ trả CONFLICT mà tài xế chưa đóng thông báo (tab 5). */
  conflict?: boolean;
  onDismissConflict?: () => void;
}

/** Số thao tác chờ gửi phải thấy được ở mọi màn hình (tab 5). */
export function SyncStatusBar({
  isOnline,
  pendingCount,
  pendingOverdue,
  warnMinutes,
  conflict,
  onDismissConflict,
}: SyncStatus) {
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
      {conflict && (
        <div className="banner" role="alert">
          <span>{vi.actions.conflict}</span>
          <button type="button" className="btn-secondary btn-inline" onClick={onDismissConflict}>
            {vi.actions.dismiss}
          </button>
        </div>
      )}
    </>
  );
}
