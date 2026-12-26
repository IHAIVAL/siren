// The preview feed's 30-second clips (docs/PREVIEW_FEED_PLAN.md, 1.1), asked as the app asks them: from inside the hidden
// open.spotify.com page, the public embed page of a song without credentials (no account, no token, no cookie). Counts how
// many songs of well-known lists have one, how long it takes and what the clip's server says. No sound is saved.
import { chromium } from 'playwright';
import fs from 'fs';
const OUT = process.env.OUT_DIR;
fs.mkdirSync(OUT, { recursive: true });
const out = [];
const log = (...a) => { const s = a.map(x => typeof x === 'string' ? x : JSON.stringify(x)).join(' '); out.push(s); console.log(s); };
const browser = await chromium.launch();
// (the user agent the app gives its hidden page: SpotifyOpen.desktopUa)
const ctx = await browser.newContext({ locale: 'ko-KR', userAgent: 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36' });
const page = await ctx.newPage();
const lists = {};
page.on('response', async r => {
  if (!r.url().includes('pathfinder')) return;
  try { const t = await r.text(); for (const m of t.matchAll(/spotify:track:([A-Za-z0-9]{22})/g)) (lists[at] ||= new Set()).add(m[1]); } catch (e) {}
});
let at = '';
const visit = async (name, path) => {
  at = name;
  try { await page.goto('https://open.spotify.com' + path, { waitUntil: 'domcontentloaded', timeout: 60000 }); } catch (e) { log('goto failed', String(e)); }
  await page.waitForTimeout(12000);
  log('list', name, (lists[name] || new Set()).size);
};
await visit('global top 50', '/playlist/37i9dQZEVXbMDoHDwVN2tF');
await visit('korea top 50', '/playlist/37i9dQZEVXbNxXF4SkHj9F');
await visit('japan top 50', '/playlist/37i9dQZEVXbKXQ4mDTEBXq');
await visit("today's top hits", '/playlist/37i9dQZF1DXcBWIGoYBM5M');
await visit('YOASOBI', '/artist/64tJ2EAv1R6UaZqc4iOCyj');
await visit('Vaundy', '/artist/2IUl3m1H1EQ7QfNbNWvgru');
await visit('Eminem', '/artist/7dGJo4pcD2V6oG8kP0tJRR');
await visit('NewJeans', '/artist/6HvZYsbFfjnjFrWF950C9d');
await visit('Fall Out Boy', '/artist/4UXqAaa6dQYAk18Lv7PEgX');
// one at a time, as the app will (this card and the next)
const ask = id => page.evaluate(async id => {
  const t0 = performance.now();
  try {
    const r = await fetch('https://open.spotify.com/embed/track/' + id, { credentials: 'omit', cache: 'no-store' });
    const t = await r.text();
    const m = /<script id="__NEXT_DATA__"[^>]*>([\s\S]*?)<\/script>/.exec(t);
    let url = null, dur = null;
    if (m) { const e = (((JSON.parse(m[1]).props || {}).pageProps || {}).state || {}); const x = (e.data || {}).entity || {}; url = (x.audioPreview || {}).url || null; dur = x.duration; }
    return { status: r.status, len: t.length, data: !!m, url, dur, ms: Math.round(performance.now() - t0) };
  } catch (e) { return { status: 0, err: String(e), ms: Math.round(performance.now() - t0) }; }
}, id);
let first = null; const all = { n: 0, yes: 0 }; const ms = []; const hosts = {};
for (const [name, set] of Object.entries(lists)) {
  const ids = [...set].slice(0, 30); let yes = 0, bad = {}, none = [];
  for (const id of ids) {
    const a = await ask(id);
    ms.push(a.ms);
    if (a.url) { yes++; first ||= a.url; const u = new URL(a.url); const k = u.protocol + '//' + u.host + u.pathname.replace(/[^/]+$/, '*'); hosts[k] = (hosts[k] || 0) + 1; } else { none.push(id); const k = a.status + (a.err ? ' ' + a.err : a.data ? ' data without a clip' : ' no data'); bad[k] = (bad[k] || 0) + 1; }
    await page.waitForTimeout(250);
  }
  all.n += ids.length; all.yes += yes;
  log('clips', name, yes + '/' + ids.length, bad, none.slice(0, 6));
}
ms.sort((a, b) => a - b);
log('TOTAL', all.yes + '/' + all.n, 'ms median', ms[ms.length >> 1], 'p90', ms[Math.floor(ms.length * 0.9)], hosts);
if (first) {
  const r = await fetch(first, { headers: { range: 'bytes=0-65535' } });
  const b = new Uint8Array(await r.arrayBuffer());
  log('clip', r.status, r.headers.get('content-type'), r.headers.get('content-range'), 'starts', [...b.slice(0, 4)].map(x => x.toString(16)).join(' '));
  const a = await fetch(first, { method: 'HEAD' });
  log('clip whole', a.status, a.headers.get('content-length'), a.headers.get('accept-ranges'), a.headers.get('cache-control'));
}
fs.writeFileSync(OUT + '/preview.txt', out.join('\n') + '\n');
for (const l of out.filter(l => /^(TOTAL|clip)/.test(l))) console.log('::notice::' + l);
await browser.close();
