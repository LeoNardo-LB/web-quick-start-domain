import { App as AntApp, ConfigProvider, Layout, Typography } from 'antd'
import antdZhCN from 'antd/locale/zh_CN'
import DemoPage from './pages/DemoPage'

/** 应用外壳：语言、antd App 上下文（message/modal）与布局；页面在 DemoPage。 */
export default function App() {
  return (
    <ConfigProvider locale={antdZhCN}>
      <AntApp>
        <Layout style={{ minHeight: '100vh' }}>
          <Layout.Header style={{ display: 'flex', alignItems: 'center' }}>
            <Typography.Title level={4} style={{ color: '#fff', margin: 0 }}>
              DDD-lite 示例前端
            </Typography.Title>
          </Layout.Header>
          <Layout.Content style={{ padding: 24, maxWidth: 960, width: '100%', margin: '0 auto' }}>
            <DemoPage />
          </Layout.Content>
        </Layout>
      </AntApp>
    </ConfigProvider>
  )
}
