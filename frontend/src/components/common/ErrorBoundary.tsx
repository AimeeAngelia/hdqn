import { Component, type ErrorInfo, type ReactNode } from 'react'
import { Button, Result, Space } from 'antd'

interface ErrorBoundaryProps {
  children: ReactNode
  resetKey?: string
}

interface ErrorBoundaryState {
  hasError: boolean
  message: string
}

export default class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = {
    hasError: false,
    message: '',
  }

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return {
      hasError: true,
      message: error?.message || '未知运行时错误',
    }
  }

  componentDidCatch(error: Error, info: ErrorInfo): void {
    console.error('[HDQN ErrorBoundary]', error, info.componentStack)
  }

  componentDidUpdate(prevProps: ErrorBoundaryProps): void {
    if (this.state.hasError && prevProps.resetKey !== this.props.resetKey) {
      this.setState({ hasError: false, message: '' })
    }
  }

  private handleReload = (): void => {
    window.location.reload()
  }

  private handleGoHome = (): void => {
    this.setState({ hasError: false, message: '' })
    window.location.href = '/app/ledger/dashboard'
  }

  render(): ReactNode {
    if (this.state.hasError) {
      return (
        <div className="page-wrap">
          <Result
            status="error"
            title="页面渲染出现异常"
            subTitle={this.state.message}
            extra={
              <Space>
                <Button type="primary" onClick={this.handleReload}>
                  重新加载
                </Button>
                <Button onClick={this.handleGoHome}>返回工作概览</Button>
              </Space>
            }
          />
        </div>
      )
    }
    return this.props.children
  }
}
