# BLUEPRINT — incident-commander（AI 事故指挥中心）

> Approved 2026-12-26（决策全按推荐）· 文件 #0 · 变更需 delta + 再确认 · 参照 PRODUCTION.md 12 关

## 1. 成功判据（可测）
- SC1 注入 1 个故障场景 → Agent 90s 内给出根因服务，每条假设挂可点击证据（指标点 / 日志行 / 变更记录）
- SC2 评测集 20 个确定性场景 root-cause 命中率 ≥80%，`mvn test` 可复现
- SC3 全链路 trace（token/cost/延迟/重试/降级标记）可查 `GET /api/observability`
- SC4 无 LLM key 自动降级启发式 agent，不白屏
- SC5 3D 大屏 60fps；SSE 断连显示 STALE 徽章

## 2. 原则
- 不给证据不下结论：每条假设必须挂 evidence，置信度由证据数推导
- 数据源是确定性模拟器（seed 可重放）——评测基线可复现
- 治理单点收敛：消费闸/反注入/输出 schema 校验
- 3D 拓扑是主界面，不做聊天框

## 3. 流程全图
| Stage | Input | Output | Gate | Rollback |
|---|---|---|---|---|
| 故障注入 | scenarioId | 指标/日志/变更 60 tick | seed 确定性 | 可重放 |
| 检测 | 指标序列 | 异常点 | EWMA+3σ | 少于 1 点→标无异常 |
| 事故聚合 | 异常点 | incident + affected services | 写 H2 | 落库失败→内存仍可查 |
| Agent 调查 | incident | 工具调用序列 | 每步可观测 | LLM 超时→重试×2→启发式 |
| 结论 | 假设+证据 | 根因 + 证据链 ≥2 | schema 校验 | 无证据→置信度 0 |
| 大屏 | SSE | 3D 拓扑 + 时间轴 | 断连→STALE | 降级静态快照 |

## 4. 文件清单
```
backend/  pom.xml · IncidentApplication
  sim/ScenarioDef · ScenarioSimulator · ScenarioData
  detect/AnomalyDetector · Anomaly
  incident/Incident · IncidentStore(H2) · IncidentService
  agent/LlmClient · AgentTools · IncidentAgent · HeuristicAgent · AgentTrace
  eval/EvalHarness
  web/IncidentController · ObservabilityController
  resources/application.yaml · resources/golden/scenarios.jsonl
backend/src/test/  DetectorScenariosTest · AgentEvalTest
frontend/  Vite+React+TS+Tailwind+three+r3f+postprocessing（scene/TopologyScene · panel/Timeline · panel/InvestigationPanel）
docs/PRODUCTION.md（12 关 checklist 逐项）
README.md · .gitignore · SIGNATURE.md
```

## 5. 批次
| 批 | 范围 | 可跑终点 |
|---|---|---|
| B1 | 模拟器+检测+事故聚合+H2 | `mvn test` 20 场景检测全过 |
| B2 | LLM 工具调用循环+证据链+启发式降级+SSE+可观测 | curl `/api/incidents/simulate` 出根因+证据 |
| B3 | EvalHarness+20 场景基线 | `mvn test` 出命中率/耗时/降级率 |
| B4 | 前端 3D 大屏接真数据 | 3D 节点+证据链点击高亮+识图断言 |
| B5 | 12 关验收+README+推送 | 全绿+仓库公开 |

## 6. 验收
- B1：20 场景逐个 `detect` → rootService 有异常；两次生成逐值相同
- B2：`curl -X POST /api/incidents/simulate -d '{"scenarioId":0}'` → rootCause+evidence≥2；NO key → fallback 不崩
- B3：命中率≥80%，eval 数字落盘
- B4：识图断言（DOM+几何+画布像素非空）
- B5：12 关 checklist 逐项打勾 + `mvn test` + `npm run build`

## 7. 范围锁
不做真实集群采集 agent；不做多租户；不做自动修复执行（只建议）；不做移动端；不做多语言

## 8. 决策点（已定）
D1 H2（file）✔ · D2 NIM+启发式 fallback ✔ · D3 确定性模拟器 ✔ · D4 React+Tailwind+three+r3f+postprocessing ✔ · D5 独立仓库 incident-commander ✔

## PRODUCTION 12 关落点
1 立项 kill: 20 场景命中<60% 停｜1.5 意图层: 菜单已选｜2 数据: 模拟器 seed 重放｜3 权限: 密钥只服务端/事件 UUID｜4 集成: 超时+重试×2+启发式 fallback｜5 评测: 20 场景 golden 命中率≥80%｜6 安全: OWASP LLM Top10+反注入+预算闸｜7 合规: 「AI 推演，非事实核查」固定声明｜8 人工: 只建议不执行｜9 可观测: token/cost/延迟/重试/降级看板｜10 验收: 功能/性能/安全/成本/回滚清单｜11 运营: runbook+降级方案｜12 纠错闭环: 失败场景入回归集
