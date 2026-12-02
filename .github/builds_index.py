#!/usr/bin/env python3
"""Keeps the build list on the u1-shots branch (builds/index.tsv -> builds/README.md).

Every debug APK the debug-apk workflow makes gets a version name "<minor>.<patch>" (.github/versions.tsv; the patch
comes from the workflow's run number, which only grows) and is kept as builds/siren-<version>[-<label>]-<sha>.apk; see
docs/VERSIONING.md. The minor versions' names come from builds/versions.tsv.

  builds_index.py add <dir> <run> <version> <sha> <label> <built_at> <file> <summary>   one row (replaces that run's row)
  builds_index.py render <dir>                                                         README.md from index.tsv
"""
import datetime
import os
import sys

COLS = ["run", "version", "sha", "label", "built_at", "file", "summary"]
RAW = "https://github.com/IHAIVAL/siren/raw/u1-shots/builds/"
KST = datetime.timezone(datetime.timedelta(hours=9))


def read(path):
    rows = []
    if os.path.exists(path):
        for line in open(path, encoding="utf-8"):
            line = line.rstrip("\n")
            if not line or line.startswith("run\t"):
                continue
            rows.append(dict(zip(COLS, line.split("\t"))))
    return rows


def write(path, rows):
    rows = sorted(rows, key=lambda r: (int(r["run"]), r["file"]))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\t".join(COLS) + "\n")
        for r in rows:
            f.write("\t".join(r.get(c, "").replace("\t", " ").replace("\n", " ") for c in COLS) + "\n")


def kst(ts):
    try:
        t = datetime.datetime.fromisoformat(ts.replace("Z", "+00:00"))
        return t.astimezone(KST)
    except ValueError:
        return None


def milestones(d):
    """minor -> name, from versions.tsv (a copy of .github/versions.tsv)."""
    out = {}
    p = os.path.join(d, "versions.tsv")
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3:
                out[parts[0]] = parts[2]
    return out


def minor_of(version):
    return ".".join(version.split("-")[0].split(".")[:2])


def new_scheme(r):
    """Builds named MAJOR.MINOR.PATCH by .github/semver.py (user 2026-12-02 "다시 정리"): their file has -b<run>-."""
    return f"-b{r['run']}-" in r["file"]


def render(d):
    rows = read(os.path.join(d, "index.tsv"))
    rows.sort(key=lambda r: (int(r["run"]), r["file"]), reverse=True)
    names = milestones(d)
    out = [
        "# Siren 빌드 목록",
        "",
        "모든 디버그 APK의 버전 이름과 내려받기 링크입니다. 최신이 위에 있습니다. 시각은 한국 시간입니다.",
        "",
        "- 버전 이름(2026-12-02 다시 정리): `주.부.수`, 0.1.0부터. 새 기능이 들어가면 가운데 숫자가 오르고 끝 숫자는 0으로,"
        " 고치기만 한 빌드는 끝 숫자가 오릅니다. 파일 이름은 `siren-<버전>-b<빌드>-<커밋>.apk`.",
        "- 빌드 번호: GitHub Actions debug-apk 실행 번호(앱의 versionCode). 겹치지 않고 계속 커집니다.",
        "- 아래 \"이전 이름\" 묶음은 다시 정리하기 전 이름(`0.<묶음>.<번호>`)입니다. 새 0.1.x와 다른 빌드입니다.",
        "- 꼬리표: `design` = 디자인(D) 브랜치 빌드(중단됨), `i1` = 아이콘 브랜치 빌드, `local` = PC에서 만든 빌드,"
        " 그 밖의 꼬리표 = 그 작업 브랜치에서 따로 돌린 빌드. 꼬리표 없음 = 통합 브랜치 빌드.",
        "- 요약은 그 빌드에 들어간 가장 최근 커밋의 제목입니다.",
        "",
    ]
    group = None
    for r in rows:
        m = minor_of(r["version"])
        key = (new_scheme(r), m)
        if key != group:
            group = key
            if key[0]:
                title = f"## {m}"
            else:
                title = f"## 이전 이름 {m}" + (f" — {names[m]}" if m in names else "")
            out += ["", title, "", "| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |", "|---|---|---|---|---|---|"]
        t = kst(r["built_at"])
        name = r["version"] + (f" `{r['label']}`" if r["label"] else "")
        summary = r["summary"].replace("|", "\\|")
        when = t.strftime("%m-%d %H:%M") if t else ""
        out.append(f"| {name} | {r['run']} | {when} | `{r['sha']}` | {summary} | [받기]({RAW}{r['file']}) |")
    open(os.path.join(d, "README.md"), "w", encoding="utf-8").write("\n".join(out) + "\n")


def main(a):
    if a[0] == "add":
        d, row = a[1], dict(zip(COLS, a[2:9]))
        p = os.path.join(d, "index.tsv")
        rows = [r for r in read(p) if r["run"] != row["run"]] + [row]
        write(p, rows)
        render(d)
    elif a[0] == "render":
        render(a[1])
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
