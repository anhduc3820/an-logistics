import { App, ConfigProvider, type ThemeConfig } from 'antd';
import viVN from 'antd/locale/vi_VN';
import type { ReactNode } from 'react';

export const TMS_THEME: ThemeConfig = {
  token: {
    colorPrimary: '#1677ff',
    borderRadius: 6,
    fontFamily:
      "-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif",
  },
};

export interface TmsThemeProviderProps {
  readonly children: ReactNode;
}

export function TmsThemeProvider({ children }: TmsThemeProviderProps) {
  return (
    <ConfigProvider locale={viVN} theme={TMS_THEME}>
      <App>{children}</App>
    </ConfigProvider>
  );
}
