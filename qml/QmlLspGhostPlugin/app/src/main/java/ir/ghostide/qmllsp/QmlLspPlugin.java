package ir.ghostide.qmllsp;

import android.content.Context;

import java.util.List;
import java.util.Locale;

import ir.ghost.codeeditor.apply.widget.CodeEditor;

import ir.hanzodev1375.ghostide.ide.api.EditorExtensionPoints;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.FileEvent;
import ir.hanzodev1375.ghostide.ide.ui.api.FileEventListener;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeEvents;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.plugin.api.Disposable;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginSetupAction;

/**
 * Installs and runs a QML language server inside the proot rootfs, and highlights QML with the
 * TextMate grammar bundled in the plugin.
 */
public final class QmlLspPlugin implements GhostPlugin {

  private static final String INSTALL_DIR = "/opt/qml-lsp";
  private static final String QML_EXTENSION = ".qml";

  /**
   * Kept as a constant instead of an asset: {@link #getSetupActions()} may be called before
   * {@code activate}, so there is no {@link PluginContext} to read the APK from yet, and an
   * asset-backed command would silently hand the user an empty setup list.
   *
   * <p>The official standalone qmlls (about 8 MB) is tried first on every rootfs. Debian lacks the
   * libmysqlclient it links and may carry an older libpq, so a small stand-in library is added when
   * the plain start fails; the smoke test decides, and the self-contained Go server is installed as
   * the fallback. Downloads are kept in a persistent cache and resumed, so a dropped connection does
   * not throw the download away. The IDE launches {@code /opt/qml-lsp/run.sh}, which starts whichever
   * server was installed and keeps its stderr in {@code /opt/qml-lsp/server.log}.
   */
  private static final String INSTALL_SCRIPT =
      """
      #!/bin/sh
      # QML language server installer for the proot rootfs (Debian/Ubuntu, arm64/amd64/32-bit).
      # Safe to run again: a download that was cut off resumes from /opt/qml-lsp/cache.
      set -e
      export DEBIAN_FRONTEND=noninteractive

      BASE=/opt/qml-lsp
      BINDIR=/usr/local/bin
      CACHE="$BASE/cache"
      LIBDIR="$BASE/lib"
      mkdir -p "$BASE" "$BINDIR" "$CACHE" "$LIBDIR"

      case "$(uname -m)" in
        aarch64|arm64) ARCH=arm64 ;;
        x86_64|amd64)  ARCH=amd64 ;;
        *)             ARCH=32 ;;
      esac

      say() { echo ">> $*"; }

      have_lib() {
        find /usr/lib /lib /usr/local/lib -name "$1*" 2>/dev/null | grep -q .
      }

      run_ok() {
        if command -v timeout >/dev/null 2>&1; then
          timeout 30 "$1" --version >/dev/null 2>&1
        else
          "$1" --version >/dev/null 2>&1
        fi
      }

      zip_ok() {
        [ -s "$1" ] || return 1
        if command -v unzip >/dev/null 2>&1; then
          unzip -tq "$1" >/dev/null 2>&1
        else
          python3 -c 'import sys, zipfile; sys.exit(1 if zipfile.ZipFile(sys.argv[1]).testzip() else 0)' "$1" >/dev/null 2>&1
        fi
      }

      unpack() {
        if command -v unzip >/dev/null 2>&1; then
          unzip -o -q "$1" -d "$2"
        else
          python3 -c 'import sys, zipfile; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])' "$1" "$2"
        fi
      }

      ensure_tools() {
        command -v apt-get >/dev/null 2>&1 || return 0
        NEED=""
        command -v curl >/dev/null 2>&1 || NEED="$NEED curl"
        [ -e /etc/ssl/certs/ca-certificates.crt ] || NEED="$NEED ca-certificates"
        if ! command -v unzip >/dev/null 2>&1 && ! command -v python3 >/dev/null 2>&1; then
          NEED="$NEED unzip"
        fi
        [ -n "$NEED" ] || return 0
        say "installing:$NEED"
        apt-get update -qq >/dev/null 2>&1 || true
        apt-get install -y --no-install-recommends $NEED >/dev/null 2>&1 || true
      }

      # Downloads $1 to $2. The partial file lives in the persistent cache, so a dropped connection
      # (or the app being closed) only costs the part that was not received yet; the next attempt, or
      # the next run of this script, continues from where it stopped.
      fetch() {
        if zip_ok "$2"; then
          say "already downloaded: $(basename "$2")"
          return 0
        fi
        n=0
        while [ "$n" -lt 30 ]; do
          n=$((n + 1))
          if zip_ok "$2.part"; then
            mv -f "$2.part" "$2"
            return 0
          fi
          HAVE=$(wc -c 2>/dev/null < "$2.part" || echo 0)
          say "download attempt $n, $HAVE bytes so far"
          rc=0
          curl -fL -sS --connect-timeout 20 --speed-time 25 --speed-limit 2048 --max-time 900 \\
            -C - -o "$2.part" "$1" || rc=$?
          if [ "$rc" -eq 0 ] && zip_ok "$2.part"; then
            mv -f "$2.part" "$2"
            return 0
          fi
          # 22/33: the server refused the resume offset or the partial file is bad, start over.
          if [ "$rc" -eq 22 ] || [ "$rc" -eq 33 ] || [ "$rc" -eq 0 ]; then
            rm -f "$2.part"
          fi
          if [ "$n" -lt 5 ]; then sleep $((n * 2)); else sleep 10; fi
        done
        return 1
      }

      install_deps() {
        command -v apt-get >/dev/null 2>&1 || return 0
        MISSING=""
        have_lib libbrotlidec.so.1 || MISSING="$MISSING libbrotli1"
        have_lib libzstd.so.1 || MISSING="$MISSING libzstd1"
        have_lib libglib-2.0.so.0 || MISSING="$MISSING libglib2.0-0"
        have_lib libpq.so.5 || MISSING="$MISSING libpq5"
        [ -n "$MISSING" ] || return 0
        say "installing runtime libraries:$MISSING"
        apt-get update -qq >/dev/null 2>&1 || say "apt-get update failed, continuing"
        for p in $MISSING; do
          apt-get install -y --no-install-recommends "$p" >/dev/null 2>&1 || say "warning: could not install $p"
        done
      }

      # qmlls links the Qt SQL drivers. Debian has no libmysqlclient.so.21 and its libpq may be older
      # than the one qmlls was built against, and qmlls never touches SQL, so a tiny stand-in library
      # with the same versioned symbols is enough to let it load.
      install_stub() {
        base64 -d <<'STUB_EOF' | gzip -dc > "$LIBDIR/libmysqlclient.so.21"
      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
      STUB_EOF
        chmod 755 "$LIBDIR/libmysqlclient.so.21"
      }

      # Decides whether a qmlls binary can start here, with or without the stand-in library.
      qmlls_works() {
        if run_ok "$1"; then
          rm -f "$BASE/use-stub"
          return 0
        fi
        install_stub
        if LD_LIBRARY_PATH="$LIBDIR" run_ok "$1"; then
          : > "$BASE/use-stub"
          return 0
        fi
        return 1
      }

      go_works() {
        REQ='{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"processId":null,"rootUri":"file:///tmp","capabilities":{}}}'
        TO=""
        command -v timeout >/dev/null 2>&1 && TO="timeout 30"
        REPLY=$({ printf 'Content-Length: %s\\r\\n\\r\\n%s' "${#REQ}" "$REQ"; sleep 10; } | $TO "$1" 2>/dev/null | head -c 4000) || true
        case "$REPLY" in
          *capabilities*) return 0 ;;
        esac
        return 1
      }

      # The IDE starts this wrapper instead of the server itself: it picks the server that works,
      # makes sure the libraries are found and keeps the server's stderr in server.log.
      write_wrapper() {
        cat > "$BASE/run.sh" <<'RUN_EOF'
      #!/bin/sh
      BASE=/opt/qml-lsp
      LOG="$BASE/server.log"
      if [ -f "$LOG" ] && [ "$(wc -c < "$LOG" 2>/dev/null || echo 0)" -gt 1048576 ]; then
        mv -f "$LOG" "$LOG.old" 2>/dev/null
      fi
      : >> "$LOG" 2>/dev/null || LOG=/dev/null
      export HOME="${HOME:-/root}"
      export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/tmp/runtime-$(id -u)}"
      mkdir -p "$XDG_RUNTIME_DIR" 2>/dev/null
      chmod 700 "$XDG_RUNTIME_DIR" 2>/dev/null
      echo "--- $(date) cwd=$(pwd)" >> "$LOG"
      if [ -x /usr/local/bin/qmlls ]; then
        if [ -f "$BASE/use-stub" ]; then
          export LD_LIBRARY_PATH="$BASE/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
        fi
        export QMLLS_NO_CMAKE_CALLS=1
        echo "server: qmlls" >> "$LOG"
        exec /usr/local/bin/qmlls "$@" 2>> "$LOG"
      fi
      if [ -x /usr/local/bin/qml-language-server ]; then
        export GOGC=50
        echo "server: qml-language-server" >> "$LOG"
        exec /usr/local/bin/qml-language-server "$@" 2>> "$LOG"
      fi
      echo "no QML language server installed, run the plugin setup action" >&2
      exit 127
      RUN_EOF
        chmod 755 "$BASE/run.sh"
      }

      finish() {
        write_wrapper
        rm -f "$CACHE"/*.zip "$CACHE"/*.part
        echo "OK: $1"
        echo "log file: $BASE/server.log"
        echo "Lsp Done"
        exit 0
      }

      # --- already installed and working? -------------------------------------------------------
      if [ -x "$BINDIR/qmlls" ]; then
        if qmlls_works "$BINDIR/qmlls"; then
          finish "qmlls already installed at $BINDIR/qmlls"
        fi
        rm -f "$BINDIR/qmlls"
      fi
      if [ -x "$BINDIR/qml-language-server" ] && go_works "$BINDIR/qml-language-server"; then
        finish "qml-language-server already installed at $BINDIR/qml-language-server"
      fi

      # --- 32-bit userland: the distro package is the only option -----------------------------
      if [ "$ARCH" = 32 ]; then
        apt-get update -qq || true
        apt-get install -y --no-install-recommends qt6-declarative-dev-tools
        QMLS=$(ls /usr/lib/*/qt6/bin/qmlls /usr/lib/qt6/bin/qmlls 2>/dev/null | head -n1)
        [ -n "$QMLS" ] || { echo "no 32-bit qmlls package for $(uname -m)"; exit 1; }
        ln -sf "$QMLS" "$BINDIR/qmlls"
        "$BINDIR/qmlls" --version
        finish "qmlls installed at $BINDIR/qmlls"
      fi

      ensure_tools
      install_deps
      TMP=$(mktemp -d /tmp/qml-lsp-XXXXXX)
      trap 'rm -rf "$TMP"' EXIT

      # --- official qmlls (about 8 MB) -----------------------------------------------------------
      QMLS_ZIP="$CACHE/qmlls-$ARCH.zip"
      QMLS_URL="https://github.com/TheQtCompanyRnD/qmlls-workflow/releases/download/0.9/qmllanguageserver-linux-${ARCH}-0.9.zip"
      say "downloading qmlls ($ARCH) ..."
      if fetch "$QMLS_URL" "$QMLS_ZIP" && unpack "$QMLS_ZIP" "$TMP/qmlls"; then
        QBIN=$(find "$TMP/qmlls" -type f -name qmlls | head -n1)
        if [ -n "$QBIN" ]; then
          chmod +x "$QBIN"
          if qmlls_works "$QBIN"; then
            mv -f "$QBIN" "$BINDIR/qmlls"
            chmod 755 "$BINDIR/qmlls"
            finish "qmlls installed at $BINDIR/qmlls"
          fi
        fi
        say "qmlls cannot start on this rootfs, trying the static QML server"
      else
        say "qmlls download did not complete, trying the static QML server"
      fi

      # --- fallback: self-contained Go server (about 18 MB) -------------------------------------
      GO_VER=1.7.0
      GO_ARCH=$([ "$ARCH" = arm64 ] && echo arm64 || echo amd64)
      GO_ZIP="$CACHE/qml-language-server-$GO_ARCH.zip"
      GO_URL="https://github.com/cushycush/qml-language-server/releases/download/v${GO_VER}/qml-language-server-v${GO_VER}-linux-${GO_ARCH}.zip"
      say "downloading qml-language-server ($GO_ARCH) ..."
      if ! fetch "$GO_URL" "$GO_ZIP"; then
        echo "FAILED: the connection kept dropping. Run the setup action again, the download continues from where it stopped (cache: $CACHE)."
        exit 1
      fi
      unpack "$GO_ZIP" "$TMP/gols"
      GO_BIN=$(find "$TMP/gols" -type f -name 'qml-language-server*' | head -n1)
      [ -n "$GO_BIN" ] || { rm -f "$GO_ZIP"; echo "FAILED: qml-language-server archive is empty, run the setup action again."; exit 1; }
      chmod +x "$GO_BIN"
      if ! go_works "$GO_BIN"; then
        echo "FAILED: qml-language-server did not answer initialize on this rootfs."
        exit 1
      fi
      mv -f "$GO_BIN" "$BINDIR/qml-language-server"
      chmod 755 "$BINDIR/qml-language-server"
      finish "qml-language-server installed at $BINDIR/qml-language-server"
      """;

