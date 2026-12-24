import {
  applyDomI18n,
  getLocale,
  initLocale,
  localizeBackendMessage,
  setLocale,
  t,
} from './i18n.js';
import { renderQrSvg } from './qr.js';

const GROUP_KEYS = ['core', 'tools', 'desktop', 'other'];

const ICONS = {
  terminal: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="4 17 10 11 4 5"/><line x1="12" y1="19" x2="20" y2="19"/></svg>',
  activity: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg>',
  chart: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="20" x2="18" y2="10"/><line x1="12" y1="20" x2="12" y2="4"/><line x1="6" y1="20" x2="6" y2="14"/><line x1="2" y1="20" x2="22" y2="20"/></svg>',
  calendar: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="18" rx="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/></svg>',
  mail: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-10 7L2 7"/></svg>',
  monitor: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/></svg>',
  globe: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><line x1="2" y1="12" x2="22" y2="12"/><path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"/></svg>',
  server: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="8" rx="2"/><rect x="2" y="13" width="20" height="8" rx="2"/><line x1="6" y1="7" x2="6.01" y2="7"/><line x1="6" y1="17" x2="6.01" y2="17"/></svg>',
  cpu: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="4" width="16" height="16" rx="2"/><rect x="9" y="9" width="6" height="6"/><path d="M9 1v3M15 1v3M9 20v3M15 20v3M20 9h3M20 14h3M1 9h3M1 14h3"/></svg>',
  database: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><ellipse cx="12" cy="5" rx="9" ry="3"/><path d="M21 12c0 1.66-4 3-9 3s-9-1.34-9-3"/><path d="M3 5v14c0 1.66 4 3 9 3s9-1.34 9-3V5"/></svg>',
  code: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="16 18 22 12 16 6"/><polyline points="8 6 2 12 8 18"/></svg>',
  folder: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>',
  wrench: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"/></svg>',
};

const EDIT_ICON = '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="8" cy="3.5" r="1"/><circle cx="8" cy="8" r="1"/><circle cx="8" cy="12.5" r="1"/></svg>';
const SUN_ICON = '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="3"/><path d="M8 1.5v1.3M8 13.2v1.3M1.5 8h1.3M13.2 8h1.3M3.4 3.4l.9.9M11.7 11.7l.9.9M12.6 3.4l-.9.9M4.3 11.7l-.9.9"/></svg>';
const MOON_ICON = '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M13.2 10.2A5.5 5.5 0 0 1 5.8 2.8a5.5 5.5 0 1 0 7.4 7.4Z"/></svg>';

const STORAGE_KEYS = {
  theme: 'pc_portal_theme',
  mode: 'pc_portal_mode',
  hostOverride: 'pc_portal_host_override',
};

const state = {
  data: null,
  pairingData: null,
  pairingUri: '',
  mode: readStorage(STORAGE_KEYS.mode) === 'workspace' ? 'workspace' : 'direct',
  hostOverride: readStorage(STORAGE_KEYS.hostOverride) || '',
  inWorkspace: false,
  activeWorkspaceId: null,
  openFrameIds: new Set(),
  frameMap: new Map(),
  selectedIcon: 'globe',
  editingServiceId: null,
  deleteConfirmTimer: null,
  toastTimer: null,
  copyFeedbackTimer: null,
  modalCloseTimers: new Map(),
  workspaceCloseTimer: null,
  hasInitialRendered: false,
  refreshing: false,
};

const els = {
  homeView: document.getElementById('home-view'),
  workspaceView: document.getElementById('workspace-view'),
  portalTitle: document.getElementById('portal-title'),
  hostPill: document.getElementById('host-pill'),
  hostDot: document.getElementById('host-dot'),
  hostLabel: document.getElementById('host-label'),
  modeSegmented: document.getElementById('mode-segmented'),
  segIndicator: document.getElementById('seg-indicator'),
  langToggle: document.getElementById('lang-toggle'),
  themeToggle: document.getElementById('theme-toggle'),
  btnWorkspaceTheme: document.getElementById('btn-workspace-theme'),
  btnAdd: document.getElementById('btn-add'),
  btnRefresh: document.getElementById('btn-refresh'),
  teleHost: document.getElementById('tele-host'),
  teleOnlineDot: document.getElementById('tele-online-dot'),
  teleOnline: document.getElementById('tele-online'),
  teleLoad: document.getElementById('tele-load'),
  teleMem: document.getElementById('tele-mem'),
  servicesContainer: document.getElementById('services-container'),
  lastChecked: document.getElementById('last-checked'),
  btnNetworkFooter: document.getElementById('btn-network-footer'),
  resumeBar: document.getElementById('workspace-resume-bar'),
  resumeLabel: document.getElementById('resume-label'),
  btnResumeWorkspace: document.getElementById('btn-resume-workspace'),
  workspaceFrames: document.getElementById('workspace-frames'),
  dockTabs: document.getElementById('dock-tabs'),
  btnBackHome: document.getElementById('btn-back-home'),
  btnFrameReload: document.getElementById('btn-frame-reload'),
  btnFrameExternal: document.getElementById('btn-frame-external'),
  networkModal: document.getElementById('network-modal'),
  networkList: document.getElementById('network-list'),
  pairingQrContainer: document.getElementById('pairing-qr-container'),
  pairingRoutesSummary: document.getElementById('pairing-routes-summary'),
  pairingUriPreview: document.getElementById('pairing-uri-preview'),
  btnCopyPairing: document.getElementById('btn-copy-pairing'),
  serviceModal: document.getElementById('service-modal'),
  serviceModalTitle: document.getElementById('service-modal-title'),
  discoverSection: document.getElementById('discover-section'),
  btnDiscover: document.getElementById('btn-discover'),
  discoverResults: document.getElementById('discover-results'),
  serviceForm: document.getElementById('service-form'),
  fieldId: document.getElementById('field-id'),
  fieldName: document.getElementById('field-name'),
  fieldPort: document.getElementById('field-port'),
  fieldPath: document.getElementById('field-path'),
  fieldGroup: document.getElementById('field-group'),
  fieldDesc: document.getElementById('field-desc'),
  fieldCustomUrl: document.getElementById('field-custom-url'),
  fieldPinned: document.getElementById('field-pinned'),
  fieldEmbeddable: document.getElementById('field-embeddable'),
  iconPicker: document.getElementById('icon-picker'),
  formError: document.getElementById('form-error'),
  btnDeleteService: document.getElementById('btn-delete-service'),
  btnSaveService: document.getElementById('btn-save-service'),
  toast: document.getElementById('toast'),
};

