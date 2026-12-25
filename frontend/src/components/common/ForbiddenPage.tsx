import { Button, Result } from 'antd'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'
import { resolveDefaultRoute } from '../../router/systems'

export default function ForbiddenPage() {
  const navigate = useNavigate()
  const { user } = useAuth()

  return (
    <div className="page-wrap">
      <Result
        status="403"
        title="403"
        subTitle="当前账号角色无权访问该子系统或页面"
        extra={
          <Button type="primary" onClick={() => navigate(resolveDefaultRoute(user), { replace: true })}>
            返回我的工作台
          </Button>
        }
      />
    </div>
  )
}
