#!/usr/bin/env bash
# CI wrapper for Gradle test runs: the full output goes to build/ci-logs/<name>.log (the workflows upload it as an
# artifact), the step prints what tools/runtests.py prints locally: one line, or only the failing tests with their
# first error lines (or the first error lines of a build that failed before any test ran).
#   tools/ci-gradle.sh <name> [<results-dir>...] -- <gradle args>   (no results dir: a build, only the exit code and time)
# Exit code is Gradle's.
name=$1; shift
dirs=()
while [ $# -gt 0 ] && [ "$1" != "--" ]; do dirs+=("$1"); shift; done
shift
mkdir -p build/ci-logs
log=build/ci-logs/$name.log
SECONDS=0
status=0
./gradlew "$@" --console=plain > "$log" 2>&1 || status=$?
if [ ${#dirs[@]} -eq 0 ]; then echo "gradle exit $status, ${SECONDS} s"   # a build without tests
else python3 tools/runtests.py --summarize "${dirs[@]}" | sed "\$s/\$/, ${SECONDS} s/"; fi
if [ "$status" -ne 0 ]; then
  echo "gradle exit $status; first error lines (full log: artifact logs-$name):"
  grep -m10 -E '^e: |error:|FAILED|What went wrong|Execution failed' "$log" | cut -c1-220
fi
exit "$status"
