#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP="$(mktemp -d "${TMPDIR:-/tmp}/agy-unit-tests.XXXXXX")"
trap 'rm -rf "$TMP"' EXIT

echo "[tests] Compiling & running SecretRedactorTest..."
javac -encoding UTF-8 -d "$TMP" \
    "$ROOT/app/src/main/java/com/agy/util/SecretRedactor.java" \
    "$ROOT/tests/SecretRedactorTest.java"
java -cp "$TMP" SecretRedactorTest

echo "[tests] Checking shell syntax..."
find "$ROOT/build" "$ROOT/bus" -name '*.sh' -exec bash -n {} \;
bash -n "$ROOT/build.sh" "$ROOT/web/build.sh" "$ROOT/tests/run_unit_tests.sh"

echo "[tests] Checking Python syntax..."
python3 -m py_compile \
    "$ROOT/build/tools/gen_android_config.py" \
    "$ROOT/env/bootstrap/patch-prefix.py" \
    "$ROOT/env/scripts/pack_bootstrap.py" \
    "$ROOT/web/patch_main.py" \
    "$ROOT/patches/patch_runner.py"

echo "[tests] Static regression checks..."
if grep -q 'compareAndSet(false, false)' "$ROOT/app/src/main/java/com/agy/usb/UsbOtgBridgeServer.java"; then
    echo "FAIL: UsbOtgBridgeServer.stop() still has compareAndSet(false, false)" >&2
    exit 1
fi
if ! grep -q 'SecretRedactor.redact' "$ROOT/app/src/main/java/com/agy/ui/splash/LogExporter.java"; then
    echo "FAIL: LogExporter does not use SecretRedactor.redact" >&2
    exit 1
fi
if ! grep -q 'SecretRedactor.redact' "$ROOT/app/src/main/java/com/agy/core/CoreProcessSupervisor.java"; then
    echo "FAIL: CoreProcessSupervisor does not redact logcat output" >&2
    exit 1
fi

echo "[tests] Checking updater-bridge.js syntax..."
if command -v node >/dev/null 2>&1; then
    node --check "$ROOT/web/src/core/updater-bridge.js"
fi

echo "[tests] ALL UNIT & REGRESSION CHECKS PASSED"
