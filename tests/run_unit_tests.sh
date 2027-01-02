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

echo "[tests] Checking updater-bridge.js and terminal-extrakeys.js syntax..."
if command -v node >/dev/null 2>&1; then
    node --check "$ROOT/web/src/core/updater-bridge.js"
    node --check "$ROOT/web/src/patches/web_optimizations/terminal-extrakeys.js"
fi

echo "[tests] Testing 00-env.sh (Termux env, plugin_cli_shims PATH, BYOM CA preservation)..."
bash -n "$ROOT/env/overlay/etc/profile.d/00-env.sh"
python3 - "$ROOT" "$TMP" <<'PY'
import os, subprocess, sys
root, tmp = sys.argv[1], sys.argv[2]
prefix = os.path.join(tmp, "data", "user", "0", "com.alam.antigravity", "files", "usr")
home = os.path.dirname(prefix)
data_dir = os.path.dirname(home)
os.makedirs(prefix, exist_ok=True)
ca = os.path.join(tmp, "byom-ca-bundle.pem")
with open(ca, "w", encoding="utf-8") as f:
    f.write("dummy-ca\n")
env = {
    "PREFIX": prefix,
    "HOME": home,
    "PATH": f"{tmp}/plugin_cli_shims:/usr/bin:/bin",
    "SSL_CERT_FILE": ca,
}
cmd = f'. "{root}/env/overlay/etc/profile.d/00-env.sh" && printf "%s\\n%s\\n%s\\n%s\\n%s\\n" "$TERMUX__PREFIX" "$TERMUX__ROOTFS" "$TERMUX_APP__DATA_DIR" "$TERMUX_APP__LEGACY_DATA_DIR" "$SSL_CERT_FILE" && printf "%s\\n" "$PATH"'
out = subprocess.check_output(["sh", "-c", cmd], env=env, text=True).splitlines()
assert out[0] == prefix, out
assert out[1] == "/", out
assert out[2] == data_dir, out
assert out[3] == data_dir, out
assert out[4] == ca, out
assert f"{tmp}/plugin_cli_shims" in out[5], out
print("00-env.sh OK")
PY

echo "[tests] Testing agy-daemon.py trigger precedence & stale PID status..."
python3 -m py_compile "$ROOT/env/overlay/libexec/agy-daemon.py"
python3 - "$ROOT" "$TMP" <<'PY'
import json, os, subprocess, sys
root, tmp = sys.argv[1], sys.argv[2]
fake_home = os.path.join(tmp, "daemon_home")
os.makedirs(fake_home, exist_ok=True)
env = dict(os.environ, HOME=fake_home)
daemon = os.path.join(root, "env", "overlay", "libexec", "agy-daemon.py")
subprocess.check_call([
    sys.executable, daemon, "add",
    "--name", "pr-watch",
    "--command", "echo hi",
    "--github-pr", "Vrbx84/AntigravityApp",
    "--interval", "5m",
], env=env)
tasks_path = os.path.join(fake_home, ".gemini", "antigravity-app", "daemon", "tasks.json")
tasks = json.load(open(tasks_path, encoding="utf-8"))
assert len(tasks) == 1, tasks
assert tasks[0]["trigger"]["type"] == "github_pr", tasks
assert tasks[0]["trigger"]["interval_sec"] == 300, tasks
pid_file = os.path.join(fake_home, ".gemini", "antigravity-app", "daemon", "daemon.pid")
with open(pid_file, "w", encoding="utf-8") as f:
    f.write("999999\n")
st = subprocess.check_output([sys.executable, daemon, "status"], env=env, text=True)
assert "stale PID" in st, st
print("agy-daemon.py OK")
PY

echo "[tests] Terminal & lifecycle static regression checks..."
if ! grep -q 'TERMUX__PREFIX' "$ROOT/app/src/main/java/com/agy/runtime/ShellBridgeInstaller.java"; then
    echo "FAIL: ShellBridgeInstaller does not export TERMUX__PREFIX" >&2
    exit 1
fi
if ! grep -q 'TERMUX_APP__LEGACY_DATA_DIR' "$ROOT/app/src/main/java/com/agy/runtime/ShellBridgeInstaller.java"; then
    echo "FAIL: ShellBridgeInstaller does not export TERMUX_APP__LEGACY_DATA_DIR" >&2
    exit 1
fi
if ! grep -q "pointer-events: none !important;" "$ROOT/web/src/patches/web_optimizations/terminal-extrakeys.js"; then
    echo "FAIL: terminal-extrakeys.js invisible scrollbar still intercepts pointer events" >&2
    exit 1
fi
if ! grep -q 'CustomImportManager.getInstance(this).detachWebView' "$ROOT/app/src/main/java/com/agy/ui/MainActivity.java"; then
    echo "FAIL: MainActivity does not detach CustomImportManager WebView" >&2
    exit 1
fi
if grep -q 'REQUEST_IMPORT_CUSTOM_PLUGIN = 1006;' "$ROOT/app/src/main/java/com/agy/bridge/CustomImportManager.java"; then
    echo "FAIL: CustomImportManager.REQUEST_IMPORT_CUSTOM_PLUGIN still collides with REQUEST_NOTIFICATIONS (1006)" >&2
    exit 1
