import { vi } from '../vi.js';
import { Icon } from '../icons.js';

export interface SyncStatus {
  isOnline: boolean;
  pendingCount: number;
  pendingOverdue: boolean;
  warnMinutes: number;
  /** Sự kiện máy chủ không xử lý được, giữ lại trên máy. */
  quarantinedCount?: number;
  /** Ảnh không gửi được, tài xế phải chụp lại. */
  lostPhotoCount?: number;
  /** Việc của tài xế khác còn trên máy này; chỉ báo số, không nêu tên (BR-19). */
  foreignCount?: number;
  /** Số việc vừa chuyển cho văn phòng mà tài xế chưa đóng thông báo. */
  handedOverCount?: number;
  onDismissHandedOver?: () => void;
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
  quarantinedCount = 0,
  lostPhotoCount = 0,
  foreignCount = 0,
  handedOverCount = 0,
  onDismissHandedOver,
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
            {pendingCount > 0
              ? vi.home.pendingSync(pendingCount)
              : quarantinedCount + lostPhotoCount > 0
                ? vi.home.othersSynced
                : vi.home.allSynced}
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
      {lostPhotoCount > 0 && (
        <div className="banner" role="alert">
          <span>{vi.lostPhotos.count(lostPhotoCount)}</span>
        </div>
      )}
      {quarantinedCount > 0 && (
        <div className="banner" role="alert">
          <span>{vi.home.quarantined(quarantinedCount)}</span>
        </div>
      )}
      {handedOverCount > 0 && (
        <div className="banner" role="status">
          <span>{vi.home.handedOver(handedOverCount)}</span>
          <button type="button" className="btn-secondary btn-inline" onClick={onDismissHandedOver}>
            {vi.actions.dismiss}
          </button>
        </div>
      )}
      {foreignCount > 0 && (
        <div className="banner">
          <span>{vi.home.foreignEvents(foreignCount)}</span>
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
