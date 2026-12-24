import { describe, it, before, after } from 'node:test';
import assert from 'node:assert/strict';
import fsp from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import {
  DEFAULT_TITLE,
  buildPairingUri,
  createPortalServer,
  extractHtmlTitle,
  getNetworkInterfaces,
  loadConfig,
  sanitizeServiceInput,
  saveConfig,
  slugifyId,
} from '../src/server.mjs';
import { encodeQrMatrix, getQrCapacity, renderQrSvg } from '../public/qr.js';

describe('portal helpers', () => {
  it('slugifies service names and falls back cleanly', () => {
    assert.equal(slugifyId('Training Pulse', 3800), 'training-pulse');
    assert.equal(slugifyId('  Agent   Monitor!! ', 3789), 'agent-monitor');
    assert.equal(slugifyId('中文服务', 8080), 'svc-8080');
  });

  it('extracts normalized HTML titles', () => {
    assert.equal(extractHtmlTitle('<html><head><title>  Kata   Portal </title></head></html>'), 'Kata Portal');
    assert.equal(extractHtmlTitle('<html><body>No title</body></html>'), null);
  });

  it('validates and normalizes service inputs', () => {
    const localSvc = sanitizeServiceInput({
      name: 'Training Pulse',
      port: '3800',
      path: 'dashboard',
      group: 'core',
      icon: 'cpu',
      pinned: true,
      embeddable: true,
    });
    assert.equal(localSvc.id, 'training-pulse');
    assert.equal(localSvc.port, 3800);
    assert.equal(localSvc.path, '/dashboard');
    assert.equal(localSvc.group, 'core');
    assert.equal(localSvc.icon, 'cpu');
    assert.equal(localSvc.pinned, true);

    const extSvc = sanitizeServiceInput({
      name: 'Docs',
      customUrl: 'https://example.com/docs?v=1',
      group: 'invalid-group',
      icon: 'invalid-icon',
    });
    assert.equal(extSvc.customUrl, 'https://example.com/docs?v=1');
    assert.equal(extSvc.protocol, 'https');
    assert.equal(extSvc.port, 443);
    assert.equal(extSvc.group, 'tools');
    assert.equal(extSvc.icon, 'globe');

    assert.throws(() => sanitizeServiceInput({ name: '', port: 8080 }), /Service name is required/);
    assert.throws(() => sanitizeServiceInput({ name: 'Bad Port', port: 70000 }), /Port must be an integer/);
    assert.throws(
      () => sanitizeServiceInput({ name: 'Bad URL', customUrl: 'ftp://example.com' }),
      /only supports http:\/\/ or https:\/\//,
    );
  });

  it('detects EasyTier interfaces ahead of ZeroTier, Tailscale, and LAN', () => {
    const fakeIfaces = {
      lo: [{ family: 'IPv4', internal: true, address: '127.0.0.1' }],
      docker0: [{ family: 'IPv4', internal: false, address: '172.17.0.1' }],
      'br-abc': [{ family: 'IPv4', internal: false, address: '172.18.0.1' }],
      veth123: [{ family: 'IPv4', internal: false, address: '169.254.1.1' }],
      Mihomo: [{ family: 'IPv4', internal: false, address: '198.18.0.1' }],
      eth0: [
        { family: 'IPv6', internal: false, address: 'fe80::1' },
        { family: 'IPv4', internal: false, address: '192.168.1.50' },
      ],
      tailscale0: [{ family: 'IPv4', internal: false, address: '100.64.0.12' }],
      zt3jabcd: [{ family: 'IPv4', internal: false, address: '10.144.0.8' }],
      easytier0: [{ family: 'IPv4', internal: false, address: '10.11.11.2' }],
      ET1: [{ family: 'IPv4', internal: false, address: '10.11.12.9' }],
      wg0: [{ family: 'IPv4', internal: false, address: '10.200.0.1' }],
    };

    const result = getNetworkInterfaces(1109, fakeIfaces);
    assert.deepEqual(
      result.map((r) => [r.iface, r.kind, r.label, r.priority, r.portalUrl]),
      [
        ['easytier0', 'easytier', 'EasyTier (easytier0)', 8, 'http://10.11.11.2:1109'],
        ['ET1', 'easytier', 'EasyTier (ET1)', 8, 'http://10.11.12.9:1109'],
        ['zt3jabcd', 'zerotier', 'ZeroTier (zt3jabcd)', 10, 'http://10.144.0.8:1109'],
        ['tailscale0', 'tailscale', 'Tailscale (tailscale0)', 15, 'http://100.64.0.12:1109'],
        ['eth0', 'lan', 'LAN (eth0)', 20, 'http://192.168.1.50:1109'],
        ['wg0', 'other', 'wg0', 50, 'http://10.200.0.1:1109'],
      ],
    );
  });

  it('builds compact priority-sorted kataportal://pair URIs', () => {
    const uri = buildPairingUri('Kata Portal', [
      { address: '192.168.1.10', priority: 20, portalUrl: 'http://192.168.1.10:1109' },
      { address: '10.11.11.2', priority: 8, portalUrl: 'http://10.11.11.2:1109' },
      { address: '10.144.0.5', priority: 10, portalUrl: 'http://10.144.0.5:1109' },
      { address: '10.11.11.2', priority: 8, portalUrl: 'http://10.11.11.2:1109' },
    ]);
    assert.equal(
      uri,
      'kataportal://pair?title=Kata%20Portal&urls=http://10.11.11.2:1109,http://10.144.0.5:1109,http://192.168.1.10:1109',
    );
    const parsed = new URL(uri);
    assert.equal(parsed.protocol, 'kataportal:');
    assert.equal(parsed.hostname, 'pair');
    assert.equal(parsed.searchParams.get('title'), 'Kata Portal');
    assert.deepEqual(parsed.searchParams.get('urls').split(','), [
      'http://10.11.11.2:1109',
      'http://10.144.0.5:1109',
      'http://192.168.1.10:1109',
    ]);
  });
});

