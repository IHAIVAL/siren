// This report against the same device's earlier builds.
//
// The numbers and the "worse" list are worked out here, not by the model: the model only gets them to say what they
// most likely mean. So the table is still right when there is no summary (no key, no credit, budget used up).

/** reports/20261227-184930_next-26.1227.1_SM-F956N_ddsf (with or without "reports/") -> its parts, null when it is not a real build. */
export function parseFolder(path) {
  const name = String(path).split("/").pop();
  const m = name.match(/^(\d{8}-\d{6})_((?:next-)?)(\d+(?:\.\d+)+)[^_]*_([^_]+)_[a-z0-9]{4}$/);
  return m && { name, at: m[1], line: m[2], version: m[3], device: m[4] };
}

/** 2.10.0 is newer than 2.9.1, and 26.1227.1 (a date) newer than 3.22.0. */
export function versionOrder(a, b) {
  const x = a.split(".").map(Number), y = b.split(".").map(Number);
  for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) - (y[i] || 0);
  return 0;
}

/**
 * The newest report of each of the [n] builds before this one, on the same device and the same app (Siren or Siren
 * Next), newest first. Reports of the same version, and of newer versions (someone went back a build), are not a "before".
 */
export function earlier(names, current, n = 2) {
  const me = parseFolder(current);
  if (!me) return [];
  const byVersion = new Map();
  for (const f of names.map(parseFolder)) {
    if (!f || f.device !== me.device || f.line !== me.line || f.name === me.name || f.at > me.at || versionOrder(f.version, me.version) >= 0) continue;
    const had = byVersion.get(f.version);
    if (!had || had.at < f.at) byVersion.set(f.version, f);
  }
  return [...byVersion.values()].sort((a, b) => versionOrder(b.version, a.version)).slice(0, n);
}

// ---------------------------------------------------------------- numbers in the summaries

const pick = (s, re) => { const m = String(s || "").match(re); return m ? m.slice(1).map(Number) : []; };

/** Few frames, or a start that took this long, say more about how the test was run than about the build. */
const FEW_FRAMES = 1000;
const ODD_START_S = 20;

/** The measured things: which check says them, how to read them, and from which step on a rise counts ([times, at least]). */
const MEASURES = [
  { section: "device", check: "speed", label: "느린 프레임", unit: "%", read: (s) => pick(s, /slow frames ([\d.]+)% of (\d+)/), step: [1.25, 1.5], few: true },
  { section: "frames", check: "frame timing (jank)", label: "느린 프레임", unit: "%", read: (s) => { const [n, p] = pick(s, /janky frames \d+ \/ (\d+) \(([\d.]+)%\)/); return [p, n]; }, step: [1.25, 1.5], few: true },
  { section: "device", check: "speed", label: "프레임 p95", unit: " ms", read: (s) => [...pick(s, /p95 ([\d.]+)/), ...pick(s, /slow frames [\d.]+% of (\d+)/)], step: [1.25, 5], few: true },
  { section: "device", check: "speed", label: "프레임 p99", unit: " ms", read: (s) => [...pick(s, /p99 ([\d.]+)/), ...pick(s, /slow frames [\d.]+% of (\d+)/)], step: [1.25, 10], few: true },
  { section: "device", check: "speed", label: "첫 화면", unit: "초", read: (s) => pick(s, /first frame ([\d.]+) s/), step: [1.5, 0.5], odd: ODD_START_S },
  { section: "device", check: "speed", label: "홈 목록", unit: "초", read: (s) => pick(s, /home row ([\d.]+) s/), step: [1.5, 0.5], odd: ODD_START_S },
  { section: "device", check: "speed", label: "홈 새 목록", unit: "초", read: (s) => pick(s, /fresh row ([\d.]+) s/), step: [1.5, 2], odd: ODD_START_S },
  { section: "device", check: "crashes and freezes", label: "앱 꺼짐(24시간)", unit: "번", read: (s) => pick(s, /(\d+) crash/), step: [1, 1] },
  { section: "device", check: "crashes and freezes", label: "멈춤 ANR(24시간)", unit: "번", read: (s) => pick(s, /(\d+) freeze/), step: [1, 1] },
  { section: "device", check: "lyrics page frames", label: "가사 화면 평균 프레임", unit: " ms", read: (s) => { const [n, v] = pick(s, /lyrics page: (\d+) frames, mean ([\d.]+) ms/); return [v, n]; }, step: [1.25, 3], few: true },
  { section: "device", check: "lyrics page frames", label: "가사 화면 늦은 프레임", unit: "%", read: (s) => { const [n] = pick(s, /lyrics page: (\d+) frames/); return [...pick(s, /late ([\d.]+) %/), n]; }, step: [1.25, 3], few: true },
  { section: "playback", check: "in-app player", label: "재생 중 가장 긴 멈춤", unit: " ms", read: (s) => pick(s, /worst stand-still (\d+) ms/), step: [1.5, 500] },
];

