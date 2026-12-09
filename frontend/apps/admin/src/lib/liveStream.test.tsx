import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { invalidationKeys, useLiveStream, type StreamSource } from './liveStream';

class FakeSource implements StreamSource {
  static instances: FakeSource[] = [];
  readonly listeners = new Map<string, () => void>();
  closed = false;
  onopen: (() => void) | null = null;

  constructor(readonly url: string) {
    FakeSource.instances.push(this);
  }

  addEventListener(type: string, listener: () => void) {
    this.listeners.set(type, listener);
  }

  removeEventListener(type: string) {
    this.listeners.delete(type);
  }

  close() {
    this.closed = true;
  }

  emit(type: string) {
    this.listeners.get(type)?.();
  }
}

afterEach(() => {
  cleanup();
  FakeSource.instances = [];
});

const makeSource = (url: string) => new FakeSource(url);

function setup(enabled = true) {
  const client = new QueryClient();
  const invalidate = vi.spyOn(client, 'invalidateQueries');
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const hook = renderHook(
    () => {
      useLiveStream(enabled, makeSource);
    },
    { wrapper },
  );
  return { invalidate, hook };
}

describe('useLiveStream (TRK-01, ADR-12)', () => {
  it('mở đúng một kết nối tới /api/v1/stream và đóng khi rời màn hình', () => {
    const { hook } = setup();
    expect(FakeSource.instances).toHaveLength(1);
    expect(FakeSource.instances[0]?.url).toBe('/api/v1/stream');

    hook.rerender();
    expect(FakeSource.instances).toHaveLength(1);

    hook.unmount();
    expect(FakeSource.instances[0]?.closed).toBe(true);
  });

  it('không mở kết nối khi người dùng không có quyền xem', () => {
    setup(false);
    expect(FakeSource.instances).toHaveLength(0);
  });

  it.each([
    ['trip', [['dispatch-board'], ['trip']]],
    ['work-item', [['work-items']]],
    ['position', [['fleet-map']]],
  ] as const)('tin %s làm mới đúng khoá truy vấn', (type, keys) => {
    const { invalidate } = setup();
    act(() => {
      FakeSource.instances[0]?.emit(type);
    });
    expect(invalidate.mock.calls.map(([filters]) => filters?.queryKey)).toEqual(keys);
  });

  it('heartbeat không làm mới gì', () => {
    const { invalidate } = setup();
    act(() => {
      FakeSource.instances[0]?.emit('heartbeat');
    });
    expect(invalidate).not.toHaveBeenCalled();
  });

  it('nối lại sau khi rớt thì tải lại mọi thứ vì có thể đã mất tin', () => {
    const { invalidate } = setup();
    act(() => {
      FakeSource.instances[0]?.onopen?.(); // lần mở đầu: dữ liệu vừa tải, không cần làm mới
    });
    expect(invalidate).not.toHaveBeenCalled();
    act(() => {
      FakeSource.instances[0]?.onopen?.(); // nối lại
    });
    expect(invalidate.mock.calls.map(([filters]) => filters?.queryKey)).toEqual(
      invalidationKeys('all'),
    );
  });
});
