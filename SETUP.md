# SET UP — 从零到运行的完整步骤

> 目标：clone 后 5 分钟内看到 3D 大屏 + AI 调查结论。

## 前置条件

| 软件 | 版本 | 用途 | 检查命令 |
|---|---|---|---|
| JDK | 17+ | 编译与运行 | `java -version` |
| Maven | 3.9+ | 构建 | `mvn -version` |
| Node.js | 20+ | 前端构建 | `node -v` |
| Redis | 6+ | 缓存旁路（可选，不装不影响核心功能） | `redis-cli ping` |
| NVIDIA API Key | — | LLM 调用（可选，不设走启发式降级） | [build.nvidia.com](https://build.nvidia.com) 免费注册 |

## 步骤 1：克隆仓库

```bash
git clone https://github.com/YALI58/incident-commander.git
cd incident-commander
```

## 步骤 2：配置环境变量

```bash
cp .env.example .env
# 编辑 .env，填入 NIM_API_KEY
# 不填 NIM_API_KEY → Agent 自动降级启发式（功能完整但无 LLM 调查）
```

## 步骤 3：构建后端

```bash
cd backend
mvn -DskipTests package
# 产出: target/incident-commander-0.1.0.jar
```

## 步骤 4：启动后端

```bash
# 加载 .env 环境变量
export $(grep -v '^#' ../.env | xargs)
java -jar target/incident-commander-0.1.0.jar
# 服务启动在 :9300
```

验证：
```bash
curl http://localhost:9300/api/scenarios | python3 -m json.tool
# 应返回 20 个故障场景
```

## 步骤 5：构建前端

```bash
cd ../frontend
npm install
npm run build
# 产出: dist/
```

启动开发服务器（带 API 代理）：
```bash
npm run dev
# 服务启动在 :5173，/api 代理到 :9300
```

或用生产构建 + preview：
```bash
npm run preview
# 服务启动在 :4173，/api 代理到 :9300
```

## 步骤 6：打开大屏

浏览器打开 http://localhost:5173（或 :4173）

**你会看到：**
- 顶栏：场景下拉 + 「模拟事故并调查」按钮 + LIVE/DONE/STALE 徽章
- 左侧：3D 服务拓扑（5 节点 + 6 边 + 粒子流 + Bloom 发光）
- 右侧：调查时间轴 + Agent 步骤流 + 证据链
- 底部：图例（8 项视觉元素对照含义）

**操作：**
1. 选择一个场景（默认 sc-00）
2. 点「模拟事故并调查」
3. 等待 ~20s，看到 Agent 步骤流 + 证据链 + 结论卡
4. 点一条证据 → 3D 节点高亮 + 时间轴定位

## 步骤 7：跑测试

```bash
# 后端测试（20 场景检测 + Agent 降级 + Redis + 评测 harness）
cd backend && mvn test
# 期望: Tests run: N, Failures: 0

# 前端识图验收（DOM/几何/画布像素断言）
cd ../tests/e2e && npm i && npm run test:e2e
# 期望: 10+ passed, 0 failed
```

## 故障排查

| 症状 | 原因 | 修法 |
|---|---|---|
| 端口 9300 被占 | 其他进程占用 | `lsof -i :9300` 找到并 kill |
| Redis 连接失败 | Redis 未启动或密码不对 | `redis-cli ping` 验证；`config set requirepass ""` 清除密码 |
| LLM 调用超时 | NIM 限流（免费额度 40 RPM） | Agent 自动降级启发式，功能不损失 |
| 前端 /api 请求 404 | 后端未启动或端口不对 | 确认 :9300 health OK |
| 前端 3D 空白 | WebGL 不可用 | 用 `--use-gl=swiftshader` 启动 Chromium |