const key = (it) => `${it.section} / ${it.name}`;
const isBad = (st) => st === "FAIL" || st === "WARN";
const RANK = { FAIL: 2, WARN: 1 };
const rises = (now, was, [times, least]) => now - was >= least && now >= was * times;
const secs = (ms) => (ms >= 1000 ? (ms / 1000).toFixed(1) + "초" : ms + " ms");

/**
 * [now] against [before] = [{version, report}], newest first. Rows are {key, what, was, now, note}:
 *   worse     a check that went to WARN or FAIL, a measured number that rose, a check that took much longer
 *   unsure    numbers that rose but can't be held against the build (few frames, an odd start)
 *   fresh     checks the build before did not have that say WARN or FAIL now: no proof that this build made it so
 *   better    checks that were WARN or FAIL and are not now
 *   unchecked checks that ran before and were skipped or not run now
 */
export function compareReports(now, before) {
  const prev = before[0];
  const items = (now && now.items) || [];
  const maps = before.map((b) => new Map((b.report.items || []).map((it) => [key(it), it])));
  const out = { version: prev.version, versions: before.map((b) => b.version), worse: [], unsure: [], fresh: [], better: [], unchecked: [] };

  for (const it of items) {
    const k = key(it), was = maps[0].get(k);
    if (!was) {
      if (isBad(it.status)) out.fresh.push({ key: k, what: `새 검사, ${it.status}`, was: "검사가 없었음", now: it.summary, note: "" });
      continue;
    }
    const st = it.status, ps = was.status;
    // the same check in the builds before that: one that keeps coming and going is no news
    const older = maps.slice(1).map((m, i) => { const o = m.get(k); return o && isBad(o.status) ? `${before[i + 1].version}에서도 ${o.status}` : null; }).filter(Boolean);
    if (isBad(st) && (RANK[st] || 0) > (RANK[ps] || 0)) {
      out.worse.push({ key: k, what: `${ps} → ${st}`, was: was.summary, now: it.summary, note: older.join(", ") });
    } else if (isBad(ps) && st === "PASS") { // INFO is no better: often it only says that there was nothing to measure
      out.better.push({ key: k, what: `${ps} → ${st}`, was: was.summary, now: it.summary, note: "" });
    } else if (ps !== "SKIP" && st === "SKIP") {
      out.unchecked.push({ key: k, what: `${ps} → SKIP`, was: was.summary, now: it.summary, note: "" });
    }
    // time: slower than the build before by half a second and twice, and than every build looked at
    const times = maps.map((m) => (m.get(k) || {}).ms).filter((n) => n > 0);
    if (it.ms > 0 && was.ms > 0 && rises(it.ms, was.ms, [2, 500]) && rises(it.ms, Math.max(...times), [1.5, 500])) {
      const row = out.worse.find((r) => r.key === k);
      if (row) row.note = [row.note, `걸린 시간 ${secs(was.ms)} → ${secs(it.ms)}`].filter(Boolean).join(", ");
      else out.worse.push({ key: k, what: "오래 걸림", was: secs(was.ms), now: secs(it.ms), note: "" });
    }
  }

  const nowMap = new Map(items.map((it) => [key(it), it]));
  for (const m of MEASURES) {
    const k = `${m.section} / ${m.check}`;
    const a = maps[0].get(k), b = nowMap.get(k);
    if (!a || !b) continue;
    const [was, wasN] = m.read(a.summary), [cur, curN] = m.read(b.summary);
    if (!Number.isFinite(was) || !Number.isFinite(cur) || !rises(cur, was, m.step)) continue;
    const doubts = [];
    if (m.few && Math.min(wasN || 0, curN || 0) < FEW_FRAMES) doubts.push(`잰 프레임이 적음(${wasN || 0}장 → ${curN || 0}장)`);
    if (m.odd && cur > m.odd) doubts.push("너무 길어서 화면 없이 먼저 켜졌던 시작일 수 있음");
    (doubts.length ? out.unsure : out.worse).push({ key: k, what: m.label, was: was + m.unit, now: cur + m.unit, note: doubts.join(", ") });
  }

  for (const [k, it] of maps[0]) {
    if (!nowMap.has(k) && !isBad(it.status) && it.status !== "SKIP") out.unchecked.push({ key: k, what: `${it.status} → 없음`, was: it.summary, now: "이번 리포트에 없음", note: "" });
  }
  out.worse.sort((x, y) => weight(y) - weight(x));
  out.fresh.sort((x, y) => weight(y) - weight(x));
  return out;
}

