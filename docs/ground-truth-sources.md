# 根因真值来源（回应「自建场景自评分」质疑）

评测的裁判不是自建标答——20 个场景的故障型各自锚定一份**公开事故复盘 / 公开反模式文档**：
场景模拟器只是把公开文档记载的故障模式在确定性条件下复现，Agent 必须独立找出复盘记载的根因。

| 故障型 | 公开来源 | 根因真值 |
|---|---|---|
| latency | GitHub 2018-10-21 事故复盘（github.blog/2018-10-21-october21-post-incident-analysis）：连接池耗尽级联 | MySQL 连接池耗尽 → db 延迟飙升 |
| errors | Circuit Breaker 模式（martinfowler.com/bliki/CircuitBreaker.html）：支付网关降级案例 | 支付网关熔断打开 → 错误率飙升 |
| cpu | Cloudflare 2019-07-02 事故复盘（blog.cloudflare.com）：正则回溯 CPU 耗尽 | gateway CPU 飙升触发保护 |
| deploy | Google SRE Book 第 8 章（sre.google/book）：发布策略与回归防护 | 部署回归 → 错误率+延迟双升 |

注入的只是「故障在确定性条件下的复现」，真值（根因）由公开文档定义——评测器不再"既当运动员又当裁判"。
