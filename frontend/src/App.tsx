import { useEffect, useState } from 'react'
import { api, serviceFromRef, type AgentEvent, type Conclusion, type Incident, type Scenario, type TimelineData } from './api'
import AlarmBar from './components/AlarmBar'
import TopologyScene from './scene/TopologyScene'
import Timeline from './panel/Timeline'
import InvestigationPanel from './panel/InvestigationPanel'

export default function App() {
  const [scenarios, setScenarios] = useState<Scenario[]>([])
  const [scenarioId, setScenarioId] = useState(0)
  const [incident, setIncident] = useState<Incident | null>(null)
  const [timeline, setTimeline] = useState<TimelineData | null>(null)
  const [events, setEvents] = useState<AgentEvent[]>([])
  const [conclusion, setConclusion] = useState<Conclusion | null>(null)
  const [running, setRunning] = useState(false)
  const [live, setLive] = useState(false)
  const [done, setDone] = useState(false)
  const [selectedRef, setSelectedRef] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api.scenarios().then(setScenarios).catch((e) => setError(String(e)))
  }, [])

  const selectedService = selectedRef ? serviceFromRef(selectedRef) : null
  const affected = incident?.affectedServices ?? []

  async function run() {
    setRunning(true)
    setError(null)
    setIncident(null)
    setTimeline(null)
    setEvents([])
    setConclusion(null)
    setSelectedRef(null)
    setLive(false)
    setDone(false)
    try {
      const inc = await api.simulate(scenarioId)
      setIncident(inc)
      api.timeline(inc.id).then(setTimeline).catch(() => {})
      const es = new EventSource(`/api/incidents/${inc.id}/stream`)
      es.onopen = () => setLive(true)
      es.onerror = () => setLive(false)
      es.onmessage = (e) => {
        try {
          const ev = JSON.parse(e.data) as AgentEvent
          setEvents((prev) => [...prev, ev])
          if (ev.type === 'conclusion') {
            es.close()
            setLive(false)
            api.result(inc.id).then((c) => { setConclusion(c); setDone(true) }).catch(() => {})
          }
        } catch {
          /* ignore malformed */
        }
      }
      api.investigate(inc.id)
        .then((c) => { if (c) setConclusion((prev) => prev ?? c) })
        .catch((e) => setError(String(e)))
        .finally(() => { setRunning(false) })
    } catch (e) {
      setError(String(e))
      setRunning(false)
    }
  }

  return (
    <div className="h-full flex flex-col" data-selected-service={selectedService ?? ''}>
      <AlarmBar
        scenarios={scenarios}
        scenarioId={scenarioId}
        onScenarioChange={setScenarioId}
        onRun={run}
        running={running}
        live={live}
        done={done}
        conclusion={conclusion}
      />
      {error && <div className="px-4 py-1 text-xs font-mono text-alarm border-b border-line">{error}</div>}
      <div className="flex-1 min-h-0 flex flex-col md:flex-row">
        <main className="relative flex-1 min-w-0 min-h-[46vh] md:min-h-0">
          <TopologyScene affected={affected} selected={selectedService} rootCause={conclusion?.rootCause ?? null} />
          <div className="absolute left-3 bottom-3 font-mono text-[10px] text-muted leading-relaxed pointer-events-none select-none">
            <div>节点 = 服务 · 红脉冲 = 异常服务 · 蓝光点 = 请求流</div>
            <div>点右侧证据 → 3D 节点高亮 + 时间轴定位</div>
          </div>
        </main>
        <aside className="w-full md:w-[360px] shrink-0 border-t md:border-t-0 md:border-l border-line bg-panel p-4 overflow-y-auto">
          {incident && (
            <div className="mb-3">
              <div className="font-mono text-[11px] text-muted">INCIDENT</div>
              <div className="font-mono text-sm text-fg">{incident.title}</div>
              <div className="font-mono text-[11px] text-muted mt-0.5">
                {incident.anomalyCount} 异常点 · 受影响 {incident.affectedServices.join(', ')}
              </div>
            </div>
          )}
          {incident && timeline && (
            <Timeline
              startTick={incident.startTick}
              anomalies={incident.anomalies}
              logs={timeline.logs}
              changes={timeline.changes}
              selectedService={selectedService}
            />
          )}
          <InvestigationPanel
            events={events}
            conclusion={conclusion}
            selectedRef={selectedRef}
            onSelectEvidence={setSelectedRef}
          />
        </aside>
      </div>
    </div>
  )
}
