import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// Ứng dụng tài xế (PWA): Caddy phục vụ ở "/driver/" (tab 8). vite-plugin-pwa thêm ở P07.
export default defineConfig({
  base: '/driver/',
  plugins: [react()],
  test: { environment: 'jsdom', setupFiles: ['./src/test-setup.ts'] },
});
