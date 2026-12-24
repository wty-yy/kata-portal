export const SUPPORTED_LOCALES = ['en', 'zh-CN'];
export const DEFAULT_LOCALE = 'en';
export const LANG_STORAGE_KEY = 'kata_portal_lang';

export const TRANSLATIONS = {
  en: {
    'app.defaultTitle': 'Kata Portal',
    'topbar.hostPillTitle': 'Switch network route / view host addresses',
    'topbar.detecting': 'Detecting...',
    'topbar.modeAria': 'Open mode',
    'topbar.modeDirect': 'Direct',
    'topbar.modeDirectTitle': 'Open services directly in a new tab',
    'topbar.modeWorkspace': 'Workspace',
    'topbar.modeWorkspaceTitle': 'Keep services alive in embedded workspace tabs',
    'topbar.langToggleLabel': '中文',
    'topbar.langToggleTitle': 'Switch to Simplified Chinese (中文)',
    'topbar.themeToDark': 'Switch to dark mode',
    'topbar.themeToLight': 'Switch to light mode',
    'topbar.add': 'Add',
    'topbar.addTitle': 'Add or scan services',

    'host.local': 'Local · {host}',
    'host.custom': 'Custom · {host}',
    'host.easytier': 'ET · {host}',
    'host.zt': 'ZT · {host}',
    'host.tailscale': 'TS · {host}',
    'host.lan': 'LAN · {host}',

    'telemetry.aria': 'Host and service telemetry',
    'telemetry.host': 'Host',
    'telemetry.online': 'Online',
    'telemetry.load': 'Load',
    'telemetry.memory': 'Mem',
    'telemetry.refresh': 'Refresh',
    'telemetry.refreshTitle': 'Refresh online status for all services',

    'resume.default': 'Workspace running in background',
    'resume.count': 'Workspace keeping {count} tabs alive',
    'resume.countOne': 'Workspace keeping 1 tab alive',
    'resume.button': 'Resume',

    'services.loading': 'Loading service status...',
    'services.empty': 'No services configured yet. Click "Add" above to add one or scan local ports.',
    'services.group.core': 'Core Services',
    'services.group.tools': 'Tools & Utilities',
    'services.group.desktop': 'Remote Desktop',
    'services.group.other': 'Other Services',
    'services.groupCount': '{online}/{total} online',
    'services.externalTag': 'Link',
    'services.statusOnline': 'Online',
    'services.statusOnlineMs': 'Online {ms}ms',
    'services.statusOffline': 'Offline',
    'services.editAria': 'Edit {name}',
    'services.editTitle': 'Edit service',

    'footer.waiting': 'Waiting for status check',
    'footer.lastChecked': 'Checked {time}',
    'footer.networkGuide': 'Network Routes, Android Pairing & PWA',

    'workspace.backHome': 'Portal',
    'workspace.backHomeTitle': 'Back to portal home',
    'workspace.reloadTitle': 'Reload current page',
    'workspace.externalTitle': 'Open in new browser tab',

    'modal.close': 'Close',
    'network.title': 'Network Routes & Mobile Access',
    'network.strategyLabel': 'Target Host Resolution',
    'network.strategyHint':
      'Follows the host IP you used to open this portal (overlay or LAN) by default, or select a specific endpoint below.',
    'network.autoName': 'Auto-follow current host (Recommended)',
    'network.active': 'Active',
    'network.useAuto': 'Use Auto',
    'network.copy': 'Copy',
    'network.open': 'Open',
    'network.ifaceLan': 'LAN ({iface})',
    'network.ifaceEasytier': 'EasyTier ({iface})',
    'network.ifaceZerotier': 'ZeroTier ({iface})',
    'network.ifaceTailscale': 'Tailscale ({iface})',
    'network.pairingLabel': 'Android App Pairing',
    'network.pairingHint':
      'Scan with the Kata Portal Android app to automatically import all portal routes.',
    'network.pairingCopy': 'Copy Pairing Link',
    'network.pairingCopied': 'Copied',
    'network.pairingQrAlt': 'Kata Portal Android pairing QR code',
    'network.pairingUnavailable': 'No reachable portal address available for pairing.',
    'network.pairingRouteOne': '1 route included',
    'network.pairingRoutesCount': '{count} routes included',
    'network.pwaLabel': 'Add to Home Screen (PWA)',
    'network.pwaStep1': '1. Open a LAN or overlay portal URL above in your mobile browser (Chrome / Edge / Safari).',
    'network.pwaStep2': '2. Tap the browser menu and select Add to Home Screen to launch Kata Portal like a native app.',

    'serviceModal.addTitle': 'Add Service',
    'serviceModal.editTitle': 'Edit Service',
    'serviceModal.discoverLabel': 'Auto-discover listening ports',
    'serviceModal.discoverBtn': 'Scan Ports',
    'serviceModal.discoverScanning': 'Scanning...',
    'serviceModal.discoverProbing': 'Probing listening web ports on this host...',
    'serviceModal.discoverEmpty': 'No unconfigured HTTP ports found.',
    'serviceModal.discoverError': 'Port scan failed. Please try again.',
    'serviceModal.discoveredDesc': 'Local {process} service (:{port})',
    'serviceModal.fieldName': 'Service Name *',
    'serviceModal.fieldNamePlaceholder': 'e.g. Agent Monitor',
    'serviceModal.fieldPort': 'Port *',
    'serviceModal.fieldPortPlaceholder': '3789',
    'serviceModal.fieldPath': 'Entry Path',
    'serviceModal.fieldGroup': 'Group',
    'serviceModal.fieldDesc': 'Description',
    'serviceModal.fieldDescPlaceholder': 'Short note about what this web service does',
    'serviceModal.fieldCustomUrl': 'Custom Full URL (optional; overrides host + port)',
    'serviceModal.fieldCustomUrlPlaceholder': 'https://example.com (leave blank to use current host + port)',
    'serviceModal.fieldIcon': 'Icon',
    'serviceModal.fieldPinned': 'Pin to workspace bottom dock',
    'serviceModal.fieldEmbeddable': 'Allow embedding in workspace (disable for strict frame headers)',
    'serviceModal.delete': 'Delete',
    'serviceModal.deleteConfirm': 'Click again to delete',
    'serviceModal.cancel': 'Cancel',
    'serviceModal.save': 'Save',

    'toast.themeLight': 'Switched to light mode',
    'toast.themeDark': 'Switched to dark mode',
    'toast.noEmbeddable': 'No embeddable services available for workspace mode',
    'toast.notEmbeddable': '{name} cannot be embedded; opened in a new tab',
    'toast.reloaded': 'Reloaded {name}',
    'toast.copied': 'Copied {text}',
    'toast.pairingCopied': 'Pairing link copied',
    'toast.copyFailed': 'Copy failed; please copy manually',
    'toast.autoHostRestored': 'Restored auto host resolution',
    'toast.portFilled': 'Filled port :{port}',
    'toast.serviceUpdated': 'Service updated',
    'toast.serviceAdded': 'Service added',
    'toast.serviceDeleted': 'Service deleted',
    'toast.refreshed': 'Status refreshed',
    'toast.refreshFailed': 'Refresh failed; check network connection',

    'error.portOrUrlRequired': 'Enter a port number or a full custom URL.',
    'error.saveFailed': 'Failed to save service',
    'error.deleteFailed': 'Failed to delete service',
    'error.nameRequired': 'Service name is required and must be 60 characters or fewer',
    'error.invalidCustomUrl': 'Invalid custom URL; must start with http:// or https://',
    'error.unsupportedProtocol': 'Custom URL only supports http:// or https://',
    'error.invalidPort': 'Port must be an integer between 1 and 65535',
    'error.notFound': 'Service not found',
    'error.invalidJson': 'Invalid JSON payload',
    'error.bodyTooLarge': 'Request body too large',
    'error.idsRequired': 'ids array required',
  },
  'zh-CN': {
    'app.defaultTitle': 'Kata Portal',
    'topbar.hostPillTitle': '切换网络线路 / 查看本机地址',
    'topbar.detecting': '检测中...',
    'topbar.modeAria': '打开方式',
    'topbar.modeDirect': '直达',
    'topbar.modeDirectTitle': '点击服务直接在新标签打开',
    'topbar.modeWorkspace': '工作台',
    'topbar.modeWorkspaceTitle': '在门户工作台底部标签保活切换',
    'topbar.langToggleLabel': 'EN',
    'topbar.langToggleTitle': '切换到英文 (English)',
    'topbar.themeToDark': '切换到深色模式',
    'topbar.themeToLight': '切换到浅色模式',
    'topbar.add': '添加',
    'topbar.addTitle': '添加或扫描服务',

    'host.local': '本机 · {host}',
    'host.custom': '手动 · {host}',
    'host.easytier': 'ET · {host}',
    'host.zt': 'ZT · {host}',
    'host.tailscale': 'TS · {host}',
    'host.lan': 'LAN · {host}',

    'telemetry.aria': '主机与服务状态',
    'telemetry.host': '主机',
    'telemetry.online': '在线',
    'telemetry.load': '负载',
    'telemetry.memory': '内存',
    'telemetry.refresh': '刷新',
    'telemetry.refreshTitle': '刷新所有服务在线状态',

    'resume.default': '工作台后台保活中',
    'resume.count': '工作台后台保活 {count} 个页面',
    'resume.countOne': '工作台后台保活 1 个页面',
    'resume.button': '回到工作台',

    'services.loading': '正在加载本机服务状态...',
    'services.empty': '还没有配置服务，点击右上角「添加」即可添加或扫描本机端口。',
    'services.group.core': '常用核心',
    'services.group.tools': '工具服务',
    'services.group.desktop': '远程桌面',
    'services.group.other': '其他服务',
    'services.groupCount': '{online}/{total} 在线',
    'services.externalTag': '外链',
    'services.statusOnline': '在线',
    'services.statusOnlineMs': '在线 {ms}ms',
    'services.statusOffline': '离线',
    'services.editAria': '编辑 {name}',
    'services.editTitle': '编辑服务',

    'footer.waiting': '等待状态检查',
    'footer.lastChecked': '最近探测 {time}',
    'footer.networkGuide': '网络线路 / 扫码配对 & 添加到桌面',

    'workspace.backHome': '门户',
    'workspace.backHomeTitle': '返回门户首页',
    'workspace.reloadTitle': '重载当前页面',
    'workspace.externalTitle': '在浏览器新标签打开',

    'modal.close': '关闭',
    'network.title': '网络线路与手机入口',
    'network.strategyLabel': '目标主机解析策略',
    'network.strategyHint': '默认自动跟随当前访问门户所用的 IP（组网或局域网），也可在下方直接选择入口。',
    'network.autoName': '自动跟随当前访问主机（推荐）',
    'network.active': '当前生效',
    'network.useAuto': '使用自动',
    'network.copy': '复制',
    'network.open': '跳转',
    'network.ifaceLan': '局域网 ({iface})',
    'network.ifaceEasytier': 'EasyTier ({iface})',
    'network.ifaceZerotier': 'ZeroTier ({iface})',
    'network.ifaceTailscale': 'Tailscale ({iface})',
    'network.pairingLabel': 'Android 客户端扫码配对',
    'network.pairingHint': '使用 Kata Portal Android 客户端扫描二维码，自动导入所有门户线路。',
    'network.pairingCopy': '复制配对链接',
    'network.pairingCopied': '已复制',
    'network.pairingQrAlt': 'Kata Portal Android 配对二维码',
    'network.pairingUnavailable': '暂无可用于配对的门户地址。',
    'network.pairingRouteOne': '包含 1 条线路',
    'network.pairingRoutesCount': '包含 {count} 条线路',
    'network.pwaLabel': '添加到主屏幕（PWA）',
    'network.pwaStep1': '1. 用手机浏览器（Chrome / Edge / Safari）打开上方局域网或组网门户地址。',
    'network.pwaStep2': '2. 点击浏览器菜单选择「添加到主屏幕」，即可像原生 App 一样启动 Kata Portal。',

    'serviceModal.addTitle': '添加服务',
    'serviceModal.editTitle': '编辑服务',
    'serviceModal.discoverLabel': '自动发现本机新端口',
    'serviceModal.discoverBtn': '扫描监听端口',
    'serviceModal.discoverScanning': '扫描中...',
    'serviceModal.discoverProbing': '正在探测本机监听中的 Web 端口...',
    'serviceModal.discoverEmpty': '未发现尚未收录的对外 Web 端口。',
    'serviceModal.discoverError': '端口扫描失败，请稍后重试。',
    'serviceModal.discoveredDesc': '本机 {process} 服务 (:{port})',
    'serviceModal.fieldName': '服务名称 *',
    'serviceModal.fieldNamePlaceholder': '例如：Agent Monitor',
    'serviceModal.fieldPort': '端口 *',
    'serviceModal.fieldPortPlaceholder': '3789',
    'serviceModal.fieldPath': '入口路径',
    'serviceModal.fieldGroup': '分组',
    'serviceModal.fieldDesc': '简短说明',
    'serviceModal.fieldDescPlaceholder': '一句话说明这个网页的用途',
    'serviceModal.fieldCustomUrl': '完整自定义链接（可选，填了将忽略端口并跳转此地址）',
    'serviceModal.fieldCustomUrlPlaceholder': 'https://example.com（留空则自动用当前主机 + 端口）',
    'serviceModal.fieldIcon': '图标',
    'serviceModal.fieldPinned': '固定到工作台底部快捷栏',
    'serviceModal.fieldEmbeddable': '允许在工作台内嵌打开（部分带安全头的站点需关闭）',
    'serviceModal.delete': '删除服务',
    'serviceModal.deleteConfirm': '再点一次确认删除',
    'serviceModal.cancel': '取消',
    'serviceModal.save': '保存',

    'toast.themeLight': '已切换为浅色界面',
    'toast.themeDark': '已切换为深色界面',
    'toast.noEmbeddable': '当前没有支持工作台内嵌的服务',
    'toast.notEmbeddable': '{name} 不支持内嵌，已新标签打开',
    'toast.reloaded': '已重载 {name}',
    'toast.copied': '已复制 {text}',
    'toast.pairingCopied': '已复制配对链接',
    'toast.copyFailed': '复制失败，请长按手动复制',
    'toast.autoHostRestored': '已恢复自动跟随当前主机',
    'toast.portFilled': '已填入端口 :{port}',
    'toast.serviceUpdated': '已更新服务配置',
    'toast.serviceAdded': '已添加新服务',
    'toast.serviceDeleted': '已删除服务',
    'toast.refreshed': '状态已刷新',
    'toast.refreshFailed': '刷新失败，请检查网络连接',

    'error.portOrUrlRequired': '请填写服务端口，或者填写完整自定义链接。',
    'error.saveFailed': '保存失败',
    'error.deleteFailed': '删除失败',
    'error.nameRequired': '服务名称不能为空且不能超过 60 个字符',
    'error.invalidCustomUrl': '自定义链接格式不正确，需以 http:// 或 https:// 开头',
    'error.unsupportedProtocol': '自定义链接仅支持 http:// 或 https://',
    'error.invalidPort': '端口必须是 1 到 65535 之间的整数',
    'error.notFound': '未找到对应服务',
    'error.invalidJson': 'JSON 请求体格式无效',
    'error.bodyTooLarge': '请求体过大',
    'error.idsRequired': '缺少有效的排序 ID 列表',
  },
};