function readStorage(key) {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function writeStorage(key, val) {
  try {
    if (val === null || val === '') {
      localStorage.removeItem(key);
    } else {
      localStorage.setItem(key, val);
    }
  } catch {
    // Ignore storage errors
  }
}

function prefersReducedMotion() {
  return Boolean(window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches);
}

function showToast(msg) {
  clearTimeout(state.toastTimer);
  els.toast.textContent = msg;
  els.toast.setAttribute('aria-hidden', 'false');
  els.toast.classList.add('is-visible');
  state.toastTimer = setTimeout(() => {
    els.toast.classList.remove('is-visible');
    els.toast.setAttribute('aria-hidden', 'true');
  }, 2400);
}

function getActiveHost() {
  return state.hostOverride || window.location.hostname || '127.0.0.1';
}

function buildServiceUrl(svc) {
  if (svc.customUrl) return svc.customUrl;
  const proto = svc.protocol === 'https' ? 'https' : 'http';
  const host = getActiveHost();
  const formattedHost = host.includes(':') && !host.startsWith('[') ? `[${host}]` : host;
  const portPart =
    (proto === 'http' && svc.port === 80) || (proto === 'https' && svc.port === 443)
      ? ''
      : `:${svc.port}`;
  const p = svc.path && svc.path.startsWith('/') ? svc.path : '/';
  return `${proto}://${formattedHost}${portPart}${p}`;
}

function formatIfaceLabel(net) {
  if (net.kind === 'easytier' && net.iface) {
    return t('network.ifaceEasytier', { iface: net.iface });
  }
  if (net.kind === 'zerotier' && net.iface) {
    return t('network.ifaceZerotier', { iface: net.iface });
  }
  if (net.kind === 'tailscale' && net.iface) {
    return t('network.ifaceTailscale', { iface: net.iface });
  }
  if (net.kind === 'lan' && net.iface) {
    return t('network.ifaceLan', { iface: net.iface });
  }
  return net.label || net.iface || net.address;
}

function buildFallbackPairingUri(title, endpoints = []) {
  const sorted = [...endpoints].sort(
    (a, b) =>
      (a?.priority ?? 50) - (b?.priority ?? 50) ||
      String(a?.address || '').localeCompare(String(b?.address || '')),
  );
  const urls = [];
  const seen = new Set();
  for (const ep of sorted) {
    const u = String(ep?.portalUrl || '').trim();
    if (u && !seen.has(u)) {
      seen.add(u);
      urls.push(u);
    }
  }
  if (urls.length === 0 && window.location?.origin) {
    urls.push(window.location.origin);
  }
  const safeTitle = encodeURIComponent(String(title || t('app.defaultTitle')).trim() || 'Kata Portal');
  const safeUrls = urls
    .map((u) => u.replace(/[&#%?+\s]/g, (ch) => encodeURIComponent(ch)))
    .join(',');
  return {
    uri: `kataportal://pair?title=${safeTitle}&urls=${safeUrls}`,
    urlCount: urls.length,
  };
}

function updateLangButton() {
  if (!els.langToggle) return;
  const label = t('topbar.langToggleLabel');
  const title = t('topbar.langToggleTitle');
  els.langToggle.textContent = label;
  els.langToggle.title = title;
  els.langToggle.setAttribute('aria-label', title);
}

function updateThemeIcon() {
  const isDark = document.documentElement.dataset.theme === 'dark';
  const nextTitle = isDark ? t('topbar.themeToLight') : t('topbar.themeToDark');
  const iconMarkup = isDark ? SUN_ICON : MOON_ICON;
  if (els.themeToggle) {
    els.themeToggle.innerHTML = iconMarkup;
    els.themeToggle.title = nextTitle;
    els.themeToggle.setAttribute('aria-label', nextTitle);
  }
  if (els.btnWorkspaceTheme) {
    els.btnWorkspaceTheme.innerHTML = iconMarkup;
    els.btnWorkspaceTheme.title = nextTitle;
    els.btnWorkspaceTheme.setAttribute('aria-label', nextTitle);
  }
}

let themeSwitchTimer = null;

function toggleTheme() {
  const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
  if (!prefersReducedMotion()) {
    document.documentElement.classList.add('theme-switching');
    clearTimeout(themeSwitchTimer);
    themeSwitchTimer = setTimeout(() => {
      document.documentElement.classList.remove('theme-switching');
    }, 220);
  }
  document.documentElement.dataset.theme = next;
  document.documentElement.style.colorScheme = next;
  writeStorage(STORAGE_KEYS.theme, next);
  const meta = document.getElementById('meta-theme-color');
  if (meta) meta.setAttribute('content', next === 'light' ? '#F4F6F8' : '#0B0D10');
  updateThemeIcon();
  showToast(next === 'light' ? t('toast.themeLight') : t('toast.themeDark'));
}

function isModalVisible(el) {
  return Boolean(el && !el.classList.contains('hidden'));
}

function applyAllLocalization() {
  applyDomI18n(document, getLocale());
  updateLangButton();
  updateThemeIcon();

  const titleText = state.data?.title || t('app.defaultTitle');
  els.portalTitle.textContent = titleText;
  document.title = titleText;

  if (isModalVisible(els.serviceModal)) {
    els.serviceModalTitle.textContent = state.editingServiceId
      ? t('serviceModal.editTitle')
      : t('serviceModal.addTitle');
    if (els.btnDeleteService.classList.contains('confirming')) {
      els.btnDeleteService.textContent = t('serviceModal.deleteConfirm');
    } else {
      els.btnDeleteService.textContent = t('serviceModal.delete');
    }
  }

  if (state.data) {
    updateHostPill();
    renderTelemetry();
    renderServices();
    renderDockTabs();
    updateResumeBar();
    if (isModalVisible(els.networkModal)) {
      renderNetworkSheet();
      renderPairingCard();
    }
  }

  requestAnimationFrame(() => updateSegmentedIndicator());
}

function toggleLanguage() {
  const next = getLocale() === 'zh-CN' ? 'en' : 'zh-CN';
  setLocale(next, { persist: true });
  applyAllLocalization();
}

function updateSegmentedIndicator({ immediate = false } = {}) {
  if (!els.modeSegmented || !els.segIndicator) return;
  const activeBtn = els.modeSegmented.querySelector('.seg-btn.active');
  if (!activeBtn) return;

  if (immediate) {
    els.modeSegmented.classList.remove('is-ready');
  }

  const left = activeBtn.offsetLeft;
  const width = activeBtn.offsetWidth;
  if (width > 0) {
    els.segIndicator.style.transform = `translateX(${left}px)`;
    els.segIndicator.style.width = `${width}px`;
    els.modeSegmented.classList.add('is-measured');
  }

  if (immediate) {
    requestAnimationFrame(() => {
      els.modeSegmented?.classList.add('is-ready');
    });
  }
}

function syncModeButtons(options = {}) {
  document.querySelectorAll('.seg-btn').forEach((btn) => {
    const isActive = btn.dataset.mode === state.mode;
    btn.classList.toggle('active', isActive);
    btn.setAttribute('aria-pressed', String(isActive));
  });
  updateSegmentedIndicator(options);
}

function setMode(mode) {
  state.mode = mode === 'workspace' ? 'workspace' : 'direct';
  writeStorage(STORAGE_KEYS.mode, state.mode);
  syncModeButtons();

  if (state.mode === 'workspace') {
    const embeddable = (state.data?.services || []).filter((s) => s.embeddable);
    const first = embeddable.find((s) => s.pinned) || embeddable[0];
    if (first) {
      openInWorkspace(first.id);
    } else {
      showToast(t('toast.noEmbeddable'));
    }
  }
}

function updateHostPill() {
  const active = getActiveHost();
  const ifaces = state.data?.networkInterfaces || [];
  const matched = ifaces.find((n) => n.address === active);

  let text = active;
  if (state.hostOverride) {
    text = t('host.custom', { host: active });
    els.hostDot.classList.add('override');
  } else {
    els.hostDot.classList.remove('override');
    if (matched) {
      if (matched.kind === 'easytier') {
        text = t('host.easytier', { host: active });
      } else if (matched.kind === 'zerotier') {
        text = t('host.zt', { host: active });
      } else if (matched.kind === 'tailscale') {
        text = t('host.tailscale', { host: active });
      } else if (matched.kind === 'lan') {
        text = t('host.lan', { host: active });
      }
    } else if (active === 'localhost' || active === '127.0.0.1') {
      text = t('host.local', { host: active });
    }
  }
  els.hostLabel.textContent = text;
}

function renderTelemetry() {
  const sys = state.data?.system;
  const services = state.data?.services || [];
  const onlineCount = services.filter((s) => s.status?.online).length;

  els.teleHost.textContent = sys?.hostname || '—';
  els.teleOnline.textContent = `${onlineCount}/${services.length}`;
  if (els.teleOnlineDot) {
    els.teleOnlineDot.classList.toggle('is-live', onlineCount > 0);
  }
  els.teleLoad.textContent = sys ? String(sys.load1.toFixed(2)) : '—';
  els.teleMem.textContent = sys ? `${sys.memUsedGB}/${sys.memTotalGB}G` : '—';

  if (state.data?.checkedAt) {
    const dt = new Date(state.data.checkedAt);
    const hh = String(dt.getHours()).padStart(2, '0');
    const mm = String(dt.getMinutes()).padStart(2, '0');
    const ss = String(dt.getSeconds()).padStart(2, '0');
    els.lastChecked.textContent = t('footer.lastChecked', { time: `${hh}:${mm}:${ss}` });
  } else {
    els.lastChecked.textContent = t('footer.waiting');
  }
}

function renderServices() {
  const services = state.data?.services || [];
  const shouldStagger = !state.hasInitialRendered && !prefersReducedMotion();
  els.servicesContainer.textContent = '';

  if (services.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'empty-state';
    empty.textContent = t('services.empty');
    els.servicesContainer.appendChild(empty);
    state.hasInitialRendered = true;
    return;
  }

  const grouped = new Map();
  for (const key of GROUP_KEYS) grouped.set(key, []);
  for (const svc of services) {
    const key = grouped.has(svc.group) ? svc.group : 'other';
    grouped.get(key).push(svc);
  }

  let staggerIndex = 0;

  for (const groupKey of GROUP_KEYS) {
    const list = grouped.get(groupKey);
    if (!list || list.length === 0) continue;

    const section = document.createElement('section');
    section.className = shouldStagger ? 'service-section enter-stagger' : 'service-section';
    if (shouldStagger) {
      section.style.setProperty('--stagger-i', String(Math.min(staggerIndex, 10)));
      staggerIndex += 1;
    }

    const header = document.createElement('div');
    header.className = 'section-header';

    const title = document.createElement('span');
    title.className = 'section-title';
    title.textContent = t(`services.group.${groupKey}`);

    const count = document.createElement('span');
    count.className = 'section-count mono';
    const onlineInGroup = list.filter((s) => s.status?.online).length;
    count.textContent = t('services.groupCount', { online: onlineInGroup, total: list.length });

    header.append(title, count);

    const flush = document.createElement('div');
    flush.className = 'flush-list';

    for (const svc of list) {
      const isOnline = Boolean(svc.status?.online);
      const row = document.createElement('div');
      row.className = `service-row ${isOnline ? 'is-online' : 'is-offline'}`;
      if (shouldStagger) {
        row.classList.add('enter-stagger');
        row.style.setProperty('--stagger-i', String(Math.min(staggerIndex, 10)));
        staggerIndex += 1;
      }

      const mainBtn = document.createElement('button');
      mainBtn.type = 'button';
      mainBtn.className = 'service-main';
      mainBtn.title = buildServiceUrl(svc);
      mainBtn.addEventListener('click', () => openService(svc));

      const iconKey = svc.icon && ICONS[svc.icon] ? svc.icon : 'globe';
      const iconBox = document.createElement('div');
      iconBox.className = 'service-icon';
      iconBox.dataset.icon = iconKey;
      iconBox.innerHTML = ICONS[iconKey];

      const info = document.createElement('div');
      info.className = 'service-info';

      const titleLine = document.createElement('div');
      titleLine.className = 'service-title-line';

      const nameEl = document.createElement('span');
      nameEl.className = 'service-name';
      nameEl.textContent = svc.name;

      const portTag = document.createElement('span');
      portTag.className = 'port-tag';
      portTag.textContent = svc.customUrl ? t('services.externalTag') : `:${svc.port}`;

      titleLine.append(nameEl, portTag);

      const descEl = document.createElement('div');
      descEl.className = 'service-desc';
      descEl.textContent = svc.description || buildServiceUrl(svc);

      info.append(titleLine, descEl);
      mainBtn.append(iconBox, info);

      const meta = document.createElement('div');
      meta.className = 'service-meta';

      const badge = document.createElement('span');
      badge.className = `status-badge ${isOnline ? 'ok' : 'err'}`;
      const dot = document.createElement('span');
      dot.className = `status-dot ${isOnline ? 'ok' : 'err'}`;
      const badgeText = document.createElement('span');
      if (isOnline) {
        badgeText.textContent = svc.status?.latencyMs
          ? t('services.statusOnlineMs', { ms: svc.status.latencyMs })
          : t('services.statusOnline');
      } else {
        badgeText.textContent = t('services.statusOffline');
      }
      badge.append(dot, badgeText);

      const editBtn = document.createElement('button');
      editBtn.type = 'button';
      editBtn.className = 'row-edit-btn';
      editBtn.setAttribute('aria-label', t('services.editAria', { name: svc.name }));
      editBtn.title = t('services.editTitle');
      editBtn.innerHTML = EDIT_ICON;
      editBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        openServiceModal(svc);
      });

      meta.append(badge, editBtn);
      row.append(mainBtn, meta);
      flush.appendChild(row);
    }

    section.append(header, flush);
    els.servicesContainer.appendChild(section);
  }

  state.hasInitialRendered = true;
}

function openService(svc) {
  const targetUrl = buildServiceUrl(svc);
  if (state.mode === 'workspace') {
    if (svc.embeddable) {
      openInWorkspace(svc.id);
      return;
    }
    showToast(t('toast.notEmbeddable', { name: svc.name }));
  }
  window.open(targetUrl, '_blank', 'noopener');
}

function getWorkspaceTabServices() {
  const all = state.data?.services || [];
  return all.filter((s) => s.embeddable && (s.pinned || state.openFrameIds.has(s.id)));
}

function renderDockTabs() {
  const tabs = getWorkspaceTabServices();
  els.dockTabs.textContent = '';

  for (const svc of tabs) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `dock-tab ${svc.id === state.activeWorkspaceId ? 'active' : ''}`;
    btn.setAttribute('role', 'tab');
    btn.setAttribute('aria-selected', String(svc.id === state.activeWorkspaceId));

    const dot = document.createElement('span');
    dot.className = `status-dot ${svc.status?.online ? 'ok' : 'err'}`;
    const label = document.createElement('span');
    label.textContent = svc.name;

    btn.append(dot, label);
    btn.addEventListener('click', () => openInWorkspace(svc.id));
    els.dockTabs.appendChild(btn);
  }
}

function updateResumeBar() {
  if (!state.inWorkspace && state.openFrameIds.size > 0) {
    const count = state.openFrameIds.size;
    els.resumeLabel.textContent =
      count === 1 ? t('resume.countOne') : t('resume.count', { count });
    els.resumeBar.classList.remove('hidden');
  } else {
    els.resumeBar.classList.add('hidden');
  }
}

function openInWorkspace(serviceId) {
  const svc = (state.data?.services || []).find((s) => s.id === serviceId);
  if (!svc) return;

  clearTimeout(state.workspaceCloseTimer);
  state.openFrameIds.add(svc.id);
  state.activeWorkspaceId = svc.id;
  state.inWorkspace = true;

  const targetUrl = buildServiceUrl(svc);
  let iframe = state.frameMap.get(svc.id);
  if (!iframe) {
    iframe = document.createElement('iframe');
    iframe.className = 'workspace-frame';
    iframe.src = targetUrl;
    iframe.dataset.url = targetUrl;
    iframe.title = svc.name;
    iframe.setAttribute('allow', 'clipboard-read; clipboard-write; fullscreen');
    els.workspaceFrames.appendChild(iframe);
    state.frameMap.set(svc.id, iframe);
  } else if (iframe.dataset.url !== targetUrl) {
    iframe.src = targetUrl;
    iframe.dataset.url = targetUrl;
  }

  for (const [id, frameEl] of state.frameMap.entries()) {
    frameEl.classList.toggle('is-inactive', id !== svc.id);
  }

  const wasHidden = els.workspaceView.classList.contains('hidden');
  els.workspaceView.classList.remove('hidden');
  if (wasHidden) {
    requestAnimationFrame(() => {
      els.workspaceView.classList.add('is-open');
    });
  } else {
    els.workspaceView.classList.add('is-open');
  }
  els.homeView.classList.add('hidden');
  renderDockTabs();
  updateResumeBar();
}

function exitWorkspace() {
  state.inWorkspace = false;
  els.homeView.classList.remove('hidden');
  els.workspaceView.classList.remove('is-open');
  clearTimeout(state.workspaceCloseTimer);
  const finish = () => {
    if (!state.inWorkspace) {
      els.workspaceView.classList.add('hidden');
    }
  };
  if (prefersReducedMotion()) {
    finish();
  } else {
    state.workspaceCloseTimer = setTimeout(finish, 210);
  }
  updateResumeBar();
  requestAnimationFrame(() => updateSegmentedIndicator({ immediate: true }));
}

function reloadActiveFrame() {
  if (!state.activeWorkspaceId) return;
  const svc = (state.data?.services || []).find((s) => s.id === state.activeWorkspaceId);
  const frame = state.frameMap.get(state.activeWorkspaceId);
  if (!svc || !frame) return;
  const url = buildServiceUrl(svc);
  frame.src = 'about:blank';
  requestAnimationFrame(() => {
    frame.src = url;
    frame.dataset.url = url;
  });
  showToast(t('toast.reloaded', { name: svc.name }));
}

function openActiveFrameExternal() {
  if (!state.activeWorkspaceId) return;
  const svc = (state.data?.services || []).find((s) => s.id === state.activeWorkspaceId);
  if (!svc) return;
  window.open(buildServiceUrl(svc), '_blank', 'noopener');
}

async function copyText(text, toastMessage = null) {
  const successMsg = toastMessage || t('toast.copied', { text });
  try {
    await navigator.clipboard.writeText(text);
    showToast(successMsg);
    return true;
  } catch {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    let ok = false;
    try {
      ok = document.execCommand('copy');
      showToast(ok ? successMsg : t('toast.copyFailed'));
    } catch {
      showToast(t('toast.copyFailed'));
    }
    ta.remove();
    return ok;
  }
}

function resolvePairingDisplay() {
  const api = state.pairingData;
  if (api && typeof api.pairingUri === 'string' && api.pairingUri.includes('urls=')) {
    const endpoints = Array.isArray(api.endpoints) ? api.endpoints : [];
    const hasUrls = /urls=[^&]+/.test(api.pairingUri);
    if (hasUrls) {
      return {
        uri: api.pairingUri,
        routeCount: endpoints.length || 1,
      };
    }
  }
  const fallback = buildFallbackPairingUri(
    state.data?.title || t('app.defaultTitle'),
    state.data?.networkInterfaces || [],
  );
  return {
    uri: fallback.uri,
    routeCount: fallback.urlCount,
  };
}

function renderPairingCard() {
  if (!els.pairingQrContainer) return;
  const { uri, routeCount } = resolvePairingDisplay();
  state.pairingUri = uri;

  if (els.pairingRoutesSummary) {
    els.pairingRoutesSummary.textContent =
      routeCount === 1
        ? t('network.pairingRouteOne')
        : routeCount > 1
          ? t('network.pairingRoutesCount', { count: routeCount })
          : '';
  }

  if (els.pairingUriPreview) {
    els.pairingUriPreview.textContent = uri || t('network.pairingUnavailable');
    els.pairingUriPreview.title = uri || '';
  }

  if (els.btnCopyPairing) {
    els.btnCopyPairing.disabled = !uri;
  }

  if (!uri) {
    els.pairingQrContainer.innerHTML = `<span class="qr-empty">${t('network.pairingUnavailable')}</span>`;
    return;
  }

  try {
    els.pairingQrContainer.innerHTML = renderQrSvg(uri, {
      margin: 4,
      dark: '#000000',
      light: '#FFFFFF',
      label: t('network.pairingQrAlt'),
    });
  } catch {
    els.pairingQrContainer.innerHTML = `<span class="qr-empty">${t('network.pairingUnavailable')}</span>`;
  }
}

async function fetchPairingInfo() {
  try {
    const res = await fetch('/api/pairing', { cache: 'no-store' });
    if (!res.ok) return;
    const payload = await res.json();
    state.pairingData = payload;
    if (isModalVisible(els.networkModal)) {
      renderPairingCard();
    }
  } catch {
    // Keep fallback URI derived from networkInterfaces
  }
}

function renderNetworkSheet() {
  const ifaces = state.data?.networkInterfaces || [];
  els.networkList.textContent = '';

  const autoRow = document.createElement('div');
  autoRow.className = `net-row ${!state.hostOverride ? 'is-active' : ''}`;
  const autoInfo = document.createElement('div');
  autoInfo.className = 'net-info';
  const autoName = document.createElement('span');
  autoName.className = 'net-name';
  autoName.textContent = t('network.autoName');
  const autoUrl = document.createElement('span');
  autoUrl.className = 'net-url mono';
  autoUrl.textContent = window.location.origin;
  autoInfo.append(autoName, autoUrl);

  const autoActions = document.createElement('div');
  autoActions.className = 'net-actions';
  const btnUseAuto = document.createElement('button');
  btnUseAuto.type = 'button';
  btnUseAuto.className = 'btn-secondary-xs';
  btnUseAuto.textContent = !state.hostOverride ? t('network.active') : t('network.useAuto');
  btnUseAuto.disabled = !state.hostOverride;
  btnUseAuto.addEventListener('click', () => {
    state.hostOverride = '';
    writeStorage(STORAGE_KEYS.hostOverride, '');
    updateHostPill();
    renderServices();
    renderNetworkSheet();
    showToast(t('toast.autoHostRestored'));
  });
  autoActions.appendChild(btnUseAuto);
  autoRow.append(autoInfo, autoActions);
  els.networkList.appendChild(autoRow);

  for (const net of ifaces) {
    const isCurrent = state.hostOverride === net.address;
    const row = document.createElement('div');
    row.className = `net-row ${isCurrent ? 'is-active' : ''}`;

    const info = document.createElement('div');
    info.className = 'net-info';
    const name = document.createElement('span');
    name.className = 'net-name';
    name.textContent = formatIfaceLabel(net);
    const urlText = document.createElement('span');
    urlText.className = 'net-url mono';
    urlText.textContent = net.portalUrl;
    urlText.title = net.portalUrl;
    info.append(name, urlText);

    const actions = document.createElement('div');
    actions.className = 'net-actions';

    const copyBtn = document.createElement('button');
    copyBtn.type = 'button';
    copyBtn.className = 'btn-secondary-xs';
    copyBtn.textContent = t('network.copy');
    copyBtn.addEventListener('click', () => copyText(net.portalUrl));

    const openBtn = document.createElement('button');
    openBtn.type = 'button';
    openBtn.className = 'btn-secondary-xs';
    openBtn.textContent = t('network.open');
    openBtn.addEventListener('click', () => {
      window.location.href = net.portalUrl;
    });

    actions.append(copyBtn, openBtn);
    row.append(info, actions);
    els.networkList.appendChild(row);
  }
}

function renderIconPicker() {
  els.iconPicker.textContent = '';
  for (const [key, svg] of Object.entries(ICONS)) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `icon-option ${state.selectedIcon === key ? 'selected' : ''}`;
    btn.dataset.icon = key;
    btn.innerHTML = svg;
    btn.title = key;
    btn.addEventListener('click', () => {
      state.selectedIcon = key;
      renderIconPicker();
    });
    els.iconPicker.appendChild(btn);
  }
}

