'use strict';

const https = require('https');
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { spawn } = require('child_process');

const GITHUB_LATEST_API = '[https://api.github.com/repos/Miladmi1994/FloatingMic/releases/latest](https://api.github.com/repos/Miladmi1994/FloatingMic/releases/latest)';
const ASSET_NAME = 'FloatingMic-Windows.zip';
const USER_AGENT = 'FloatingMic-Windows-Updater';

function parseVersionParts(v) {
  return String(v || '')
    .trim()
    .replace(/^v/i, '')
    .split(/[^0-9]+/)
    .filter(Boolean)
    .map((n) => parseInt(n, 10) || 0);
}

// Returns >0 if a > b, <0 if a < b, 0 if equal (3.5 == 3.5.0).
function compareVersions(a, b) {
  const pa = parseVersionParts(a);
  const pb = parseVersionParts(b);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const da = pa[i] || 0;
    const db = pb[i] || 0;
    if (da !== db) return da - db;
  }
  return 0;
}

function parseLatestRelease(json) {
  if (!json || typeof json !== 'object') {
    throw new Error('Invalid GitHub release payload');
  }
  const tag = String(json.tag_name || '').trim();
  if (!tag) throw new Error('Release tag_name is missing');
  const assets = Array.isArray(json.assets) ? json.assets : [];
  const winAsset = assets.find((a) => a && a.name === ASSET_NAME) ||
    assets.find((a) => a && /windows.*\.zip$/i.test(a.name || ''));
  return {
    tag,
    version: tag.replace(/^v/i, ''),
    htmlUrl: String(json.html_url || ''),
    downloadUrl: winAsset ? String(winAsset.browser_download_url || '') : '',
    assetName: winAsset ? String(winAsset.name || ASSET_NAME) : ASSET_NAME,
    size: winAsset && typeof winAsset.size === 'number' ? winAsset.size : 0,
  };
}

function fetchJson(url, maxRedirects = 5) {
  return new Promise((resolve, reject) => {
    const mod = url.startsWith('https:') ? https : http;
    const req = mod.get(url, {
      headers: {
        'User-Agent': USER_AGENT,
        Accept: 'application/vnd.github+json',
      },
      timeout: 15000,
    }, (res) => {
      if ([301, 302, 303, 307, 308].includes(res.statusCode) && res.headers.location && maxRedirects > 0) {
        res.resume();
        const nextUrl = new URL(res.headers.location, url).toString();
        return resolve(fetchJson(nextUrl, maxRedirects - 1));
      }
      if (res.statusCode !== 200) {
        res.resume();
        return reject(new Error(`HTTP ${res.statusCode}`));
      }
      let data = '';
      res.setEncoding('utf8');
      res.on('data', (chunk) => { data += chunk; });
      res.on('end', () => {
        try {
          resolve(JSON.parse(data));
        } catch (err) {
          reject(err);
        }
      });
    });
    req.on('timeout', () => { req.destroy(new Error('Request timed out')); });
    req.on('error', reject);
  });
}

async function checkForUpdate(currentVersion, apiUrl = GITHUB_LATEST_API) {
  const json = await fetchJson(apiUrl);
  const info = parseLatestRelease(json);
  const hasUpdate = compareVersions(info.version, currentVersion) > 0 && !!info.downloadUrl;
  return {
    hasUpdate,
    currentVersion: String(currentVersion || ''),
    latestVersion: info.version,
    tag: info.tag,
    downloadUrl: info.downloadUrl,
    assetName: info.assetName,
    size: info.size,
    htmlUrl: info.htmlUrl,
  };
}

