#!/usr/bin/env bash
# Deletes remote branches whose commits are all in the integration branch.
# Never deletes: main, the integration branch, storage branches, open PR heads,
# branches a workflow names, branches with commits the integration branch lacks,
# or branches pushed in the last QUIET_HOURS.
# Each deleted branch is printed with its last commit, so it can be recreated:
#   git push origin <sha>:refs/heads/<name>
set -euo pipefail
REPO="${REPO:-IHAIVAL/siren}"
BASE="${BASE:-claude/project-thread-7higg8}"
QUIET_HOURS="${QUIET_HOURS:-2}"
DRY_RUN="${DRY_RUN:-0}"
KEEP_RE='^(main|u1-shots|selftest-reports|claude/project-thread-(nxjbhz|spg75h|l26hjx|7zg12p|3i0urn))$'
now=$(date -u +%s)
cutoff=$((now - QUIET_HOURS * 3600))
prs=$(gh api "repos/$REPO/pulls?state=open&per_page=100" --jq '.[].head.ref')
deleted=() kept_unmerged=()
for page in 1 2 3; do
  names=$(gh api "repos/$REPO/branches?per_page=100&page=$page" --jq '.[].name')
  [ -z "$names" ] && break
  for br in $names; do
    [ "$br" = "$BASE" ] && continue
    [[ "$br" =~ $KEEP_RE ]] && continue
    grep -qxF "$br" <<<"$prs" && { echo "keep (open PR): $br"; continue; }
    grep -rqF -- "$br" .github/workflows 2>/dev/null && { echo "keep (named in a workflow): $br"; continue; }
    cmp=$(gh api "repos/$REPO/compare/$BASE...$br" --jq '[.ahead_by, .status] | @tsv' 2>/dev/null) || { echo "keep (compare failed): $br"; continue; }
    ahead=${cmp%%$'\t'*}
    info=$(gh api "repos/$REPO/commits/$br" --jq '[.sha, .commit.committer.date] | @tsv')
    sha=${info%%$'\t'*}; when=${info##*$'\t'}
    if [ "$ahead" != "0" ]; then
      echo "keep (unmerged, $ahead commits, last $when): $br"
      kept_unmerged+=("$br ($ahead commits, last $when)")
      continue
    fi
    if [ "$(date -u -d "$when" +%s)" -gt "$cutoff" ]; then
      echo "keep (pushed $when, under ${QUIET_HOURS}h): $br"; continue
    fi
    if [ "$DRY_RUN" = "1" ]; then echo "would delete: $br $sha"; continue; fi
    gh api -X DELETE "repos/$REPO/git/refs/heads/$br" >/dev/null && { echo "deleted: $br $sha"; deleted+=("$br $sha"); }
  done
done
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  { echo "### Deleted (merged into $BASE)"; printf -- '- `%s`\n' "${deleted[@]:-none}"
    echo "### Kept with unmerged commits"; printf -- '- %s\n' "${kept_unmerged[@]:-none}"; } >> "$GITHUB_STEP_SUMMARY"
fi
