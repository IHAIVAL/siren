#!/usr/bin/env python3
"""Version name for a debug APK (docs/VERSIONING.md), from the git history alone, so builds running at the same time
never clash and the name only grows along the branch.

User 2026-12-02 ("알파 1.0.0 안해도 되니까 다시 정리" → "그랴"): versionName is MAJOR.MINOR.PATCH, starting at 0.1.0. A
new feature raises MINOR (PATCH back to 0); a fix raises PATCH. The build counter is only the versionCode.

- Start: .github/version-base holds "MAJOR.MINOR.PATCH"; the last commit that changed that file is that version.
- Each later non-merge commit that changes the app (app/src/main) is one step:
  * feature (MINOR) when its message has [feature] or [minor], or, without a mark, when it adds a source file under
    app/src/main or a new English string (<string name=...> in app/src/main/res/values/strings.xml);
  * fix (PATCH) when its message has [fix] or [patch], or otherwise.
  Commits that change only tests, docs or CI are not steps.
- MINOR = base MINOR + number of features; PATCH = number of fixes committed after the newest feature (by commit time),
  or base PATCH + number of fixes when there is no feature yet.

  semver.py [rev]     prints the version for rev (default HEAD)
"""
import re
import subprocess
import sys

BASE_FILE = ".github/version-base"
STRINGS = "app/src/main/res/values/strings.xml"


def git(*a):
    return subprocess.run(["git", *a], check=True, capture_output=True, text=True).stdout


def kind(sha):
    msg = git("log", "-1", "--format=%B", sha).lower()
    if "[feature]" in msg or "[minor]" in msg:
        return "minor"
    if "[fix]" in msg or "[patch]" in msg:
        return "patch"
    added = git("diff-tree", "--no-commit-id", "-r", "--diff-filter=A", "--name-only", sha, "--", "app/src/main/java",
                "app/src/main/kotlin").split()
    if added:
        return "minor"
    diff = git("show", "--format=", "--unified=0", sha, "--", STRINGS)
    if re.search(r'^\+\s*<string name=', diff, re.M):
        return "minor"
    return "patch"


def version(rev="HEAD"):
    base_sha = git("log", "-1", "--format=%H", rev, "--", BASE_FILE).strip()
    major, minor, patch = (int(x) for x in git("show", f"{base_sha}:{BASE_FILE}").split()[0].split("."))
    steps = []
    for line in git("log", "--no-merges", "--format=%H %ct", f"{base_sha}..{rev}", "--", "app/src/main").split("\n"):
        if line.strip():
            h, ct = line.split()
            steps.append((int(ct), h))
    steps.sort()
    feats = [s for s in steps if kind(s[1]) == "minor"]
    if feats:
        last = feats[-1]
        fixes = [s for s in steps if s > last and kind(s[1]) == "patch"]
        return f"{major}.{minor + len(feats)}.{len(fixes)}"
    return f"{major}.{minor}.{patch + len(steps)}"


if __name__ == "__main__":
    print(version(sys.argv[1] if len(sys.argv) > 1 else "HEAD"))
