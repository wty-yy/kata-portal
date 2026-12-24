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

该仓库为 **Kata AI Tool Stack** 的统一主面板与入口，提供零 npm 依赖的 Node.js 20+ 网页网关，支持按 EasyTier / ZeroTier / Tailscale / 局域网自动解析访问主机、HTTP/TCP 存活探测、监听端口自动发现、离线二维码扫码配对、带移动端 PWA 安装体验的保活 iframe 工作台，以及零 GMS 依赖的原生 Android 伴侣客户端。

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

- **自适应路由、扫码配对与 PWA 安装**：自动识别 EasyTier（`easytier*` / `et*`，最高优先级）、ZeroTier、Tailscale 与局域网网卡并动态拼接服务链接；网络面板内置零依赖离线配对二维码（`GET /api/pairing` -> `kataportal://pair?...`），同时支持手机浏览器一键添加到主屏幕。
- **原生 Android 伴侣客户端（零 GMS）**：内置 Kotlin + Jetpack Compose 客户端（`io.katastack.portal`），采用类微信 3 标签架构（`终端` / `发现` / `我`）、LRU 多 WebView 会话池与默认开启的后台自动暂停省流省电、左滑关闭保活会话、默认全屏选项、多线路并发探测优选、CameraX + ZXing 离线扫码配对与内置 GitHub Releases 自动更新。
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

## Android 客户端

[`android/`](android) 目录包含原生 Android 伴侣客户端（包名 `io.katastack.portal`，`minSdk 26` / `targetSdk 35` / `compileSdk 36`），基于 Kotlin、Jetpack Compose、Material 3、OkHttp、DataStore、CameraX 与 ZXing 构建，**完全零 Google Play Services（GMS）依赖**，可直接运行于各类国产 Android ROM。

<table>
  <tr>
    <th width="33.3%">终端</th>
    <th width="33.3%">发现</th>
    <th width="33.3%">我</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/android-terminals-zh.png" alt="Android 终端页预览（中文深色模式）" height="420"></td>
    <td align="center"><img src="docs/assets/android-discover-zh.png" alt="Android 发现页预览（中文深色模式）" height="420"></td>
    <td align="center"><img src="docs/assets/android-me-zh.png" alt="Android 设置页预览（中文深色模式）" height="420"></td>
  </tr>
</table>

- **类微信 3 标签结构**：包含「终端」（置顶与分组服务列表、运行中徽章与线路切换）、「发现」（主机遥测与端口扫描）与「我」（多线路管理、主题/语言、WebView 保活与全屏偏好、受信任证书及应用更新）。
- **多 WebView 会话池、左滑关闭、挖孔全屏适配与后台自动暂停**：在 LRU 池中保留已打开页面的状态与 Cookie；支持在「终端」列表与页内顶栏「快速切换器」中左滑关闭单个运行中会话、开启默认全屏模式并适配挖孔屏（竖屏全屏下保留状态栏可见并自动采样融合当前网页顶部边缘背景色），并**默认开启「后台标签自动暂停」**以省电省流（需要后台持续流式刷新时可随时关闭）。
- **多线路并发优选与离线扫码配对**：扫描门户网络面板中的配对二维码（或导入 `kataportal://pair?...` 链接）自动导入全部入口，并发探测并按 `EasyTier > ZeroTier > Tailscale > 局域网 > 自定义` 优先级自动切换最优线路。
- **内置 GitHub Releases 自动更新与 APK 安装器**：默认每天启动时静默检查 GitHub Releases（亦可在「我 → 关于与更新」手动检查），下载前校验 `SHA256SUMS.txt`，支持自定义下载镜像前缀（如 `https://gh-proxy.com/`），并通过 `FileProvider` 直接拉起系统安装界面。

### 本地构建与安装

需要 JDK 17/21（`JAVA_HOME`）与 Android SDK（`ANDROID_HOME`）：

