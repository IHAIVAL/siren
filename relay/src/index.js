// Siren self-test relay (Cloudflare Worker).
//
// Testers press one button in Settings > Debug > Self test; the app sends the report here and this worker puts it on
// the repository's `selftest-reports` branch, optionally with a short Korean summary from the Claude API, and opens a
// GitHub issue so the owner is told. The GitHub token and the Anthropic API key live only here (Worker secrets), never
// in the APK.
//
// Three small requests per report (each well under the free plan's CPU time per request):
//   POST /v1/begin   JSON {app, model, android, counts, md, json, shots:[names]}  -> {ticket, folder}
//                    (kind: "feedback": a tester's own complaint, md = what they wrote, shots = their pictures)
//   POST /v1/file    ?ticket=…&name=x.jpg, body = the picture in base64          -> {sha}
//   POST /v1/finish  JSON {ticket, files:[{name, sha}]}                           -> {url, issue, summary}
// Every request carries the app key (X-Siren-Key). The ticket is signed here (HMAC), so /file and /finish only work for
// a report /begin accepted.
//
// Limits (vars in wrangler.toml): reports a day in all and per phone model, and dollars a month for the Claude API.
// Counts are kept in usage/<YYYY-MM>.json on the reports branch, written in the same commit as each report.

import Anthropic from "@anthropic-ai/sdk";

const GH = "https://api.github.com";
const MAX_MD = 400_000;          // characters of report.md
const MAX_JSON = 800_000;        // characters of report.json
const MAX_SHOTS = 24;
const MAX_SHOT_B64 = 2_800_000;  // about 2 MB of picture
const TICKET_TTL_MS = 30 * 60_000;
const NAME_RE = /^[A-Za-z0-9_.-]{1,80}\.(jpg|jpeg|png|webp)$/;
// dollars per million tokens [input, output]; an unknown model is priced high so the cap still holds
const PRICES = {
  "claude-opus-5-5": [4, 20],
  "claude-sonnet-5-5": [2, 10],
  "claude-haiku-5-5": [0.1, 0.5],
};
const UNKNOWN_PRICE = [10, 50];

export default {
  async fetch(request, env) {
    try {
      return await route(request, env);
    } catch (e) {
      if (e instanceof HttpError) return json({ error: e.message }, e.status);
      console.error("relay error", e && e.stack || e);
      return json({ error: "relay error" }, 500);
    }
  },
};

class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

async function route(request, env) {
  const url = new URL(request.url);
  if (request.method === "GET" && url.pathname === "/") return json({ ok: true, service: "siren-selftest-relay" });
  if (request.method !== "POST") throw new HttpError(405, "POST only");
  if (!env.GITHUB_TOKEN || !env.APP_KEY) throw new HttpError(503, "relay not set up (secrets missing)");
  if (!safeEqual(request.headers.get("X-Siren-Key") || "", env.APP_KEY)) throw new HttpError(401, "wrong app key");
  switch (url.pathname) {
    case "/v1/begin": return begin(request, env);
    case "/v1/file": return file(request, env, url);
    case "/v1/finish": return finish(request, env);
    default: throw new HttpError(404, "no such path");
  }
}

// ---------------------------------------------------------------- begin

async function begin(request, env) {
  const body = await readJson(request, MAX_MD + MAX_JSON + 20_000);
  const md = str(body.md);
  const fb = body.kind === "feedback";
  const js = fb ? "" : str(body.json);
  if (!md) throw new HttpError(400, "report.md missing");
  if (md.length > MAX_MD || js.length > MAX_JSON) throw new HttpError(413, "report too large");
  const shots = Array.isArray(body.shots) ? body.shots.map(String) : [];
  if (shots.length > MAX_SHOTS) throw new HttpError(413, "too many screenshots");
  for (const n of shots) if (!NAME_RE.test(n)) throw new HttpError(400, "bad screenshot name");
  const app = clean(body.app, /[^A-Za-z0-9.+-]/g, 32) || "unknown";
  const model = clean(body.model, /[^A-Za-z0-9 _-]/g, 40) || "unknown";
  const android = clean(body.android, /[^A-Za-z0-9.]/g, 12);
  const c = body.counts || {};
  const counts = { fail: int(c.fail), warn: int(c.warn), pass: int(c.pass), skip: int(c.skip) };

  // early answer when today's limits are already reached (finish checks again)
  const head = await branchHead(env);
  const usage = head ? await readUsage(env, head.commit) : null;
  limitCheck(env, usage, model, fb);

  const mdBlob = await gh(env, "POST", `/repos/${repo(env)}/git/blobs`, { content: scrub(md), encoding: "utf-8" }, 201);
  const jsBlob = js ? await gh(env, "POST", `/repos/${repo(env)}/git/blobs`, { content: scrub(js), encoding: "utf-8" }, 201) : null;
  const now = kst();
  const folder = `${fb ? "feedback" : "reports"}/${now.stamp}_${app}_${model.replace(/ /g, "")}_${rand(4)}`;
  const ticket = await sign(env, {
    k: fb ? "fb" : "st", f: folder, md: mdBlob.sha, js: jsBlob && jsBlob.sha, s: shots, app, model, android, counts,
    exp: Date.now() + TICKET_TTL_MS,
  });
  return json({ ticket, folder });
}

