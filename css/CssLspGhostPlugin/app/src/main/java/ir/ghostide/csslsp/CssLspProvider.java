package ir.ghostide.csslsp;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import ir.hanzodev1375.ghostide.ide.api.LspServerConnection;
import ir.hanzodev1375.ghostide.ide.api.LspServerDefinition;
import ir.hanzodev1375.ghostide.ide.api.LspServerProvider;
import ir.hanzodev1375.ghostide.ide.api.LspServerRequest;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.plugin.api.PluginLogger;

/** Routes CSS (.css) files to the variable-color proxy in front of vscode-css-language-server. */
public final class CssLspProvider implements LspServerProvider {

  private static final String WRAPPER = "/usr/local/bin/css-language-server";
  private static final String NODE = "/usr/bin/node";
  private static final String RAW_SERVER = "/opt/css-lsp/server.js";
  private static final String CONFIG = "/opt/css-lsp/config.json";

  private static final List<String> CANDIDATE_PATHS =
      Arrays.asList(
          "/usr/bin/vscode-css-language-server",
          "/usr/local/bin/vscode-css-language-server",
          "/usr/lib/node_modules/@t1ckbase/vscode-langservers-extracted/bin/css.js");

  private static final List<String> SERVER_ARGS = List.of("--stdio");

  private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("css");

  private final ProotProcessLauncher launcher;
  private final PluginLogger logger;

  public CssLspProvider(ProotProcessLauncher launcher, PluginLogger logger) {
    this.launcher = launcher;
    this.logger = logger;
  }

  @Override
  public String getId() {
    return "ir.ghostide.csslsp";
  }

  @Override
  public String getDisplayName() {
    return "CSS Language Server (variable colors)";
  }

  public boolean isInstalled() {
    if (probe(WRAPPER) || (probe(NODE) && probe(RAW_SERVER) && probe(CONFIG))) {
      return true;
    }
    for (String path : CANDIDATE_PATHS) {
      if (probe(path)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean supports(LspServerRequest request) {
    return SUPPORTED_EXTENSIONS.contains(request.extension().toLowerCase());
  }

  @Override
  public LspServerDefinition createDefinition(LspServerRequest request) {
    return LspServerDefinition.builder(
            getId(), SUPPORTED_EXTENSIONS, getDisplayName(), this::connect)
        .build();
  }

  private LspServerConnection connect(LspServerRequest request) {
    String cwd = request.projectRoot().getAbsolutePath();
    if (launcher.isInstalled(WRAPPER)) {
      logger.info("csslsp: launching " + WRAPPER + " in " + cwd);
      return launcher.launch(cwd, WRAPPER, SERVER_ARGS);
    }
    if (launcher.isInstalled(NODE) && launcher.isInstalled(RAW_SERVER) && launcher.isInstalled(CONFIG)) {
      logger.info("csslsp: launching node " + RAW_SERVER + " in " + cwd);
      return launcher.launch(cwd, NODE, List.of(RAW_SERVER, "--stdio"));
    }
    String stock = findExecutable();
    logger.warn("csslsp: proxy not installed, falling back to " + stock);
    return launcher.launch(cwd, stock, SERVER_ARGS);
  }

  private String findExecutable() {
    for (String path : CANDIDATE_PATHS) {
      if (launcher.isInstalled(path)) {
        return path;
      }
    }
    return CANDIDATE_PATHS.get(0);
  }

  private boolean probe(String path) {
    try {
      return launcher.isInstalled(path);
    } catch (RuntimeException e) {
      return false;
    }
  }
}