```bash
# 运行 JVM 单元测试并构建 Debug APK
./scripts/build-android.sh debug

# 构建后通过 ADB 安装到已连接设备并直接启动
./scripts/build-android.sh debug --install --launch

# 构建混淆压缩后的 Release APK（支持可选 VERSION_NAME/VERSION_CODE 与 KEYSTORE_* 环境变量）
./scripts/build-android.sh release
```

### GitHub Actions 签名发布（Release APK）

[`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml) 自动执行零 GMS 依赖门禁、运行 `./gradlew testDebugUnitTest`、构建并上传 `kata-portal-android-debug` / `kata-portal-android-release` 产物。推送 `v*` 版本标签即可自动发布包含 `kata-portal-v<VERSION>.apk` 与 `SHA256SUMS.txt` 的 GitHub Release（也支持通过 `workflow_dispatch` 传入 `release_tag` 手动发布）：

```bash
git tag v1.0.0 && git push --tags
```

为保证后续应用内更新可直接覆盖安装而无需卸载重装，可生成固定 Release Keystore 并在仓库配置 4 个可选 GitHub Secrets（`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`；未配置时自动回退为 debug 签名）：

```bash
keytool -genkeypair -v -keystore kata-portal-release.jks -storetype PKCS12 \
  -keyalg RSA -keysize 2048 -validity 10000 -alias kata-portal
base64 < kata-portal-release.jks | tr -d '\n'
```

## 配置

运行期服务列表保存在 `services.json` 中（不会提交到仓库，字段结构见 [services.example.json](services.example.json)），可手工编辑或通过网页界面直接管理。

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `PORTAL_HOST` | `0.0.0.0` | HTTP 监听地址；仅本机使用时设为 `127.0.0.1` |
| `PORTAL_PORT` | `1109` | HTTP 监听端口 |
| `PORTAL_CONFIG_PATH` | `./services.json` | 运行期服务列表 JSON 文件路径（别名：`CONFIG_PATH`） |

## 目录与主要接口

- `src/server.mjs`：原生 Node.js HTTP 服务端、EasyTier/ZeroTier/Tailscale/局域网接口识别、HTTP/TCP 探测、基于 `ss -tlnp` 的端口发现、配对 URI 生成、原子配置持久化与 REST API。
- `public/`：无构建静态前端（`index.html`、`i18n.js`、`qr.js`、`app.js`、`app.css`、`manifest.webmanifest`、`sw.js` 与 PWA 图标）。
- `android/`：零 GMS 原生 Android 客户端（Gradle Wrapper、Kotlin/Compose 3 标签界面、带后台自动暂停的 LRU WebView 池、多线路探测器、CameraX + ZXing 扫码、GitHub Releases 自动更新与 JVM 单元测试）。
- `scripts/generate-icons.mjs`：零依赖 PNG 图标生成脚本，用于生成 `public/icon-192.png` 与 `public/icon-512.png`。
- `scripts/build-android.sh`：Android APK 本地构建、单测、可选自定义签名与 ADB `--install` / `--launch` 辅助脚本。
- `.github/workflows/android-apk.yml`：GitHub Actions CI/Release 工作流（零 GMS 门禁、单测、固定 Keystore 签名及 `v*` 标签自动发布 APK + `SHA256SUMS.txt`）。
- `deploy/pc-portal.service.example`：参数化 `systemd --user` 单元模板，用于后台常驻运行。
- `tests/`：基于内置 `node:test` 的单元测试，覆盖服务端 API、EasyTier 识别、`/api/pairing`、`public/qr.js`、配置校验/CRUD 与双语词典完整性。

核心接口包括 `GET /api/health`、`GET /api/status`（支持 `?fresh=1`）、`GET /api/bootstrap`、`GET /api/pairing`、`GET /api/discover`、`POST /api/services`、`PUT /api/services/:id`、`DELETE /api/services/:id` 以及 `POST /api/services/reorder`。
