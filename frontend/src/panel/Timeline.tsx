import type { Anomaly, LogRow, ChangeRow } from '../api'

interface Props {
  startTick: number
  anomalies: Anomaly[]
  logs: LogRow[]
  changes: ChangeRow[]
  selectedService: string | null
}

const TICKS = 60

export default function Timeline({ startTick, anomalies, logs, changes, selectedService }: Props) {
  const anomalyTicks = new Map<number, string[]>()
  for (const a of anomalies) {
    const list = anomalyTicks.get(a.tick) ?? []
    list.push(a.service)
    anomalyTicks.set(a.tick, list)
  }
  const logTicks = new Set(logs.map((l) => l.tick))
  const changeTicks = new Set(changes.map((c) => c.tick))

  return (
    <section className="mb-4" data-testid="timeline">
      <div className="flex items-center justify-between mb-1.5">
        <h2 className="font-mono text-[11px] tracking-widest text-muted">TIMELINE · tick 0–59</h2>
        <span className="font-mono text-[11px] text-muted">事件链起点 t={startTick}</span>
      </div>
      <div className="flex items-end gap-[2px] h-7" aria-label="事故时间轴">
        {Array.from({ length: TICKS }, (_, t) => {
          const svcs = anomalyTicks.get(t)
          const isAnom = !!svcs
          const dimmed = selectedService !== null && isAnom && !svcs!.includes(selectedService)
          const color = isAnom
            ? dimmed
              ? 'bg-line'
              : 'bg-alarm'
            : changeTicks.has(t)
              ? 'bg-accent'
              : logTicks.has(t)
                ? 'bg-amber-500'
                : 'bg-line/60'
          const title = isAnom
            ? `t=${t} 异常 ${svcs!.join(',')}`
            : changeTicks.has(t)
              ? `t=${t} 变更`
              : logTicks.has(t)
                ? `t=${t} 日志`
                : `t=${t}`
          return (
            <div
              key={t}
              title={title}
              className={`flex-1 rounded-sm ${color} ${isAnom && !dimmed ? 'h-7' : 'h-3'} self-end`}
            />
          )
        })}
      </div>
      <div className="flex justify-between font-mono text-[10px] text-muted mt-1">
        <span>0</span><span>15</span><span>30</span><span>45</span><span>59</span>
      </div>
      <div className="flex gap-3 mt-2 font-mono text-[10px] text-muted">
        <span><i className="inline-block w-2 h-2 bg-alarm mr-1" />异常</span>
        <span><i className="inline-block w-2 h-2 bg-amber-500 mr-1" />日志</span>
        <span><i className="inline-block w-2 h-2 bg-accent mr-1" />变更</span>
      </div>
    </section>
  )
}