const BACKEND_ERROR_MAP = new Map([
  ['Service name is required and must be 60 characters or fewer', 'error.nameRequired'],
  ['服务名称不能为空且不能超过 60 个字符', 'error.nameRequired'],
  ['Invalid custom URL; must start with http:// or https://', 'error.invalidCustomUrl'],
  ['自定义链接格式不正确，需以 http:// 或 https:// 开头', 'error.invalidCustomUrl'],
  ['Custom URL only supports http:// or https://', 'error.unsupportedProtocol'],
  ['自定义链接仅支持 http:// 或 https://', 'error.unsupportedProtocol'],
  ['Port must be an integer between 1 and 65535', 'error.invalidPort'],
  ['端口必须是 1 到 65535 之间的整数', 'error.invalidPort'],
  ['Service not found', 'error.notFound'],
  ['未找到对应服务', 'error.notFound'],
  ['Invalid JSON payload', 'error.invalidJson'],
  ['Request body too large', 'error.bodyTooLarge'],
  ['ids array required', 'error.idsRequired'],
]);

export function normalizeLocale(raw) {
  if (!raw) return null;
  const value = String(raw).trim().toLowerCase().replace(/_/g, '-');
  if (value === 'zh' || value.startsWith('zh-')) return 'zh-CN';
  if (value === 'en' || value.startsWith('en-')) return 'en';
  return null;
}

