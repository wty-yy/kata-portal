<div align="center">
  <h1>Kata Portal</h1>
  <p><strong>自托管网页服务统一 PWA 门户、实时在线状态面板与保活内嵌工作台</strong></p>
  <p><a href="README.md">🌎 English</a>&nbsp;&nbsp;·&nbsp;&nbsp;<strong>🇨🇳 中文</strong></p>
  <p>
    <a href="#kata-ai-tool-stack"><img src="https://img.shields.io/badge/Kata_AI_Tool_Stack-Portal-2563EB?style=flat-square&logo=stackblitz&logoColor=white" alt="Kata AI Tool Stack"></a>
    <img src="https://img.shields.io/badge/OS-Linux-334155?style=flat-square&logo=linux&logoColor=white" alt="OS: Linux">
    <img src="https://img.shields.io/badge/Node.js-20%2B-339933?style=flat-square&logo=nodedotjs&logoColor=white" alt="Node.js 20+">
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-16A34A?style=flat-square" alt="License: MIT"></a>
  </p>
</div>

该仓库为 **Kata AI Tool Stack** 的统一主面板与入口，提供零 npm 依赖的 Node.js 20+ 网页网关，支持按局域网 / ZeroTier / Tailscale 自动解析访问主机、HTTP/TCP 存活探测、监听端口自动发现，以及带移动端 PWA 安装体验的保活 iframe 工作台。

## 界面预览

<table>
  <tr>
    <th width="76%">桌面端</th>
    <th width="24%">移动端</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/desktop-zh.png" alt="桌面端门户预览（中文）" height="420"></td>
    <td align="center"><img src="docs/assets/mobile-zh.png" alt="移动端门户预览（中文）" height="420"></td>
  </tr>
</table>

## 核心特性

- **自适应路由与 PWA 安装**：自动跟随当前访问门户的主机 IP（局域网、ZeroTier、Tailscale 或本机）拼接服务链接，在网络面板中集中展示可用入口，并支持手机端一键添加到主屏幕。
- **主机遥测与服务探测**：实时展示主机名、在线统计、1 分钟负载与内存占用，并为每项服务提供带短时缓存的 HTTP/TCP 在线状态与延迟徽章。
- **直达与工作台双模式**：支持新标签页打开（`直达`）或内嵌多标签保活切换（`工作台`），底部快捷栏提供固定服务切换、页面重载与外部浏览器打开。
- **端口自动发现与服务管理**：通过 `ss -tlnp` 扫描未收录的本机监听 Web 端口，自动探测网页标题与内嵌安全头，并以原子写入方式将增删改与排序持久化到 `services.json`。
- **中英双语响应式界面**：内置中/英文界面切换（顶栏单按钮切换、`?lang=zh-CN` / `?lang=en`、`localStorage` 记忆与浏览器语言自动识别）及单按钮亮暗主题切换，适配桌面与移动端视口。

## Kata AI Tool Stack

完整主机搭建与串联指南（涵盖全部 7 个仓库、SnappyMail 邮箱与 Linux 基础环境配置）：[My AI Setup](https://wty-yy.top/posts/47853/)。

| 仓库 | 说明 |
| --- | --- |
| [`kata-portal`](https://github.com/wty-yy/kata-portal) | 自托管网页服务统一 PWA 门户、实时在线状态面板与保活内嵌工作台 |
| [`kata-training-pulse`](https://github.com/wty-yy/kata-training-pulse) | 多服务器 GPU 训练监控控制台，支持 Shadow Fork 只读 AI 进度分析与人工介入调度 |
| [`kata-agent-monitor`](https://github.com/wty-yy/kata-agent-monitor) | 多主机 tmux AI Agent 统一监控控制台，支持 Inbox Zero 优先待看队列、原生会话增强与 xterm.js 交互终端 |
| [`kata-feishu-agent`](https://github.com/wty-yy/kata-feishu-agent) | 面向 Antigravity CLI（`agy`）的无头飞书（Lark）长连接桥接与分级鉴权 MCP 服务，支持多 Agent Swarm 协作、目标监督与云文档自动化 |
| [`kata-memory-hub`](https://github.com/wty-yy/kata-memory-hub) | 私有跨设备 AI 对话记忆归档中心，内置 SQLite WAL/FTS5 全文检索、端侧脱敏与流量护栏 |
| [`kata-cloud-monitor`](https://github.com/wty-yy/kata-cloud-monitor) | 按量计费云服务器公网出站监控看板，内置 nftables 按服务计费账本与 EasyTier 组网节点遥测 |
| [`kata-token-usage`](https://github.com/wty-yy/kata-token-usage) | 多用户多设备 AI Token 用量聚合中心、公开仪表盘、配额重置窗口追踪与无界面采集器 |

## 快速开始

运行环境需要 Node.js `>= 20.0.0`（无需安装任何外部 npm 依赖）；在 Linux 上依赖 `ss`（`iproute2`）以启用本机端口自动发现。

```bash
# 克隆仓库
git clone https://github.com/wty-yy/kata-portal.git
cd kata-portal

# 从示例模板生成本地服务列表（已被 .gitignore 忽略）
cp services.example.json services.json

# 默认监听 0.0.0.0:1109
npm start

# 或自定义绑定地址、端口与配置文件路径
PORTAL_HOST=127.0.0.1 PORTAL_PORT=1109 PORTAL_CONFIG_PATH=./services.json npm start
```

启动后在桌面或手机浏览器中打开 `http://127.0.0.1:1109` 或 `http://<LAN_OR_OVERLAY_IP>:1109` 即可使用。

### 作为 `systemd` 用户服务运行

复制 [deploy/pc-portal.service.example](deploy/pc-portal.service.example) 并按需调整路径后启用后台常驻服务：

```bash
mkdir -p ~/.config/systemd/user
cp deploy/pc-portal.service.example ~/.config/systemd/user/pc-portal.service
systemctl --user daemon-reload
systemctl --user enable --now pc-portal.service
```

## 配置

运行期服务列表保存在 `services.json` 中（不会提交到仓库，字段结构见 [services.example.json](services.example.json)），可手工编辑或通过网页界面直接管理。

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `PORTAL_HOST` | `0.0.0.0` | HTTP 监听地址；仅本机使用时设为 `127.0.0.1` |
| `PORTAL_PORT` | `1109` | HTTP 监听端口 |
| `PORTAL_CONFIG_PATH` | `./services.json` | 运行期服务列表 JSON 文件路径（别名：`CONFIG_PATH`） |

## 目录与主要接口

- `src/server.mjs`：原生 Node.js HTTP 服务端、HTTP/TCP 探测、基于 `ss -tlnp` 的端口发现、原子配置持久化与 REST API。
- `public/`：无构建静态前端（`index.html`、`i18n.js`、`app.js`、`app.css`、`manifest.webmanifest`、`sw.js` 与 PWA 图标）。
- `scripts/generate-icons.mjs`：零依赖 PNG 图标生成脚本，用于生成 `public/icon-192.png` 与 `public/icon-512.png`。
- `deploy/pc-portal.service.example`：参数化 `systemd --user` 单元模板，用于后台常驻运行。
- `tests/`：基于内置 `node:test` 的单元测试，覆盖服务端 API、配置校验/CRUD 与双语词典完整性。

核心接口包括 `GET /api/health`、`GET /api/status`（支持 `?fresh=1`）、`GET /api/bootstrap`、`GET /api/discover`、`POST /api/services`、`PUT /api/services/:id`、`DELETE /api/services/:id` 以及 `POST /api/services/reorder`。