describe('pure-JS QR encoder (public/qr.js)', () => {
  it('encodes valid QR matrices across versions 1..10 with finder, timing, and dark module', () => {
    assert.equal(getQrCapacity(1, 'M'), 14);
    assert.equal(getQrCapacity(1, 'L'), 17);
    assert.equal(getQrCapacity(10, 'M'), 213);
    assert.equal(getQrCapacity(10, 'L'), 271);

    const shortQr = encodeQrMatrix('Hello', { ecc: 'M' });
    assert.equal(shortQr.version, 1);
    assert.equal(shortQr.ecc, 'M');
    assert.equal(shortQr.size, 21);
    assert.equal(shortQr.modules.length, 21);
    assert.equal(shortQr.modules[0].length, 21);

    // Top-left 7x7 finder outer ring and 3x3 center
    assert.equal(shortQr.modules[0][0], true);
    assert.equal(shortQr.modules[1][1], false);
    assert.equal(shortQr.modules[3][3], true);
    assert.equal(shortQr.modules[7][0], false); // separator

    // Fixed dark module at (4*v + 9, 8)
    assert.equal(shortQr.modules[4 * shortQr.version + 9][8], true);

    // Timing pattern alternating on row 6 and col 6
    for (let i = 8; i < shortQr.size - 8; i += 1) {
      assert.equal(shortQr.modules[6][i], i % 2 === 0);
      assert.equal(shortQr.modules[i][6], i % 2 === 0);
    }

    // Multi-block V7+ and auto-fallback from M to L above 213 bytes
    const pairingPayload =
      'kataportal://pair?title=Kata%20Portal&urls=http://10.11.11.2:1109,http://10.144.0.8:1109,http://192.168.1.50:1109';
    const pairQr = encodeQrMatrix(pairingPayload);
    assert.ok(pairQr.version >= 6 && pairQr.version <= 10);
    assert.equal(pairQr.size, 17 + pairQr.version * 4);
    assert.equal(pairQr.modules[4 * pairQr.version + 9][8], true);

    const longFallback = encodeQrMatrix('x'.repeat(240));
    assert.equal(longFallback.version, 10);
    assert.equal(longFallback.ecc, 'L');
    assert.equal(longFallback.size, 57);

    assert.throws(() => encodeQrMatrix('x'.repeat(300)), RangeError);
  });

  it('renders a clean black-on-white SVG with 4-module quiet zone', () => {
    const uri = 'kataportal://pair?title=Kata%20Portal&urls=http://10.11.11.2:1109';
    const qr = encodeQrMatrix(uri);
    const expectedViewBox = qr.size + 8;
    const svg = renderQrSvg(uri, { label: 'Pairing QR' });

    assert.match(svg, /^<svg xmlns="http:\/\/www\.w3\.org\/2000\/svg"/);
    assert.match(svg, new RegExp(`viewBox="0 0 ${expectedViewBox} ${expectedViewBox}"`));
    assert.match(svg, /shape-rendering="crispEdges"/);
    assert.match(svg, /aria-label="Pairing QR"/);
    assert.match(svg, new RegExp(`<rect width="${expectedViewBox}" height="${expectedViewBox}" fill="#FFFFFF"\/>`));
    assert.match(svg, /<path d="M\d+ \d+h\d+v1h-\d+z.*?" fill="#000000"\/>/);
    assert.match(svg, /<\/svg>$/);
  });
});

