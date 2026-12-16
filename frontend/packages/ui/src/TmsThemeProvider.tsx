import { App, ConfigProvider, type ThemeConfig } from 'antd';
import viVN from 'antd/locale/vi_VN';
import type { ReactNode } from 'react';

/** Cùng bộ giá trị với `tokens.css`; antd cần mã màu thật để tính các sắc độ. */
export const TMS_THEME: ThemeConfig = {
  token: {
    colorPrimary: '#1557b0',
    colorLink: '#1557b0',
    colorSuccess: '#157347',
    colorError: '#b3261e',
    // Màu đậm làm antd suy ra nền nhãn bị xỉn, nên đặt tay
    colorSuccessBg: '#e3f3ea',
    colorSuccessBorder: '#a9d8bd',
    colorErrorBg: '#fcebeb',
    colorErrorBorder: '#f0b4b0',
    colorText: '#17212b',
    colorTextSecondary: '#5a6773',
    colorBgLayout: '#eef1f4',
    borderRadius: 8,
    controlHeight: 36,
    fontFamily:
      "'Be Vietnam Pro', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif",
  },
  components: {
    Layout: { siderBg: '#0b3a6e', headerBg: '#ffffff', headerHeight: 56 },
    Menu: {
      darkItemBg: '#0b3a6e',
      darkSubMenuItemBg: '#0b3a6e',
      darkItemSelectedBg: '#1557b0',
      darkItemColor: 'rgba(255,255,255,0.82)',
      darkGroupTitleColor: 'rgba(255,255,255,0.55)',
      itemHeight: 36,
    },
    Table: { headerBg: '#f4f6f8', headerColor: '#5a6773', rowHoverBg: '#f2f6fc' },
    Card: { headerFontSize: 16 },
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
