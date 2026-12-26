import type { Scenario, Conclusion } from '../api'

interface Props {
  scenarios: Scenario[]
  scenarioId: number
  onScenarioChange: (id: number) => void
  onRun: () => void
  running: boolean
  live: boolean
  done: boolean
  conclusion: Conclusion | null
}

export default function AlarmBar({ scenarios, scenarioId, onScenarioChange, onRun, running, live, done, conclusion }: Props) {
  return (
    <header className="min-h-14 shrink-0 flex flex-wrap items-center gap-x-3 gap-y-1.5 px-3 py-2 md:h-14 md:flex-nowrap md:gap-4 md:px-4 md:py-0 border-b border-line bg-panel">
      <div className="hidden sm:block font-mono text-xs tracking-[0.25em] text-alarm whitespace-nowrap">INCIDENT COMMANDER</div>
      <div className="flex items-center gap-2 min-w-0 w-full md:w-auto">
        <select
          aria-label="选择故障场景"
          value={scenarioId}
          onChange={(e) => onScenarioChange(Number(e.target.value))}
          className="bg-ink border border-line rounded px-2 py-1 text-xs font-mono min-w-0 flex-1 md:flex-none md:max-w-[260px]"
        >
          {scenarios.map((s) => (
            <option key={s.index} value={s.index}>
              {s.id} · {s.title}
            </option>
          ))}
        </select>
        <button
          onClick={onRun}
          disabled={running}
          className="px-3 py-1.5 text-xs font-mono border border-accent text-accent hover:bg-accent hover:text-ink disabled:opacity-40 rounded whitespace-nowrap"
        >
          {running ? '调查中…' : '模拟事故并调查'}
        </button>
      </div>
      <div className="ml-auto flex flex-wrap items-center gap-x-3 gap-y-1 font-mono text-[11px] whitespace-nowrap">
        <span data-testid="live-badge" className={live ? 'text-accent' : done ? 'text-amber-400' : 'text-muted'}>
          {live ? '● LIVE' : done ? '❚❚ DONE' : '○ STALE'}
        </span>
        {conclusion && (
          <>
            <span className="text-muted">
              root <span className="text-fg">{conclusion.rootCause}</span>
            </span>
            <span className="text-muted">
              conf <span className="text-fg">{conclusion.confidence.toFixed(2)}</span>
            </span>
            <span className="text-muted">
              ev <span className="text-fg">{conclusion.evidence.length}</span>
            </span>
            {conclusion.degraded && <span className="text-amber-400">DEGRADED</span>}
            <span className="text-muted">{Math.round(conclusion.elapsedMs / 100) / 10}s</span>
          </>
        )}
      </div>
    </header>
  )
}
