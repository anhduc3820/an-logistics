import { type ComponentType, createElement, use } from 'react';

const RELOADED_KEY = 'tms_page_reload:';

/** Lời báo của Chrome, Firefox và Safari khi tệp mã không còn trên máy chủ, thường do vừa có bản mới. */
const isMissingFile = (error: unknown): error is Error =>
  error instanceof Error &&
  /^(Failed to fetch dynamically imported module|error loading dynamically imported module|Importing a module script failed)/.test(
    error.message,
  );

/** Tải lại trang đúng một lần cho mỗi tệp thiếu, để lấy danh sách tệp của bản mới. */
function reloadOnce(error: unknown): boolean {
  if (!isMissingFile(error) || sessionStorage.getItem(RELOADED_KEY + error.message)) {
    return false;
  }
  sessionStorage.setItem(RELOADED_KEY + error.message, '1');
  window.location.reload();
  return true;
}

type Loaded<P> = { page: ComponentType<P> } | { error: unknown };

/** Ghi sẵn kết quả theo quy ước của `use()`: mã đã về thì React vẽ ngay, không phải treo thêm một nhịp. */
function settled<T>(promise: Promise<T>): Promise<T> {
  void promise.then((value) => Object.assign(promise, { status: 'fulfilled', value }));
  return promise;
}

/**
 * Trang chỉ tải mã khi mở. Dùng thay `lazyRouteComponent` của TanStack Router: hàm đó chỉ gọi `use()` ở lần vẽ
 * đầu nên React báo lỗi trong console (BUG-014). Ở đây lần vẽ nào cũng gọi `use()` trên cùng một promise.
 */
export function lazyPage<P extends object>(importer: () => Promise<ComponentType<P>>) {
  let loading: Promise<Loaded<P>> | undefined;
  let failed = false;

  // Lỗi là một kết quả, không phải promise bị từ chối: không ai bắt thì trình duyệt báo lỗi lần nữa
  const load = () => {
    loading ??= settled(
      importer().then(
        (page): Loaded<P> => ({ page }),
        (error: unknown): Loaded<P> | Promise<never> => {
          if (reloadOnce(error)) {
            // Trang sắp được tải lại: giữ màn hình chờ, đừng loé lên trang lỗi
            return new Promise<never>(() => undefined);
          }
          failed = true;
          return { error };
        },
      ),
    );
    return loading;
  };

  function LazyPage(props: P) {
    const loaded = use(load());
    if ('error' in loaded) {
      throw loaded.error;
    }
    return createElement(loaded.page, props);
  }
  /** Router gọi trước khi vẽ; lần trước hỏng thì mở lại trang sẽ thử tải lại. */
  LazyPage.preload = async () => {
    if (failed) {
      failed = false;
      loading = undefined;
    }
    await load();
  };
  return LazyPage;
}