const weight = (r) => (/FAIL$/.test(r.what) ? 3 : /WARN$/.test(r.what) ? 2 : r.what === "오래 걸림" ? 0 : 1);

// ---------------------------------------------------------------- the table people see

const cut = (s, n) => (s.length > n ? s.slice(0, n - 1) + "…" : s);
/** One cell: no line breaks, no column breaks, no HTML, and no @mention (GitHub would notify whoever is named). */
const cell = (s, n = 110) => cut(String(s || "").replace(/\s+/g, " ").trim(), n)
  .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/\|/g, "\\|").replace(/@(?=[A-Za-z0-9_-])/g, "@\u200b");

const table = (rows) => "| 검사 | 달라진 것 | 이전 | 지금 | 참고 |\n|---|---|---|---|---|\n" +
  rows.map((r) => `| ${cell(r.key)} | ${cell(r.what, 40)} | ${cell(r.was)} | ${cell(r.now)} | ${cell(r.note)} |`).join("\n") + "\n";

const MAX_ROWS = 30;

/** The comparison as Markdown, for the report's page and the issue. */
export function compareTable(c, version) {
  const more = (rows) => (rows.length > MAX_ROWS ? `\n_(그 밖에 ${rows.length - MAX_ROWS}개)_\n` : "");
  const names = (rows) => rows.slice(0, 12).map((r) => cell(r.key, 70)).join(", ") + (rows.length > 12 ? ` 외 ${rows.length - 12}개` : "");
  return [
    `## 이전 빌드와 비교 (${c.version} → ${version})`,
    "",
    c.worse.length ? `나빠진 것 ${c.worse.length}개\n\n` + table(c.worse.slice(0, MAX_ROWS)) + more(c.worse) : "나빠진 것이 없습니다.\n",
    c.fresh.length ? `이전 리포트에 없던 검사의 경고 ${c.fresh.length}개 (이번 빌드에서 나빠졌는지는 알 수 없음)\n\n` + table(c.fresh.slice(0, MAX_ROWS)) + more(c.fresh) : "",
    c.unsure.length ? "올랐지만 빌드 때문이라고 보기 어려운 숫자\n\n" + table(c.unsure) : "",
    c.better.length ? `좋아진 것: ${names(c.better)}\n` : "",
    c.unchecked.length ? `이번에 확인하지 못한 것: ${names(c.unchecked)}\n` : "",
  ].filter((s, i) => s || i === 1).join("\n");
}

// ---------------------------------------------------------------- what changed between the two builds

/** next/index.tsv on the builds branch: code, version, commit, time, file, summary. The build with this code, else the last with this version. */
export function buildCommit(tsv, version, code) {
  const rows = String(tsv).split("\n").map((l) => l.split("\t")).filter((r) => r.length >= 3 && r[1] === version && /^[0-9a-f]{7,40}$/.test(r[2]));
  const hit = rows.find((r) => r[0] === String(code)) || rows[rows.length - 1];
  return hit ? hit[2] : null;
}

