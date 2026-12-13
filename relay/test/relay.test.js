// node --test test/  — the relay against a GitHub and Claude API stand-in (no network).
import { test, beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker, { scrub } from "../src/index.js";

const ENV = {
  GITHUB_TOKEN: "ghs_testtoken", APP_KEY: "k".repeat(40), ANTHROPIC_API_KEY: "sk-ant-test",
  REPO: "o/r", BRANCH: "selftest-reports", MAX_REPORTS_PER_DAY: "3", MAX_REPORTS_PER_MODEL_PER_DAY: "2",
  MAX_API_USD_PER_MONTH: "1", SUMMARY_MODEL: "claude-opus-5-5", OPEN_ISSUES: "1",
};
const JPG = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]).toString("base64");

// a tiny in-memory GitHub: blobs, trees (flat path -> blob), commits, one branch, issues
let gh;
function resetGh() {
  gh = { blobs: new Map(), trees: new Map(), commits: new Map(), ref: null, issues: [], claude: [], n: 0, raceOnce: false, noCredit: false };
}
const sha = () => (++gh.n).toString(16).padStart(40, "0");
const ok = (status, body) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

globalThis.fetch = async (input, init = {}) => {
  const url = new URL(typeof input === "string" ? input : input.url);
  const method = (init.method || (input.method) || "GET").toUpperCase();
  if (url.hostname === "api.anthropic.com") {
    const body = JSON.parse(typeof init.body === "string" ? init.body : await new Response(init.body).text());
    gh.claude.push(body);
    if (gh.noCredit) return ok(400, { type: "error", error: { type: "invalid_request_error", message: "Your credit balance is too low to access the Anthropic API." } });
    return ok(200, {
      id: "msg_1", type: "message", role: "assistant", model: body.model, stop_reason: "end_turn", stop_details: null,
      content: [{ type: "text", text: "요약: 실패 1건. token=abcdefghijkl" }],
      usage: { input_tokens: 10000, output_tokens: 500, cache_creation_input_tokens: 0, cache_read_input_tokens: 0 },
    });
  }
  assert.equal(url.hostname, "api.github.com");
  assert.equal(init.headers.Authorization, "Bearer ghs_testtoken");
  const body = init.body ? JSON.parse(init.body) : null;
  const p = url.pathname.replace("/repos/o/r", "");
  if (method === "POST" && p === "/git/blobs") {
    const s = sha();
    gh.blobs.set(s, body.encoding === "base64" ? Buffer.from(body.content, "base64").toString("utf8") : body.content);
    return ok(201, { sha: s });
  }
  if (method === "GET" && p.startsWith("/git/blobs/")) {
    const c = gh.blobs.get(p.split("/").pop());
    return ok(200, { content: Buffer.from(c).toString("base64"), encoding: "base64" });
  }
  if (method === "GET" && p === "/git/ref/heads/selftest-reports") return gh.ref ? ok(200, { object: { sha: gh.ref } }) : ok(404, {});
  if (method === "GET" && p.startsWith("/git/commits/")) return ok(200, { tree: { sha: gh.commits.get(p.split("/").pop()).tree } });
  if (method === "POST" && p === "/git/trees") {
    const files = new Map(body.base_tree ? gh.trees.get(body.base_tree) : []);
    for (const e of body.tree) {
      let s = e.sha;
      if (e.content !== undefined) { s = sha(); gh.blobs.set(s, e.content); }
      files.set(e.path, s);
    }
    const s = sha(); gh.trees.set(s, files); return ok(201, { sha: s });
  }
  if (method === "POST" && p === "/git/commits") { const s = sha(); gh.commits.set(s, { tree: body.tree, parents: body.parents, message: body.message }); return ok(201, { sha: s }); }
  if (method === "POST" && p === "/git/refs") { gh.ref = body.sha; return ok(201, {}); }
  if (method === "PATCH" && p === "/git/refs/heads/selftest-reports") {
    if (gh.raceOnce) { gh.raceOnce = false; return ok(422, { message: "Update is not a fast forward" }); }
    gh.ref = body.sha; return ok(200, {});
  }
  if (method === "GET" && p.startsWith("/contents/")) {
    const path = decodeURIComponent(p.slice("/contents/".length));
    const files = gh.trees.get(gh.commits.get(url.searchParams.get("ref")).tree);
    if (files.has(path)) return ok(200, { content: Buffer.from(gh.blobs.get(files.get(path))).toString("base64") });
    for (const k of files.keys()) if (k.startsWith(path + "/")) return ok(200, []);
    return ok(404, {});
  }
  if (method === "POST" && p === "/issues") { gh.issues.push(body); return ok(201, { html_url: "https://github.com/o/r/issues/" + gh.issues.length }); }
  throw new Error("unexpected " + method + " " + p);
};