function openModal(id) {
  const el = document.getElementById(id);
  if (!el) return;
  const pendingTimer = state.modalCloseTimers.get(id);
  if (pendingTimer) {
    clearTimeout(pendingTimer);
    state.modalCloseTimers.delete(id);
  }
  el.classList.remove('hidden');
  if (prefersReducedMotion()) {
    el.classList.add('is-open');
  } else {
    void el.offsetWidth;
    requestAnimationFrame(() => {
      el.classList.add('is-open');
    });
  }
}

function closeModal(id) {
  const el = document.getElementById(id);
  if (!el || el.classList.contains('hidden')) return;

  el.classList.remove('is-open');
  if (id === 'service-modal') {
    state.editingServiceId = null;
  }
  resetDeleteConfirm();

  const existingTimer = state.modalCloseTimers.get(id);
  if (existingTimer) clearTimeout(existingTimer);

  const finalize = () => {
    state.modalCloseTimers.delete(id);
    if (!el.classList.contains('is-open')) {
      el.classList.add('hidden');
    }
  };

  if (prefersReducedMotion()) {
    finalize();
  } else {
    state.modalCloseTimers.set(id, setTimeout(finalize, 220));
  }
}

function resetDeleteConfirm() {
  clearTimeout(state.deleteConfirmTimer);
  els.btnDeleteService.classList.remove('confirming');
  els.btnDeleteService.textContent = t('serviceModal.delete');
}

