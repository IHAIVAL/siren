// CI probe, run 3 (playlists). (thread "Get around Spotify request limits", 2026-12-02), run 2. Run 1: the web player's anonymous token gets
// 429 at once on every api.spotify.com/v1 path, while the page itself reads through api-partner pathfinder (persisted
// GraphQL queries) with Authorization + client-token. This run records which operations each page uses (name, hash,
// variables), saves one answer of each (public catalog data) to write the app's readers, and replays a few from inside
// the page with the page's own headers. Never prints or saves a token.
import { chromium } from 'playwright';
import fs from 'fs';
const OUT = process.env.OUT_DIR;
fs.mkdirSync(OUT, { recursive: true });
const out = [];
const log = (...a) => { const s = a.map(x => typeof x === 'string' ? x : JSON.stringify(x)).join(' '); out.push(s); console.log(s); };
const browser = await chromium.launch();
const ctx = await browser.newContext({ locale: 'ko-KR' });
const page = await ctx.newPage();
const seen = {};
let headers = null;
page.on('request', r => {
  const u = r.url();
  if (!u.includes('pathfinder')) return;
  const h = r.headers();
  if (h['authorization']) headers = { authorization: h['authorization'], 'client-token': h['client-token'] || '', 'app-platform': h['app-platform'] || '', 'spotify-app-version': h['spotify-app-version'] || '', 'content-type': h['content-type'] || '' };
  let b = null; try { b = r.postDataJSON(); } catch (e) {}
  const name = b && b.operationName;
  if (!name) { log('pathfinder non-json', r.method(), u.slice(0, 120)); return; }
  log('OP', name, b.extensions && b.extensions.persistedQuery && b.extensions.persistedQuery.sha256Hash, JSON.stringify(b.variables).slice(0, 300));
  log('HDR names', Object.keys(h).filter(k => !/cookie/i.test(k)).join(','));
});
page.on('response', async r => {
  const u = r.url();
  if (!u.includes('pathfinder')) return;
  let b = null; try { b = r.request().postDataJSON(); } catch (e) {}
  const name = (b && b.operationName) || 'unknown';
  if (seen[name]) return;
  seen[name] = true;
  try {
    const t = await r.text();
    log('ANS', name, r.status(), t.length);
    fs.writeFileSync(OUT + '/op-' + name + '.json', t.slice(0, 600000));
  } catch (e) { log('ANS', name, 'unreadable', String(e)); }
});
const visit = async (path, wait = 12000) => {
  log('--- visit', path);
  try { await page.goto('https://open.spotify.com' + path, { waitUntil: 'domcontentloaded', timeout: 60000 }); } catch (e) { log('goto failed', String(e)); }
  await page.waitForTimeout(wait);
  try { await page.mouse.wheel(0, 3000); await page.waitForTimeout(3000); } catch (e) {}
};
const artist = '4Z8W4fKeB5YxbusRsdQVPb';
// run 3 (user 2026-12-02 chose: library and playlists from the web player too): what a playlist page and the library
// pages ask, signed out (public playlists answer; the library needs a sign-in, which CI does not have)
await visit('/playlist/37i9dQZF1DXcBWIGoYBM5M', 15000);
await visit('/playlist/37i9dQZF1DX4JAvHpjipBk', 12000);
await visit('/collection/tracks', 8000);
await visit('/collection/playlists', 8000);
await visit('/', 10000);
// replay from inside the page with the page's own headers: does a hand-made call answer?
const ops = [];
for (const f of fs.readdirSync(OUT)) if (f.startsWith('op-')) ops.push(f.slice(3, -5));
log('ops saved', ops);
if (headers) {
  const tries = [];
  const hashOf = name => { const l = out.find(x => x.startsWith('OP ' + name + ' ')); return l ? l.split(' ')[2] : null; };
  const fp = hashOf('fetchPlaylist');
  if (fp) tries.push({ operationName: 'fetchPlaylist', variables: { uri: 'spotify:playlist:37i9dQZF1DXcBWIGoYBM5M', offset: 25, limit: 50, enableWatchFeedEntrypoint: false }, extensions: { persistedQuery: { version: 1, sha256Hash: fp } } });
  const fc = hashOf('fetchPlaylistContents');
  if (fc) tries.push({ operationName: 'fetchPlaylistContents', variables: { uri: 'spotify:playlist:37i9dQZF1DXcBWIGoYBM5M', offset: 25, limit: 50 }, extensions: { persistedQuery: { version: 1, sha256Hash: fc } } });
  const disc = hashOf('queryArtistDiscographyAll');
  if (disc) tries.push({ operationName: 'queryArtistDiscographyAll', variables: { uri: 'spotify:artist:' + artist, offset: 0, limit: 50, order: 'DATE_DESC' }, extensions: { persistedQuery: { version: 1, sha256Hash: disc } } });
  const ov = hashOf('queryArtistOverview');
  if (ov) tries.push({ operationName: 'queryArtistOverview', variables: { uri: 'spotify:artist:0Ehl5ztvDqOfLB5bgaR5kG', locale: '' }, extensions: { persistedQuery: { version: 1, sha256Hash: ov } } });
  for (const body of tries) {
    for (const withCt of [true, false]) {
      const h = Object.assign({}, headers); if (!withCt) delete h['client-token'];
      const r = await page.evaluate(async ([h, body]) => {
        try {
          const res = await fetch('https://api-partner.spotify.com/pathfinder/v2/query', { method: 'POST', headers: h, body: JSON.stringify(body) });
          const t = await res.text();
          return res.status + ' ' + t.length + ' ' + t.slice(0, 160);
        } catch (e) { return 'threw ' + e; }
      }, [h, body]);
      log('REPLAY', body.operationName, 'client-token:', withCt, '=>', r);
    }
  }
}
fs.writeFileSync(OUT + '/probe.txt', out.join('\n') + '\n');
await browser.close();
