# 00-env.sh -- core environment of the tlx prefix.
_agy_files="${HOME:-${PREFIX%/*}}"
export HOME="$_agy_files"
export ANTIGRAVITY_APP_DATA_DIR="${ANTIGRAVITY_APP_DATA_DIR:-$HOME/.gemini/antigravity-app}"
export TMPDIR="$PREFIX/tmp"
_agy_shim_path=""
_agy_rest="${PATH:-}"
while [ -n "$_agy_rest" ]; do
    case "$_agy_rest" in
        *:*) _agy_p="${_agy_rest%%:*}"; _agy_rest="${_agy_rest#*:}" ;;
        *) _agy_p="$_agy_rest"; _agy_rest="" ;;
    esac
    case "$_agy_p" in
        *plugin_cli_shims*) _agy_shim_path="${_agy_shim_path:+$_agy_shim_path:}$_agy_p" ;;
    esac
done
export PATH="${_agy_shim_path:+$_agy_shim_path:}$PREFIX/bin:$HOME/runtime/bin:$ANTIGRAVITY_APP_DATA_DIR/bin:$HOME/.local/bin:/system/bin"
unset _agy_shim_path _agy_rest _agy_p
export LD_LIBRARY_PATH="$PREFIX/lib"
if [ -f "$PREFIX/lib/libagy-go-dns.so" ] && [ -f "$PREFIX/lib/libtermux-exec.so" ]; then
    export LD_PRELOAD="$PREFIX/lib/libagy-go-dns.so:$PREFIX/lib/libtermux-exec.so"
elif [ -f "$PREFIX/lib/libtermux-exec.so" ]; then
    export LD_PRELOAD="$PREFIX/lib/libtermux-exec.so"
elif [ -f "$PREFIX/lib/libagy-go-dns.so" ]; then
    export LD_PRELOAD="$PREFIX/lib/libagy-go-dns.so"
fi
export CHROME_PATH="$HOME/runtime/bin/chrome"
export PUPPETEER_EXECUTABLE_PATH="$HOME/runtime/bin/chrome"
_agy_data_dir="${_agy_files%/*}"
export TERMUX__PREFIX="$PREFIX"
export TERMUX__ROOTFS="/"
export TERMUX_APP__DATA_DIR="$_agy_data_dir"
export TERMUX_APP__LEGACY_DATA_DIR="$_agy_data_dir"
unset _agy_files _agy_data_dir
export OPENSSL_CONF="${OPENSSL_CONF:-$PREFIX/etc/tls/openssl.cnf}"
if [ -z "${SSL_CERT_FILE:-}" ] || [ ! -r "${SSL_CERT_FILE:-}" ]; then
    export SSL_CERT_FILE="$PREFIX/etc/tls/cert.pem"
fi
if [ -z "${CURL_CA_BUNDLE:-}" ] || [ ! -r "${CURL_CA_BUNDLE:-}" ]; then
    export CURL_CA_BUNDLE="$SSL_CERT_FILE"
fi
if [ -z "${GIT_SSL_CAINFO:-}" ] || [ ! -r "${GIT_SSL_CAINFO:-}" ]; then
    export GIT_SSL_CAINFO="$SSL_CERT_FILE"
fi
export LANG="${LANG:-C.UTF-8}"
if [ -z "${TZ:-}" ] && [ -x /system/bin/getprop ]; then
    _agy_tz="$(/system/bin/getprop persist.sys.timezone 2>/dev/null || true)"
    [ -n "$_agy_tz" ] && TZ="$_agy_tz"
    unset _agy_tz
fi
export TZ="${TZ:-UTC}"
export JDK_JAVA_OPTIONS="-Duser.home=$HOME -Djava.io.tmpdir=$PREFIX/tmp"
# CPU & toolchain compatibility: baseline ARMv8.0-A with dynamic outline atomics
export CFLAGS="-march=armv8-a -moutline-atomics ${CFLAGS:-}"
export CXXFLAGS="-march=armv8-a -moutline-atomics ${CXXFLAGS:-}"
mkdir -p "$TMPDIR" "$HOME" "$ANTIGRAVITY_APP_DATA_DIR/bin" "$HOME/.local/bin" 2>/dev/null || true
