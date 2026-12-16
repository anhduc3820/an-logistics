/** Chế độ chữ to 20 px cho tài xế (tab 5), nhớ trên máy. */
const KEY = 'tms-large-text';

export function isLargeText(): boolean {
  return window.localStorage.getItem(KEY) === '1';
}

export function applyTextSize(large: boolean = isLargeText()): void {
  window.localStorage.setItem(KEY, large ? '1' : '0');
  document.documentElement.classList.toggle('large-text', large);
}
