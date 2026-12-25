# SIGNATURE.md — what makes this repo not-a-template

**Persona:** 值班 on-call 后端 / SRE
**Complaint (verbatim):** 「线上炸了，指标日志变更散在五个系统，我在群里喊人查了 40 分钟还没定位到根因——AI 能不能自己查完给我根因？」
**Design DNA:** Brutalism 暗色运维风 — bg `#0B0B10` / card `#1E1E23` / fg `#F8FAFC` / accent `#3B82F6` / alarm `#FF3333`；JetBrains Mono（数据 tabular）+ Noto Sans SC（标签）；4px 硬边；左 3D 舞台 + 右 360px 调查时间轴 + 顶 56px 告警条；受损节点脉冲 1Hz、事件入场 180ms
**Signature Move:** 事故时间轴即证据链 — 每条 AI 假设必须挂一条可点击证据（指标点/日志行/变更记录），点证据→3D 节点高亮 + 时间轴定位
**Signature lands at:** `frontend/src/scene/TopologyScene.tsx`（节点高亮）、`frontend/src/panel/Timeline.tsx`（证据链时间轴）、`frontend/src/panel/InvestigationPanel.tsx`（结论卡「证据 n 条」）
**Excluded defaults:** 聊天框当主界面、渐变 hero、默认 rounded-card 网格、紫色渐变、「AI 助手你好」人设
