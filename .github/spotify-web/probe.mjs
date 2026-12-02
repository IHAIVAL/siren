// One CI run (thread "Get around Spotify request limits", 2026-12-02): what open.spotify.com's web player does for its
// token, and whether that token answers the same api.spotify.com/v1 catalog paths the app asks. Never prints a token.
import { chromium } from 'playwright';
import fs from 'fs';
const out = [];
const log = (...a) => { const s = a.map(x => typeof x === 'string' ? x : JSON.stringify(x)).join(' '); out.push(s); console.log(s); };
const UA = 'Mozilla/5.0 (Linux; Android 15; SM-F956N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36';
const browser = await chromium.launch();
const ctx = await browser.newContext({ userAgent: process.argv[3] === 'mobile' ? UA : undefined, locale: 'ko-KR' });
const page = await ctx.newPage();
const ops = new Set();
page.on('request', r => {
  const u = r.url();
  if (/api\/token|get_access_token|clienttoken|pathfinder|api\.spotify\.com/.test(u)) {
    const h = r.headers();
    let op = '';
    if (u.includes('pathfinder')) {
      try { const b = r.postDataJSON(); op = b ? (b.operationName + ' ' + JSON.stringify(b.extensions || {})) : ''; } catch (e) {}
      try { const q = new URL(u).searchParams; if (q.get('operationName')) op = q.get('operationName') + ' ' + q.get('extensions'); } catch (e) {}
      ops.add(op);
    }
    log('REQ', r.method(), u.replace(/totp=[^&]*/, 'totp=…').slice(0, 220), 'auth:', !!h['authorization'], 'client-token:', !!h['client-token'], op.slice(0, 200));
  }
});
page.on('response', async r => {
  const u = r.url();
  if (/api\/token|get_access_token|clienttoken/.test(u)) {
    let keys = '';
    try { const j = await r.json(); keys = Object.keys(j).join(',') + ' anon=' + j.isAnonymous + ' clientId=' + (j.clientId || '').slice(0, 6) + '…'; } catch (e) { keys = 'not json'; }
    log('RES', r.status(), u.split('?')[0], keys);
  }
});
// hook like the app would: capture the bearer the page sends
await page.addInitScript(() => {
  window.__tok = null;
  const of = window.fetch;
  window.fetch = function (i, init) {
    try {
      const h = (init && init.headers) || (i && i.headers);
      let a = null;
      if (h) a = (typeof h.get === 'function') ? h.get('authorization') : (h.authorization || h.Authorization);
      if (a && /^Bearer /.test(a)) window.__tok = a.slice(7);
    } catch (e) {}
    return of.apply(this, arguments);
  };
  const sh = XMLHttpRequest.prototype.setRequestHeader;
  XMLHttpRequest.prototype.setRequestHeader = function (k, v) {
    try { if (/^authorization$/i.test(k) && /^Bearer /.test(v)) window.__tok = v.slice(7); } catch (e) {}
    return sh.apply(this, arguments);
  };
});
const artist = process.argv[2] || '4Z8W4fKeB5YxbusRsdQVPb';
try {
  await page.goto('https://open.spotify.com/artist/' + artist, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForTimeout(15000);
} catch (e) { log('goto failed', String(e)); }
log('hooked token present:', await page.evaluate(() => !!window.__tok));
const paths = [
  '/artists/' + artist,
  '/artists/' + artist + '/albums?include_groups=album,single&limit=50',
  '/artists/' + artist + '/albums?include_groups=album,single,compilation,appears_on&limit=50&market=KR',
  '/artists/' + artist + '/top-tracks?market=KR',
  '/artists/' + artist + '/related-artists',
  '/search?q=vaundy&type=artist,album,track&limit=10',
  '/search?q=vaundy&type=artist,album,track&limit=10&market=KR',
  '/browse/new-releases?limit=20',
  '/me',
];
for (const p of paths) {
  const r = await page.evaluate(async (p) => {
    if (!window.__tok) return 'no token';
    try {
      const res = await fetch('https://api.spotify.com/v1' + p, { headers: { Authorization: 'Bearer ' + window.__tok } });
      const t = await res.text();
      let summary = '';
      try {
        const j = JSON.parse(t);
        summary = Object.keys(j).join(',');
        if (j.items) summary += ' items=' + j.items.length + ' total=' + j.total;
        if (j.tracks && j.tracks.length !== undefined) summary += ' tracks=' + j.tracks.length;
        if (j.artists && j.artists.items) summary += ' artists=' + j.artists.items.length;
        if (j.error) summary += ' error=' + JSON.stringify(j.error);
      } catch (e) { summary = t.slice(0, 120); }
      return res.status + ' ' + summary + ' retry-after=' + res.headers.get('retry-after');
    } catch (e) { return 'fetch threw ' + e; }
  }, p);
  log('API', p, '=>', r);
}
log('pathfinder ops seen:', [...ops]);
// discography page: which operation lists every release
ops.clear();
try {
  await page.goto('https://open.spotify.com/artist/' + artist + '/discography/all', { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForTimeout(10000);
} catch (e) { log('disco goto failed', String(e)); }
log('pathfinder ops on discography:', [...ops]);
fs.mkdirSync(process.env.OUT_DIR, { recursive: true });
fs.writeFileSync(process.env.OUT_DIR + '/probe-' + (process.argv[3] || 'desktop') + '.txt', out.join('\n') + '\n');
await browser.close();
