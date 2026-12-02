#!/usr/bin/env python3
"""Keeps the build list on the u1-shots branch (builds/index.tsv -> builds/README.md).

Every debug APK the debug-apk workflow makes gets a version name "0.1.0-dev.<run number>" (the workflow's run number
only grows, so it is unique and in order) and is kept as builds/siren-<version>[-<label>]-<sha>.apk; see
docs/VERSIONING.md.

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


def render(d):
    rows = read(os.path.join(d, "index.tsv"))
    rows.sort(key=lambda r: (int(r["run"]), r["file"]), reverse=True)
    out = [
        "# Siren 빌드 목록",
        "",
        "모든 디버그 APK에 붙인 버전 이름과 내려받기 링크입니다. 최신이 위에 있습니다. 시각은 한국 시간입니다.",
        "",
        "- 버전 이름: `0.1.0-dev.<빌드 번호>`. 빌드 번호는 GitHub Actions의 debug-apk 실행 번호라 겹치지 않고 계속 커집니다.",
        "- 앱 안에서는 설정 > 정보(About)와 업데이트 화면에 같은 이름이 보입니다 (버전 관리를 넣은 뒤의 빌드부터. 그 전 APK는 앱 안에 1.0.0으로 보이고, 여기 이름은 나중에 붙인 것입니다).",
        "- 꼬리표: `design` = 디자인(D) 브랜치 빌드(중단됨), `i1` = 아이콘 브랜치 빌드, `local` = PC에서 만든 빌드, 그 밖의 꼬리표 = 그 작업 브랜치에서 따로 돌린 빌드. 꼬리표 없음 = 통합 브랜치 빌드.",
        "- 요약은 그 빌드에 들어간 가장 최근 커밋의 제목입니다.",
        "",
    ]
    day = None
    for r in rows:
        t = kst(r["built_at"])
        dstr = t.strftime("%Y-%m-%d") if t else "?"
        if dstr != day:
            day = dstr
            out += ["", f"## {day}", "", "| 버전 | 시각 | 커밋 | 요약 | APK |", "|---|---|---|---|---|"]
        name = r["version"] + (f" `{r['label']}`" if r["label"] else "")
        summary = r["summary"].replace("|", "\\|")
        out.append(f"| {name} | {t.strftime('%H:%M') if t else ''} | `{r['sha']}` | {summary} | [받기]({RAW}{r['file']}) |")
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
