import { ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import { vi as text } from './vi';

export function App() {
  return (
    <ConfigProvider locale={viVN}>
      <h1>{text.title}</h1>
    </ConfigProvider>
  );
}
