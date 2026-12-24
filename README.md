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

Unified portal and entry point for the **Kata AI Tool Stack**, providing a zero-npm-dependency Node.js 20+ web gateway with automatic host resolution across EasyTier / ZeroTier / Tailscale / LAN, HTTP/TCP service probing, listening-port discovery, offline QR pairing, a keep-alive iframe workspace with PWA support, and a native zero-GMS Android companion app.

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

- **Adaptive host routing, QR pairing & PWA install**: Auto-detects EasyTier (`easytier*` / `et*`, highest priority), ZeroTier, Tailscale, and LAN endpoints, resolves service URLs dynamically from the active host, renders a zero-dependency scannable pairing QR code (`GET /api/pairing` -> `kataportal://pair?...`) in the Network sheet, and installs as a standalone mobile PWA.
- **Native Android companion app (zero GMS)**: Includes a Kotlin + Jetpack Compose Android app (`io.katastack.portal`) with a WeChat-style 3-tab layout (`Terminals` / `Discover` / `Me`), LRU multi-WebView pool with default-ON background auto-pause, swipe-left session close, default-fullscreen option, multi-route auto-selection, offline CameraX + ZXing QR pairing, and built-in GitHub Releases auto-update.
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

## Android Companion App

The [`android/`](android) directory contains the native Android client (`io.katastack.portal`, `minSdk 26`, `targetSdk 35`, `compileSdk 36`) built with Kotlin, Jetpack Compose, Material 3, OkHttp, DataStore, CameraX, and ZXing—with **zero Google Play Services (GMS)** dependencies for full compatibility across domestic Android ROMs.

<table>
  <tr>
    <th width="33.3%">Terminals</th>
    <th width="33.3%">Discover</th>
    <th width="33.3%">Me</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/android-terminals-en.png" alt="Android Terminals tab (English, dark mode)" height="420"></td>
    <td align="center"><img src="docs/assets/android-discover-en.png" alt="Android Discover tab (English, dark mode)" height="420"></td>
    <td align="center"><img src="docs/assets/android-me-en.png" alt="Android Me tab (English, dark mode)" height="420"></td>
  </tr>
</table>

- **WeChat-style 3-tab navigation**: `Terminals` (pinned + grouped service list, live session badges, and route switcher), `Discover` (host telemetry & port scanner), and `Me` (routes, theme, language, WebView pool/fullscreen preferences, trusted certs, and app updates).
- **Multi-WebView pool with swipe-left close, cutout-aware fullscreen & auto-pause**: Keeps open pages, scroll position, and cookies ready in an LRU pool with swipe-left-to-close in both the `Terminals` list and the in-service topbar Quick Switcher, an optional default-fullscreen mode with punch-hole cutout adaptation (keeps the status bar visible in portrait fullscreen while blending seamlessly into the live web page's top edge color), and **default-ON background WebView auto-pause** to save battery & traffic (toggleable OFF when uninterrupted background streams are desired).
- **Multi-route auto-selection & offline QR pairing**: Scans the QR code from Kata Portal's Network & Mobile Access sheet (or imports a `kataportal://pair?...` link), then probes all candidate routes concurrently with priority tie-breaking (`EasyTier > ZeroTier > Tailscale > LAN > Custom`).
- **Built-in GitHub Releases auto-update**: Silently checks GitHub Releases once daily (plus manual check in `Me -> About & Updates`), verifies `SHA256SUMS.txt`, supports an optional download mirror prefix (e.g. `https://gh-proxy.com/`), and launches the system APK installer via `FileProvider`.

### Build & Install Locally

Requires JDK 17/21 (`JAVA_HOME`) and Android SDK (`ANDROID_HOME`):

```bash
# Run JVM unit tests and build the debug APK
./scripts/build-android.sh debug

# Build, install to a connected ADB device, and launch
./scripts/build-android.sh debug --install --launch

# Build a minified release APK (supports optional VERSION_NAME/VERSION_CODE and KEYSTORE_* env vars)
./scripts/build-android.sh release
```

### Signed GitHub Releases CI

[`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml) enforces the zero-GMS dependency check, runs `./gradlew testDebugUnitTest`, builds debug/release APKs, and uploads `kata-portal-android-debug` and `kata-portal-android-release` artifacts. Pushing a semver tag publishes a GitHub Release with `kata-portal-v<VERSION>.apk` and `SHA256SUMS.txt` (also triggerable via `workflow_dispatch` with `release_tag`):

```bash
git tag v1.0.0 && git push --tags
```

To sign release APKs with a fixed keystore so in-app updates install cleanly over existing builds, generate a keystore once and configure 4 optional GitHub Repository Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`; omitted secrets fall back to debug signing):

```bash
keytool -genkeypair -v -keystore kata-portal-release.jks -storetype PKCS12 \
  -keyalg RSA -keysize 2048 -validity 10000 -alias kata-portal
base64 < kata-portal-release.jks | tr -d '\n'
```

## Configuration

Runtime configuration lives in `services.json` (git-ignored; schema shown in [services.example.json](services.example.json)) and can be edited either manually or from the web UI.

| Variable | Default | Description |
| --- | --- | --- |
| `PORTAL_HOST` | `0.0.0.0` | HTTP bind address; set to `127.0.0.1` for localhost-only access |
| `PORTAL_PORT` | `1109` | HTTP listening port |
| `PORTAL_CONFIG_PATH` | `./services.json` | Path to the runtime service catalog JSON (alias: `CONFIG_PATH`) |

## Layout & Key Endpoints

- `src/server.mjs`: Native Node.js HTTP server, EasyTier/ZeroTier/Tailscale/LAN interface detection, HTTP/TCP service prober, `ss -tlnp` port discovery, pairing URI builder, atomic config persistence, and REST APIs.
- `public/`: Build-free static frontend (`index.html`, `i18n.js`, `qr.js`, `app.js`, `app.css`, `manifest.webmanifest`, `sw.js`, and PWA icons).
- `android/`: Native zero-GMS Android companion app (Gradle Wrapper, Kotlin/Compose 3-tab UI, LRU WebView pool with auto-pause, route prober, CameraX + ZXing QR scanner, GitHub Releases auto-updater, and JVM unit tests).
- `scripts/generate-icons.mjs`: Zero-dependency PNG icon generator for `public/icon-192.png` and `public/icon-512.png`.
- `scripts/build-android.sh`: Local Android APK build, unit-test, optional custom signing, and ADB `--install` / `--launch` helper.
- `.github/workflows/android-apk.yml`: GitHub Actions CI/Release workflow enforcing zero-GMS checks, unit tests, fixed keystore signing, and signed GitHub Release APK + `SHA256SUMS.txt` publishing on `v*` tags.
- `deploy/pc-portal.service.example`: Parameterized `systemd --user` unit template for persistent background execution.
- `tests/`: Built-in `node:test` suites covering server APIs, EasyTier detection, `/api/pairing`, `public/qr.js`, config validation/CRUD, and i18n dictionary integrity.

Key endpoints include `GET /api/health`, `GET /api/status` (supports `?fresh=1`), `GET /api/bootstrap`, `GET /api/pairing`, `GET /api/discover`, `POST /api/services`, `PUT /api/services/:id`, `DELETE /api/services/:id`, and `POST /api/services/reorder`.