fi
if ! grep -q 'TYPE_TEXT_VARIATION_VISIBLE_PASSWORD' "$ROOT/app/src/main/java/com/agy/ui/webview/WebViewFactory.java"; then
    echo "FAIL: WebViewFactory missing TYPE_TEXT_VARIATION_VISIBLE_PASSWORD for terminal IME" >&2
    exit 1
fi
if ! grep -q 'setTerminalInputActive' "$ROOT/app/src/main/java/com/agy/ui/webview/AppHtmlInjector.java"; then
    echo "FAIL: AppHtmlInjector does not expose setTerminalInputActive" >&2
    exit 1
fi

echo "[tests] Testing Android terminal IME diff & composition sanitizer..."
if command -v node >/dev/null 2>&1; then
    node - "$ROOT/web/src/patches/web_optimizations/terminal-extrakeys.js" <<'JS'
const fs = require('fs');
const vm = require('vm');
const assert = require('assert');
const code = fs.readFileSync(process.argv[2], 'utf8');

const listeners = {};
const taAttrs = {};
const termSent = [];
const imeCalls = [];
const ta = {
  tagName: 'TEXTAREA',
  value: '',
  classList: { contains: c => c === 'xterm-helper-textarea' },
  setAttribute: (k, v) => { taAttrs[k] = v; },
  closest: sel => sel === '[data-testid="terminal-active"]' ? {
    querySelector: s => s === '[data-agy-term-extrakeys]' ? {
      getAttribute: a => a === 'data-agy-term-extrakeys' ? 'term-1' : ''
    } : null
  } : null,
};
const doc = {
  body: null,
  activeElement: ta,
  head: { appendChild: () => {} },
  documentElement: { appendChild: () => {} },
  getElementById: () => ({}),
  createElement: () => ({ setAttribute: () => {}, appendChild: () => {} }),
  querySelectorAll: () => [],
  addEventListener: (type, fn, opts) => {
    (listeners[type] = listeners[type] || []).push(fn);
  },
};
const sandbox = {
  window: {
    navigator: { userAgent: 'Mozilla/5.0 (Linux; Android 14)' },
    __agTermRegistry: { 'term-1': { send: s => termSent.push(s), focus: () => {} } },
    Android: { setTerminalInputActive: v => imeCalls.push(v) },
  },
  document: doc,
  navigator: { userAgent: 'Mozilla/5.0 (Linux; Android 14)' },
  setTimeout,
  clearTimeout,
  console,
};
vm.createContext(sandbox);
vm.runInContext(code + '\ninstallTerminalExtraKeys(window, document);', sandbox);

assert.strictEqual(sandbox.computeImeDiff('', 'l'), 'l');
assert.strictEqual(sandbox.computeImeDiff('l', 'ls'), 's');
assert.strictEqual(sandbox.computeImeDiff('ls', 'kg '), '\x7f\x7fkg ');
assert.strictEqual(sandbox.computeImeDiff('hello', 'he'), '\x7f\x7f\x7f');
assert.strictEqual(sandbox.computeImeDiff('a😀', 'a'), '\x7f');
assert.strictEqual(sandbox.computeImeDiff('ab', 'ab'), '');

function fire(type, props) {
  let stopped = false, prevented = false;
  const ev = Object.assign({
    type, target: ta, cancelable: true,
    stopImmediatePropagation: () => { stopped = true; },
    preventDefault: () => { prevented = true; },
  }, props);
  for (const fn of (listeners[type] || [])) fn(ev);
  return { stopped, prevented };
}

fire('focusin', {});
assert.strictEqual(taAttrs.autocomplete, 'off');
assert.strictEqual(taAttrs.autocapitalize, 'none');
assert.strictEqual(taAttrs.spellcheck, 'false');
assert.deepStrictEqual(imeCalls, [true]);

// Simulate Android IME composition where Space mutates "ls" -> "kg" + duplicate input + real Space
fire('keydown', { keyCode: 229 });
fire('compositionstart', {});
fire('compositionupdate', { data: 'l' });
fire('compositionupdate', { data: 'ls' });
fire('compositionend', { data: 'kg' });
fire('input', { inputType: 'insertCompositionText', data: 'kg' });
fire('input', { inputType: 'insertText', data: ' ' });
assert.strictEqual(termSent.join(''), 'ls\x7f\x7fkg ');

// Simulate single Backspace via keydown(8) + beforeinput + input (must emit 0 extra \x7f)
termSent.length = 0;
fire('keydown', { keyCode: 8 });
fire('beforeinput', { inputType: 'deleteContentBackward' });
fire('input', { inputType: 'deleteContentBackward' });
assert.deepStrictEqual(termSent, []);

// Simulate Backspace via keydown(229) + beforeinput + input (must emit exactly 1 \x7f)
fire('keydown', { keyCode: 229 });
fire('beforeinput', { inputType: 'deleteContentBackward' });
fire('input', { inputType: 'deleteContentBackward' });
assert.deepStrictEqual(termSent, ['\x7f']);

console.log('terminal IME sanitizer OK');
JS
fi

echo "[tests] ALL UNIT & REGRESSION CHECKS PASSED"
