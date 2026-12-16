#!/usr/bin/env bash
# The one way to check a change: runs the tests named, prints one line per test class and the
# first lines of each failure, and leaves Gradle's full report where it always is.
#
#   scripts/dev-test.sh WeekStatsTest                       # a class, by its simple name
#   scripts/dev-test.sh RowGestureTest 'TodoNestTest.aShortSlideStaysARow'   # several; a method too
#   scripts/dev-test.sh --fast                              # all non-screenshot Android tests (no lint/web/server)
#   scripts/dev-test.sh --all                               # the gate: all Android behavior/UI tests, AppClock, lint, web, server
#   scripts/dev-test.sh --shots [filter...]                 # opt-in Roborazzi pixel diff (default: CoreScreensShotTest)
#   scripts/dev-test.sh --accept                            # take the last --shots run as the new baselines
#   scripts/dev-test.sh --brand                             # redraw the README's banner and icon
#   scripts/dev-test.sh --compile                           # only compile the app and the tests
#
# --all runs every non-screenshot Android test (-PskipShots), the AppClock guard, lintRelease,
# web checks, and Go server tests; scripts/publish-release.sh runs the very same command, so
# content that passed it is not tested twice, before a commit or after it (only *.md and docs/
# may change in between). Roborazzi screenshots are opt-in via --shots (compared, never recorded):
# differences are written side by side to app/build/outputs/roborazzi/*_compare.png, and --accept
# promotes them to baselines without running anything again.
set -euo pipefail

PROJECT="$(cd "$(dirname "$0")/.." && pwd)"
ENV_FILE="$HOME/.local/share/dev-dl/android-env.sh"
# shellcheck disable=SC1090
[ -f "$ENV_FILE" ] && source "$ENV_FILE"
cd "$PROJECT"

offline=--offline
rerun=
full_shots=0
has_filter=0
args=()
filters=()
mode=tests
for a in "$@"; do
  case "$a" in
    --shots) args+=(-Proborazzi.test.compare=true); mode=shots ;;
    --fast) args+=(-PskipShots); mode=fast ;;
    --all) mode=all ;;
    --accept) mode=accept ;;
    --brand) mode=brand ;;
    --compile) mode=compile ;;
    --online) offline= ;;
    # Run them even when nothing changed: Gradle otherwise hands back the cached results.
    --rerun) filters+=(--rerun); rerun=1 ;;
    -*) echo "unknown option: $a" >&2; exit 2 ;;
    *) filters+=(--tests "*$a"); has_filter=1 ;;
  esac
done
[ -n "$offline" ] && args+=("$offline")

results="app/build/test-results/testDebugUnitTest"
full_run="app/build/test-results/roborazzi/full-run"
passed="build/gate-passed"

# What the gate checks, as one hash: every file git would commit but the prose (*.md, docs/).
# Committing changes the build itself (BuildConfig carries the commit), so Gradle's cache cannot
# carry a pass across a commit; this does, for the very same content.
fingerprint() {
  python3 -I - <<'PY'
import hashlib, os, subprocess
listed = subprocess.run(["git", "ls-files", "-z", "-co", "--exclude-standard"], capture_output=True, check=True).stdout
files = sorted({f for f in listed.decode().split("\0") if f and not f.endswith(".md") and not f.startswith("docs/")})
h = hashlib.sha1()
for p in files:
    if os.path.isfile(p):
        h.update(p.encode() + b"\0")
        with open(p, "rb") as f:
            h.update(hashlib.sha1(f.read()).digest())
print(h.hexdigest())
PY
}
case "$mode" in
  compile) exec ./gradlew "${args[@]}" -q compileDebugUnitTestKotlin ;;
  accept) exec python3 -I scripts/shots.py accept ;;
  brand)
    # BrandShotTest composites the README banner from three core screen baselines; generate them on demand.
    missing_core=0
    for f in app/screenshots/01-overview.png app/screenshots/20-todo-home.png app/screenshots/50-notes.png; do
      [ -f "$f" ] || missing_core=1
    done
    if [ "$missing_core" = 1 ]; then
      ./gradlew "${args[@]}" -q testDebugUnitTest --tests '*CoreScreensShotTest' --rerun -Proborazzi.test.record=true
    fi
    # Drawn straight into app/screenshots/ from the baselines there, then by hand to docs/images/.
    ./gradlew "${args[@]}" -q testDebugUnitTest --tests '*BrandShotTest' --rerun -Pbrand -Proborazzi.test.record=true
    ls -la app/screenshots/brand-*.png
    exit 0 ;;
  shots)
    if [ "$has_filter" = 0 ]; then
      filters+=(--tests '*CoreScreensShotTest')
      full_shots=1
    fi ;;
  tests)
    if [ "$has_filter" = 0 ]; then
      sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 2
    fi ;;
esac

