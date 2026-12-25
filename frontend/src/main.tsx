import React from 'react'
import ReactDOM from 'react-dom/client'
import { App as AntdApp, ConfigProvider } from 'antd'
import zhCN from 'antd/locale/zh_CN'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import App from './App'
import './styles/global.css'

dayjs.locale('zh-cn')

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <ConfigProvider
      locale={zhCN}
      theme={{
        token: {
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
        components: {
          Layout: { siderBg: '#0b1a33', triggerBg: '#0a1729', bodyBg: '#f5f7fb' },
          Menu: {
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
  </React.StrictMode>,
)
