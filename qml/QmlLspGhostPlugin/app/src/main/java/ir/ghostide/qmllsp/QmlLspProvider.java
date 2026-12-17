package ir.ghostide.qmllsp;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ir.hanzodev1375.ghostide.ide.api.LspServerConnection;
import ir.hanzodev1375.ghostide.ide.api.LspServerDefinition;
import ir.hanzodev1375.ghostide.ide.api.LspServerProvider;
import ir.hanzodev1375.ghostide.ide.api.LspServerRequest;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.plugin.api.PluginLogger;

/**
 * Routes QML files to qmlls running inside the host's proot rootfs.
 *
 * <p>The servers speak LSP over stdin/stdout with no arguments, so the process is started bare.
 * They resolve imports from the project directory they are started in, which is why the project
 * root is passed as the working directory. The preferred entry point is the {@code run.sh}
 * wrapper written by the setup action; the bare binaries stay as candidates for rootfs installs
 * made by an older version of the plugin.
 */
public final class QmlLspProvider implements LspServerProvider {

  private static final List<String> CANDIDATE_PATHS =
      Arrays.asList(
          "/opt/qml-lsp/run.sh",
          "/usr/local/bin/qmlls",
          "/usr/local/bin/qml-language-server",
          "/opt/qml-lsp/qmlls",
          "/usr/bin/qmlls");

  private static final String GRAMMAR_LINK =
      "https://raw.githubusercontent.com/seanwu1105/vscode-qt-for-python/master/syntaxes/qml.tmLanguage.json";

  private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("qml");

  private static final int INITIALIZATION_TIMEOUT_MILLIS = 60_000;

  private final ProotProcessLauncher launcher;
  private final QmlTextmateHost textmate;
  private final PluginLogger logger;

  public QmlLspProvider(
      ProotProcessLauncher launcher, QmlTextmateHost textmate, PluginLogger logger) {
    this.launcher = launcher;
    this.textmate = textmate;
    this.logger = logger;
  }

  @Override
  public String getId() {
    return "ir.ghostide.qmllsp";
  }

  @Override
  public String getDisplayName() {
    return "QML Language Server";
  }

  @Override
  public int getPriority() {
    return 320;
  }

  public boolean isInstalled() {
    return findExecutable() != null;
  }

  /** The binary that will be launched, or {@code null} when nothing is installed yet. */
  public String installedPath() {
    return findExecutable();
  }

  @Override
  public boolean supports(LspServerRequest request) {
    return request != null
        && SUPPORTED_EXTENSIONS.contains(request.extension().toLowerCase(Locale.ROOT));
  }

  @Override
  public LspServerDefinition createDefinition(LspServerRequest request) {
    logger.info("qml: lsp definition for " + request.file().getName());
    if (textmate != null) {
      textmate.registerScope(QmlTextmateHost.QML_SCOPE);
    }
    return LspServerDefinition.builder(
            getId(), SUPPORTED_EXTENSIONS, getDisplayName(), this::connect)
        .grammarScopeName(QmlTextmateHost.QML_SCOPE)
        .textMateGrammarLink(GRAMMAR_LINK)
        .enableInlayHints(true)
        .enableSignatureHelp(true)
        .initializationTimeoutMillis(INITIALIZATION_TIMEOUT_MILLIS)
        .build();
  }

  private LspServerConnection connect(LspServerRequest request) {
    String projectRoot = request.projectRoot().getAbsolutePath();
    String executable = findExecutable();
    if (executable != null) {
      logger.info("qml: launching \"" + executable + "\" cwd=" + projectRoot);
      return launcher.launch(projectRoot, executable, Collections.emptyList());
    }
    logger.error(
        "qml: no language server binary (checked " + String.join(", ", CANDIDATE_PATHS) + ")",
        null);
    throw new IllegalStateException(
        "QML language server is not installed, run the plugin setup action first");
  }

  private String findExecutable() {
    for (String path : CANDIDATE_PATHS) {
      if (launcher.isInstalled(path)) {
        return path;
      }
    }
    return null;
  }
}
