import { vi } from '../vi.js';
import { Icon } from '../icons.js';

export interface SyncStatus {
  isOnline: boolean;
  pendingCount: number;
  pendingOverdue: boolean;
  warnMinutes: number;
  /** Có sự kiện máy chủ trả CONFLICT mà tài xế chưa đóng thông báo (tab 5). */
  conflict?: boolean;
  onDismissConflict?: () => void;
  onSyncNow?: () => void;
  isSyncing?: boolean;
}

/** Số thao tác chờ gửi phải thấy được ở mọi màn hình (tab 5). */
export function SyncStatusBar({
  isOnline,
  pendingCount,
  pendingOverdue,
  warnMinutes,
  conflict,
  onDismissConflict,
  onSyncNow,
  isSyncing = false,
}: SyncStatus) {
  return (
    <>
      <div className={`status-bar ${isOnline ? 'online' : 'offline'}`} role="status">
        <span className="status-text">
          <span>{isOnline ? vi.home.online : vi.home.offline}</span>
          <strong>
            {pendingCount > 0 ? vi.home.pendingSync(pendingCount) : vi.home.allSynced}
          </strong>
        </span>
        {onSyncNow && (
          <button
            type="button"
            className="btn-sync"
            disabled={isSyncing || !isOnline}
            onClick={onSyncNow}
          >
            <Icon name="sync" />
            {isSyncing ? vi.home.syncing : vi.home.syncNow}
          </button>
        )}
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
