#!/usr/bin/env node
/**
 * Turns the Gradle release APK into GitHub Release assets:
 *   dist/chatdesk-v<version>.apk
 *   dist/update.json
 *   dist/release-body.md
 */
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const DIST = path.join(ROOT, 'dist');

function fail(message) {
  console.error('[release] ERROR: ' + message);
  process.exit(1);
}

const props = Object.fromEntries(fs.readFileSync(path.join(ROOT, 'version.properties'), 'utf8')
  .replace(/^\uFEFF/, '').split(/\r?\n/).filter((l) => l.trim() && !l.trim().startsWith('#'))
  .map((l) => { const i = l.indexOf('='); return [l.slice(0, i).trim(), l.slice(i + 1).trim()]; }));
const versionName = props.VERSION_NAME;
const versionCode = Number(props.VERSION_CODE);
if (!versionName || !Number.isFinite(versionCode)) fail('version.properties is missing VERSION_NAME/VERSION_CODE.');

const apkSource = path.join(ROOT, 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');
if (!fs.existsSync(apkSource)) {
  fail('Release APK missing: app/build/outputs/apk/release/app-release.apk. Run `gradlew :app:assembleRelease` first.');
}
const notesPath = path.join(ROOT, 'release-notes', `v${versionName}.md`);
if (!fs.existsSync(notesPath)) fail(`Missing release notes: release-notes/v${versionName}.md`);
const notes = fs.readFileSync(notesPath, 'utf8').trim();

fs.mkdirSync(DIST, { recursive: true });
const assetName = `chatdesk-v${versionName}.apk`;
const apkPath = path.join(DIST, assetName);
fs.copyFileSync(apkSource, apkPath);
const bytes = fs.readFileSync(apkPath);
const sha256 = crypto.createHash('sha256').update(bytes).digest('hex');
const publishedAt = process.env.RELEASE_PUBLISHED_AT || new Date().toISOString();

const manifest = {
  versionName,
  versionCode,
  packageName: 'com.ctomall.chatdesk',
  apkAsset: assetName,
  sha256,
  sizeBytes: bytes.length,
  publishedAt,
  notes
};
fs.writeFileSync(path.join(DIST, 'update.json'), JSON.stringify(manifest, null, 2) + '\n');

const body = [
  notes,
  '',
  '---',
  '',
  '### 下载',
  '',
  `- 安装包：\`${assetName}\`（${(bytes.length / 1024).toFixed(1)} KB）`,
  `- SHA-256：\`${sha256}\``,
  `- versionCode：\`${versionCode}\` · 包名：\`com.ctomall.chatdesk\``,
  '',
  '### 安装与升级',
  '',
  '- 首次安装：下载 APK，按 Android 系统提示允许安装来自此来源的应用。',
  '- 在线更新：打开 **ChatDesk → 工具 → 在线更新 → 检查更新 → 一键升级**。系统会在安装器里再让你确认一次。',
  '- v1.0.2 原型使用不同的包名（`com.ctomall.chatdesk.prototype`），不能直接覆盖升级到这个原生版；请直接安装本版本，旧原型可保留或手动卸载。',
  '- 原生版之后的版本沿用 `com.ctomall.chatdesk` 和同一签名证书，因此可以应用内覆盖升级。',
  '',
  '### 更新机制',
  '',
  '应用只读取本仓库最新非草稿、非预发布的 GitHub Release，解析 `update.json` 与 APK 资产。下载后在本机校验 SHA-256、包名、versionCode 与签名证书，再打开 Android 系统安装器。',
  '',
  '此版本是 v1.0.2 交互基线的原生重写，当前使用本地示例数据，未接入真实 WhatsApp API、通话或 AI 后端。',
  ''
].join('\n');
fs.writeFileSync(path.join(DIST, 'release-body.md'), body + '\n');
console.log('[release] wrote dist/update.json, dist/release-body.md and ' + assetName);
console.log(`[release] v${versionName} (${versionCode}) · ${bytes.length} bytes · sha256=${sha256}`);

