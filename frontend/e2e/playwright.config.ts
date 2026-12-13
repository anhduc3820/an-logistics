import { defineConfig, devices } from '@playwright/test';

const CI = Boolean(process.env['CI']);

/**
 * Địa chỉ lấy từ biến môi trường: E2E_BASE_URL (web quản trị), E2E_DRIVER_URL (app tài xế), E2E_API_URL (REST).
 * Trên CI (job `e2e` của pr.yml) cả ba trỏ về Caddy của `infra/ci/e2e-stack.sh`.
 */
export default defineConfig({
  testDir: '.',
  timeout: 30_000,
  retries: CI ? 1 : 0,
  // Các luồng dùng chung dữ liệu seed (chuyến CX-DEMO-0001, tài xế demo), chạy lần lượt cho chắc.
  workers: CI ? 1 : undefined,
  reporter: CI
    ? [
        ['list'],
        ['html', { open: 'never', outputFolder: 'playwright-report' }],
        ['junit', { outputFile: 'test-results/junit.xml' }],
      ]
    : 'list',
  use: {
    baseURL: process.env['E2E_BASE_URL'] ?? 'http://localhost:5173',
    trace: CI ? 'retain-on-failure' : 'on-first-retry',
    video: CI ? 'retain-on-failure' : 'off',
    screenshot: 'only-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],
});