const call = (path, body, { key = ENV.APP_KEY, env = ENV, raw = false } = {}) => worker.fetch(new Request("https://relay.test" + path, {
  method: "POST",
  headers: { "X-Siren-Key": key, "Content-Type": raw ? "text/plain" : "application/json" },
  body: raw ? body : JSON.stringify(body),
}), env);

const report = (model = "SM-F966N") => ({
  app: "0.9.60", model, android: "16", counts: { fail: 1, warn: 2, pass: 30, skip: 1 },
  md: "# Siren self test\n| FAIL | sound | badge | Bearer abcdefghijklmnop |\nclient ID 0123456789abcdef0123456789abcdef mail me@example.com",
  json: JSON.stringify({ items: [{ section: "player", name: "4. landscape: lyrics", status: "FAIL", summary: "FAIL plateau 328dp but cover 436dp wide", detail: "panel lyrics\nshot: cover.jpg" }] }),
  shots: ["cover.jpg"],
});

async function send(model) {
  const b = await (await call("/v1/begin", report(model))).json();
  assert.ok(b.ticket, JSON.stringify(b));
  const f = await (await call(`/v1/file?ticket=${encodeURIComponent(b.ticket)}&name=cover.jpg`, JPG, { raw: true })).json();
  const r = await call("/v1/finish", { ticket: b.ticket, files: [{ name: "cover.jpg", sha: f.sha }] });
  return { b, r, body: await r.json() };
}

const headFiles = () => gh.trees.get(gh.commits.get(gh.ref).tree);
const read = (path) => gh.blobs.get(headFiles().get(path));

beforeEach(resetGh);

test("a whole report goes up in one commit, scrubbed, with summary, usage and an issue", async () => {
  const { b, r, body } = await send();
  assert.equal(r.status, 200);
  assert.match(b.folder, /^reports\/\d{8}-\d{6}_0\.9\.60_SM-F966N_[a-z2-9]{4}$/);
  const md = read(`${b.folder}/report.md`);
  assert.ok(!md.includes("abcdefghijklmnop") && !md.includes("me@example.com") && !md.includes("0123456789abcdef0123456789abcdef"), md);
  assert.ok(headFiles().has(`${b.folder}/shots/cover.jpg`));
  assert.ok(headFiles().has(`${b.folder}/report.json`));
  assert.match(read(`${b.folder}/summary.md`), /요약/);
  assert.ok(!read(`${b.folder}/summary.md`).includes("abcdefghijkl"), "summary scrubbed too");
  assert.equal(read("reports/LATEST").trim(), b.folder);
  const usage = JSON.parse(read([...headFiles().keys()].find((k) => k.startsWith("usage/"))));
  assert.equal(usage.summaries, 1);
  assert.equal(usage.usd, 0.05); // 10k in x $4 + 500 out x $20, per million
  assert.equal(gh.issues.length, 1);
  assert.match(gh.issues[0].title, /^Self test 0\.9\.60 · SM-F966N: 1 fail, 2 warn, 30 pass$/);
  assert.equal(body.issue, "https://github.com/o/r/issues/1");
  // the folder's page: problems and every screenshot under the check that took it
  const page = read(`${b.folder}/README.md`);
  assert.match(page, /\| FAIL \| sound \| badge \|/);
  assert.match(page, /<img src="shots\/cover\.jpg" width="260">/);
  assert.match(page, /❌ <b>4\. landscape: lyrics<\/b>/);
  assert.match(page, /<code>cover\.jpg<\/code><br>❌/);
  assert.match(gh.issues[0].body, /<code>cover\.jpg<\/code>/);
  // the issue: the same problems and small pictures from the reports branch
  assert.match(gh.issues[0].body, /\| FAIL \| sound \| badge \|/);
  assert.ok(gh.issues[0].body.includes(`https://github.com/o/r/raw/selftest-reports/${b.folder}/shots/cover.jpg`));
  // the Claude request: default model, low effort, fallbacks, the report as the user turn
  const c = gh.claude[0];
  assert.equal(c.model, "claude-opus-5-5");
  assert.deepEqual(c.output_config, { effort: "low" });
  assert.equal(c.fallbacks, "default");
  assert.match(c.messages[0].content, /Siren self test/);
});