export function resolveLocale({ search = '', stored = '', browserLang = '' } = {}) {
  try {
    const params = new URLSearchParams(search || '');
    const fromQuery = normalizeLocale(params.get('lang'));
    if (fromQuery) return fromQuery;
  } catch {
    // Ignore malformed query strings
  }
  const fromStorage = normalizeLocale(stored);
  if (fromStorage) return fromStorage;
  const fromBrowser = normalizeLocale(browserLang);
  return fromBrowser === 'zh-CN' ? 'zh-CN' : DEFAULT_LOCALE;
}

let currentLocale = DEFAULT_LOCALE;

export function getLocale() {
  return currentLocale;
}

export function setLocale(locale, { persist = true } = {}) {
  const normalized = normalizeLocale(locale) || DEFAULT_LOCALE;
  currentLocale = normalized;
  if (typeof document !== 'undefined') {
    document.documentElement.lang = normalized;
  }
  if (persist && typeof localStorage !== 'undefined') {
    try {
      localStorage.setItem(LANG_STORAGE_KEY, normalized);
    } catch {
      // Ignore storage errors
    }
  }
  return currentLocale;
}

export function initLocale() {
  const search = typeof window !== 'undefined' ? window.location.search : '';
  let stored = '';
  try {
    stored = typeof localStorage !== 'undefined' ? localStorage.getItem(LANG_STORAGE_KEY) || '' : '';
  } catch {
    stored = '';
  }
  const browserLang = typeof navigator !== 'undefined' ? navigator.language || '' : '';
  const resolved = resolveLocale({ search, stored, browserLang });
  return setLocale(resolved, { persist: false });
}