// ---------------------------------------------------------------- file

async function file(request, env, url) {
  const t = await verify(env, url.searchParams.get("ticket") || "");
  const name = url.searchParams.get("name") || "";
  if (!t.s.includes(name)) throw new HttpError(400, "screenshot not named at begin");
  const len = Number(request.headers.get("Content-Length") || 0);
  if (len > MAX_SHOT_B64 + 16) throw new HttpError(413, "screenshot too large");
  const b64 = (await request.text()).trim();
  if (b64.length > MAX_SHOT_B64) throw new HttpError(413, "screenshot too large");
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(b64)) throw new HttpError(400, "not base64");
  // only pictures: JPEG, PNG or WebP by their first bytes
  if (!(b64.startsWith("/9j/") || b64.startsWith("iVBORw0KGgo") || b64.startsWith("UklGR"))) throw new HttpError(415, "not a picture");
  const blob = await gh(env, "POST", `/repos/${repo(env)}/git/blobs`, { content: b64, encoding: "base64" }, 201);
  return json({ sha: blob.sha });
}

// ---------------------------------------------------------------- finish

async function finish(request, env) {
  const body = await readJson(request, 20_000);
  const t = await verify(env, str(body.ticket));
  const files = Array.isArray(body.files) ? body.files : [];
  const shots = [];
  for (const f of files) {
    const name = str(f && f.name), sha = str(f && f.sha);
    if (!t.s.includes(name) || !/^[0-9a-f]{40}$/.test(sha)) throw new HttpError(400, "bad file entry");
    shots.push({ name, sha });
  }
  const month = kst().month;
  let summary = null, cost = 0, issueUrl = null, creditError = null, alerts = [], notice = null, spent = 0;

  // the report's text, for the summary and the list of problems on the gallery page
  const mdText = b64decode((await gh(env, "GET", `/repos/${repo(env)}/git/blobs/${t.md}`, null, 200)).content);
  // which check took each screenshot (report.json items carry a "shot: <name>" line), for the captions
  let captions = {};
  if (t.js) {
    try { captions = shotCaptions(JSON.parse(b64decode((await gh(env, "GET", `/repos/${repo(env)}/git/blobs/${t.js}`, null, 200)).content))); }
    catch (e) { captions = {}; }
  }

  const fb = t.k === "fb";
  for (let attempt = 0; ; attempt++) {
    const head = await branchHead(env);
    const usage = (head ? await readUsage(env, head.commit) : null) || newUsage(month);
    if (head && await exists(env, t.f, head.commit)) throw new HttpError(409, "report already sent");
    limitCheck(env, usage, t.model, fb);

    // the Claude summary, once, when there is budget left this month (not for a tester's own words)
    if (attempt === 0 && !fb && env.ANTHROPIC_API_KEY && usage.usd < budget(env)) {
      try {
        const r = await summarize(env, mdText);
        summary = r.text; cost = r.cost;
      } catch (e) {
        console.error("summary failed", e && e.message);
        if (isCreditError(e)) creditError = String(e.message || e).slice(0, 300);
      }
    }

    const day = kst().day;
    const d = usage.days[day] || (usage.days[day] = { reports: 0, models: {} });
    if (fb) d.feedback = int(d.feedback) + 1;
    else {
      d.reports++;
      d.models[t.model] = (d.models[t.model] || 0) + 1;
    }
    if (cost > 0) { usage.usd = round(usage.usd + cost); usage.summaries++; }
    // spend alerts, each once (the budget ones a month, the credit one a day), written down in the same commit
    const b = budget(env);
    usage.alerts = usage.alerts || {};
    alerts = [];
    if (usage.usd >= b * 0.8 && !usage.alerts.budget80) { usage.alerts.budget80 = day; alerts.push("budget80"); }
    if (usage.usd >= b && !usage.alerts.budget) { usage.alerts.budget = day; alerts.push("budget"); }
    if (creditError && usage.alerts.credit !== day) { usage.alerts.credit = day; alerts.push("credit"); }
    notice = usage.usd >= b ? "budget" : creditError ? "credit" : usage.usd >= b * 0.8 ? "budget80" : null;
    spent = usage.usd;

    const tree = [
      { path: `${t.f}/${fb ? "feedback.md" : "report.md"}`, mode: "100644", type: "blob", sha: t.md },
      { path: fb ? "feedback/LATEST" : "reports/LATEST", mode: "100644", type: "blob", content: t.f + "\n" },
      { path: `usage/${month}.json`, mode: "100644", type: "blob", content: JSON.stringify(usage, null, 1) + "\n" },
    ];
    if (t.js) tree.push({ path: `${t.f}/report.json`, mode: "100644", type: "blob", sha: t.js });
    if (summary) tree.push({ path: `${t.f}/summary.md`, mode: "100644", type: "blob", content: summary + "\n" });
    // GitHub shows a folder's README.md under its file list: the report as a page with every screenshot
    tree.push({ path: `${t.f}/README.md`, mode: "100644", type: "blob",
      content: fb ? feedbackPage(t, mdText, shots.map((x) => x.name)) : gallery(t, mdText, summary, shots.map((x) => x.name), captions) });
    for (const s of shots) tree.push({ path: `${t.f}/shots/${s.name}`, mode: "100644", type: "blob", sha: s.sha });
    const tr = await gh(env, "POST", `/repos/${repo(env)}/git/trees`, head ? { tree, base_tree: head.tree } : { tree }, 201);
    const cm = await gh(env, "POST", `/repos/${repo(env)}/git/commits`, {
      message: title(t, mdText), tree: tr.sha, parents: head ? [head.commit] : [],
    }, 201);
    const r = head
      ? await ghRaw(env, "PATCH", `/repos/${repo(env)}/git/refs/heads/${branch(env)}`, { sha: cm.sha, force: false })
      : await ghRaw(env, "POST", `/repos/${repo(env)}/git/refs`, { ref: `refs/heads/${branch(env)}`, sha: cm.sha });
    if (r.status === 200 || r.status === 201) break;
    // someone else's report landed in between: start again from the new head (the summary is kept)
    if ((r.status === 422 || r.status === 409) && attempt < 3) continue;
    throw new HttpError(502, `GitHub ref update ${r.status}`);
  }

  const url = `https://github.com/${repo(env)}/tree/${branch(env)}/${t.f}`;
  if (env.OPEN_ISSUES !== "0" && fb) {
    const body = [
      `**${t.app}** · ${t.model} · Android ${t.android || "?"} · [folder](${url})`,
      "",
      quiet(mdText),
      "",
      thumbs(env, t, shots.map((x) => x.name), {}),
      "---",
      "_A tester's own report, sent from Settings > Send feedback._",
    ];
    const r = await ghRaw(env, "POST", `/repos/${repo(env)}/issues`, { title: title(t, mdText), body: body.join("\n") });
    if (r.status === 201) issueUrl = r.body.html_url;
    else console.error("issue not opened", r.status);
  } else if (env.OPEN_ISSUES !== "0") {
    const lines = [
      `**${t.app}** · ${t.model} · Android ${t.android || "?"}`,
      `${t.counts.fail} fail · ${t.counts.warn} warn · ${t.counts.pass} pass · ${t.counts.skip} skipped`,
      "",
      `Report and screenshots: ${url}`,
      "",
      problems(mdText),
      thumbs(env, t, shots.map((x) => x.name), captions),
      summary ? "## 요약\n\n" + summary : "_(요약 없음: " + (notice === "budget" ? "이번 달 요약 예산을 다 씀" :
        creditError ? "Anthropic API 크레딧 부족" : "API 키가 없거나 요약 실패") + ")_",
      "",
      "---",
      "_Sent by the Siren self-test relay._",
    ];
    const r = await ghRaw(env, "POST", `/repos/${repo(env)}/issues`, { title: title(t), body: lines.join("\n") });
    if (r.status === 201) issueUrl = r.body.html_url;
    else console.error("issue not opened", r.status);
  }
  for (const a of alerts) await alertIssue(env, a, spent, creditError);
  return json({ url, issue: issueUrl, summary: summary ? true : false, notice });
}

