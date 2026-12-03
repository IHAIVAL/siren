#!/usr/bin/env bash
# Deletes remote branches whose commits are all in the integration branch.
# Never deletes: main, the integration branch, storage branches, branches with
# commits the integration branch lacks, or branches pushed in the last QUIET_HOURS.
# (user 12-03 19:30, "브랜치 정리": a merged branch is deleted even when a workflow names it
# (that trigger just stops firing) or an old PR still points at it (the PR is closed first,
# it can be reopened); PRs into main from the integration branch stay.)
# Each deleted branch is printed with its last commit, so it can be recreated:
#   git push origin <sha>:refs/heads/<name>
set -euo pipefail
REPO="${REPO:-IHAIVAL/siren}"
BASE="${BASE:-claude/project-thread-nxjbhz}"
QUIET_HOURS="${QUIET_HOURS:-2}"
DRY_RUN="${DRY_RUN:-0}"
KEEP_RE='^(main|u1-shots|selftest-reports)$'
# Unmerged branches the user chose to drop (12-03 19:36: the CI experiments; last commits 6lgwnv bb117903,
# awx5b1 67234a11, nhkmvr 475abe94; 19:38 also fv2l95 2a4679a7 with the Explore rows commit 7922185c), recoverable with git push origin <sha>:refs/heads/<name>)
DROP_RE='^claude/project-thread-(6lgwnv|awx5b1|nhkmvr|fv2l95)$'
now=$(date -u +%s)
cutoff=$((now - QUIET_HOURS * 3600))
deleted=() kept_unmerged=()
for page in 1 2 3; do
  names=$(gh api "repos/$REPO/branches?per_page=100&page=$page" --jq '.[].name')
  [ -z "$names" ] && break
  for br in $names; do
    [ "$br" = "$BASE" ] && continue
    [[ "$br" =~ $KEEP_RE ]] && continue
    cmp=$(gh api "repos/$REPO/compare/$BASE...$br" --jq '[.ahead_by, .status] | @tsv' 2>/dev/null) || { echo "keep (compare failed): $br"; continue; }
    ahead=${cmp%%$'\t'*}
    info=$(gh api "repos/$REPO/commits/$br" --jq '[.sha, .commit.committer.date] | @tsv')
    sha=${info%%$'\t'*}; when=${info##*$'\t'}
    if [[ "$br" =~ $DROP_RE ]]; then
      if [ "$DRY_RUN" = "1" ]; then echo "would delete (user's choice, $ahead unmerged): $br $sha"; continue; fi
      gh api -X DELETE "repos/$REPO/git/refs/heads/$br" >/dev/null && { echo "deleted (user's choice, $ahead unmerged): $br $sha"; deleted+=("$br $sha"); }
      continue
    fi
    if [ "$ahead" != "0" ]; then
      echo "keep (unmerged, $ahead commits, last $when): $br"
      kept_unmerged+=("$br ($ahead commits, last $when)")
      continue
    fi
    if [ "$(date -u -d "$when" +%s)" -gt "$cutoff" ]; then
      echo "keep (pushed $when, under ${QUIET_HOURS}h): $br"; continue
    fi
    if [ "$DRY_RUN" = "1" ]; then echo "would delete: $br $sha"; continue; fi
    for pr in $(gh api "repos/$REPO/pulls?state=open&head=${REPO%%/*}:$br&per_page=100" --jq '.[].number'); do
      gh api -X PATCH "repos/$REPO/pulls/$pr" -f state=closed >/dev/null && echo "closed PR #$pr (its branch is merged into $BASE): $br"
    done
    gh api -X DELETE "repos/$REPO/git/refs/heads/$br" >/dev/null && { echo "deleted: $br $sha"; deleted+=("$br $sha"); }
  done
done
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  { echo "### Deleted (merged into $BASE)"; printf -- '- `%s`\n' "${deleted[@]:-none}"
    echo "### Kept with unmerged commits"; printf -- '- %s\n' "${kept_unmerged[@]:-none}"; } >> "$GITHUB_STEP_SUMMARY"
fi