function downloadFile(url, destPath, onProgress, signal) {
  return new Promise((resolve, reject) => {
    let activeReq = null;
    let fileStream = null;
    let settled = false;

    function finishErr(err) {
      if (settled) return;
      settled = true;
      if (fileStream) {
        try { fileStream.destroy(); } catch {}
      }
      try { fs.unlinkSync(destPath); } catch {}
      reject(err);
    }

    if (signal) {
      if (signal.aborted) return finishErr(new Error('Download cancelled'));
      signal.addEventListener('abort', () => {
        if (activeReq) {
          try { activeReq.destroy(); } catch {}
        }
        finishErr(new Error('Download cancelled'));
      }, { once: true });
    }

    function start(currentUrl, redirectsLeft) {
      const mod = currentUrl.startsWith('https:') ? https : http;
      activeReq = mod.get(currentUrl, {
        headers: { 'User-Agent': USER_AGENT },
        timeout: 30000,
      }, (res) => {
        if ([301, 302, 303, 307, 308].includes(res.statusCode) && res.headers.location && redirectsLeft > 0) {
          res.resume();
          const nextUrl = new URL(res.headers.location, currentUrl).toString();
          return start(nextUrl, redirectsLeft - 1);
        }
        if (res.statusCode !== 200) {
          res.resume();
          return finishErr(new Error(`HTTP ${res.statusCode}`));
        }
        const total = parseInt(res.headers['content-length'] || '0', 10) || 0;
        let downloaded = 0;
        let lastEmit = 0;

        fs.mkdirSync(path.dirname(destPath), { recursive: true });
        fileStream = fs.createWriteStream(destPath);
        fileStream.on('error', finishErr);

        res.on('data', (chunk) => {
          downloaded += chunk.length;
          const now = Date.now();
          if (onProgress && (now - lastEmit >= 120 || (total > 0 && downloaded >= total))) {
            lastEmit = now;
            const percent = total > 0 ? Math.min(100, Math.round((downloaded * 100) / total)) : -1;
            onProgress({ downloaded, total, percent });
          }
        });

        res.on('error', finishErr);
        res.pipe(fileStream);

        fileStream.on('finish', () => {
          if (settled) return;
          settled = true;
          fileStream.close(() => {
            if (onProgress) onProgress({ downloaded, total: total || downloaded, percent: 100 });
            resolve(destPath);
          });
        });
      });

      activeReq.on('timeout', () => {
        activeReq.destroy(new Error('Download timed out'));
      });
      activeReq.on('error', finishErr);
    }

    start(url, 8);
  });
}

function applyUpdateAndRestart(zipPath, appDir, exePath, pid) {
  if (!zipPath || !fs.existsSync(zipPath)) {
    throw new Error('Downloaded update archive not found');
  }
  const workDir = path.join(os.tmpdir(), `floatingmic-update-${Date.now()}`);
  const extractDir = path.join(workDir, 'extracted');
  const scriptPath = path.join(workDir, 'apply-update.ps1');
  fs.mkdirSync(workDir, { recursive: true });

  const esc = (s) => String(s).replace(/'/g, "''");
  const psScript = [
    `$ErrorActionPreference = 'Stop'`,
    `$pidToWait = ${Number(pid) || 0}`,
    `if ($pidToWait -gt 0) {`,
    `  for ($i = 0; $i -lt 60; $i++) {`,
    `    if (-not (Get-Process -Id $pidToWait -ErrorAction SilentlyContinue)) { break }`,
    `    Start-Sleep -Milliseconds 500`,
    `  }`,
    `}`,
    `Expand-Archive -Path '${esc(zipPath)}' -DestinationPath '${esc(extractDir)}' -Force`,
    `$src = Join-Path '${esc(extractDir)}' 'FloatingMic'`,
    `if (-not (Test-Path $src)) { $src = '${esc(extractDir)}' }`,
    `Copy-Item -Path (Join-Path $src '*') -Destination '${esc(appDir)}' -Recurse -Force`,
    `Start-Process -FilePath '${esc(exePath)}'`,
    `Remove-Item -Path '${esc(zipPath)}' -Force -ErrorAction SilentlyContinue`,
    `Remove-Item -Path '${esc(workDir)}' -Recurse -Force -ErrorAction SilentlyContinue`,
  ].join('\r\n');

  fs.writeFileSync(scriptPath, psScript, 'utf8');

  const child = spawn('powershell.exe', [
    '-NoProfile',
    '-ExecutionPolicy', 'Bypass',
    '-WindowStyle', 'Hidden',
    '-File', scriptPath,
  ], {
    detached: true,
    windowsHide: true,
    stdio: 'ignore',
  });
  child.unref();
  return scriptPath;
}

module.exports = {
  GITHUB_LATEST_API,
  ASSET_NAME,
  compareVersions,
  parseLatestRelease,
  checkForUpdate,
  downloadFile,
  applyUpdateAndRestart,
};