// ---------------------------------------------------------------- report page

/** The FAIL and WARN rows of report.md's table, as a Markdown table (empty when there are none). */
export function problems(md) {
  const rows = String(md).split("\n").filter((l) => /^\| (FAIL|WARN) \|/.test(l));
  if (!rows.length) return "";
  return "| | section | check | result | ms |\n|---|---|---|---|---|\n" + rows.slice(0, 60).join("\n") +
    (rows.length > 60 ? `\n\n_(${rows.length - 60} more in report.md)_` : "") + "\n";
}

const esc = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

const ICON = { FAIL: "❌", WARN: "⚠️", PASS: "✅", INFO: "ℹ️", SKIP: "⏭️" };

/** Shot name -> {status, name, summary} of the check whose detail names it ("shot: <name>"). */
export function shotCaptions(report) {
  const out = {};
  for (const it of (report && report.items) || []) {
    for (const m of String(it.detail || "").matchAll(/shot: ([A-Za-z0-9_.-]+\.(?:jpg|jpeg|png|webp))/g)) {
      out[m[1]] = { status: String(it.status || ""), name: String(it.name || ""), summary: String(it.summary || "") };
    }
  }
  return out;
}

function caption(n, captions) {
  const c = captions && captions[n];
  const file = `<code>${esc(n)}</code>`;
  if (!c) return file;
  const sum = c.summary.length > 90 ? c.summary.slice(0, 89) + "…" : c.summary;
  return `${file}<br>${ICON[c.status] || ""} <b>${esc(c.name)}</b><br><sub>${esc(sum)}</sub>`;
}

