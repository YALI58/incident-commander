export interface Scenario { index: number; id: string; title: string; faultType: string }
export interface Anomaly { service: string; metric: string; tick: number; value: number; mean: number; std: number; z: number }
export interface Incident { id: string; scenarioId: number; title: string; affectedServices: string[]; startTick: number; anomalyCount: number; createdAt: string; anomalies: Anomaly[] }
export interface Evidence { ref: string; type: string; detail: string }
export interface TraceStep { step: number; action: string; args: string; observation: string; tsMs: number }
export interface Conclusion { rootCause: string; confidence: number; evidence: Evidence[]; summary: string; steps: number; degraded: boolean; degradeReason: string | null; elapsedMs: number; llmCalls: number; promptTokens: number; completionTokens: number; trace: TraceStep[] }
export interface LogRow { tick: number; service: string; level: string; message: string }
export interface ChangeRow { tick: number; service: string; change: string; operator: string }
export interface TimelineData { scenario: string; logs: LogRow[]; changes: ChangeRow[] }
export interface AgentEvent { type: string; [k: string]: unknown }

async function getJSON<T>(url: string): Promise<T> {
  const r = await fetch(url)
  if (!r.ok) throw new Error(url + ' -> ' + r.status)
  return r.json()
}
async function postJSON<T>(url: string, body?: unknown): Promise<T> {
  const r = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!r.ok) throw new Error(url + ' -> ' + r.status)
  return r.json()
}
export const api = {
  scenarios: () => getJSON<Scenario[]>('/api/scenarios'),
  simulate: (scenarioId: number) => postJSON<Incident>('/api/incidents/simulate', { scenarioId }),
  timeline: (id: string) => getJSON<TimelineData>(`/api/incidents/${id}/timeline`),
  investigate: (id: string) => postJSON<Conclusion>(`/api/incidents/${id}/investigate`),
  result: (id: string) => getJSON<Conclusion>(`/api/incidents/${id}/result`),
}
export function serviceFromRef(ref: string): string | null {
  const parts = ref.split(':')
  if (parts.length >= 2) return parts[1].split('@')[0]
  return null
}
export const SERVICES = ['gateway', 'order', 'payment', 'inventory', 'db'] as const
