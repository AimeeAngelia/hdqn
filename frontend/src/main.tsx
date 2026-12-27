import React from 'react'
import ReactDOM from 'react-dom/client'
import { App as AntdApp, ConfigProvider, theme as antdTheme } from 'antd'
import zhCN from 'antd/locale/zh_CN'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import App from './App'
import { ThemeProvider, useTheme } from './context/ThemeContext'
import './styles/global.css'

dayjs.locale('zh-cn')

function ThemedRoot() {
  const { resolved } = useTheme()
  const isDark = resolved === 'dark'

  return (
    <ConfigProvider
      locale={zhCN}
      theme={{
        algorithm: isDark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
        token: isDark
          ? {
              colorPrimary: '#3b82f6',
              colorInfo: '#3b82f6',
              colorSuccess: '#22c55e',
              colorWarning: '#f59e0b',
              colorError: '#ef4444',
              borderRadius: 10,
              fontSize: 14,
              colorBgBase: '#0b1120',
              colorBgLayout: '#0b1120',
              colorBgContainer: '#111827',
              colorBgElevated: '#172033',
              colorBorder: '#263246',
              colorBorderSecondary: '#1e293b',
              colorTextBase: '#e5e7eb',
              fontFamily:
                "-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', system-ui, sans-serif",
            }
          : {
              colorPrimary: '#2563eb',
              colorInfo: '#2563eb',
              colorSuccess: '#16a34a',
              colorWarning: '#f59e0b',
              colorError: '#dc2626',
              borderRadius: 10,
              fontSize: 14,
              colorBgLayout: '#f5f7fb',
              colorBorderSecondary: '#edf1f7',
              fontFamily:
                "-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', system-ui, sans-serif",
            },
        components: isDark
          ? {
              Layout: { siderBg: '#070e1a', triggerBg: '#070e1a', bodyBg: '#0b1120' },
              Menu: {
                darkItemBg: 'transparent',
                darkSubMenuItemBg: 'transparent',
                darkItemSelectedBg: 'rgba(59,130,246,0.28)',
                darkItemHoverBg: 'rgba(255,255,255,0.08)',
                itemBorderRadius: 10,
                itemMarginInline: 10,
                itemHeight: 40,
              },
              Card: { borderRadiusLG: 16, colorBgContainer: '#111827' },
              Table: {
                headerBg: '#162033',
                headerColor: '#cbd5e1',
                borderColor: '#1f2b3e',
                rowHoverBg: '#19253a',
                colorBgContainer: '#111827',
              },
              Segmented: { trackBg: '#172033', itemSelectedBg: '#2563eb', itemSelectedColor: '#fff' },
              Button: { primaryShadow: '0 6px 16px -8px rgba(59,130,246,.5)' },
              Drawer: { paddingLG: 24, colorBgElevated: '#111827' },
              Modal: { borderRadiusLG: 16, contentBg: '#111827', headerBg: '#111827' },
            }
          : {
              Layout: { siderBg: '#ffffff', triggerBg: '#ffffff', bodyBg: '#f5f7fb' },
              Menu: {
                itemBg: 'transparent',
                itemColor: '#334155',
                itemHoverBg: '#f1f5f9',
                itemHoverColor: '#0f172a',
                itemSelectedBg: '#eff6ff',
                itemSelectedColor: '#1d4ed8',
                darkItemBg: 'transparent',
                darkSubMenuItemBg: 'transparent',
                darkItemSelectedBg: 'rgba(59,130,246,0.22)',
                darkItemHoverBg: 'rgba(255,255,255,0.06)',
                itemBorderRadius: 10,
                itemMarginInline: 10,
                itemHeight: 40,
              },
              Card: { borderRadiusLG: 16 },
              Table: { headerBg: '#f8fafc', headerColor: '#475569', borderColor: '#eef2f7', rowHoverBg: '#f8fbff' },
              Segmented: { itemSelectedBg: '#fff' },
              Button: { primaryShadow: '0 6px 16px -8px rgba(37,99,235,.65)' },
              Drawer: { paddingLG: 24 },
              Modal: { borderRadiusLG: 16 },
            },
      }}
    >
      <AntdApp>
        <App />
      </AntdApp>
    </ConfigProvider>
  )
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <ThemeProvider>
      <ThemedRoot />
    </ThemeProvider>
  </React.StrictMode>,
)
