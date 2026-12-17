#!/usr/bin/env bash
set -uo pipefail

DIR="/opt/ninja-lsp"
LIB="$DIR/lib"
BIN="/usr/local/bin/ninja-language-server"
RUN_BIN="/usr/local/bin/ninja"

say() { printf ':: %s\n' "$*"; }
ok() { printf '  ok %s\n' "$*"; }
die() { printf 'error: %s\n' "$*" >&2; exit 1; }

mkdir -p "$LIB"

SRC="${1:-}"
[ -f "$SRC/ninja-core-lsp.jar" ] && [ -f "$SRC/ninja-lsp.jar" ] || die "payload jars not found in '$SRC'"
cp -f "$SRC/ninja-core-lsp.jar" "$LIB/ninja-core.jar" || die "could not copy core jar"
cp -f "$SRC/ninja-lsp.jar" "$LIB/ninja-lsp.jar" || die "could not copy lsp jar"

JAVA_BIN="$(command -v java 2>/dev/null || true)"
if [ -z "$JAVA_BIN" ]; then
  say "java not found, installing openjdk-17"
  DEBIAN_FRONTEND=noninteractive apt-get update >/dev/null 2>&1 || true
  DEBIAN_FRONTEND=noninteractive apt-get install -y openjdk-17-jre-headless >/dev/null 2>&1 || true
  JAVA_BIN="$(command -v java 2>/dev/null || true)"
fi
[ -n "$JAVA_BIN" ] || die "java 17 is required"
ok "java -> $JAVA_BIN"

download() {
  local path="$1" dest="$2" base
  for base in \
    "https://repo1.maven.org/maven2" \
    "https://repo.maven.apache.org/maven2" \
    "https://maven.aliyun.com/repository/central"; do
    if curl -fL --retry 2 --connect-timeout 15 -o "$dest" "$base/$path" 2>/dev/null && [ -s "$dest" ]; then
      return 0
    fi
    rm -f "$dest"
  done
  return 1
}

fetch() {
  local path="$1" name="$2"
  if [ -s "$LIB/$name" ]; then
    return 0
  fi
  say "downloading $name"
  download "$path" "$LIB/$name" || die "could not download $name"
  ok "$name"
}

fetch "org/eclipse/lsp4j/org.eclipse.lsp4j/0.24.0/org.eclipse.lsp4j-0.24.0.jar" "org.eclipse.lsp4j-0.24.0.jar"
fetch "org/eclipse/lsp4j/org.eclipse.lsp4j.jsonrpc/0.24.0/org.eclipse.lsp4j.jsonrpc-0.24.0.jar" "org.eclipse.lsp4j.jsonrpc-0.24.0.jar"
fetch "com/google/code/gson/gson/2.15.0/gson-2.15.0.jar" "gson-2.15.0.jar"

cat > "$BIN" <<'NINJA_LSP_WRAPPER'
#!/usr/bin/env bash
JAVA_BIN="$(command -v java 2>/dev/null || true)"
[ -n "$JAVA_BIN" ] || { echo "ninja-language-server: java not found" >&2; exit 127; }
exec "$JAVA_BIN" -cp "/opt/ninja-lsp/lib/*" io.ninjalang.lsp.NinjaLanguageServerLauncher "$@"
NINJA_LSP_WRAPPER
chmod 0755 "$BIN"

cat > "$RUN_BIN" <<'NINJA_RUN_WRAPPER'
#!/usr/bin/env bash
JAVA_BIN="$(command -v java 2>/dev/null || true)"
[ -n "$JAVA_BIN" ] || { echo "ninja: java not found" >&2; exit 127; }
exec "$JAVA_BIN" -cp "/opt/ninja-lsp/lib/ninja-core.jar" io.ninjalang.core.NinjaCompilerCli "$@"
NINJA_RUN_WRAPPER
chmod 0755 "$RUN_BIN"

printf '%s\n' "1.0.0" > "$DIR/VERSION"
printf ':: ninja-language-server -> %s\n' "$BIN"
printf ':: ninja (run/check) -> %s\n' "$RUN_BIN"
printf '  ok NinjaLang LSP 1.0.0 installed\n'