/** Screenshots three to a row, each under the check that took it, from [base] (relative on the page, absolute in the issue). */
function grid(names, base, width, captions) {
  if (!names.length) return "_(no screenshots)_\n";
  let h = "<table>\n";
  for (let i = 0; i < names.length; i += 3) {
    h += "<tr>\n";
    for (const n of names.slice(i, i + 3)) {
      const src = base + "shots/" + encodeURIComponent(n);
      h += `<td align="center" valign="top"><a href="${esc(src)}"><img src="${esc(src)}" width="${width}"></a><br>${caption(n, captions)}</td>\n`;
    }
    h += "</tr>\n";
  }
  return h + "</table>\n";
}

/** The folder's README.md: who sent it, the summary, what failed, and every screenshot (tap for full size). */
export function gallery(t, md, summary, names, captions) {
  return [
    `# Self test ${t.app} · ${t.model} · Android ${t.android || "?"}`,
    "",
    `**${t.counts.fail} fail · ${t.counts.warn} warn · ${t.counts.pass} pass · ${t.counts.skip} skipped** · [report.md](report.md) · [report.json](report.json)`,
    "",
    summary ? "## 요약\n\n" + summary + "\n" : "",
    problems(md) ? "## FAIL · WARN\n\n" + problems(md) : "",
    `## 스크린샷 (${names.length})\n`,
    grid(names, "", 260, captions),
  ].join("\n");
}

/** A tester's report as the folder's page: what they wrote and their pictures. */
export function feedbackPage(t, md, names) {
  return [
    `# Feedback ${t.app} · ${t.model} · Android ${t.android || "?"}`,
    "",
    quiet(md),
    "",
    `## 사진 (${names.length})\n`,
    grid(names, "", 260, {}),
  ].join("\n");
}