start=$(date +%s)
status=0
if [ "$mode" = all ]; then
  tree=$(fingerprint)
  if [ -z "$rerun" ] && [ "$(cat "$passed" 2>/dev/null)" = "$tree" ]; then
    echo "gate passed: it already passed on exactly this content (--rerun to run it again)"
    exit 0
  fi
  rm -f "$passed"
  # The app reads the time only through AppClock, which the screenshots pin (PinnedClock).
  if grep -rnE 'System\.currentTimeMillis\(\)|System::currentTimeMillis|(LocalDate|LocalDateTime|LocalTime|YearMonth)\.now\(\)' \
      app/src/main --include='*.kt' | grep -v 'domain/AppClock.kt'; then
    echo "read the time through AppClock (domain/AppClock.kt), or screenshots go stale by the day"
    exit 1
  fi
  # Nothing is deleted first: an unchanged tree's results come back from Gradle's cache.
  # Task options (--tests, --rerun) bind to the task just before them, so they follow
  # testDebugUnitTest; after lintRelease they would silently do nothing to the tests.
  ./gradlew "${args[@]}" testDebugUnitTest "${filters[@]}" -PskipShots lintRelease \
    > /tmp/asset-board-test.log 2>&1 || status=$?
else
  rm -rf "$results" "app/build/outputs/roborazzi" "$full_run"
  ./gradlew "${args[@]}" testDebugUnitTest "${filters[@]}" > /tmp/asset-board-test.log 2>&1 || status=$?
fi

# Compile errors and the like: no results to read, so show what Gradle said.
if [ ! -d "$results" ] || [ -z "$(ls -A "$results" 2>/dev/null)" ]; then
  grep -E '^e: |error:|What went wrong' -A3 /tmp/asset-board-test.log | head -40 || tail -40 /tmp/asset-board-test.log
  echo "no tests ran (full log: /tmp/asset-board-test.log)"
  exit 1
fi

# The gate lists only the classes that failed; a named run lists every class it ran.
failed=0
python3 -I - "$results" "$mode" <<'PY' || failed=1
import glob, os, sys, xml.etree.ElementTree as ET
total = failed = 0
for p in sorted(glob.glob(os.path.join(sys.argv[1], "*.xml"))):
    s = ET.parse(p).getroot()
    n, bad = int(s.get("tests")), int(s.get("failures")) + int(s.get("errors"))
    total += n; failed += bad
    if bad or sys.argv[2] != "all":
        print(f"{'FAIL' if bad else 'ok  '} {s.get('name').split('.')[-1]:34} {n:>4} tests {float(s.get('time')):>7.1f}s")
    for case in s.iter("testcase"):
        for f in list(case.findall("failure")) + list(case.findall("error")):
            lines = (f.text or f.get("message") or "").strip().splitlines()
            print(f"     ✗ {case.get('name')}")
            for line in lines[:6]:
                print(f"       {line}")
print(f"{total} tests, {failed} failed")
sys.exit(1 if failed else 0)
PY

if [ "$mode" = all ]; then
  if [ "$status" != 0 ] && grep -q 'lint' /tmp/asset-board-test.log; then
    grep -iE 'lint found|errors? found|Wrote HTML report' /tmp/asset-board-test.log | head -5 || true
  fi
elif [ "$mode" = shots ]; then
  # Stale baselines are only known when the full core screenshot suite ran without test failures.
  if [ "$full_shots" = 1 ] && [ "$failed" = 0 ]; then
    mkdir -p "$(dirname "$full_run")"
    touch "$full_run"
    python3 -I scripts/shots.py report --full || failed=1
  else
    python3 -I scripts/shots.py report || failed=1
  fi
fi
if [ "$mode" = all ]; then
  # The read-only web dashboard ships with the same release: syntax check and unit tests.
  if (cd "$PROJECT/web" && npm run --silent check && npm test --silent) > /tmp/asset-board-web-test.log 2>&1; then
    grep -E '^ℹ (tests|pass|fail)' /tmp/asset-board-web-test.log || true
  else
    tail -30 /tmp/asset-board-web-test.log
    echo "web tests failed (full log: /tmp/asset-board-web-test.log)"
    failed=1
  fi
  # Run Go sync server tests when go is installed on this machine.
  if command -v go >/dev/null 2>&1; then
    if (cd "$PROJECT/server" && go test ./...) > /tmp/asset-board-server-test.log 2>&1; then
      echo "server go test ok"
    else
      tail -30 /tmp/asset-board-server-test.log
      echo "server tests failed (full log: /tmp/asset-board-server-test.log)"
      failed=1
    fi
  fi
fi
[ "$status" != 0 ] && failed=1

echo "took $(( $(date +%s) - start ))s (full log: /tmp/asset-board-test.log)"
if [ "$mode" = all ]; then
  if [ "$failed" = 0 ]; then
    mkdir -p build && echo "$tree" > "$passed"
    echo "gate passed"
  else
    echo "gate failed"
  fi
fi
exit $failed
