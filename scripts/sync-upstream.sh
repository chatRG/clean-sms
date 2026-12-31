#!/usr/bin/env bash
# Pull the original repo's changes into this fork's main branch.
#
#   scripts/sync-upstream.sh           fetch upstream, then merge upstream/main into main
#   scripts/sync-upstream.sh --check   fetch upstream and only report what is new
#
# The fork's main is never rebased or force-pushed, so upstream commits stay in its history and
# this stays a normal merge every time.
set -euo pipefail
cd "$(dirname "$0")/.."

UPSTREAM_REMOTE="${UPSTREAM_REMOTE:-upstream}"
UPSTREAM_URL="https://github.com/praveenpuglia/clean-sms.git"
BRANCH="main"
CHECK_ONLY=false
if [ "${1:-}" = "--check" ]; then CHECK_ONLY=true; fi

if ! git remote get-url "$UPSTREAM_REMOTE" >/dev/null 2>&1; then
  git remote add "$UPSTREAM_REMOTE" "$UPSTREAM_URL"
fi

git fetch "$UPSTREAM_REMOTE" --tags --prune

new_commits=$(git rev-list --count "HEAD..$UPSTREAM_REMOTE/$BRANCH")
local_commits=$(git rev-list --count "$UPSTREAM_REMOTE/$BRANCH..HEAD")
echo "$UPSTREAM_REMOTE/$BRANCH has $new_commits commit(s) we don't have; we have $local_commits local commit(s) not upstream."

if [ "$new_commits" -eq 0 ]; then
  echo "Already up to date with $UPSTREAM_REMOTE/$BRANCH."
  exit 0
fi

if [ "$CHECK_ONLY" = true ]; then
  git log --oneline --no-decorate "HEAD..$UPSTREAM_REMOTE/$BRANCH" | sed 's/^/  new upstream: /'
  exit 0
fi

if ! git diff --quiet || ! git diff --cached --quiet; then
  echo "Working tree is not clean. Commit or stash your changes first." >&2
  exit 1
fi

current_branch=$(git symbolic-ref --short HEAD)
if [ "$current_branch" != "$BRANCH" ]; then
  git checkout "$BRANCH"
fi

if git merge --no-edit "$UPSTREAM_REMOTE/$BRANCH"; then
  echo
  echo "Merged $UPSTREAM_REMOTE/$BRANCH into $BRANCH. Next: ./gradlew testDebugUnitTest lintDebug && git push origin $BRANCH"
else
  echo
  echo "Merge conflicts are in the files above. Resolve them (see FORK.md), run the tests, then commit." >&2
  exit 1
fi
