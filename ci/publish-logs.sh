#!/usr/bin/env bash
# Publishes CI output (logs / screenshots) to the `ci-logs` branch so they can be
# inspected with plain git, without an authenticated GitHub API session.
# usage: publish-logs.sh <kind> <status> <files...>
set -u
KIND="$1"; STATUS="$2"; shift 2
SRC="$(pwd)"
WORK="$(mktemp -d)"
cd "$WORK" || exit 0
git init -q
git config user.name "cap0-ci"
git config user.email "cap0-ci@users.noreply.github.com"
git remote add origin "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git"

for attempt in 1 2 3 4 5 6; do
  if git fetch -q --depth 1 origin ci-logs 2>/dev/null; then
    git checkout -q -f -B ci-logs FETCH_HEAD
  else
    git checkout -q --orphan ci-logs
  fi
  rm -rf "$KIND"
  mkdir -p "$KIND"
  for f in "$@"; do
    if [ -e "$SRC/$f" ]; then cp -r "$SRC/$f" "$KIND"/; fi
  done
  echo "run=${GITHUB_RUN_ID} sha=${GITHUB_SHA} status=${STATUS} time=$(date -u +%FT%TZ)" > "$KIND/STATUS"
  git add -A
  git commit -qm "${KIND} ${STATUS} run ${GITHUB_RUN_ID}" || true
  if git push -q origin HEAD:ci-logs; then
    echo "published ${KIND} logs"
    exit 0
  fi
  sleep $((attempt * 4))
done
echo "could not publish logs"
exit 0
