import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  DEFAULT_LOCALE,
  LANG_STORAGE_KEY,
  SUPPORTED_LOCALES,
  TRANSLATIONS,
  localizeBackendMessage,
  normalizeLocale,
  resolveLocale,
  t,
} from '../public/i18n.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const INDEX_HTML_PATH = path.resolve(__dirname, '../public/index.html');

function extractPlaceholders(str) {
  return [...String(str).matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort();
}

describe('i18n dictionary integrity', () => {
  it('supports en and zh-CN with 100% key parity', () => {
    assert.deepEqual(SUPPORTED_LOCALES, ['en', 'zh-CN']);
    assert.equal(DEFAULT_LOCALE, 'en');
    assert.equal(LANG_STORAGE_KEY, 'kata_portal_lang');

    const enKeys = Object.keys(TRANSLATIONS.en).sort();
    const zhKeys = Object.keys(TRANSLATIONS['zh-CN']).sort();
    assert.deepEqual(enKeys, zhKeys);
    assert.ok(enKeys.length >= 70, 'expected comprehensive translation dictionary');
  });

  it('preserves interpolation placeholders across locales', () => {
    for (const key of Object.keys(TRANSLATIONS.en)) {
      const enVars = extractPlaceholders(TRANSLATIONS.en[key]);
      const zhVars = extractPlaceholders(TRANSLATIONS['zh-CN'][key]);
      assert.deepEqual(zhVars, enVars, `placeholder mismatch for key "${key}"`);
    }
  });

  it('has zero stray Chinese characters in en dictionary outside the language toggle', () => {
    const allowedKeys = new Set(['topbar.langToggleLabel', 'topbar.langToggleTitle']);
    const cjkRegex = /[\u4e00-\u9fff]/;

    for (const [key, value] of Object.entries(TRANSLATIONS.en)) {
      if (allowedKeys.has(key)) continue;
      assert.equal(
        cjkRegex.test(value),
        false,
        `unexpected CJK character in en["${key}"]: ${value}`,
      );
    }
    assert.equal(TRANSLATIONS.en['topbar.langToggleLabel'], '中文');
    assert.equal(TRANSLATIONS['zh-CN']['topbar.langToggleLabel'], 'EN');
  });
});

describe('locale resolution & translation helpers', () => {
  it('normalizes locale variants accurately', () => {
    assert.equal(normalizeLocale('zh'), 'zh-CN');
    assert.equal(normalizeLocale('zh-CN'), 'zh-CN');
    assert.equal(normalizeLocale('zh_TW'), 'zh-CN');
    assert.equal(normalizeLocale('en'), 'en');
    assert.equal(normalizeLocale('en-US'), 'en');
    assert.equal(normalizeLocale('fr-FR'), null);
    assert.equal(normalizeLocale(''), null);
  });

  it('applies precedence: ?lang > localStorage > navigator.language > en', () => {
    assert.equal(
      resolveLocale({ search: '?lang=zh-CN', stored: 'en', browserLang: 'en-US' }),
      'zh-CN',
    );
    assert.equal(
      resolveLocale({ search: '?lang=en', stored: 'zh-CN', browserLang: 'zh-CN' }),
      'en',
    );
    assert.equal(
      resolveLocale({ search: '', stored: 'zh-CN', browserLang: 'en-US' }),
      'zh-CN',
    );
    assert.equal(
      resolveLocale({ search: '', stored: '', browserLang: 'zh-Hans-CN' }),
      'zh-CN',
    );
    assert.equal(
      resolveLocale({ search: '', stored: '', browserLang: 'en-GB' }),
      'en',
    );
    assert.equal(
      resolveLocale({ search: '', stored: '', browserLang: 'de-DE' }),
      'en',
    );
  });

  it('interpolates variables and localizes backend error messages', () => {
    assert.equal(t('services.statusOnlineMs', { ms: 12 }, 'en'), 'Online 12ms');
    assert.equal(t('services.statusOnlineMs', { ms: 12 }, 'zh-CN'), '在线 12ms');
    assert.equal(
      localizeBackendMessage('Port must be an integer between 1 and 65535', 'zh-CN'),
      '端口必须是 1 到 65535 之间的整数',
    );
    assert.equal(
      localizeBackendMessage('未找到对应服务', 'en'),
      'Service not found',
    );
  });
});

describe('public/index.html i18n and toggle markup', () => {
  const html = fs.readFileSync(INDEX_HTML_PATH, 'utf-8');

  it('uses single-button #lang-toggle and #theme-toggle controls and clean branding', () => {
    assert.match(html, /id="lang-toggle"/);
    assert.match(html, /id="theme-toggle"/);
    assert.match(html, /<script type="module" src="\/app\.js\?v=\d+"><\/script>/);
    assert.match(html, /<title>Kata Portal<\/title>/);
    assert.match(html, /<h1 id="portal-title">Kata Portal<\/h1>/);
  });

  it('references only valid translation keys in data-i18n attributes', () => {
    const attrRegex = /data-i18n(?:-(?:title|aria-label|placeholder))?="([^"]+)"/g;
    const keys = [...html.matchAll(attrRegex)].map((m) => m[1]);
    assert.ok(keys.length >= 25, 'expected data-i18n keys in index.html');
    for (const key of keys) {
      assert.ok(
        Object.prototype.hasOwnProperty.call(TRANSLATIONS.en, key),
        `missing en key referenced by index.html: ${key}`,
      );
      assert.ok(
        Object.prototype.hasOwnProperty.call(TRANSLATIONS['zh-CN'], key),
        `missing zh-CN key referenced by index.html: ${key}`,
      );
    }
  });
});
