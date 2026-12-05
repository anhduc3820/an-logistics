/** Kiểm tra chế độ cài đặt PWA (Màn hình chính / standalone) trên Android & iPhone (tab 5). */

interface IosNavigator extends Navigator {
  standalone?: boolean;
}

export function isStandaloneMode(win: Window = window): boolean {
  const nav = win.navigator as IosNavigator;
  if (nav.standalone === true) {
    return true;
  }
  if (typeof win.matchMedia === 'function') {
    return win.matchMedia('(display-mode: standalone)').matches;
  }
  return false;
}

export function isIosDevice(win: Window = window): boolean {
  const ua = win.navigator.userAgent;
  if (/iPhone|iPad|iPod/i.test(ua)) {
    return true;
  }
  return /Macintosh/i.test(ua) && win.navigator.maxTouchPoints > 1;
}

/** Trên iPhone/iOS, bắt buộc mở từ Màn hình chính (standalone) mới cho đăng nhập để giữ dữ liệu offline và đẩy thông báo. */
export function isIosStandaloneBlocked(win: Window = window): boolean {
  return isIosDevice(win) && !isStandaloneMode(win);
}
