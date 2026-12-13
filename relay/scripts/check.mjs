// After a deploy: checks the live relay. node scripts/check.mjs <url> <app key> [full]
// Always: the relay answers, refuses a wrong key, and takes a report's first step with the right one (which needs its
// secrets and a GitHub token that can write blobs). With "full": also sends a tiny made-up report all the way, which
// commits it to the reports branch, asks Claude for a summary and opens an issue, so it only runs when asked.
const [url, key, full] = process.argv.slice(2);
if (!url || !key) { console.error("usage: check.mjs <url> <key> [full]"); process.exit(2); }
const post = (path, body, k = key, type = "application/json") =>
  fetch(url + path, { method: "POST", headers: { "X-Siren-Key": k, "Content-Type": type }, body });
const fail = (m) => { console.log("::error::relay check: " + m); process.exit(1); };

const home = await fetch(url + "/");
if (home.status !== 200) fail("GET / answered " + home.status);
if ((await post("/v1/begin", "{}", "wrong")).status !== 401) fail("a wrong app key was not refused");
const md = "# Siren self test relay-check\n\nA made-up report sent by the relay's deploy check, not from a phone.\n\n" +
  "| | section | check | result | ms |\n|---|---|---|---|---|\n| PASS | relay | deploy check | relay answered | |\n" +
  "| WARN | relay | made-up warning | only here so the summary has something to say | |\n";
const shots = full ? ["check.jpg"] : [];
const b = await post("/v1/begin", JSON.stringify({ app: "relay-check", model: "relay-check", android: "0",
  counts: { fail: 0, warn: 1, pass: 1, skip: 0 }, md, json: "{}", shots }));
const bj = await b.json().catch(() => ({}));
if (b.status !== 200 || !bj.ticket) fail("begin answered " + b.status + " " + JSON.stringify(bj));
console.log("begin ok: secrets set, app key and GitHub token accepted");
if (!full) process.exit(0);
const jpg = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0, 16, 74, 70, 73, 70, 0, 1, 1, 0, 0, 1, 0, 1, 0, 0, 0xff, 0xd9]).toString("base64");
const f = await post(`/v1/file?ticket=${encodeURIComponent(bj.ticket)}&name=check.jpg`, jpg, key, "text/plain");
const fj = await f.json().catch(() => ({}));
if (f.status !== 200) fail("file answered " + f.status + " " + JSON.stringify(fj));
const fin = await post("/v1/finish", JSON.stringify({ ticket: bj.ticket, files: [{ name: "check.jpg", sha: fj.sha }] }));
const finj = await fin.json().catch(() => ({}));
if (fin.status !== 200) fail("finish answered " + fin.status + " " + JSON.stringify(finj));
console.log("finish ok: " + finj.url + " issue " + finj.issue + " summary " + finj.summary);
if (!finj.issue) console.log("::warning::relay check: no issue opened (token needs Issues: Read and write)");
if (!finj.summary) console.log("::warning::relay check: no summary (Anthropic key missing, refused, or out of credit)");
