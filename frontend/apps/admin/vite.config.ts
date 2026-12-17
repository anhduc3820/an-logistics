import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// Web điều phối: Caddy phục vụ ở "/" (tab 8)
export default defineConfig({
  base: '/',
  plugins: [react()],
  // Máy phát triển: chuyển các đường dẫn của ứng dụng sang backend như infra/Caddyfile, để cookie và CSRF cùng nguồn
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080' },
      '^/[pt]/': { target: 'http://localhost:8080' },
    },
  },
  test: { environment: 'jsdom', setupFiles: ['./src/test-setup.ts'], testTimeout: 15_000 },
});