test("wrong app key is refused", async () => {
  const r = await call("/v1/begin", report(), { key: "nope" });
  assert.equal(r.status, 401);
});

test("forged or reused tickets are refused", async () => {
  const { b } = await send();
  const replay = await call("/v1/finish", { ticket: b.ticket, files: [] });
  assert.equal(replay.status, 409);
  const [p, s] = b.ticket.split(".");
  const forged = await call("/v1/finish", { ticket: p.slice(0, -2) + "xx." + s, files: [] });
  assert.equal(forged.status, 401);
  const unnamed = await call(`/v1/file?ticket=${encodeURIComponent(b.ticket)}&name=other.jpg`, JPG, { raw: true });
  assert.equal(unnamed.status, 400);
});

test("only pictures are taken as screenshots", async () => {
  const b = await (await call("/v1/begin", report())).json();
  const r = await call(`/v1/file?ticket=${encodeURIComponent(b.ticket)}&name=cover.jpg`, Buffer.from("#!/bin/sh").toString("base64"), { raw: true });
  assert.equal(r.status, 415);
});

test("daily limits: per phone model, then in all", async () => {
  assert.equal((await send("A")).r.status, 200);
  assert.equal((await send("A")).r.status, 200);
  assert.equal((await call("/v1/begin", report("A"))).status, 429);
  assert.equal((await send("B")).r.status, 200);
  assert.equal((await call("/v1/begin", report("C"))).status, 429);
});

test("no summary once the month's API budget is spent; the report still goes up, one alert each", async () => {
  const env = { ...ENV, MAX_API_USD_PER_MONTH: "0.06", MAX_REPORTS_PER_DAY: "9", MAX_REPORTS_PER_MODEL_PER_DAY: "9" };
  const notices = [];
  for (let i = 0; i < 3; i++) {
    const b = await (await call("/v1/begin", report(), { env })).json();
    const r = await call("/v1/finish", { ticket: b.ticket, files: [] }, { env });
    assert.equal(r.status, 200);
    notices.push((await r.json()).notice);
  }
  // $0.05 a summary against $0.06: the first passes 80%, the second runs it out, the third goes without
  assert.deepEqual(notices, ["budget80", "budget", "budget"]);
  assert.equal(gh.claude.length, 2, "the third report finds the budget used");
  const titles = gh.issues.map((i) => i.title);
  assert.equal(titles.filter((t) => t.includes("80%")).length, 1);
  assert.equal(titles.filter((t) => t.includes("다 씀")).length, 1);
  const last = gh.issues[gh.issues.length - 1];
  assert.match(last.title, /^Self test/);
  assert.match(last.body, /요약 없음: 이번 달 요약 예산을 다 씀/);
});

test("Anthropic credit running out: report goes up without a summary, one alert a day, app is told", async () => {
  gh.noCredit = true;
  const env = { ...ENV, MAX_REPORTS_PER_DAY: "9", MAX_REPORTS_PER_MODEL_PER_DAY: "9" };
  for (let i = 0; i < 2; i++) {
    const b = await (await call("/v1/begin", report(), { env })).json();
    const r = await call("/v1/finish", { ticket: b.ticket, files: [] }, { env });
    assert.equal(r.status, 200);
    const j = await r.json();
    assert.equal(j.notice, "credit");
    assert.equal(j.summary, false);
  }
  const alerts = gh.issues.filter((i) => i.title.includes("크레딧"));
  assert.equal(alerts.length, 1);
  assert.match(alerts[0].body, /credit balance is too low/);
});

test("a report that lands in between is not overwritten", async () => {
  await send("A");
  gh.raceOnce = true;
  const { b, r } = await send("B");
  assert.equal(r.status, 200);
  assert.ok(headFiles().has(`${b.folder}/report.md`));
  assert.equal([...headFiles().keys()].filter((k) => k.endsWith("/report.md")).length, 2);
  assert.equal(gh.claude.length, 2, "one summary per report, not per retry");
});

