#!/usr/bin/env bash
# Peanuts Native zh - distributed monotonic version allocator (single source of truth)
#
# Root cause this fixes:
#   Two machines (Windows workstation + VM106) both build APKs. Each had its own
#   version source (Windows hand-typed VC, VM106 local counter + flock) so they
#   collided (one built c81, the other handed out c61). This script makes the
#   counter file IN THE GIT REPO the only source of truth.
#
# Design (2026-12-04, hardened after a concurrent-run test):
#   - Read the counter from REMOTE origin/main, never from the working tree.
#   - Reserve a number by building a commit with git PLUMBING on a TEMP index,
#     then push it. This NEVER touches the working tree, HEAD, staged files, or
#     the user's uncommitted work. Works identically on Windows Git Bash (no
#     flock) and Linux, and is immune to a stale/dirty local checkout.
#   - Cross-machine lock = git push non-fast-forward rejection (optimistic CAS).
#     On rejection, refetch and retry with the new counter. No flock needed.
#
# Usage:
#   next-vc.sh              allocate next number (reserve + push), print it
#   next-vc.sh --peek       print next number WITHOUT reserving (read remote only)
#   next-vc.sh --state      print counter / next / remote sha
#   next-vc.sh --set N      manually raise the counter to N (refuses to lower)
#
# Exit codes: 0 ok; 30 fetch/network fail; 31 bad arg; 32 refuse lower;
#             33 reserve conflict after retries; 34 plumbing/push failure.
set -uo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO" || exit 30
CFILE=".version-counter"
REMOTE="${VC_REMOTE:-origin}"
BRANCH="${VC_BRANCH:-main}"
MAX_RETRY=10
TMPIDX=""

cleanup() { [ -n "$TMPIDX" ] && rm -f "$TMPIDX" "$TMPIDX.lock"; }
trap cleanup EXIT

# Fetch latest remote refs (never touches working tree).
fetch_remote() {
  git fetch "$REMOTE" "$BRANCH" -q 2>/dev/null
}

# Counter value read from the remote ref, not the working tree.
remote_counter() {
  git show "$REMOTE/$BRANCH:$CFILE" 2>/dev/null | tr -dc '0-9'
}

read_counter() {
  local v
  v=$(remote_counter)
  [ -z "$v" ] && v=0
  echo "$v"
}

# Build a commit on a throwaway index that sets $CFILE to $VAL on top of the
# current origin/main tip, push it, and echo the new commit sha. Working tree
# and HEAD are untouched. Fails (nonzero) if push is rejected or plumbing errs.
reserve_commit() {
  local val="$1" parent tree blob commit
  parent=$(git rev-parse "$REMOTE/$BRANCH" 2>/dev/null) || return 1
  TMPIDX=$(mktemp "${TMPDIR:-/tmp}/vcidx.XXXXXX") || return 1
  rm -f "$TMPIDX"   # git will create it; mktemp only reserving a unique name
  GIT_INDEX_FILE="$TMPIDX" git read-tree "$REMOTE/$BRANCH" 2>/dev/null || return 1
  blob=$(printf '%s\n' "$val" | git hash-object -w --stdin 2>/dev/null) || return 1
  GIT_INDEX_FILE="$TMPIDX" git update-index --add --cacheinfo "100644,$blob,$CFILE" 2>/dev/null || return 1
  tree=$(GIT_INDEX_FILE="$TMPIDX" git write-tree 2>/dev/null) || return 1
  commit=$(git commit-tree "$tree" -p "$parent" -m "version: reserve c$val" 2>/dev/null) || return 1
  git push "$REMOTE" "$commit:refs/heads/$BRANCH" -q 2>/dev/null || return 1
  echo "$commit"
  return 0
}

if ! fetch_remote; then
  echo "!!! cannot fetch $REMOTE/$BRANCH (network/remote problem)" >&2
  exit 30
fi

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
    for i in $(seq 1 "$MAX_RETRY"); do
      fetch_remote || continue
      BASE=$(read_counter)
      if [ "$ARG" -le "$BASE" ]; then
        echo "!!! refuse: counter already $BASE, requested $ARG is not higher" >&2
        exit 32
      fi
      if reserve_commit "$ARG" >/dev/null 2>&1; then
        echo "counter raised to $ARG"
        exit 0
      fi
      # push lost the race; retry with the new remote counter
    done
    echo "!!! could not raise counter after $MAX_RETRY retries" >&2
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

# ---- allocate: CAS loop against the remote truth, no working-tree dependency ----
for i in $(seq 1 "$MAX_RETRY"); do
  fetch_remote || { sleep 1; continue; }
  BASE=$(read_counter)
  NEXT=$((BASE + 1))
  if reserve_commit "$NEXT" >/dev/null 2>&1; then
    echo "$NEXT"
    exit 0
  fi
  # Someone reserved first; loop refetches and recomputes from the new remote.
done

echo "!!! could not reserve a version after $MAX_RETRY retries" >&2
exit 33
