import type { AgentEvent, Conclusion } from '../api'

interface Props {
  events: AgentEvent[]
  conclusion: Conclusion | null
  selectedRef: string | null
  onSelectEvidence: (ref: string | null) => void
}

const TYPE_COLOR: Record<string, string> = {
  metric: 'text-alarm',
  log: 'text-amber-400',
  change: 'text-accent',
  runbook: 'text-muted',
}

export default function InvestigationPanel({ events, conclusion, selectedRef, onSelectEvidence }: Props) {
  const steps = events.filter((e) => e.type === 'agent_step')
  const observations = events.filter((e) => e.type === 'agent_observation')

  return (
    <div className="space-y-4">
      <section>
        <h2 className="font-mono text-[11px] tracking-widest text-muted mb-1.5">AGENT · 调查过程</h2>
        {steps.length === 0 && !conclusion && (
          <p className="text-xs text-muted">接入后，AI 指挥官的每一步工具调用会实时出现在这里。</p>
        )}
        <ol className="space-y-1" data-testid="agent-steps">
          {steps.map((s, i) => {
            const obs = observations.find((o) => o.step === s.step)
            return (
              <li key={i} className="font-mono text-[11px] flex items-baseline gap-2 border-b border-line/50 pb-1">
                <span className="text-muted w-4">{String(s.step)}</span>
                <span className="text-fg">{String(s.action)}</span>
                {obs && <span className="text-muted">→ +{String(obs.evidenceAdded)} ev</span>}
              </li>
            )
          })}
        </ol>
      </section>

      {conclusion && (
        <section data-testid="conclusion-card" className="border border-line rounded p-3 bg-ink/40">
          <div className="flex items-center justify-between mb-2">
            <h2 className="font-mono text-[11px] tracking-widest text-muted">CONCLUSION · 根因</h2>
            {conclusion.degraded && (
              <span className="font-mono text-[10px] text-amber-400">启发式降级 · {conclusion.degradeReason}</span>
            )}
          </div>
          <div className="flex items-baseline gap-2 mb-2">
            <span className="font-mono text-xl text-alarm">{conclusion.rootCause}</span>
            <span className="font-mono text-[11px] text-muted">
              confidence {conclusion.confidence.toFixed(2)} · {conclusion.steps} 步 · {conclusion.llmCalls} 次调用
            </span>
          </div>
          <div className="h-1.5 bg-line rounded mb-2 overflow-hidden">
            <div className="h-full bg-alarm" style={{ width: `${Math.round(conclusion.confidence * 100)}%` }} />
          </div>
          <p className="text-xs leading-relaxed text-fg/90 mb-3">{conclusion.summary}</p>

          <div className="font-mono text-[11px] text-muted mb-1.5" data-testid="evidence-count">
            证据 {conclusion.evidence.length} 条 · 点击高亮 3D 节点
          </div>
          <ul className="space-y-1" data-testid="evidence-list">
            {conclusion.evidence.map((ev, i) => (
              <li key={i}>
                <button
                  data-testid="evidence-item"
                  data-ref={ev.ref}
                  onClick={() => onSelectEvidence(selectedRef === ev.ref ? null : ev.ref)}
                  className={`w-full text-left text-[11px] font-mono px-2 py-1 rounded border transition-colors ${
                    selectedRef === ev.ref ? 'border-accent bg-accent/10' : 'border-line hover:border-accent/60'
                  }`}
                >
                  <span className={`${TYPE_COLOR[ev.type] ?? 'text-muted'} mr-1.5`}>{ev.type}</span>
                  <span className="text-fg/80 break-all">{ev.detail}</span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
