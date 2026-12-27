import { useEffect, useRef } from 'react'
import * as echarts from 'echarts'
import { useTheme } from '../../context/ThemeContext'

interface ChartProps {
  option: echarts.EChartsOption
  height?: number | string
}

export default function EChart({ option, height = 280 }: ChartProps) {
  const { resolved } = useTheme()
  const ref = useRef<HTMLDivElement | null>(null)
  const instanceRef = useRef<echarts.ECharts | null>(null)

  useEffect(() => {
    const el = ref.current
    if (!el) return
    const chart = echarts.init(el, resolved === 'dark' ? 'dark' : undefined)
    instanceRef.current = chart
    chart.setOption({ ...option, backgroundColor: 'transparent' }, true)
    const ro = new ResizeObserver(() => chart.resize())
    ro.observe(el)
    return () => {
      ro.disconnect()
      chart.dispose()
      instanceRef.current = null
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resolved])

  useEffect(() => {
    instanceRef.current?.setOption({ ...option, backgroundColor: 'transparent' }, true)
  }, [option])

  return <div ref={ref} style={{ width: '100%', height }} />
}
