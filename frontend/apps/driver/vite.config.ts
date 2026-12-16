import { createHash } from 'node:crypto';
import { readdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import react from '@vitejs/plugin-react';
import { build as viteBuild, type Plugin } from 'vite';
import { defineConfig } from 'vitest/config';

const APP_VERSION = '1.0.0';
const BASE_PATH = '/driver/';

const WEB_MANIFEST = {
  name: 'An Logistics – Tài xế',
  short_name: 'TMS Tài xế',
  description: 'Ứng dụng tài xế chạy tuyến, hoạt động offline-first',
  start_url: BASE_PATH,
  scope: BASE_PATH,
  display: 'standalone',
  orientation: 'portrait',
  theme_color: '#0b3a6e',
  background_color: '#eef1f4',
  lang: 'vi',
  icons: [
    {
      src: `${BASE_PATH}icons/icon.svg`,
      sizes: 'any',
      type: 'image/svg+xml',
      purpose: 'any maskable',
    },
  ],
};

async function collectFiles(dir: string, root: string): Promise<string[]> {
  const entries = await readdir(dir, { withFileTypes: true });
  const results: string[] = [];
  for (const entry of entries) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...(await collectFiles(full, root)));
    } else {
      results.push(path.relative(root, full).replace(/\\/g, '/'));
    }
  }
  return results;
}

/** Biên dịch src/sw.ts thành `outDir/sw.js`; tách riêng để test chạy được file đã build. */
export async function buildServiceWorker(
  rootDir: string,
  outDir: string,
  precacheEntries: Array<{ url: string; revision: string }>,
): Promise<void> {
  await viteBuild({
    configFile: false,
    root: rootDir,
    logLevel: 'silent',
    define: {
      'self.__WB_MANIFEST': JSON.stringify(precacheEntries),
      // Chế độ lib giữ nguyên process.env.NODE_ENV của Workbox, mà ServiceWorker không có `process`
      'process.env.NODE_ENV': JSON.stringify('production'),
    },
    build: {
      emptyOutDir: false,
      outDir,
      lib: {
        entry: path.resolve(rootDir, 'src/sw.ts'),
        formats: ['iife'],
        name: 'TmsDriverSw',
        fileName: () => 'sw.js',
      },
      rolldownOptions: {
        output: {
          codeSplitting: false,
        },
      },
    },
  });
}

/**
 * Plugin PWA nội bộ: phát manifest.webmanifest và biên dịch src/sw.ts thành dist/sw.js kèm danh sách
 * precache (self.__WB_MANIFEST) cho workbox-precaching. Không chèn inline script để giữ đúng CSP script-src 'self'.
 */
function driverPwaPlugin(): Plugin {
  let outDir = 'dist';
  let rootDir = process.cwd();

  return {
    name: 'tms-driver-pwa',
    apply: 'build',
    configResolved(config) {
      outDir = path.resolve(config.root, config.build.outDir);
      rootDir = config.root;
    },
    async closeBundle() {
      const manifestPath = path.join(outDir, 'manifest.webmanifest');
      await writeFile(manifestPath, JSON.stringify(WEB_MANIFEST, null, 2), 'utf8');

      const files = await collectFiles(outDir, outDir);
      const precacheEntries: Array<{ url: string; revision: string }> = [];
      for (const rel of files) {
        if (rel === 'sw.js' || rel.endsWith('.map')) {
          continue;
        }
        const content = await readFile(path.join(outDir, rel));
        const hash = createHash('sha256').update(content).digest('hex').slice(0, 12);
        precacheEntries.push({ url: `${BASE_PATH}${rel}`, revision: hash });
      }

      await buildServiceWorker(rootDir, outDir, precacheEntries);
    },
  };
}

// Ứng dụng tài xế (PWA): Caddy phục vụ ở "/driver/" (tab 8).
export default defineConfig({
  base: BASE_PATH,
  define: {
    __APP_VERSION__: JSON.stringify(APP_VERSION),
  },
  plugins: [react(), driverPwaPlugin()],
  // Máy phát triển: chuyển /api sang backend như infra/Caddyfile, để cookie và CSRF cùng nguồn
  server: {
    port: 5174,
    proxy: {
      '/api': { target: 'http://localhost:8080' },
    },
  },
  test: { environment: 'jsdom', setupFiles: ['./src/test-setup.ts'] },
});
