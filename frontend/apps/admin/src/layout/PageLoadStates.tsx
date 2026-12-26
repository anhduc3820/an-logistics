import { Button, Result, Spin } from 'antd';
import { LAYOUT_VI } from './vi';

/** Hiện khi phần mã của trang tải lâu hơn một giây. */
export function PageLoading() {
  return (
    <Spin
      size="large"
      description={LAYOUT_VI.pageLoading}
      style={{ display: 'block', margin: '96px auto' }}
    />
  );
}

/** Trang lỗi khi vẽ, hoặc phần mã tải khi cần không về tới máy (mất mạng, vừa có bản mới). */
export function PageLoadError() {
  return (
    <Result
      status="warning"
      title={LAYOUT_VI.pageError.title}
      subTitle={LAYOUT_VI.pageError.hint}
      extra={
        <Button
          type="primary"
          onClick={() => {
            window.location.reload();
          }}
        >
          {LAYOUT_VI.pageError.reload}
        </Button>
      }
    />
  );
}
