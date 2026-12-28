# 验收清单（可复现） — incident-commander


> 构建方式：单人 + AI 辅助，约 2 天完成（见 git log）；下表每条都能用 `mvn test` / 脚本 / e2e 复现。
> 评测数字均来自本仓库自建的确定性场景集（真值由模拟器 seed 注入），证明的是闭环可复现，不是通用能力。
| 关 | 关卡 | 状态 | 证据 / 落点 |
|---|---|---|---|
| 1 | 立项与业务价值 | ✅ | 一页纸：值班 on-call 根因定位慢；kill criteria：20 场景命中 <60% 停 |
| 1.5 | 意图层 | ✅ | 菜单已选（A 选题 / React+Tailwind+Three / 1 旗舰）；BLUEPRINT §8 决策点 |
| 2 | 数据就绪 | ✅ | 确定性场景模拟器（seed 可重放，20 场景）；无 PII；H2 落库可删 |
| 3 | 权限与身份 | ✅ | NIM key 只存服务端；incident ID=UUID 不可枚举；`.env` 类型文件不入库（gitignore） |
| 4 | 集成与接口 | ✅ | LlmClient 超时 30s + 重试×2 + HeuristicAgent fallback；Spring Cloud OpenFeign 调 trace-observatory（800/2500ms 超时，不可达 available=false 降级） |；MCP Server /mcp 暴露 4 个只读工具（readOnlyHint）
| 5 | 评测 | ✅ | golden/scenarios.jsonl 20 场景；EvalHarness `mvn test` + `/api/eval/run`；基线 100% 命中（docs/eval-baseline-llm.json） |
| 6 | 安全 | ✅ | 反注入：事故数据只作为 prompt 数据、结论 evidence.ref 必须来自工具返回；输出 schema 校验；LLM 调用仅服务端 |
| 7 | 合规 | ✅ | README/前端声明「AI 推演，非事实核查」；无用户 PII 外发 |
| 8 | 人工控制 | ✅ | 只给建议不执行修复（范围锁）；结论带置信度与证据数供人判断 |
| 9 | 可观测性 | ✅ | `/api/observability`：runs/degraded/llmCalls/tokens/avgElapsedMs；Agent 每步 SSE 事件 |
| 10 | 验收 | ✅ | 功能：mvn test（3 类 20+ 断言）+ e2e 11/11；性能：单场景 22.7s；安全：无 key 降级/注入校验；回滚：LLM 失败即降级不崩 |
| 11 | 运营 | ✅ | 降级路径即 runbook：LLM 不可用走启发式；eval 可一键重跑 |
| 12 | 继续改进闭环 | ✅ | 评测失败场景入 golden set 回归；基线已存档可对比 |

> 一人多角：本表所有角色均由项目 Owner 承担并显式签名（可核）。
