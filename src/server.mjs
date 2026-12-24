import http from 'node:http';
import https from 'node:https';
import net from 'node:net';
import fs from 'node:fs';
import fsp from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';

const execFileAsync = promisify(execFile);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT_DIR = path.resolve(__dirname, '..');

export const DEFAULT_TITLE = 'Kata Portal';
export const DEFAULT_SUBTITLE = 'Unified Gateway for Self-Hosted Web Services';

const DEFAULT_PUBLIC_DIR = path.join(ROOT_DIR, 'public');
const DEFAULT_CONFIG_PATH =
  process.env.PORTAL_CONFIG_PATH || process.env.CONFIG_PATH || path.join(ROOT_DIR, 'services.json');
const DEFAULT_HOST = process.env.PORTAL_HOST || '0.0.0.0';
const DEFAULT_PORT = Number.parseInt(process.env.PORTAL_PORT || '1109', 10);

const PROBE_TIMEOUT_MS = 1500;
const EXTERNAL_PROBE_TIMEOUT_MS = 3500;
const STATUS_CACHE_TTL_MS = 3000;
const MAX_BODY_BYTES = 64 * 1024;

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
  '.txt': 'text/plain; charset=utf-8',
};

export const VALID_GROUPS = new Set(['core', 'tools', 'desktop', 'other']);
export const VALID_ICONS = new Set([
  'terminal',
  'activity',
  'chart',
  'calendar',
  'mail',
  'monitor',
  'globe',
  'server',
  'cpu',
  'database',
  'code',
  'folder',
  'wrench',
]);

const BASE_IGNORE_DISCOVERY_PORTS = [
  22, 53, 80, 139, 443, 445, 5900, 5901, 5902, 7890, 9993, 9994, 21118,
];

function sendJson(res, statusCode, data) {
  const body = JSON.stringify(data);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'Content-Length': Buffer.byteLength(body),
  });
  res.end(body);
}

function sendError(res, statusCode, message) {
  sendJson(res, statusCode, { error: message });
}

async function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        reject(new Error('Request body too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        const raw = Buffer.concat(chunks).toString('utf-8').trim();
        resolve(raw ? JSON.parse(raw) : {});
      } catch {
        reject(new Error('Invalid JSON payload'));
      }
    });
    req.on('error', reject);
  });
}

export async function loadConfig(configPath = DEFAULT_CONFIG_PATH) {
  try {
    const raw = await fsp.readFile(configPath, 'utf-8');
    const parsed = JSON.parse(raw);
    if (!parsed || !Array.isArray(parsed.services)) {
      throw new Error('Malformed services.json');
    }
    return {
      title: typeof parsed.title === 'string' && parsed.title.trim() ? parsed.title.trim() : DEFAULT_TITLE,
      subtitle: typeof parsed.subtitle === 'string' ? parsed.subtitle.trim() : DEFAULT_SUBTITLE,
      services: parsed.services,
    };
  } catch (err) {
    if (err.code === 'ENOENT') {
      console.warn(`[portal] Config not found at ${configPath}; starting with empty service list.`);
    } else {
      console.error('[portal] Failed to load services.json:', err.message);
    }
    return {
      title: DEFAULT_TITLE,
      subtitle: DEFAULT_SUBTITLE,
      services: [],
    };
  }
}

export async function saveConfig(config, configPath = DEFAULT_CONFIG_PATH) {
  await fsp.mkdir(path.dirname(configPath), { recursive: true });
  const tmpPath = `${configPath}.tmp.${process.pid}.${Date.now()}`;
  const content = `${JSON.stringify(config, null, 2)}\n`;
  await fsp.writeFile(tmpPath, content, 'utf-8');
  await fsp.rename(tmpPath, configPath);
}

export function slugifyId(name, fallbackPort) {
  const base = String(name || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 32);
  if (base) return base;
  return `svc-${fallbackPort || Date.now().toString(36)}`;
}

