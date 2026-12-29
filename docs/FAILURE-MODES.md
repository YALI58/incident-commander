# FAILURE-MODES.md — 未来事故分类 × 先行指标 × 防线

> 来源：2026-12「自评分」质疑事故复盘——那次事故的本质是 **评测合法性缺陷**（自建场景自评分）。
> 本文件把这次事故归入分类学，并预注册未来可能的同类/异类事故：每类给先行指标（爆炸前可观测）
> 和防线（爆炸前部署），避免下一场事故仍然靠运气被发现。

## 元原则

**同一错误出现两次，就改系统而不是改输出。**
每一类事故 = 一个先行指标（爆炸前可观测）+ 一道自动防线（爆炸前部署）+ 一个人工兜底（自动防线失效时）。

---

## FMEA 矩阵（按影响排序）

| # | 未来事故 | 根因类 | 先行指标（哨兵检查） | 自动防线 | 人工兜底 | Owner |
|---|---|---|---|---|---|---|
| 1 | **评测合法性缺陷**（自评分/真值漂移/场景过拟合） | 评测集由系统作者构造且真值自注 | 哨兵日跑回归 hitRate≠100% | 真值锚定公开事故复盘+公开反模式文档 | 引入外部评测者交叉标注 | 项目 Owner |
| 2 | **成本失控**（token 烧穿/免费额度耗尽） | LLM 调用无预算上限；限流缺口 | budget-burn 哨兵 ≥80% WARN / ≥80% ALARM | 预算账本 CAS + 日熔断 503 | 平台后台硬限额双保险 | 技术 Owner |
| 3 | **可用性雪崩**（LLM 持续超时→降级率飙升→用户体验崩塌） | 上游持续不稳/限流/下架 | upstream-stability 降级率 ≥30% WARN / ≥60% ALARM | HeuristicAgent 自动降级（无 key 不白屏） | runbook：切换 LLM 供应商 | 技术 Owner |
| 4 | **数据泄露**（MCP /mcp 暴露事故数据无鉴权） | MCP 端点无鉴权即可调 | 部署前渗透测试（当前 127.0.0.1 绑定=暂无风险，公网部署前必须加鉴权） | 前端只监听 localhost；生产部署加 token | 审计日志 | 安全 Owner |
| 5 | **跨服务失联**（trace-observatory 下线→Feign 超时→Agent 工具降级） | 微服务依赖单点 | feign-health 哨兵 WARN | 工具返回结构化降级（不阻断调查） | runbook：重启对端服务 | 技术 Owner |
| 6 | **缓存失效雪崩**（Redis 挂→全部回源→延迟上升） | Redis 单点无持久化 | cache-health 哨兵 WARN | RedisCache 自动 no-op（降级直查） | runbook：重启 Redis + config set requirepass | 技术 Owner |
| 7 | **Agent 行为退化**（模型版本升级/供应商变更→结论质量下降） | LLM 供应商静默变更模型 | 日跑回归 hitRate 下降（哨兵①同源） | eval 回归必跑；模型版本记录 | 切换模型供应商 | 项目 Owner |
| 8 | **内存泄漏/资源耗尽**（长时间运行 JVM 堆溢出） | 代码缺陷/泄漏 | JVM 监控（未建——依赖外部 APM） | JVM -Xmx 上限 + 容器重启 | runbook：OOM 诊断 | 技术 Owner |
| 9 | **并发竞态**（多线程/共享状态冲突） | CAS 循环/原子操作设计缺陷 | 并发单测（200 线程零超卖断言） | CAS 循环+AtomicLong 设计 | 代码审查 | 技术 Owner |
| 10 | **队列饱和**（RabbitMQ/本地队列满→429 拒绝） | 消费速度 < 生产速度 | 队列深度看板（/api/ingest/stats） | 队列满 429 舱壁 | runbook：扩容消费者 | 技术 Owner |

---

## 今天的「自评分」事故归类

**分类：#1 评测合法性缺陷**
**根因：** 评测场景由系统作者构造，真值由系统作者注入，评分由系统作者执行——三重角色重合。
**修复（已完成）：**
1. 真值锚定公开事故复盘（GitHub/Cloudflare/SRE Book），非自建标答
2. golden set JSONL 带 `groundTruthSource` 字段，贯穿到评测报告每一行
3. `docs/ground-truth-sources.md` 公开来源对照表

**残留风险：**
- 公开复盘只覆盖已知故障型——未知故障型（未知未知）无法预注册
- 场景数量（20）相对真实生产场景仍偏少——每次真实事故复盘应追加场景入回归集
- LLM-as-judge 与被评 Agent 共用同一模型——双盲/异模型 judge 是下一轮升级方向

---

## 哨兵检查项（`GET /api/sentinel`）

| 检查名 | 对应未来事故 | 阈值 | 动作 |
|---|---|---|---|
| eval-regression | #1 评测合法性 | hitRate < 100% → ALARM | 排查最近改动 |
| upstream-stability | #3 可用性雪崩 | 降级率 ≥30% WARN / ≥60% ALARM | 查 NIM 状态 |
| cache-health | #6 缓存失效 | Redis unavailable → WARN | 重启 Redis |
| budget-burn | #2 成本失控 | 已用 ≥80% → ALARM | 熔断/扩容 |
| feign-health | #5 跨服务失联 | 不可达 → WARN | 重启 trace-observatory |
