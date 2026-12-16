import { App, ConfigProvider, type ThemeConfig } from 'antd';
import viVN from 'antd/locale/vi_VN';
import type { ReactNode } from 'react';

/** Cùng bộ giá trị với `tokens.css`; antd cần mã màu thật để tính các sắc độ. */
export const TMS_THEME: ThemeConfig = {
  token: {
    colorPrimary: '#2f6690',
    colorLink: '#2f6690',
    colorSuccess: '#2f7a52',
    colorError: '#b0413a',
    // Màu đậm làm antd suy ra nền nhãn bị xỉn, nên đặt tay
    colorSuccessBg: '#e8f3ed',
    colorSuccessBorder: '#a9d8bd',
    colorErrorBg: '#f9eceb',
    colorErrorBorder: '#f0b4b0',
    colorText: '#1f2933',
    colorTextSecondary: '#5f6b78',
    colorBgLayout: '#f6f7f9',
    colorBorderSecondary: '#e4e9f2',
    borderRadius: 10,
    controlHeight: 36,
    fontFamily:
      "'Be Vietnam Pro', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif",
  },
  components: {
    Layout: { siderBg: '#ffffff', headerBg: '#ffffff', headerHeight: 56 },
    Menu: {
      itemColor: '#3e4a58',
      itemSelectedBg: '#edf3f8',
      itemSelectedColor: '#2f6690',
      groupTitleColor: '#6b7684',
      itemHeight: 38,
    },
    Table: { headerBg: '#f8f9fb', headerColor: '#4a5563', rowHoverBg: '#f6f8fa' },
    Card: { headerFontSize: 16, borderRadiusLG: 14 },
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