export function sanitizeServiceInput(input, existingId = null) {
  const name = String(input?.name ?? '').trim();
  if (!name || name.length > 60) {
    throw new Error('Service name is required and must be 60 characters or fewer');
  }

  const description = String(input?.description ?? '').trim().slice(0, 140);
  const customUrlRaw = String(input?.customUrl ?? '').trim();
  let customUrl = '';
  let port = null;
  let protocol = input?.protocol === 'https' ? 'https' : 'http';
  let svcPath = String(input?.path ?? '/').trim() || '/';

  if (customUrlRaw) {
    let parsedUrl;
    try {
      parsedUrl = new URL(customUrlRaw);
    } catch {
      throw new Error('Invalid custom URL; must start with http:// or https://');
    }
    if (parsedUrl.protocol !== 'http:' && parsedUrl.protocol !== 'https:') {
      throw new Error('Custom URL only supports http:// or https://');
    }
    customUrl = parsedUrl.toString();
    protocol = parsedUrl.protocol === 'https:' ? 'https' : 'http';
    port = parsedUrl.port ? Number.parseInt(parsedUrl.port, 10) : protocol === 'https' ? 443 : 80;
    svcPath = `${parsedUrl.pathname}${parsedUrl.search}${parsedUrl.hash}` || '/';
  } else {
    port = Number.parseInt(String(input?.port ?? ''), 10);
    if (!Number.isInteger(port) || port < 1 || port > 65535) {
      throw new Error('Port must be an integer between 1 and 65535');
    }
    if (!svcPath.startsWith('/')) {
      svcPath = `/${svcPath}`;
    }
  }

  const group = VALID_GROUPS.has(input?.group) ? input.group : 'tools';
  const icon = VALID_ICONS.has(input?.icon) ? input.icon : 'globe';
  const pinned = Boolean(input?.pinned);
  const embeddable = input?.embeddable === undefined ? true : Boolean(input.embeddable);

  const svc = {
    id: existingId || slugifyId(name, port),
    name,
    description,
    port,
    path: svcPath,
    protocol,
    group,
    icon,
    pinned,
    embeddable,
  };
  if (customUrl) {
    svc.customUrl = customUrl;
  }
  return svc;
}

export function getNetworkInterfaces(port = DEFAULT_PORT, ifaces = os.networkInterfaces()) {
  const list = [];

  for (const [name, entries] of Object.entries(ifaces || {})) {
    if (!entries) continue;
    for (const entry of entries) {
      if (entry.family !== 'IPv4' || entry.internal) continue;
      if (name.startsWith('docker') || name.startsWith('br-') || name.startsWith('veth') || name === 'Mihomo') {
        continue;
      }

      let kind = 'other';
      let label = name;
      let priority = 50;

      if (/^(easytier|et\d)/i.test(name)) {
        kind = 'easytier';
        label = `EasyTier (${name})`;
        priority = 8;
      } else if (name.startsWith('zt')) {
        kind = 'zerotier';
        label = `ZeroTier (${name})`;
        priority = 10;
      } else if (name.startsWith('tailscale')) {
        kind = 'tailscale';
        label = `Tailscale (${name})`;
        priority = 15;
      } else if (/^(en|eth|wl)/.test(name)) {
        kind = 'lan';
        label = `LAN (${name})`;
        priority = 20;
      }

      list.push({
        iface: name,
        address: entry.address,
        kind,
        label,
        priority,
        portalUrl: `http://${entry.address}:${port}`,
      });
    }
  }

  list.sort((a, b) => a.priority - b.priority || a.address.localeCompare(b.address));
  return list;
}

