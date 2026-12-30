'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { compareVersions, parseLatestRelease } = require('../updater');

test('compareVersions handles v-prefix and trailing zeros', () => {
  assert.equal(compareVersions('3.5.0', 'v3.5'), 0);
  assert.equal(compareVersions('v3.5', '3.5.0'), 0);
  assert.ok(compareVersions('v3.6', '3.5.0') > 0);
  assert.ok(compareVersions('3.5.1', '3.5.0') > 0);
  assert.ok(compareVersions('3.4', '3.5.0') < 0);
  assert.ok(compareVersions('v3.10', 'v3.9') > 0);
});

test('parseLatestRelease extracts FloatingMic-Windows.zip asset', () => {
  const info = parseLatestRelease({
    tag_name: 'v3.6',
    html_url: '[https://github.com/Miladmi1994/FloatingMic/releases/tag/v3.6](https://github.com/Miladmi1994/FloatingMic/releases/tag/v3.6)',
    assets: [
      { name: 'FloatingMic-3.6-fa-en.apk', browser_download_url: '[https://example.com/a.apk](https://example.com/a.apk)', size: 100 },
      { name: 'FloatingMic-Windows.zip', browser_download_url: '[https://example.com/win.zip](https://example.com/win.zip)', size: 188000000 },
    ],
  });
  assert.equal(info.tag, 'v3.6');
  assert.equal(info.version, '3.6');
  assert.equal(info.downloadUrl, '[https://example.com/win.zip](https://example.com/win.zip)');
  assert.equal(info.size, 188000000);
});

test('parseLatestRelease handles missing Windows asset gracefully', () => {
  const info = parseLatestRelease({
    tag_name: 'v3.6',
    html_url: '[https://example.com/r](https://example.com/r)',
    assets: [{ name: 'FloatingMic-3.6-fa-en.apk', browser_download_url: '[https://example.com/a.apk](https://example.com/a.apk)', size: 100 }],
  });
  assert.equal(info.downloadUrl, '');
  assert.equal(info.size, 0);
});
