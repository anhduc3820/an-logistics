import { BarChart } from 'echarts/charts';
import { GridComponent, TooltipComponent } from 'echarts/components';
import * as echarts from 'echarts/core';
import { CanvasRenderer } from 'echarts/renderers';
import { useEffect, useRef } from 'react';

echarts.use([BarChart, GridComponent, TooltipComponent, CanvasRenderer]);

/** Biểu đồ cột một chuỗi số. Nạp lười để ECharts không nằm trong gói chính. */
export default function ReportChart({
  title,
  labels,
  values,
}: {
  readonly title: string;
  readonly labels: readonly string[];
  readonly values: readonly number[];
}) {
  const boxRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!boxRef.current) {
      return undefined;
    }
    const chart = echarts.init(boxRef.current);
    chart.setOption({
      tooltip: { trigger: 'axis' },
      grid: { left: 48, right: 16, top: 16, bottom: 32 },
      xAxis: { type: 'category', data: [...labels] },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          type: 'bar',
          name: title,
          data: [...values],
          barMaxWidth: 48,
          itemStyle: { color: '#2f6690', borderRadius: [6, 6, 0, 0] },
        },
      ],
    });
    const resize = () => {
      chart.resize();
    };
    window.addEventListener('resize', resize);
    return () => {
      window.removeEventListener('resize', resize);
      chart.dispose();
    };
  }, [title, labels, values]);

  return <div ref={boxRef} role="img" aria-label={title} style={{ height: 260 }} />;
}
