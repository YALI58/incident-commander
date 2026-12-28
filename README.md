# incident-commander — AI 事故指挥中心

> 「线上炸了，指标日志变更散在五个系统，我在群里喊人查了 40 分钟还没定位到根因——AI 能不能自己查完给我根因？」

一条事故进去，AI 指挥官自动调用工具（查指标 → 读日志 → 查变更 → 翻 runbook），
产出**带证据链的根因结论**；每条假设都必须挂可点击的证据（指标点 / 日志行 / 变更记录），
点证据 → 3D 服务拓扑高亮对应节点 + 时间轴定位。

## 架构

```
故障注入器(确定性 seed) → 指标/日志/变更 60 tick
        │
        ├─ EWMA 3σ 异常检测（按指标最小绝对阈值）→ 事故聚合(H2)
        │
        └─ IncidentAgent（手写 ReAct JSON 工具调用循环，≤8 步）
             tools: get_metrics / get_logs / get_changes / get_runbook，每个返回值自带 evidence ref
             → 结论校验(rootCause∈服务 + evidence.ref 来自工具返回) → 置信度 = 0.35+0.12×证据数
             → LLM 超时/失败/无 key → HeuristicAgent 降级（20/20 仍判对）
        │
        └─ SSE 事件流 → 前端 3D 大屏（React + Tailwind + Three r3f + Bloom）
```

## 实测数据（NIM qwen4，docs/eval-baseline-llm.json）

| 指标 | 值 |
|---|---|
| 评测集 | 20 个确定性事故场景（5 服务 × 4 故障型） |
| 根因命中率 | **20/20 = 100%** |
| 证据完整率（metric+log 双证据） | 100% |
| 降级率 | 0% |
| 平均耗时 | 22.7s / 场景 |
| LLM 调用 | 93 次（平均 4.65 步）· tokens 89139 + 5430 |
| 无 key 降级 | 20/20 命中，degraded 100%，证据完整 100% |

## 快速开始

```bash
# 后端（Java 17）
cd backend && mvn -DskipTests package
export NIM_API_KEY=...          # 可选；不设则走启发式降级
java -jar target/incident-commander-0.1.0.jar    # :9300

# 前端（Node 20+）
cd frontend && npm i && npm run dev               # :5173，/api 代理到 9300
```

```bash
# API
curl -X POST localhost:9300/api/incidents/simulate -d '{"scenarioId":0}'      # → incident id
curl -N localhost:9300/api/incidents/{id}/stream                              # SSE 事件流
curl -X POST localhost:9300/api/incidents/{id}/investigate                    # 跑 Agent → 结论+证据链
curl -X POST localhost:9300/api/eval/run                                      # 20 场景评测 → 命中率
curl localhost:9300/api/observability                                         # token/cost/延迟/降级
```

## 验收

```bash
cd backend && mvn test
# 3 个测试类 20+ 断言：20/20 异常检出零假阳性 · seed 确定性 · 无 key 降级 20/20 · 评测 100%
cd tests/e2e && npm i && npm run test:e2e        # 前端识图验收 11/11（DOM+几何+画布像素）
```

## MCP Server（Model Context Protocol）

- Streamable HTTP 端点 `POST /mcp`（MCP Java SDK 0.17 `HttpServletStreamableServerTransportProvider`）
- 4 个只读工具（`readOnlyHint=true` + JSON Schema 自描述）：
  `get_metrics` / `get_logs` / `get_changes` / `get_slow_traces`（后者经 OpenFeign 调 trace-observatory）
- 缺省 `incidentId` 取最近一次模拟事故；外部 MCP 客户端（Claude Desktop / Cursor / 其他 Agent）可直接接入同一事故数据
- 实测握手：`initialize` → `tools/list`（4 工具 + schema）→ `tools/call get_metrics` 返回真实指标（baseline 45.55 / peak 670.6 / anomalous true）

## Spring Cloud OpenFeign 跨服务联动

- `TraceClient`：`@FeignClient(name = "trace-observatory", url = ${incident.trace.url:http://127.0.0.1:9400})`，connect 800ms / read 2500ms
- Agent 新工具 `get_slow_traces`：从 trace-observatory 拉最近慢 trace 做事故交叉验证，证据 ref=`trace:{id}`
- REST：`GET /api/incidents/{id}/trace-correlation?limit=5` → `{available, traces:[{traceId,totalMs,slowestService,slowestOperation,slowestMs,slowPct}]}`
- 对端不可达 → `available=false` 结构化降级，不阻断事故调查
- 实测：拉到 5 条慢 trace（top 962ms / 100%）

## Redis 缓存层

- `RedisCache` 旁路缓存：Redis 不可用时自动降级 no-op，不阻断主链路
- 结论缓存 `incident:conclusion:{id}` TTL 30min（同一事故复 investigation 命中缓存，二次 31ms vs 340ms）；`?refresh=true` 可强制重算
- runbook 缓存 `runbook:{service}` TTL 1h
- `GET /api/cache/stats` → `{available,hits,misses,puts,errors}`

## 构建方式

单人 + AI 辅助约 2 天完成（git log 可查）；评测数字来自自建确定性场景集（模拟器 seed 注入真值），证明闭环可复现，不是通用能力声明。

## 验收清单（可复现）

- **LLM 治理**：输入只在服务端进 prompt；反注入（异常数据声明为数据）；输出 schema 校验；超时 30s + 重试×2 + 启发式降级
- **可观测**：每步工具调用/结论/tokens/耗时/降级全部落 `/api/observability`
- **合规**：报告固定声明「AI 推演，非事实核查」；无自动修复执行（只给建议）
- 逐项清单见 [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md)

## 前端设计

Brutalism 暗色运维风 · bg `#0B0B10` / card `#1E1E23` / accent `#3B82F6` / alarm `#FF3333` ·
JetBrains Mono 数字 + Noto Sans SC 标签 · 左 3D 舞台 + 右 360px 证据时间轴 + 顶 56px 告警条 ·
**Signature：证据链即时间轴**——点证据 → 3D 节点高亮（旋转光环）+ 时间轴按服务过滤（≥3 落点）
