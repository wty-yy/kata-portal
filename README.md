<div align="center">
  <h1>Kata Portal</h1>
  <p><strong>Unified mobile-first PWA gateway, live status dashboard, and keep-alive workspace for self-hosted web services</strong></p>
  <p><strong>🌎 English</strong>&nbsp;&nbsp;·&nbsp;&nbsp;<a href="README.zh-CN.md">🇨🇳 中文</a></p>
  <p>
    <a href="#kata-ai-tool-stack"><img src="https://img.shields.io/badge/Kata_AI_Tool_Stack-Portal-2563EB?style=flat-square&logo=stackblitz&logoColor=white" alt="Kata AI Tool Stack"></a>
    <img src="https://img.shields.io/badge/OS-Linux-334155?style=flat-square&logo=linux&logoColor=white" alt="OS: Linux">
    <img src="https://img.shields.io/badge/Node.js-20%2B-339933?style=flat-square&logo=nodedotjs&logoColor=white" alt="Node.js 20+">
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-16A34A?style=flat-square" alt="License: MIT"></a>
  </p>
</div>

Unified portal and entry point for the **Kata AI Tool Stack**, providing a zero-npm-dependency Node.js 20+ web gateway with automatic host resolution across LAN / ZeroTier / Tailscale, HTTP/TCP service probing, listening-port discovery, and a keep-alive iframe workspace with PWA mobile support.

## Preview

<table>
  <tr>
    <th width="76%">Desktop</th>
    <th width="24%">Mobile</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/desktop-en.png" alt="Desktop portal preview (English)" height="420"></td>
    <td align="center"><img src="docs/assets/mobile-en.png" alt="Mobile portal preview (English)" height="420"></td>
  </tr>
</table>

## Features

- **Adaptive host routing & PWA install**: Resolves service URLs dynamically from the host IP used to open the portal (LAN, ZeroTier, Tailscale, or localhost), lists all reachable host URLs in a route sheet, and installs as a standalone mobile PWA.
- **Live telemetry & service probing**: Displays host name, online ratio, 1-minute load average, and memory usage alongside cached HTTP/TCP availability and latency badges for every configured service.
- **Direct & keep-alive workspace modes**: Opens services either in new browser tabs (`Direct`) or inside persistent iframe tabs (`Workspace`) with a bottom dock for pinned apps, reload, and external pop-out.
- **Port auto-discovery & CRUD management**: Scans listening web ports via `ss -tlnp`, probes HTTP titles and frame-embedding headers, and persists service additions, edits, reordering, and deletions atomically to `services.json`.
- **Bilingual responsive UI**: Supports built-in English/Chinese (`EN` / `中文`) language switching (single-button toggle, `?lang=en` / `?lang=zh-CN`, `localStorage`, and browser auto-detection) and single-button light/dark theme switching across desktop and mobile viewports.

## Kata AI Tool Stack

Full workstation setup & deployment walkthrough (all 7 repositories, SnappyMail Docker, and Linux dotfiles): [My AI Setup](https://wty-yy.top/posts/47853/).

| Repository | Description |
| --- | --- |
| [`kata-portal`](https://github.com/wty-yy/kata-portal) | Unified mobile-first PWA gateway, live status dashboard, and keep-alive workspace for self-hosted web services |
| [`kata-training-pulse`](https://github.com/wty-yy/kata-training-pulse) | Multi-server GPU training telemetry console with Shadow Fork read-only AI progress analysis and human intervention tracking |
| [`kata-agent-monitor`](https://github.com/wty-yy/kata-agent-monitor) | Multi-host tmux AI Agent web console with Inbox Zero triage, native conversation enrichment, and interactive xterm.js terminals |
| [`kata-feishu-agent`](https://github.com/wty-yy/kata-feishu-agent) | Headless Feishu (Lark) WebSocket bridge and scoped MCP server for orchestrating local Antigravity CLI (`agy`) sessions, multi-agent Swarms, and Cloud Docs |
| [`kata-memory-hub`](https://github.com/wty-yy/kata-memory-hub) | Private multi-device AI conversation archive with SQLite WAL/FTS5 full-text search, client-side redaction, and traffic guardrails |
| [`kata-cloud-monitor`](https://github.com/wty-yy/kata-cloud-monitor) | Pay-as-you-go cloud public egress dashboard with nftables per-service cost ledger and EasyTier mesh peer telemetry |
| [`kata-token-usage`](https://github.com/wty-yy/kata-token-usage) | Multi-user, multi-device AI token usage hub, public dashboard, quota window tracker, and headless collector |

## Quick Start

Requires Node.js `>= 20.0.0` (no external npm packages required). On Linux, `ss` (`iproute2`) enables listening-port auto-discovery.

```bash
# Clone the repository
git clone https://github.com/wty-yy/kata-portal.git
cd kata-portal

# Seed your local service catalog from the sanitized example (git-ignored)
cp services.example.json services.json

# Start on 0.0.0.0:1109 by default
npm start

# Or bind to localhost with a custom port and config path
PORTAL_HOST=127.0.0.1 PORTAL_PORT=1109 PORTAL_CONFIG_PATH=./services.json npm start
```

Open `http://127.0.0.1:1109` or `http://<LAN_OR_OVERLAY_IP>:1109` in a desktop or mobile browser.

### Run as a `systemd` User Service

Copy [deploy/pc-portal.service.example](deploy/pc-portal.service.example), adjust paths if needed, and enable the background service:

```bash
mkdir -p ~/.config/systemd/user
cp deploy/pc-portal.service.example ~/.config/systemd/user/pc-portal.service
systemctl --user daemon-reload
systemctl --user enable --now pc-portal.service
```

## Configuration

Runtime configuration lives in `services.json` (git-ignored; schema shown in [services.example.json](services.example.json)) and can be edited either manually or from the web UI.

| Variable | Default | Description |
| --- | --- | --- |
| `PORTAL_HOST` | `0.0.0.0` | HTTP bind address; set to `127.0.0.1` for localhost-only access |
| `PORTAL_PORT` | `1109` | HTTP listening port |
| `PORTAL_CONFIG_PATH` | `./services.json` | Path to the runtime service catalog JSON (alias: `CONFIG_PATH`) |

## Layout & Key Endpoints

- `src/server.mjs`: Native Node.js HTTP server, HTTP/TCP service prober, `ss -tlnp` port discovery, atomic config persistence, and REST APIs.
- `public/`: Build-free static frontend (`index.html`, `i18n.js`, `app.js`, `app.css`, `manifest.webmanifest`, `sw.js`, and PWA icons).
- `scripts/generate-icons.mjs`: Zero-dependency PNG icon generator for `public/icon-192.png` and `public/icon-512.png`.
- `deploy/pc-portal.service.example`: Parameterized `systemd --user` unit template for persistent background execution.
- `tests/`: Built-in `node:test` suites covering server APIs, config validation/CRUD, and i18n dictionary integrity.

Key endpoints include `GET /api/health`, `GET /api/status` (supports `?fresh=1`), `GET /api/bootstrap`, `GET /api/discover`, `POST /api/services`, `PUT /api/services/:id`, `DELETE /api/services/:id`, and `POST /api/services/reorder`.