export function t(key, vars = {}, locale = currentLocale) {
  const dict = TRANSLATIONS[locale] || TRANSLATIONS[DEFAULT_LOCALE];
  const fallback = TRANSLATIONS[DEFAULT_LOCALE];
  const template = dict[key] ?? fallback[key] ?? key;
  return String(template).replace(/\{(\w+)\}/g, (_, name) =>
    Object.prototype.hasOwnProperty.call(vars, name) ? String(vars[name]) : `{${name}}`,
  );
}

export function localizeBackendMessage(message, locale = currentLocale) {
  if (!message) return t('error.saveFailed', {}, locale);
  const mappedKey = BACKEND_ERROR_MAP.get(String(message).trim());
  return mappedKey ? t(mappedKey, {}, locale) : String(message);
}

export function applyDomI18n(root = typeof document !== 'undefined' ? document : null, locale = currentLocale) {
  if (!root) return;
  root.querySelectorAll('[data-i18n]').forEach((el) => {
    el.textContent = t(el.dataset.i18n, {}, locale);
  });
  root.querySelectorAll('[data-i18n-title]').forEach((el) => {
    el.title = t(el.dataset.i18nTitle, {}, locale);
  });
  root.querySelectorAll('[data-i18n-aria-label]').forEach((el) => {
    el.setAttribute('aria-label', t(el.dataset.i18nAriaLabel, {}, locale));
  });
  root.querySelectorAll('[data-i18n-placeholder]').forEach((el) => {
    el.setAttribute('placeholder', t(el.dataset.i18nPlaceholder, {}, locale));
  });
}
