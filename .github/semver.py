#!/usr/bin/env python3
"""Version name for a debug APK (docs/VERSIONING.md).

User 2026-12-02 ("알파 1.0.0 안해도 되니까 다시 정리" → "그랴"): versionName is MAJOR.MINOR.PATCH, from 0.1.0, and it moves
at most ONE step per build: a build with a new feature raises MINOR (PATCH back to 0), a build with only fixes raises
PATCH, a build with no app change keeps the version. The build counter is only the versionCode.

- The previous version: the newest row of u1-shots builds/index.tsv that is an integration-branch build (no label) under
  this scheme (its file has -b<run>-), built after the base's run, from a commit this one contains. Without one, the base.
- .github/version-base: "VERSION SHA RUN" — the start (VERSION for commit SHA) and the last build run to ignore (builds up
  to RUN were numbered per commit by mistake).
- What changed since that build: the non-merge commits that touch app/src/main. Feature when the message has [feature] or
  [minor], or, without a mark, it adds a source file under app/src/main or a new English string
  (<string name=...> in app/src/main/res/values/strings.xml); otherwise a fix ([fix] / [patch] force it).
  Commits that change only tests, docs or CI are not app changes.

  semver.py <rev> [index.tsv]     prints the version for rev
"""
import os
import re
import subprocess
import sys

BASE_FILE = ".github/version-base"
STRINGS = "app/src/main/res/values/strings.xml"


def git(*a, check=True):
    return subprocess.run(["git", *a], check=check, capture_output=True, text=True).stdout


def is_ancestor(a, b):
    return subprocess.run(["git", "merge-base", "--is-ancestor", a, b], capture_output=True).returncode == 0


def kind(sha):
    msg = git("log", "-1", "--format=%B", sha).lower()
    if "[feature]" in msg or "[minor]" in msg:
        return "minor"
    if "[fix]" in msg or "[patch]" in msg:
        return "patch"
    if git("diff-tree", "--no-commit-id", "-r", "--diff-filter=A", "--name-only", sha, "--", "app/src/main/java",
           "app/src/main/kotlin").split():
        return "minor"
    if re.search(r'^\+\s*<string name=', git("show", "--format=", "--unified=0", sha, "--", STRINGS), re.M):
        return "minor"
    return "patch"


def previous(rev, index, base):
    ver, sha, run = base
    best = None
    if index and os.path.exists(index):
        for line in open(index, encoding="utf-8"):
            p = line.rstrip("\n").split("\t")
            if len(p) < 7 or p[0] == "run" or p[3] or f"-b{p[0]}-" not in p[5]:
                continue
            if int(p[0]) <= run or not is_ancestor(p[2], rev):
                continue
            if best is None or int(p[0]) > best[0]:
                best = (int(p[0]), p[1], p[2])
    return (best[1], best[2]) if best else (ver, sha)


def version(rev="HEAD", index=None):
    b = open(BASE_FILE).read().split()
    base = (b[0], b[1] if len(b) > 1 else git("log", "-1", "--format=%H", "--", BASE_FILE).strip(),
            int(b[2]) if len(b) > 2 else 0)
    ver, since = previous(rev, index, base)
    commits = [h for h in git("log", "--no-merges", "--format=%H", f"{since}..{rev}", "--", "app/src/main").split() if h]
    major, minor, patch = (int(x) for x in ver.split("."))
    if not commits:
        return ver
    if any(kind(h) == "minor" for h in commits):
        return f"{major}.{minor + 1}.0"
    return f"{major}.{minor}.{patch + 1}"


if __name__ == "__main__":
    print(version(sys.argv[1] if len(sys.argv) > 1 else "HEAD", sys.argv[2] if len(sys.argv) > 2 else None))
