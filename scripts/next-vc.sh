#!/usr/bin/env bash
# Peanuts Native zh - distributed monotonic version allocator (single source of truth)
#
# Root cause this fixes:
#   Two machines (Windows workstation + VM106) both build APKs. Each used its own
#   version source (Windows hand-typed VC, VM106 local .version-counter + flock),
#   so they collided (one built c81, the other handed out c61). This script makes
#   the counter file IN THE GIT REPO the only source of truth, read from
#   origin/main every time. Taking a number = commit + push it immediately, so
#   the number is globally reserved at allocation time. Git's non-fast-forward
#   rejection is the cross-machine lock (works everywhere, no flock needed on
#   Windows Git Bash).
#
# Usage:
#   next-vc.sh              allocate next number (reserve + push), print it
#   next-vc.sh --peek       print next number WITHOUT reserving (read origin only)
#   next-vc.sh --state      print counter / next / remote sha
#   next-vc.sh --set N      manually raise the counter to N (refuses to lower)
#
# Exit codes: 0 ok; 30 fetch/network fail; 31 bad arg; 32 refuse lower;
#             33 reserve conflict after retries; 34 push rejected after retries.
set -uo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO" || exit 30
CFILE=".version-counter"
REMOTE="${VC_REMOTE:-origin}"
BRANCH="${VC_BRANCH:-main}"
MAX_RETRY=8

# Fetch latest remote refs (never touches working tree).
if ! git fetch "$REMOTE" "$BRANCH" -q 2>/dev/null; then
  echo "!!! cannot fetch $REMOTE/$BRANCH (network/remote problem)" >&2
  exit 30
fi

# Read the counter straight from origin/main (the single source of truth).
remote_counter() {
  git show "$REMOTE/$BRANCH:$CFILE" 2>/dev/null | tr -dc '0-9'
}

read_counter() {
  local v
  v=$(remote_counter)
  [ -z "$v" ] && v=0
  echo "$v"
}

MODE="${1:-next}"
ARG="${2:-}"

case "$MODE" in
  --state)
    echo "source     : $REMOTE/$BRANCH:$CFILE"
    echo "counter    : $(read_counter)"
    echo "next       : $(( $(read_counter) + 1 ))"
    echo "remote sha : $(git rev-parse --short "$REMOTE/$BRANCH" 2>/dev/null)"
    exit 0
    ;;
  --peek)
    echo $(( $(read_counter) + 1 ))
    exit 0
    ;;
  --set)
    if ! [[ "$ARG" =~ ^[0-9]+$ ]]; then echo "!!! --set needs an integer" >&2; exit 31; fi
    BASE=$(read_counter)
    if [ "$ARG" -le "$BASE" ]; then
      echo "!!! refuse to lower counter: current $BASE, requested $ARG" >&2
      exit 32
    fi
    # reserve loop for --set too
    for i in $(seq 1 "$MAX_RETRY"); do
      git fetch "$REMOTE" "$BRANCH" -q 2>/dev/null || continue
      BASE=$(read_counter)
      if [ "$ARG" -le "$BASE" ]; then
        echo "!!! race: counter moved to $BASE, requested $ARG no longer higher" >&2
        exit 32
      fi
      echo "$ARG" > "$CFILE"
      git add "$CFILE"
      git commit -q -m "version: raise counter to $ARG" -- "$CFILE" 2>/dev/null || { echo "!!! nothing to commit" >&2; exit 33; }
      if git push "$REMOTE" "HEAD:$BRANCH" -q 2>/dev/null; then
        echo "counter raised to $ARG"
        exit 0
      fi
      git pull --rebase "$REMOTE" "$BRANCH" -q 2>/dev/null || { echo "!!! rebase failed" >&2; exit 34; }
    done
    echo "!!! reserve conflict after $MAX_RETRY retries" >&2
    exit 33
    ;;
  next|--next)
    ;;
  *)
    echo "!!! unknown mode: $MODE" >&2
    echo "usage: $0 [next|--peek|--state|--set N]" >&2
    exit 31
    ;;
esac

# ---- allocate: CAS loop against the remote truth ----
for i in $(seq 1 "$MAX_RETRY"); do
  git fetch "$REMOTE" "$BRANCH" -q 2>/dev/null || { sleep 1; continue; }
  BASE=$(read_counter)
  NEXT=$((BASE + 1))

  # Write the new counter and commit ONLY that file.
  echo "$NEXT" > "$CFILE"
  git add "$CFILE"
  if ! git commit -q -m "version: reserve c$NEXT" -- "$CFILE" 2>/dev/null; then
    # commit can fail if counter unchanged; treat as reserve conflict
    git pull --rebase "$REMOTE" "$BRANCH" -q 2>/dev/null || { echo "!!! rebase failed" >&2; exit 34; }
    continue
  fi

  # Push reserves the number globally. Rejection = someone took it first: retry.
  if git push "$REMOTE" "HEAD:$BRANCH" -q 2>/dev/null; then
    echo "$NEXT"
    exit 0
  fi

  # Lost the race: drop ONLY our counter commit (soft = keep user's working tree),
  # restore the counter file to the remote truth, then sync and recompute.
  git reset --soft "HEAD~1" >/dev/null 2>&1
  git reset -q HEAD -- "$CFILE" 2>/dev/null
  git checkout "$REMOTE/$BRANCH" -- "$CFILE" 2>/dev/null
  git pull --rebase "$REMOTE" "$BRANCH" -q 2>/dev/null || { echo "!!! rebase after conflict failed" >&2; exit 34; }
done

echo "!!! could not reserve a version after $MAX_RETRY retries" >&2
exit 33