describe('portal HTTP API and persistence', () => {
  let tmpDir;
  let configPath;
  let server;
  let baseUrl;
  let probeCalls = 0;

  before(async () => {
    tmpDir = await fsp.mkdtemp(path.join(os.tmpdir(), 'kata-portal-test-'));
    configPath = path.join(tmpDir, 'services.json');

    await saveConfig(
      {
        title: 'Kata Portal',
        subtitle: 'Test Gateway',
        services: [
          {
            id: 'training-pulse',
            name: 'Training Pulse',
            description: 'GPU training console',
            port: 3800,
            path: '/',
            protocol: 'http',
            group: 'core',
            icon: 'cpu',
            pinned: true,
            embeddable: true,
          },
        ],
      },
      configPath,
    );

    server = createPortalServer({
      configPath,
      port: 0,
      statusCacheTtlMs: 5000,
      probeServiceFn: async (svc) => {
        probeCalls += 1;
        return {
          online: svc.port !== 6080,
          statusCode: svc.port !== 6080 ? 200 : null,
          latencyMs: svc.port !== 6080 ? 7 : null,
          probeType: 'http',
        };
      },
      getSystemStatsFn: async () => ({
        hostname: 'test-node',
        uptimeSec: 3600,
        cpus: 8,
        load1: 0.25,
        load5: 0.3,
        memUsedGB: 8.5,
        memTotalGB: 32.0,
        memPercent: 27,
        portalPort: 1109,
      }),
      getNetworkInterfacesFn: () => [
        {
          iface: 'eth0',
          address: '192.0.2.10',
          kind: 'lan',
          label: 'LAN (eth0)',
          priority: 20,
          portalUrl: 'http://192.0.2.10:1109',
        },
        {
          iface: 'easytier0',
          address: '10.11.11.2',
          kind: 'easytier',
          label: 'EasyTier (easytier0)',
          priority: 8,
          portalUrl: 'http://10.11.11.2:1109',
        },
      ],
      discoverPortsFn: async () => [
        {
          port: 9090,
          processName: 'node',
          bind: '0.0.0.0',
          isHttp: true,
          statusCode: 200,
          title: 'Metrics UI',
          embeddable: true,
          latencyMs: 5,
        },
      ],
    });

    await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
    const addr = server.address();
    baseUrl = `http://127.0.0.1:${addr.port}`;
  });

  after(async () => {
    server.closeAllConnections?.();
    await new Promise((resolve) => server.close(resolve));
    await fsp.rm(tmpDir, { recursive: true, force: true });
  });

  it('falls back cleanly when config file is missing', async () => {
    const missing = await loadConfig(path.join(tmpDir, 'nonexistent.json'));
    assert.equal(missing.title, DEFAULT_TITLE);
    assert.deepEqual(missing.services, []);
  });

  it('serves /api/health, /api/status caching, and /api/discover', async () => {
    const healthRes = await fetch(`${baseUrl}/api/health`);
    assert.equal(healthRes.status, 200);
    const health = await healthRes.json();
    assert.equal(health.ok, true);
    assert.ok(health.port > 0);

    const status1 = await (await fetch(`${baseUrl}/api/status`)).json();
    assert.equal(status1.title, 'Kata Portal');
    assert.equal(status1.services.length, 1);
    assert.equal(status1.services[0].status.online, true);
    const callsAfterFirst = probeCalls;

    await fetch(`${baseUrl}/api/bootstrap`);
    assert.equal(probeCalls, callsAfterFirst, 'should reuse cached status within TTL');

    await fetch(`${baseUrl}/api/status?fresh=1`);
    assert.equal(probeCalls, callsAfterFirst + 1, 'fresh=1 should bypass cache');

    const disc = await (await fetch(`${baseUrl}/api/discover`)).json();
    assert.equal(disc.discovered.length, 1);
    assert.equal(disc.discovered[0].port, 9090);
  });

  it('serves GET /api/pairing with priority-sorted endpoints and compact pairingUri', async () => {
    const res = await fetch(`${baseUrl}/api/pairing`);
    assert.equal(res.status, 200);
    const data = await res.json();

    assert.equal(data.version, 1);
    assert.equal(data.title, 'Kata Portal');
    assert.equal(data.subtitle, 'Test Gateway');
    assert.ok(Number.isInteger(data.port) && data.port > 0);
    assert.equal(data.endpoints.length, 2);
    assert.equal(data.endpoints[0].kind, 'easytier');
    assert.equal(data.endpoints[0].priority, 8);
    assert.equal(data.endpoints[1].kind, 'lan');
    assert.equal(
      data.pairingUri,
      'kataportal://pair?title=Kata%20Portal&urls=http://10.11.11.2:1109,http://192.0.2.10:1109',
    );
  });

  it('supports full service CRUD, duplicate ID handling, reorder, and validation', async () => {
    // Create
    const createRes = await fetch(`${baseUrl}/api/services`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        name: 'Training Pulse',
        port: 3802,
        group: 'tools',
        icon: 'activity',
      }),
    });
    assert.equal(createRes.status, 201);
    const created = await createRes.json();
    assert.equal(created.service.id, 'training-pulse-2');
    assert.equal(created.services.length, 2);

    // Invalid create
    const badRes = await fetch(`${baseUrl}/api/services`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: 'Broken', port: 0 }),
    });
    assert.equal(badRes.status, 400);

    // Update
    const updateRes = await fetch(`${baseUrl}/api/services/training-pulse-2`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        name: 'Cloud Monitor',
        port: 8081,
        group: 'tools',
        icon: 'activity',
        description: 'Uptime tracker',
      }),
    });
    assert.equal(updateRes.status, 200);
    const updated = await updateRes.json();
    assert.equal(updated.service.name, 'Cloud Monitor');
    assert.equal(updated.service.port, 8081);

    // Reorder
    const reorderRes = await fetch(`${baseUrl}/api/services/reorder`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ids: ['training-pulse-2', 'training-pulse'] }),
    });
    assert.equal(reorderRes.status, 200);
    const reordered = await reorderRes.json();
    assert.deepEqual(
      reordered.services.map((s) => s.id),
      ['training-pulse-2', 'training-pulse'],
    );

    // Delete
    const delRes = await fetch(`${baseUrl}/api/services/training-pulse-2`, { method: 'DELETE' });
    assert.equal(delRes.status, 200);
    const afterDel = await delRes.json();
    assert.deepEqual(
      afterDel.services.map((s) => s.id),
      ['training-pulse'],
    );

    // 404 on unknown
    const notFound = await fetch(`${baseUrl}/api/services/missing-svc`, { method: 'DELETE' });
    assert.equal(notFound.status, 404);
  });

  it('serves static assets cleanly and blocks path traversal', async () => {
    const indexRes = await fetch(`${baseUrl}/`);
    assert.equal(indexRes.status, 200);
    const html = await indexRes.text();
    assert.match(html, /id="lang-toggle"/);
    assert.match(html, /id="theme-toggle"/);

    const i18nRes = await fetch(`${baseUrl}/i18n.js`);
    assert.equal(i18nRes.status, 200);
    assert.match(i18nRes.headers.get('content-type') || '', /javascript/);

    const qrRes = await fetch(`${baseUrl}/qr.js`);
    assert.equal(qrRes.status, 200);
    assert.match(qrRes.headers.get('content-type') || '', /javascript/);

    const manifestRes = await fetch(`${baseUrl}/manifest.webmanifest`);
    assert.equal(manifestRes.status, 200);
    const manifest = await manifestRes.json();
    assert.equal(manifest.name, 'Kata Portal');

    const traversalRes = await fetch(`${baseUrl}/..%2fsrc/server.mjs`);
    assert.ok(traversalRes.status === 403 || traversalRes.status === 404);

    const badMethod = await fetch(`${baseUrl}/api/health`, { method: 'PATCH' });
    assert.equal(badMethod.status, 405);
  });
});
