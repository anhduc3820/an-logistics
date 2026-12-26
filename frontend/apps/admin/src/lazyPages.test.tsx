import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { LAYOUT_VI } from './layout/vi';
import { queryClient } from './lib/api';
import { router } from './router';

const { slow } = vi.hoisted(() => {
  let open: () => void = () => undefined;
  const wait = new Promise<void>((resolve) => {
    open = resolve;
  });
  return {
    slow: {
      wait,
      open: () => {
        open();
      },
    },
  };
});
// Phần mã không về tới máy
vi.mock('./features/settlement/SettlementPage', () => {
  throw new Error('không tải được tệp');
});
// Phần mã về chậm
vi.mock('./features/reports/ReportsPage', async () => {
  await slow.wait;
  return { ReportsPage: () => <p>nội dung báo cáo</p> };
});

beforeEach(() => {
  queryClient.clear();
  vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
    const path = new URL((input as Request).url).pathname;
    const me = { fullName: 'Kế toán', permissions: ['statement.read', 'report.read'] };
    return Promise.resolve(
      new Response(JSON.stringify(path === '/api/v1/me' ? me : []), {
        headers: { 'Content-Type': 'application/json' },
      }),
    );
  });
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

/** TC-607-U1 */
describe('trang tải khi cần (ENG-607)', () => {
  it('phần mã của trang bị thiếu: báo lỗi có nút tải lại, thanh điều hướng vẫn còn', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    render(<App />);
    await router.navigate({ to: '/settlement' });
    expect(await screen.findByText(LAYOUT_VI.pageError.title)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: LAYOUT_VI.pageError.reload })).toBeInTheDocument();
    expect(screen.getByRole('menu')).toBeInTheDocument();
  });

  it('phần mã về chậm: báo đang mở, xong thì hiện trang', async () => {
    render(<App />);
    const done = router.navigate({ to: '/reports' });
    expect(
      await screen.findByText(LAYOUT_VI.pageLoading, undefined, { timeout: 5000 }),
    ).toBeInTheDocument();
    slow.open();
    await done;
    expect(await screen.findByText('nội dung báo cáo')).toBeInTheDocument();
  });
});