function openServiceModal(svc = null) {
  els.formError.classList.add('hidden');
  els.discoverResults.classList.add('hidden');
  els.discoverResults.textContent = '';
  resetDeleteConfirm();

  if (svc) {
    state.editingServiceId = svc.id;
    els.serviceModalTitle.textContent = t('serviceModal.editTitle');
    els.discoverSection.classList.add('hidden');
    els.btnDeleteService.classList.remove('hidden');

    els.fieldId.value = svc.id;
    els.fieldName.value = svc.name || '';
    els.fieldPort.value = svc.customUrl ? '' : String(svc.port || '');
    els.fieldPath.value = svc.path || '/';
    els.fieldGroup.value = svc.group || 'tools';
    els.fieldDesc.value = svc.description || '';
    els.fieldCustomUrl.value = svc.customUrl || '';
    els.fieldPinned.checked = Boolean(svc.pinned);
    els.fieldEmbeddable.checked = svc.embeddable !== false;
    state.selectedIcon = svc.icon && ICONS[svc.icon] ? svc.icon : 'globe';
  } else {
    state.editingServiceId = null;
    els.serviceModalTitle.textContent = t('serviceModal.addTitle');
    els.discoverSection.classList.remove('hidden');
    els.btnDeleteService.classList.add('hidden');

    els.fieldId.value = '';
    els.fieldName.value = '';
    els.fieldPort.value = '';
    els.fieldPath.value = '/';
    els.fieldGroup.value = 'tools';
    els.fieldDesc.value = '';
    els.fieldCustomUrl.value = '';
    els.fieldPinned.checked = false;
    els.fieldEmbeddable.checked = true;
    state.selectedIcon = 'globe';
  }

  renderIconPicker();
  openModal('service-modal');
}