/** A tester's words with no @mention (GitHub would notify whoever is named) and no heading bigger than ###. */
export function quiet(md) {
  return String(md).replace(/@(?=[A-Za-z0-9_-])/g, "@\u200b").replace(/^#{1,2} /gm, "### ");
}

/** Small screenshots for the issue, linked to the full pictures on the reports branch. */
export function thumbs(env, t, names, captions) {
  if (!names.length) return "";
  const base = `https://github.com/${repo(env)}/raw/${branch(env)}/${t.f}/`;
  return `<details open><summary>스크린샷 ${names.length}장</summary>\n\n` + grid(names, base, 180, captions) + "\n</details>\n";
}

// ---------------------------------------------------------------- spend alerts

/** The Anthropic API saying the money ran out: low credit balance, the console's spend limit, billing. */
export function isCreditError(e) {
  const m = String((e && e.message) || "");
  return !!e && [400, 402, 403, 429].includes(e.status) && /credit balance|usage limit|spend limit|billing|quota|insufficient/i.test(m);
}

/** A GitHub issue (an e-mail to the owner) when the month's summary budget passes 80% or runs out, or credit runs out. */
async function alertIssue(env, kind, spent, creditError) {
  const money = `$${spent.toFixed(2)} / $${budget(env)}`;
  const title = {
    budget80: `[relay] 자가 진단 요약 예산 80% 사용 (${money})`,
    budget: `[relay] 자가 진단 요약 예산을 다 씀 (${money}): 이번 달 남은 보고서는 요약 없이 올라감`,
    credit: "[relay] Anthropic API 크레딧 부족: 보고서가 요약 없이 올라가는 중",
  }[kind];
  const text = kind === "credit"
    ? "Claude API가 크레딧이나 사용 한도 때문에 요약을 거절했어요. 보고서는 요약 없이 계속 올라가요.\n\n" +
      "API 응답: `" + String(creditError).replace(/`/g, "'") + "`\n\n" +
      "충전: https://platform.claude.com/settings/billing · 한도: https://platform.claude.com/settings/limits"
    : `이번 달 요약에 ${money}를 썼어요.\n\n` +
      (kind === "budget" ? "이번 달 남은 보고서는 요약 없이 올라가요. 다음 달 1일(한국 시각)부터 다시 요약이 붙어요.\n\n" : "") +
      "상한은 relay/wrangler.toml의 MAX_API_USD_PER_MONTH예요. 고치면 다음 배포부터 적용돼요.";
  const r = await ghRaw(env, "POST", `/repos/${repo(env)}/issues`, { title, body: text + "\n\n---\n_Sent by the Siren self-test relay._" });
  if (r.status !== 201) console.error("alert issue not opened", kind, r.status);
}

function title(t, md) {
  if (t.k === "fb") {
    const first = String(md || "").split("\n").map((l) => l.trim()).find((l) => l) || "(empty)";
    return `[feedback] ${t.app} · ${t.model}: ${first.length > 70 ? first.slice(0, 69) + "…" : first}`;
  }
  return `Self test ${t.app} · ${t.model}: ${t.counts.fail} fail, ${t.counts.warn} warn, ${t.counts.pass} pass`;
}

// ---------------------------------------------------------------- limits

function newUsage(month) { return { month, usd: 0, summaries: 0, days: {} }; }

function limitCheck(env, usage, model, fb) {
  if (!usage) return;
  const d = usage.days && usage.days[kst().day];
  if (!d) return;
  if (fb) {
    if (int(d.feedback) >= num(env.MAX_FEEDBACK_PER_DAY, 40)) throw new HttpError(429, "daily feedback limit reached, try tomorrow");
    return;
  }
  if (d.reports >= num(env.MAX_REPORTS_PER_DAY, 30)) throw new HttpError(429, "daily report limit reached, try tomorrow");
  if ((d.models && d.models[model] || 0) >= num(env.MAX_REPORTS_PER_MODEL_PER_DAY, 10)) throw new HttpError(429, "daily limit for this phone model reached, try tomorrow");
}

function budget(env) { return num(env.MAX_API_USD_PER_MONTH, 20); }

async function readUsage(env, commit) {
  const month = kst().month;
  const r = await ghRaw(env, "GET", `/repos/${repo(env)}/contents/usage/${month}.json?ref=${commit}`);
  if (r.status === 404) return newUsage(month);
  if (r.status !== 200) throw new HttpError(502, `GitHub usage read ${r.status}`);
  try {
    const u = JSON.parse(b64decode(r.body.content));
    if (u.month !== month) return newUsage(month);
    u.usd = Number(u.usd) || 0; u.summaries = int(u.summaries); u.days = u.days || {};
    return u;
  } catch (e) {
    return newUsage(month);
  }
}

async function exists(env, path, commit) {
  const r = await ghRaw(env, "GET", `/repos/${repo(env)}/contents/${path}?ref=${commit}`);
  return r.status === 200;
}

// ---------------------------------------------------------------- Claude summary

const SYSTEM = [
  "You read an on-device self-test report from Siren, an Android music app for foldables and tablets.",
  "Write a short summary in Korean for the app's developer: one line with the overall result, then each FAIL and",
  "WARN item with what it most likely means and what to check next. Group related items. Skip items that passed.",
  "Plain sentences, Markdown bullets, at most 20 lines. If the report was cut, say so in one line.",
].join(" ");

async function summarize(env, mdText) {
  let md = mdText;
  const limit = num(env.SUMMARY_MAX_INPUT_CHARS, 60_000);
  let cut = false;
  if (md.length > limit) { md = md.slice(0, limit); cut = true; }
  const model = env.SUMMARY_MODEL || "claude-opus-5-5";
  const client = new Anthropic({ apiKey: env.ANTHROPIC_API_KEY, maxRetries: 1, timeout: 90_000 });
  const res = await client.beta.messages.create({
    model,
    max_tokens: 4000,
    output_config: { effort: "low" },
    betas: ["server-side-fallback-2026-07-01"],
    fallbacks: "default",
    system: SYSTEM,
    messages: [{ role: "user", content: (cut ? "(The report below was cut to fit.)\n\n" : "") + md }],
  });
  const [pin, pout] = PRICES[res.model] || PRICES[model] || UNKNOWN_PRICE;
  const u = res.usage || {};
  const inTok = (u.input_tokens || 0) + (u.cache_creation_input_tokens || 0) + (u.cache_read_input_tokens || 0);
  const cost = (inTok * pin + (u.output_tokens || 0) * pout) / 1e6;
  if (res.stop_reason === "refusal") return { text: null, cost };
  const text = res.content.filter((b) => b.type === "text").map((b) => b.text).join("\n").trim();
  return { text: text ? scrub(text) : null, cost };
}

// ---------------------------------------------------------------- privacy

/**
 * Takes out anything that looks like a secret or a person's account, in case a report carries one: GitHub, Anthropic
 * and Spotify tokens, bearer headers, JWTs, e-mail addresses, cookie values, 32-hex client IDs, Spotify user ids and
 * very long opaque strings. The app scrubs too; this is the second pass.
 */
export function scrub(s) {
  return String(s)
    .replace(/github_pat_[A-Za-z0-9_]{20,}/g, "‹token›")
    .replace(/\bgh[pousr]_[A-Za-z0-9]{20,}/g, "‹token›")
    .replace(/sk-ant-[A-Za-z0-9_-]{10,}/g, "‹key›")
    .replace(/\b(bearer|basic)\s+[A-Za-z0-9._~+/=-]{8,}/gi, "$1 ‹token›")
    .replace(/\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{4,}/g, "‹jwt›")
    .replace(/\b(BQ|AQ)[A-Za-z0-9_-]{60,}/g, "‹token›")
    .replace(/[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+/g, "‹email›")
    .replace(/\b(media-user-token|myacinfo|itua|sp_dc|sp_key|sp_t|access_token|refresh_token|client_secret|password|token)(["']?\s*[=:]\s*["']?)[^\s"';,&]{6,}/gi, "$1$2‹hidden›")
    .replace(/spotify:user:[^\s:"]+/g, "spotify:user:‹id›")
    .replace(/open\.spotify\.com\/user\/[^\s/?"]+/g, "open.spotify.com/user/‹id›")
    .replace(/\b[0-9a-f]{32}\b/gi, "‹id›")
    .replace(/[A-Za-z0-9+/_-]{100,}={0,2}/g, "‹long value›");
}

// ---------------------------------------------------------------- ticket (HMAC)

async function hmacKey(env) {
  const raw = new TextEncoder().encode("siren-ticket|" + env.APP_KEY + "|" + env.GITHUB_TOKEN);
  const digest = await crypto.subtle.digest("SHA-256", raw);
  return crypto.subtle.importKey("raw", digest, { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
}

export async function sign(env, payload) {
  const p = b64url(new TextEncoder().encode(JSON.stringify(payload)));
  const sig = await crypto.subtle.sign("HMAC", await hmacKey(env), new TextEncoder().encode(p));
  return p + "." + b64url(new Uint8Array(sig));
}

export async function verify(env, ticket) {
  const [p, s] = String(ticket).split(".");
  if (!p || !s) throw new HttpError(401, "bad ticket");
  const ok = await crypto.subtle.verify("HMAC", await hmacKey(env), unb64url(s), new TextEncoder().encode(p));
  if (!ok) throw new HttpError(401, "bad ticket");
  const t = JSON.parse(new TextDecoder().decode(unb64url(p)));
  if (!(t.exp > Date.now())) throw new HttpError(401, "ticket expired, send again");
  return t;
}

// ---------------------------------------------------------------- GitHub

async function branchHead(env) {
  const r = await ghRaw(env, "GET", `/repos/${repo(env)}/git/ref/heads/${branch(env)}`);
  if (r.status === 404) return null;
  if (r.status !== 200) throw new HttpError(502, `GitHub ref read ${r.status}`);
  const commit = r.body.object.sha;
  const c = await gh(env, "GET", `/repos/${repo(env)}/git/commits/${commit}`, null, 200);
  return { commit, tree: c.tree.sha };
}

async function gh(env, method, path, body, want) {
  const r = await ghRaw(env, method, path, body);
  if (r.status !== want) throw new HttpError(502, `GitHub ${method} ${path.split("?")[0].replace(/[0-9a-f]{40}/g, "…")} ${r.status}`);
  return r.body;
}

async function ghRaw(env, method, path, body) {
  const res = await fetch(GH + path, {
    method,
    headers: {
      Authorization: `Bearer ${env.GITHUB_TOKEN}`,
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      "User-Agent": "siren-selftest-relay",
      ...(body ? { "Content-Type": "application/json" } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  let data = null;
  try { data = await res.json(); } catch (e) { data = null; }
  return { status: res.status, body: data };
}

const repo = (env) => env.REPO || "IHAIVAL/siren";
const branch = (env) => env.BRANCH || "selftest-reports";

// ---------------------------------------------------------------- small helpers

async function readJson(request, max) {
  const len = Number(request.headers.get("Content-Length") || 0);
  if (len > max) throw new HttpError(413, "request too large");
  const text = await request.text();
  if (text.length > max) throw new HttpError(413, "request too large");
  try { return JSON.parse(text); } catch (e) { throw new HttpError(400, "not JSON"); }
}

function json(o, status = 200) {
  return new Response(JSON.stringify(o), { status, headers: { "Content-Type": "application/json; charset=utf-8" } });
}

function safeEqual(a, b) {
  const x = new TextEncoder().encode(a), y = new TextEncoder().encode(b);
  let d = x.length ^ y.length;
  for (let i = 0; i < Math.max(x.length, y.length); i++) d |= (x[i % (x.length || 1)] || 0) ^ (y[i % (y.length || 1)] || 0);
  return d === 0 && x.length > 0;
}

const str = (v) => (typeof v === "string" ? v : "");
const int = (v) => (Number.isFinite(Number(v)) ? Math.max(0, Math.floor(Number(v))) : 0);
const num = (v, d) => (v !== undefined && v !== "" && Number.isFinite(Number(v)) ? Number(v) : d);
const round = (v) => Math.round(v * 10000) / 10000;
const clean = (v, re, max) => str(v).replace(re, "").slice(0, max);

function kst() {
  const d = new Date(Date.now() + 9 * 3600_000).toISOString(); // Korea time, where the owner is
  return {
    day: d.slice(0, 10),
    month: d.slice(0, 7),
    stamp: d.slice(0, 10).replace(/-/g, "") + "-" + d.slice(11, 19).replace(/:/g, ""),
  };
}

function rand(n) {
  const a = new Uint8Array(n);
  crypto.getRandomValues(a);
  return Array.from(a, (x) => "abcdefghijkmnpqrstuvwxyz23456789"[x % 32]).join("");
}

function b64url(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function unb64url(s) {
  const b = atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4));
  return Uint8Array.from(b, (c) => c.charCodeAt(0));
}

function b64decode(s) {
  const b = atob(String(s).replace(/\s/g, ""));
  return new TextDecoder().decode(Uint8Array.from(b, (c) => c.charCodeAt(0)));
}
