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
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test-setup.ts'],
    testTimeout: 15_000,
    coverage: {
      // Các trang dùng `useForm` và lược đồ của chúng (ENG-606); thêm trang có biểu mẫu thì thêm vào đây
      include: [
        'src/features/auth/{ChangePasswordPage,LoginPage}.tsx',
        'src/features/fleet/{CreateDriverDialog,DocumentTypesDrawer,DriverDocumentsDrawer,DriverLeavesDrawer,DriversPage,EditDriverDialog,VehicleAvailabilityDialog,VehicleDocumentsDrawer,VehicleFormDialog,VehiclesPage}.tsx',
        'src/features/fleet/vehicleForm.ts',
        'src/features/masterdata/{CarriersPage,ContractsPage,CustomersPage,LocationsPage,VehicleTypesPage}.tsx',
        'src/features/orders/{OrderFormFields.tsx,OrderFormPage.tsx,OrderPointsEditor.tsx,PointPin.tsx,PointPinDialog.tsx,orderForm.ts}',
        'src/features/platform/{ReasonCodesPage,UsersPage}.tsx',
        'src/features/recurring-orders/{RecurringOrderFormPage.tsx,recurringForm.ts}',
      ],
      reporter: ['text', 'json-summary'],
      // Mức đo ngày 2026-12-23 (ENG-606): chỉ được tăng
      thresholds: {
        lines: 14,
        branches: 17,
        'src/features/orders/orderForm.ts': { lines: 84, branches: 70 },
        'src/features/recurring-orders/recurringForm.ts': { lines: 95, branches: 78 },
      },
    },
  },
});