function openNetworkModal() {
  renderNetworkSheet();
  renderPairingCard();
  openModal('network-modal');
  fetchPairingInfo();
}

async function runPortDiscovery() {
  els.btnDiscover.disabled = true;
  els.btnDiscover.textContent = t('serviceModal.discoverScanning');
  els.discoverResults.classList.remove('hidden');
  els.discoverResults.textContent = t('serviceModal.discoverProbing');

  try {
    const res = await fetch('/api/discover');
    const json = await res.json();
    const list = json.discovered || [];
    els.discoverResults.textContent = '';

    if (list.length === 0) {
      const empty = document.createElement('span');
      empty.className = 'sheet-hint';
      empty.textContent = t('serviceModal.discoverEmpty');
      els.discoverResults.appendChild(empty);
    } else {
      for (const item of list) {
        const chip = document.createElement('button');
        chip.type = 'button';
        chip.className = 'discover-chip';
        const portSpan = document.createElement('span');
        portSpan.className = 'mono';
        portSpan.textContent = `:${item.port}`;
        const nameSpan = document.createElement('span');
        nameSpan.textContent = item.title || item.processName;
        chip.append(portSpan, nameSpan);
        chip.addEventListener('click', () => {
          els.fieldName.value = item.title || `${item.processName} (${item.port})`;
          els.fieldPort.value = String(item.port);
          els.fieldPath.value = '/';
          els.fieldDesc.value = t('serviceModal.discoveredDesc', {
            process: item.processName,
            port: item.port,
          });
          els.fieldEmbeddable.checked = item.embeddable !== false;
          showToast(t('toast.portFilled', { port: item.port }));
        });
        els.discoverResults.appendChild(chip);
      }
    }
  } catch {
    els.discoverResults.textContent = t('serviceModal.discoverError');
  } finally {
    els.btnDiscover.disabled = false;
    els.btnDiscover.textContent = t('serviceModal.discoverBtn');
  }
}

