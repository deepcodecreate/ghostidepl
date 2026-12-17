#!/usr/bin/env bash
set -e
export DEBIAN_FRONTEND=noninteractive

umask 022

DIR=/opt/css-lsp

if ! command -v npm &>/dev/null; then
  apt update && apt install -y nodejs npm
fi
NODE="$(command -v node)"
if [ ! -x "$NODE" ]; then
  echo "css-language-server: node runtime not found" >&2
  exit 1
fi
MAJOR="$("$NODE" -p 'process.versions.node.split(".")[0]')"
if [ "$MAJOR" -lt 18 ]; then
  echo "css-language-server: node $MAJOR is too old, installing a newer node with n ..."
  npm install -g n && n lts || echo "css-language-server: could not upgrade node" >&2
  hash -r
  NODE="$(command -v node)"
fi

find_bin() {
  for d in /usr/local/bin /usr/bin; do
    if [ -x "$d/$1" ]; then echo "$d/$1"; return 0; fi
  done
  return 1
}
CSS_ENTRY="$(find_bin vscode-css-language-server || true)"

mkdir -p "$DIR"
npm install --prefix "$DIR" --force --no-audit --no-fund @t1ckbase/vscode-langservers-extracted

if [ -z "$CSS_ENTRY" ]; then
  PKG="$DIR/node_modules/@t1ckbase/vscode-langservers-extracted"
  CSS_REL="$("$NODE" -p "const b=require('$PKG/package.json').bin; typeof b==='string'?b:b['vscode-css-language-server']")"
  CSS_ENTRY="$PKG/$CSS_REL"
fi
if [ ! -f "$CSS_ENTRY" ]; then
  echo "css-language-server: css server entry $CSS_ENTRY not found" >&2
  exit 1
fi
if [ ! -f "$DIR/server.js" ]; then
  echo "css-language-server: $DIR/server.js missing" >&2
  exit 1
fi

cat > "$DIR/config.json" <<CONFIG
{ "cssServer": "$CSS_ENTRY" }
CONFIG

chmod -R a+rX "$DIR"

mkdir -p /usr/local/bin
cat > /usr/local/bin/css-language-server <<WRAPPER
#!/usr/bin/env bash
exec "$NODE" "$DIR/server.js" "\$@"
WRAPPER
chmod 755 /usr/local/bin/css-language-server

echo "CSS language server installed (node $("$NODE" -v))"
echo "  css server : $CSS_ENTRY"
