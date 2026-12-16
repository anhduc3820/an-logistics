import { afterEach, describe, expect, it, vi as vitest } from 'vitest';
import { registerDriverServiceWorker } from './registerSw.js';

function stubServiceWorker() {
  const register = vitest.fn().mockResolvedValue({ waiting: null, addEventListener: () => {} });
  vitest.stubGlobal('navigator', {
    serviceWorker: { register, addEventListener: () => {}, controller: null },
  });
  return register;
}

describe('Đăng ký service worker (DRV-01)', () => {
  afterEach(() => {
    vitest.unstubAllGlobals();
    vitest.restoreAllMocks();
  });

  it('đăng ký ngay khi trang đã tải xong, vì sự kiện load không bắn lại', () => {
    const register = stubServiceWorker();
    vitest.spyOn(document, 'readyState', 'get').mockReturnValue('complete');

    registerDriverServiceWorker(() => {});

    expect(register).toHaveBeenCalledWith('/driver/sw.js', { scope: '/driver/' });
  });

  it('chờ load khi trang còn đang tải', () => {
    const register = stubServiceWorker();
    vitest.spyOn(document, 'readyState', 'get').mockReturnValue('loading');

    registerDriverServiceWorker(() => {});
    expect(register).not.toHaveBeenCalled();
    window.dispatchEvent(new Event('load'));

    expect(register).toHaveBeenCalledOnce();
  });
});
