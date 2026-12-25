import { Button, Result } from 'antd'
import { useNavigate } from 'react-router-dom'

export default function ForbiddenPage() {
  const navigate = useNavigate()

  return (
    <div className="page-wrap">
      <Result
        status="403"
        title="403"
        subTitle="当前账号角色无权访问此页面"
        extra={
          <Button type="primary" onClick={() => navigate('/ledger/dashboard', { replace: true })}>
            返回工作概览
          </Button>
        }
      />
    </div>
  )
}