  private PluginContext context;

  @Override
  public List<PluginSetupAction> getSetupActions() {
    return List.of(
        new PluginSetupAction(
            "install-qml-language-server",
            "Install QML language server",
            "mkdir -p "
                + INSTALL_DIR
                + "\n"
                + "cat > "
                + INSTALL_DIR
                + "/install.sh <<'INSTALL_EOF'\n"
                + INSTALL_SCRIPT
                + "INSTALL_EOF\n"
                + "chmod +x "
                + INSTALL_DIR
                + "/install.sh\n"
                + INSTALL_DIR
                + "/install.sh\n",
            "Installs the official standalone qmlls (linux arm64/x64) into the proot rootfs, and "
                + "falls back to the self-contained qml-language-server build when qmlls cannot "
                + "start there. An interrupted download resumes on the next run. 32-bit rootfs "
                + "gets the distro's native qmlls package. Gives .qml "
                + "files completion, diagnostics, go to definition, references, rename, hover, "
                + "folding, semantic tokens and formatting."));
  }

  @Override
  public void activate(PluginContext context) {
    this.context = context;
    Context androidContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    ProotProcessLauncher launcher =
        context.getServices().require(IdeHostServices.PROOT_PROCESS_LAUNCHER);

    QmlTextmateHost.create(androidContext, context.getLogger());
    QmlTextmateHost textmate = QmlTextmateHost.instance();
    textmate.loadAsync();

    QmlLspProvider provider = new QmlLspProvider(launcher, textmate, context.getLogger());
    Disposable registration =
        context
            .getExtensions()
            .register(
                EditorExtensionPoints.LSP_SERVER_PROVIDER,
                provider,
                context.getDescriptor().getId(),
                320);
    context.registerDisposable(registration);

    Disposable fileEvents =
        context
            .getExtensions()
            .register(
                IdeEvents.FILE_EVENT,
                (FileEventListener) this::onFileEvent,
                context.getDescriptor().getId(),
                100);
    context.registerDisposable(fileEvents);

    context
        .getLogger()
        .info(
            "QML language support registered ("
                + (provider.isInstalled()
                    ? "server: " + provider.installedPath()
                    : "server not installed yet; run the setup action from the Plugin Manager")
                + ")");
  }

  /**
   * Colours a .qml file as soon as it is opened, without waiting for the language server, which
   * takes a moment to start and is not even installed on a fresh setup.
   */
  private void onFileEvent(FileEvent event) {
    if (event == null || event.type() != FileEvent.Type.OPENED) {
      return;
    }
    String path = event.path();
    if (path == null || !path.toLowerCase(Locale.ROOT).endsWith(QML_EXTENSION)) {
      return;
    }
    EditorHost editorHost = context.getServices().require(IdeHostServices.EDITOR_HOST);
    Object rawEditor = editorHost.getEditor();
    if (!(rawEditor instanceof CodeEditor editor)) {
      return;
    }
    QmlTextmateHost host = QmlTextmateHost.instance();
    if (host != null) {
      host.setWhenReady(editor, QmlTextmateHost.QML_SCOPE);
    }
  }
}
