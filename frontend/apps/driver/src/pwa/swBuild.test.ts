// @vitest-environment node
import { mkdtemp, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { runInNewContext } from 'node:vm';
import { describe, expect, it } from 'vitest';
import { buildServiceWorker } from '../../vite.config.js';

describe('Service worker bản build (DRV-01)', () => {
  it('chạy được trong môi trường không có biến của Node và precache vỏ ứng dụng', async () => {
    const outDir = await mkdtemp(path.join(tmpdir(), 'tms-sw-'));
    try {
      await buildServiceWorker(path.resolve(import.meta.dirname, '../..'), outDir, [
        { url: '/driver/index.html', revision: 'abc' },
      ]);
      const code = await readFile(path.join(outDir, 'sw.js'), 'utf8');
      const listened: string[] = [];
      // Phạm vi toàn cục giả của ServiceWorker: cố ý không có `process`
      const scope: Record<string, unknown> = {
        addEventListener: (type: string) => listened.push(type),
        location: new URL('http://localhost/driver/sw.js'),
        registration: { scope: 'http://localhost/driver/' },
        URL,
        console,
      };
      scope.self = scope;

      runInNewContext(code, scope);

      expect(listened).toEqual(expect.arrayContaining(['install', 'activate', 'fetch', 'push']));
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }
  }, 60_000);
});
