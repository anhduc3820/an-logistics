import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// Web điều phối: Caddy phục vụ ở "/" (tab 8)
export default defineConfig({
  base: '/',
  plugins: [react()],
  test: { environment: 'jsdom', setupFiles: ['./src/test-setup.ts'] },
});