export function buildPairingUri(title = DEFAULT_TITLE, endpoints = []) {
  const sorted = [...endpoints].sort(
    (a, b) =>
      (a?.priority ?? 50) - (b?.priority ?? 50) ||
      String(a?.address || '').localeCompare(String(b?.address || '')),
  );
  const urls = [];
  const seen = new Set();
  for (const ep of sorted) {
    const portalUrl = String(ep?.portalUrl || '').trim();
    if (portalUrl && !seen.has(portalUrl)) {
      seen.add(portalUrl);
      urls.push(portalUrl);
    }
  }
  const encodedTitle = encodeURIComponent(String(title || DEFAULT_TITLE).trim() || DEFAULT_TITLE);
  const compactUrls = urls
    .map((u) => u.replace(/[&#%?+\s]/g, (ch) => encodeURIComponent(ch)))
    .join(',');
  return `kataportal://pair?title=${encodedTitle}&urls=${compactUrls}`;
}

export async function getSystemStats(port = DEFAULT_PORT) {
  const totalMem = os.totalmem();
  let availMem = os.freemem();

  try {
    const meminfo = await fsp.readFile('/proc/meminfo', 'utf-8');
    const match = meminfo.match(/^MemAvailable:\s+(\d+)\s+kB/m);
    if (match) {
      availMem = Number.parseInt(match[1], 10) * 1024;
    }
  } catch {
    // Fallback to os.freemem()
  }

  const usedMem = Math.max(0, totalMem - availMem);
  const load = os.loadavg();

  return {
    hostname: os.hostname(),
    uptimeSec: Math.floor(os.uptime()),
    cpus: os.cpus().length,
    load1: Number(load[0].toFixed(2)),
    load5: Number(load[1].toFixed(2)),
    memUsedGB: Number((usedMem / 1024 ** 3).toFixed(1)),
    memTotalGB: Number((totalMem / 1024 ** 3).toFixed(1)),
    memPercent: Math.round((usedMem / totalMem) * 100),
    portalPort: port,
  };
}

function tcpProbe(host, port, timeoutMs) {
  return new Promise((resolve) => {
    const start = performance.now();
    const socket = net.createConnection({ host, port });
    let done = false;

    const finish = (online) => {
      if (done) return;
      done = true;
      socket.destroy();
      resolve({
        online,
        latencyMs: Math.max(1, Math.round(performance.now() - start)),
      });
    };

    socket.setTimeout(timeoutMs);
    socket.once('connect', () => finish(true));
    socket.once('timeout', () => finish(false));
    socket.once('error', () => finish(false));
  });
}

export function extractHtmlTitle(html) {
  const match = String(html || '').match(/<title[^>]*>([^<]{1,120})<\/title>/i);
  return match ? match[1].replace(/\s+/g, ' ').trim() : null;
}

function httpProbe(targetUrl, timeoutMs) {
  return new Promise((resolve) => {
    const start = performance.now();
    let parsed;
    try {
      parsed = new URL(targetUrl);
    } catch {
      resolve({ online: false, statusCode: null, latencyMs: null, title: null });
      return;
    }

    const client = parsed.protocol === 'https:' ? https : http;
    let settled = false;
    let req = null;

    const finish = (result) => {
      if (settled) return;
      settled = true;
      clearTimeout(hardTimer);
      resolve(result);
    };

    const hardTimer = setTimeout(() => {
      if (req) req.destroy();
      finish({ online: false, statusCode: null, latencyMs: null, title: null });
    }, timeoutMs);

    req = client.request(
      parsed,
      {
        method: 'GET',
        timeout: timeoutMs,
        rejectUnauthorized: false,
        headers: {
          'User-Agent': 'Kata-Portal-Probe/1.0',
          Accept: 'text/html,application/json;q=0.9,*/*;q=0.8',
          Connection: 'close',
        },
      },
      (res) => {
        const latencyMs = Math.max(1, Math.round(performance.now() - start));
        const statusCode = res.statusCode || 0;
        const xfo = String(res.headers['x-frame-options'] || '').toLowerCase();
        const csp = String(res.headers['content-security-policy'] || '').toLowerCase();
        const blockedByFrame =
          xfo.includes('deny') ||
          xfo.includes('sameorigin') ||
          /frame-ancestors\s+[^;]*'none'/.test(csp);

        let bodyPreview = '';
        const finishWithBody = () => {
          finish({
            online: statusCode > 0 && statusCode < 500,
            statusCode,
            latencyMs,
            title: extractHtmlTitle(bodyPreview),
            frameBlocked: blockedByFrame,
          });
        };

        res.on('data', (chunk) => {
          if (settled) return;
          bodyPreview += chunk.toString('utf-8');
          if (bodyPreview.length >= 4096 || /<\/title>/i.test(bodyPreview)) {
            finishWithBody();
            req.destroy();
          }
        });
        res.once('end', finishWithBody);
        res.once('close', finishWithBody);
        res.once('error', finishWithBody);
      },
    );

    req.on('timeout', () => {
      req.destroy();
      finish({ online: false, statusCode: null, latencyMs: null, title: null });
    });

    req.on('error', () => {
      finish({ online: false, statusCode: null, latencyMs: null, title: null });
    });

    req.end();
  });
}

export async function probeService(svc) {
  if (svc.customUrl) {
    const res = await httpProbe(svc.customUrl, EXTERNAL_PROBE_TIMEOUT_MS);
    return {
      online: res.online,
      statusCode: res.statusCode,
      latencyMs: res.latencyMs,
      probeType: 'http',
    };
  }

  const proto = svc.protocol === 'https' ? 'https' : 'http';
  const svcPath = svc.path && svc.path.startsWith('/') ? svc.path : '/';
  const localUrl = `${proto}://127.0.0.1:${svc.port}${svcPath}`;
  const httpRes = await httpProbe(localUrl, PROBE_TIMEOUT_MS);

  if (httpRes.online) {
    return {
      online: true,
      statusCode: httpRes.statusCode,
      latencyMs: httpRes.latencyMs,
      probeType: 'http',
    };
  }

  const tcpRes = await tcpProbe('127.0.0.1', svc.port, 500);
  return {
    online: tcpRes.online,
    statusCode: httpRes.statusCode,
    latencyMs: tcpRes.online ? tcpRes.latencyMs : null,
    probeType: tcpRes.online ? 'tcp' : 'http',
  };
}

export function createPortalServer(options = {}) {
  const configPath = options.configPath || DEFAULT_CONFIG_PATH;
  const publicDir = options.publicDir || DEFAULT_PUBLIC_DIR;
  const configuredPort = Number.isInteger(options.port) ? options.port : DEFAULT_PORT;
  const statusCacheTtlMs =
    typeof options.statusCacheTtlMs === 'number' ? options.statusCacheTtlMs : STATUS_CACHE_TTL_MS;

  const probeServiceFn = options.probeServiceFn || probeService;
  const getSystemStatsFn = options.getSystemStatsFn || (() => getSystemStats(getEffectivePort()));
  const getNetworkInterfacesFn =
    options.getNetworkInterfacesFn || (() => getNetworkInterfaces(getEffectivePort()));

  let statusCache = {
    timestamp: 0,
    payload: null,
  };

  let server;

  function getEffectivePort() {
    const addr = server?.address?.();
    if (addr && typeof addr === 'object' && Number.isInteger(addr.port)) {
      return addr.port;
    }
    return configuredPort;
  }

  async function saveAndInvalidate(config) {
    await saveConfig(config, configPath);
    statusCache = { timestamp: 0, payload: null };
  }

  async function buildStatusPayload(forceFresh = false) {
    const now = Date.now();
    if (!forceFresh && statusCache.payload && now - statusCache.timestamp < statusCacheTtlMs) {
      return statusCache.payload;
    }

    const [config, system] = await Promise.all([loadConfig(configPath), getSystemStatsFn()]);
    const networkInterfaces = await getNetworkInterfacesFn();

    const probedServices = await Promise.all(
      config.services.map(async (svc) => {
        const probe = await probeServiceFn(svc);
        return {
          ...svc,
          status: probe,
        };
      }),
    );

    const payload = {
      title: config.title,
      subtitle: config.subtitle,
      services: probedServices,
      networkInterfaces,
      system,
      checkedAt: new Date().toISOString(),
    };

    statusCache = { timestamp: now, payload };
    return payload;
  }

  async function defaultDiscoverPorts() {
    const config = await loadConfig(configPath);
    const configuredPorts = new Set(
      config.services.filter((s) => !s.customUrl && Number.isInteger(s.port)).map((s) => s.port),
    );
    const ignorePorts = new Set([...BASE_IGNORE_DISCOVERY_PORTS, getEffectivePort()]);
    const candidates = new Map();

    try {
      const { stdout } = await execFileAsync('ss', ['-tlnp'], { timeout: 2500 });
      const lines = stdout.split('\n').slice(1);
      const ifaces = await getNetworkInterfacesFn();
      const allowedHosts = new Set(['0.0.0.0', '*', '[::]', '::', ...ifaces.map((n) => n.address)]);

      for (const line of lines) {
        if (!line.trim()) continue;
        const parts = line.trim().split(/\s+/);
        if (parts.length < 4) continue;
        const localAddr = parts[3];
        const procField = parts.slice(5).join(' ');

        const lastColon = localAddr.lastIndexOf(':');
        if (lastColon === -1) continue;
        const hostPart = localAddr.slice(0, lastColon);
        const port = Number.parseInt(localAddr.slice(lastColon + 1), 10);

        if (!Number.isInteger(port) || port < 1 || port > 65535) continue;
        if (ignorePorts.has(port) || configuredPorts.has(port)) continue;
        if (!allowedHosts.has(hostPart)) continue;

        const procMatch = procField.match(/"([^"]+)"/);
        const processName = procMatch ? procMatch[1] : '';
        if (['rygel', 'code', 'agy', 'ssh', 'adb'].includes(processName)) continue;

        if (!candidates.has(port)) {
          candidates.set(port, { port, processName, bind: hostPart });
        }
      }
    } catch (err) {
      console.warn('[portal] ss discovery failed:', err.message);
    }

    const results = await Promise.all(
      Array.from(candidates.values()).map(async (item) => {
        const probe = await httpProbe(`http://127.0.0.1:${item.port}/`, 900);
        return {
          port: item.port,
          processName: item.processName || 'service',
          bind: item.bind,
          isHttp: Boolean(probe.statusCode),
          statusCode: probe.statusCode,
          title: probe.title,
          embeddable: !probe.frameBlocked,
          latencyMs: probe.latencyMs,
        };
      }),
    );

    return results.filter((r) => r.isHttp).sort((a, b) => a.port - b.port);
  }

  const discoverPortsFn = options.discoverPortsFn || defaultDiscoverPorts;

  async function serveStatic(req, res, pathname) {
    const relPath = pathname === '/' ? '/index.html' : pathname;
    let decodedPath;
    try {
      decodedPath = decodeURIComponent(relPath);
    } catch {
      res.writeHead(400);
      res.end('Bad Request');
      return;
    }

    const safePath = path.resolve(publicDir, `.${decodedPath}`);
    if (!safePath.startsWith(publicDir + path.sep) && safePath !== publicDir) {
      res.writeHead(403);
      res.end('Forbidden');
      return;
    }

    try {
      const stat = await fsp.stat(safePath);
      if (!stat.isFile()) {
        res.writeHead(404);
        res.end('Not Found');
        return;
      }

      const ext = path.extname(safePath).toLowerCase();
      const contentType = MIME_TYPES[ext] || 'application/octet-stream';
      const cacheControl =
        ext === '.png' || ext === '.svg' || ext === '.ico' ? 'public, max-age=86400' : 'no-cache';

      res.writeHead(200, {
        'Content-Type': contentType,
        'Content-Length': stat.size,
        'Cache-Control': cacheControl,
        'X-Content-Type-Options': 'nosniff',
      });

      if (req.method === 'HEAD') {
        res.end();
        return;
      }

      fs.createReadStream(safePath).pipe(res);
    } catch {
      res.writeHead(404);
      res.end('Not Found');
    }
  }

  async function handleRequest(req, res) {
    const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    const { pathname } = url;

    if (pathname === '/api/health' && req.method === 'GET') {
      sendJson(res, 200, { ok: true, port: getEffectivePort(), ts: Date.now() });
      return;
    }

    if ((pathname === '/api/status' || pathname === '/api/bootstrap') && req.method === 'GET') {
      const fresh = url.searchParams.get('fresh') === '1';
      const payload = await buildStatusPayload(fresh);
      sendJson(res, 200, payload);
      return;
    }

    if (pathname === '/api/pairing' && req.method === 'GET') {
      const [config, rawEndpoints] = await Promise.all([
        loadConfig(configPath),
        getNetworkInterfacesFn(),
      ]);
      const endpoints = [...rawEndpoints].sort(
        (a, b) =>
          (a?.priority ?? 50) - (b?.priority ?? 50) ||
          String(a?.address || '').localeCompare(String(b?.address || '')),
      );
      const port = getEffectivePort();
      const pairingUri = buildPairingUri(config.title, endpoints);
      sendJson(res, 200, {
        version: 1,
        title: config.title,
        subtitle: config.subtitle,
        port,
        endpoints,
        pairingUri,
      });
      return;
    }

    if (pathname === '/api/discover' && req.method === 'GET') {
      const discovered = await discoverPortsFn();
      sendJson(res, 200, { discovered, checkedAt: new Date().toISOString() });
      return;
    }

    if (pathname === '/api/services' && req.method === 'POST') {
      try {
        const body = await readJsonBody(req);
        const config = await loadConfig(configPath);
        const newSvc = sanitizeServiceInput(body);

        let candidateId = newSvc.id;
        let suffix = 2;
        while (config.services.some((s) => s.id === candidateId)) {
          candidateId = `${newSvc.id}-${suffix++}`;
        }
        newSvc.id = candidateId;

        config.services.push(newSvc);
        await saveAndInvalidate(config);
        const payload = await buildStatusPayload(true);
        sendJson(res, 201, { service: newSvc, ...payload });
      } catch (err) {
        sendError(res, 400, err.message);
      }
      return;
    }

    if (pathname === '/api/services/reorder' && req.method === 'POST') {
      try {
        const body = await readJsonBody(req);
        if (!Array.isArray(body?.ids)) {
          sendError(res, 400, 'ids array required');
          return;
        }
        const config = await loadConfig(configPath);
        const byId = new Map(config.services.map((s) => [s.id, s]));
        const reordered = [];
        for (const id of body.ids) {
          if (byId.has(id)) {
            reordered.push(byId.get(id));
            byId.delete(id);
          }
        }
        for (const leftover of byId.values()) {
          reordered.push(leftover);
        }
        config.services = reordered;
        await saveAndInvalidate(config);
        const payload = await buildStatusPayload(true);
        sendJson(res, 200, payload);
      } catch (err) {
        sendError(res, 400, err.message);
      }
      return;
    }

    const serviceMatch = pathname.match(/^\/api\/services\/([a-zA-Z0-9_-]+)$/);
    if (serviceMatch) {
      const targetId = serviceMatch[1];

      if (req.method === 'PUT') {
        try {
          const body = await readJsonBody(req);
          const config = await loadConfig(configPath);
          const idx = config.services.findIndex((s) => s.id === targetId);
          if (idx === -1) {
            sendError(res, 404, 'Service not found');
            return;
          }
          const updated = sanitizeServiceInput(body, targetId);
          config.services[idx] = updated;
          await saveAndInvalidate(config);
          const payload = await buildStatusPayload(true);
          sendJson(res, 200, { service: updated, ...payload });
        } catch (err) {
          sendError(res, 400, err.message);
        }
        return;
      }

      if (req.method === 'DELETE') {
        const config = await loadConfig(configPath);
        const before = config.services.length;
        config.services = config.services.filter((s) => s.id !== targetId);
        if (config.services.length === before) {
          sendError(res, 404, 'Service not found');
          return;
        }
        await saveAndInvalidate(config);
        const payload = await buildStatusPayload(true);
        sendJson(res, 200, payload);
        return;
      }
    }

    if (req.method === 'GET' || req.method === 'HEAD') {
      await serveStatic(req, res, pathname);
      return;
    }

    res.writeHead(405);
    res.end('Method Not Allowed');
  }

  server = http.createServer((req, res) => {
    handleRequest(req, res).catch((err) => {
      console.error('[portal] Unhandled request error:', err);
      if (!res.headersSent) {
        sendError(res, 500, 'Internal Server Error');
      }
    });
  });

  return server;
}

const isMainModule =
  Boolean(process.argv[1]) && path.resolve(process.argv[1]) === path.resolve(__filename);

if (isMainModule) {
  const server = createPortalServer({
    configPath: DEFAULT_CONFIG_PATH,
    publicDir: DEFAULT_PUBLIC_DIR,
    port: DEFAULT_PORT,
  });

  server.listen(DEFAULT_PORT, DEFAULT_HOST, () => {
    console.log(`[portal] Kata Portal listening on http://${DEFAULT_HOST}:${DEFAULT_PORT}`);
  });

  for (const sig of ['SIGINT', 'SIGTERM']) {
    process.on(sig, () => {
      server.closeAllConnections?.();
      server.close(() => process.exit(0));
      setTimeout(() => process.exit(0), 2000).unref();
    });
  }
}