test("scrub takes out secrets and accounts but keeps the report readable", () => {
  const s = scrub([
    "github_pat_11ABCDEFG0123456789_abcdefghijklmnopqrstuvwxyz",
    "ghp_abcdefghijklmnopqrstuvwxyz0123",
    "Authorization: Bearer BQDxyzxyzxyzxyzxyzxyz",
    "sp_dc=AQBabcdefghijkl; media-user-token=Ahs8d8f8g8h8j8k",
    "spotify:user:someone123 https://open.spotify.com/user/someone123?si=1",
    "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghijk",
    "media-user-token cookie: true",
    "| PASS | lyrics | LRCLIB | 23 lines, 412 ms |",
  ].join("\n"));
  for (const bad of ["github_pat_11", "ghp_abc", "BQDxyz", "AQBabc", "Ahs8d8", "someone123", "eyJhbGci"]) assert.ok(!s.includes(bad), bad + " in\n" + s);
  assert.ok(s.includes("media-user-token cookie: true"));
  assert.ok(s.includes("| PASS | lyrics | LRCLIB | 23 lines, 412 ms |"));
});

test("a tester's feedback goes to feedback/ with its pictures and an issue, no summary, no mentions", async () => {
  const b = await (await call("/v1/begin", { kind: "feedback", app: "0.9.90", model: "SM-F956N", android: "16",
    md: "재생 버튼이 바로 ▶로 돌아가요 @someone\n# big heading\ntoken=abcdefghijklmnopqrstu", shots: ["photo_1.jpg"] })).json();
  assert.match(b.folder, /^feedback\/\d{8}-\d{6}_0\.9\.90_SM-F956N_[a-z2-9]{4}$/);
  const f = await (await call(`/v1/file?ticket=${encodeURIComponent(b.ticket)}&name=photo_1.jpg`, JPG, { raw: true })).json();
  const r = await call("/v1/finish", { ticket: b.ticket, files: [{ name: "photo_1.jpg", sha: f.sha }] });
  assert.equal(r.status, 200);
  const text = read(`${b.folder}/feedback.md`);
  assert.ok(!text.includes("abcdefghijklmnopqrstu"), text);
  assert.ok(headFiles().has(`${b.folder}/shots/photo_1.jpg`));
  assert.equal(read("feedback/LATEST").trim(), b.folder);
  assert.ok(!headFiles().has("reports/LATEST"), "a report's pointer is left alone");
  assert.equal(gh.claude.length, 0, "no summary for feedback");
  const usage = JSON.parse(read([...headFiles().keys()].find((k) => k.startsWith("usage/"))));
  const day = Object.values(usage.days)[0];
  assert.equal(day.feedback, 1);
  assert.equal(day.reports, 0);
  assert.equal(gh.issues.length, 1);
  assert.match(gh.issues[0].title, /^\[feedback\] 0\.9\.90 · SM-F956N: 재생 버튼이 바로 ▶로 돌아가요 @/);
  assert.ok(!/@someone/.test(gh.issues[0].body), "no @mention");
  assert.ok(!/^# big/m.test(gh.issues[0].body));
  assert.ok(gh.issues[0].body.includes(`https://github.com/o/r/raw/selftest-reports/${b.folder}/shots/photo_1.jpg`));
  assert.match(read(`${b.folder}/README.md`), /<code>photo_1\.jpg<\/code>/);
});

test("feedback has its own daily limit, apart from the reports'", async () => {
  const env = { ...ENV, MAX_FEEDBACK_PER_DAY: "1", MAX_REPORTS_PER_DAY: "1" };
  const one = async () => {
    const b = await (await call("/v1/begin", { kind: "feedback", app: "1", model: "X", md: "hi", shots: [] }, { env })).json();
    if (!b.ticket) return 429;
    return (await call("/v1/finish", { ticket: b.ticket, files: [] }, { env })).status;
  };
  assert.equal(await one(), 200);
  assert.equal(await one(), 429);
  const r = await call("/v1/begin", report(), { env });
  assert.equal(r.status, 200, "a self-test report still goes up");
});