async function handleFormSubmit(e) {
  e.preventDefault();
  els.formError.classList.add('hidden');

  const id = els.fieldId.value.trim();
  const customUrl = els.fieldCustomUrl.value.trim();
  const portVal = els.fieldPort.value.trim();

  if (!customUrl && !portVal) {
    els.formError.textContent = t('error.portOrUrlRequired');
    els.formError.classList.remove('hidden');
    return;
  }

  const payload = {
    name: els.fieldName.value.trim(),
    port: portVal ? Number.parseInt(portVal, 10) : undefined,
    path: els.fieldPath.value.trim() || '/',
    group: els.fieldGroup.value,
    description: els.fieldDesc.value.trim(),
    customUrl,
    icon: state.selectedIcon,
    pinned: els.fieldPinned.checked,
    embeddable: els.fieldEmbeddable.checked,
  };

  els.btnSaveService.disabled = true;
  try {
    const res = await fetch(id ? `/api/services/${encodeURIComponent(id)}` : '/api/services', {
      method: id ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    const json = await res.json();
    if (!res.ok) {
      throw new Error(localizeBackendMessage(json.error) || t('error.saveFailed'));
    }
    applyStatusPayload(json);
    closeModal('service-modal');
    showToast(id ? t('toast.serviceUpdated') : t('toast.serviceAdded'));
  } catch (err) {
    els.formError.textContent = localizeBackendMessage(err.message);
    els.formError.classList.remove('hidden');
  } finally {
    els.btnSaveService.disabled = false;
  }
}

async function handleDeleteService() {
  const id = els.fieldId.value.trim();
  if (!id) return;

  if (!els.btnDeleteService.classList.contains('confirming')) {
    els.btnDeleteService.classList.add('confirming');
    els.btnDeleteService.textContent = t('serviceModal.deleteConfirm');
    state.deleteConfirmTimer = setTimeout(resetDeleteConfirm, 4000);
    return;
  }

  resetDeleteConfirm();
  try {
    const res = await fetch(`/api/services/${encodeURIComponent(id)}`, { method: 'DELETE' });
    const json = await res.json();
    if (!res.ok) throw new Error(localizeBackendMessage(json.error) || t('error.deleteFailed'));

    const frame = state.frameMap.get(id);
    if (frame) {
      frame.remove();
      state.frameMap.delete(id);
      state.openFrameIds.delete(id);
    }

    applyStatusPayload(json);
    closeModal('service-modal');
    showToast(t('toast.serviceDeleted'));
  } catch (err) {
    els.formError.textContent = localizeBackendMessage(err.message);
    els.formError.classList.remove('hidden');
  }
}

function applyStatusPayload(payload) {
  state.data = payload;
  const titleText = payload.title || t('app.defaultTitle');
  els.portalTitle.textContent = titleText;
  document.title = titleText;
  updateHostPill();
  renderTelemetry();
  renderServices();
  renderDockTabs();
  updateResumeBar();
  if (isModalVisible(els.networkModal)) {
    renderNetworkSheet();
    renderPairingCard();
  }
}

async function fetchStatus(fresh = false) {
  if (state.refreshing) return;
  state.refreshing = true;
  els.btnRefresh.classList.add('spinning');

  try {
    const res = await fetch(fresh ? '/api/status?fresh=1' : '/api/status', { cache: 'no-store' });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const payload = await res.json();
    applyStatusPayload(payload);
    if (fresh) showToast(t('toast.refreshed'));
  } catch {
    if (fresh) showToast(t('toast.refreshFailed'));
  } finally {
    state.refreshing = false;
    els.btnRefresh.classList.remove('spinning');
  }
}

function bindEvents() {
  document.querySelectorAll('.seg-btn').forEach((btn) => {
    btn.addEventListener('click', () => setMode(btn.dataset.mode));
  });

  if (els.langToggle) {
    els.langToggle.addEventListener('click', toggleLanguage);
  }
  if (els.themeToggle) {
    els.themeToggle.addEventListener('click', toggleTheme);
  }
  if (els.btnWorkspaceTheme) {
    els.btnWorkspaceTheme.addEventListener('click', toggleTheme);
  }
  els.btnAdd.addEventListener('click', () => openServiceModal(null));
  els.btnRefresh.addEventListener('click', () => fetchStatus(true));

  els.hostPill.addEventListener('click', openNetworkModal);
  els.btnNetworkFooter.addEventListener('click', openNetworkModal);

  if (els.btnCopyPairing) {
    els.btnCopyPairing.addEventListener('click', async () => {
      if (!state.pairingUri) return;
      const ok = await copyText(state.pairingUri, t('toast.pairingCopied'));
      if (ok) {
        const labelSpan = els.btnCopyPairing.querySelector('span');
        els.btnCopyPairing.classList.add('is-copied');
        if (labelSpan) labelSpan.textContent = t('network.pairingCopied');
        clearTimeout(state.copyFeedbackTimer);
        state.copyFeedbackTimer = setTimeout(() => {
          els.btnCopyPairing.classList.remove('is-copied');
          if (labelSpan) labelSpan.textContent = t('network.pairingCopy');
        }, 1800);
      }
    });
  }

  els.btnBackHome.addEventListener('click', exitWorkspace);
  els.btnResumeWorkspace.addEventListener('click', () => {
    if (state.activeWorkspaceId) {
      openInWorkspace(state.activeWorkspaceId);
    }
  });
  els.btnFrameReload.addEventListener('click', reloadActiveFrame);
  els.btnFrameExternal.addEventListener('click', openActiveFrameExternal);

  els.btnDiscover.addEventListener('click', runPortDiscovery);
  els.serviceForm.addEventListener('submit', handleFormSubmit);
  els.btnDeleteService.addEventListener('click', handleDeleteService);

  document.querySelectorAll('[data-close-modal]').forEach((btn) => {
    btn.addEventListener('click', () => closeModal(btn.dataset.closeModal));
  });

  document.querySelectorAll('.modal-backdrop').forEach((backdrop) => {
    backdrop.addEventListener('click', (e) => {
      if (e.target === backdrop) closeModal(backdrop.id);
    });
  });

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      closeModal('network-modal');
      closeModal('service-modal');
    }
  });

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') {
      fetchStatus(false);
    }
  });

  window.addEventListener('resize', () => {
    updateSegmentedIndicator({ immediate: true });
  });

  if (typeof ResizeObserver !== 'undefined' && els.modeSegmented) {
    const ro = new ResizeObserver(() => updateSegmentedIndicator({ immediate: true }));
    ro.observe(els.modeSegmented);
  }
}

function registerServiceWorker() {
  if ('serviceWorker' in navigator && (window.isSecureContext || location.hostname === 'localhost')) {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }
}

// Init
initLocale();
applyAllLocalization();
syncModeButtons({ immediate: true });
bindEvents();
registerServiceWorker();
fetchStatus(false);

setInterval(() => {
  if (document.visibilityState === 'visible') {
    fetchStatus(false);
  }
}, 30000);