/** The build number in the report's first check: "app: Siren Next 26.1227.1 (code 216, fast)". */
export function buildCode(report) {
  const it = ((report && report.items) || []).find((i) => i.section === "device" && i.name === "phone and app");
  const m = String((it && it.detail) || "").match(/\(code (\d+), /);
  return m ? m[1] : null;
}

/** First lines of the commits that can change how the app runs: no merges, notes or tests; the newest [chars] characters. */
export function commitLines(commits, chars = 9000) {
  const lines = [];
  for (const c of commits) {
    const first = String((c.commit && c.commit.message) || "").split("\n")[0].trim();
    if (!first || /^(?:[\d.]+: )?(?:docs|test|ci|merge)\b/i.test(first) || /^Merge /.test(first)) continue;
    lines.push(`${String(c.sha).slice(0, 7)} ${cut(first, 220)}`);
  }
  const kept = [];
  let used = 0;
  for (const l of lines.reverse()) { if (used + l.length > chars) break; kept.push(l); used += l.length + 1; }
  return { lines: kept, left: lines.length - kept.length };
}

// ---------------------------------------------------------------- what the model reads

const detailOf = (it, n) => { const d = String(it.detail || "").trim(); return d.length > n ? d.slice(0, n) + `\n… (${d.length - n} more characters)` : d; };

/**
 * The report for the model: every check in one line, then the details, the ones that matter first and whole, the rest
 * shortened. report.md cut at its end lost whichever checks came last; here nothing drops out unnamed.
 */
export function reportText(report, counts, changed, limit) {
  const items = report.items;
  let out = `# Siren self test ${report.app} · ${report.device} · Android ${report.android} · ${report.started}\n` +
    `${counts.fail} fail · ${counts.warn} warn · ${counts.pass} pass · ${counts.skip} skipped\n\n## Every check\n` +
    items.map((it) => `${it.status} | ${key(it)} | ${it.summary}${it.ms ? ` | ${it.ms} ms` : ""}`).join("\n") + "\n\n## Details\n";
  const order = (it) => (it.status === "FAIL" ? 0 : it.status === "WARN" ? 1 : changed.has(key(it)) ? 2 : it.section === "device" ? 3 : 4);
  const size = [8000, 6000, 4000, 2500, 700];
  const left = [];
  for (const it of items.filter((i) => String(i.detail || "").trim()).sort((a, b) => order(a) - order(b))) {
    const block = `### ${it.status} · ${key(it)}\n${detailOf(it, size[order(it)])}\n\n`;
    if (out.length + block.length > limit) left.push(key(it)); else out += block;
  }
  return out.slice(0, limit) + (left.length ? `(No room for the details of: ${left.join("; ").slice(0, 2000)})\n` : "");
}

/** The comparison for the model: the rows above, the earlier build's own words on them, and what changed in between. */
export function compareText(c, version, prevReport, commits) {
  const row = (r) => `- ${r.key} | ${r.what} | before: ${cut(String(r.was), 300)} | now: ${cut(String(r.now), 300)}${r.note ? ` | ${r.note}` : ""}`;
  const list = (title, rows, max) => (rows.length ? `${title}\n${rows.slice(0, max).map(row).join("\n")}\n` : "");
  const wanted = new Set([...c.worse, ...c.unsure].map((r) => r.key));
  wanted.add("device / phone and app");
  let old = "";
  for (const it of prevReport.items || []) {
    const d = wanted.has(key(it)) ? detailOf(it, 1500) : "";
    if (d && old.length + d.length < 12000) old += `### ${it.status} · ${key(it)}\n${d}\n\n`;
  }
  return [
    `# Compared with build ${c.version} on the same device`,
    c.worse.length ? list("Worse:", c.worse, 30) : "Worse: nothing\n",
    list("Checks that build did not have, WARN or FAIL now (no earlier value, so not known to be worse):", c.fresh, 30),
    list("Rose, but likely because of how the test was run:", c.unsure, 12),
    list("Better:", c.better, 12),
    list("Checked before, not checked now:", c.unchecked, 12),
    old ? `## Build ${c.version}'s own details on these\n${old}` : "",
    commits && commits.lines.length
      ? `## Commits after ${c.version} up to ${version}, newest first${commits.left ? ` (${commits.left} older ones left out)` : ""}\n${commits.lines.join("\n")}\n`
      : "## Commits between the builds: not known\n",
  ].filter(Boolean).join("\n");
}
