package ir.ghostide.ninjalsp;

import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.util.List;

import ir.hanzodev1375.ghostide.ide.ui.api.CodeRunnerHost;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorActionHandler;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.PluginCommand;
import ir.hanzodev1375.ghostide.plugin.api.ServiceRegistry;

/**
 * Runs the open .ninja file in the IDE terminal: through the host runner when a custom runner for
 * .ninja is configured, otherwise with the bundled ninja CLI. Reachable from the command palette
 * and the LSP "Run" code action.
 */
final class NinjaRunner implements PluginCommand, EditorActionHandler {

  static final String LSP_COMMAND_ID = "ninja.run";

  private static final String GUEST_EXECUTABLE = "/usr/local/bin/ninja";
  private static final String EXTENSION = ".ninja";

  private final Handler main = new Handler(Looper.getMainLooper());
  private final ServiceRegistry services;
  private final ProotProcessLauncher launcher;

  NinjaRunner(ServiceRegistry services, ProotProcessLauncher launcher) {
    this.services = services;
    this.launcher = launcher;
  }

  @Override
  public String getId() {
    return "ir.ghostide.ninjalsp.run";
  }

  @Override
  public String getTitle() {
    return "Run Ninja file";
  }

  @Override
  public String getDescription() {
    return "Runs the open .ninja file in the terminal with the NinjaLang interpreter.";
  }

  @Override
  public void execute() {
    main.post(this::run);
  }

  @Override
  public String getCommandId() {
    return LSP_COMMAND_ID;
  }

  @Override
  public boolean execute(Object editor, String commandId, List<Object> arguments) {
    main.post(this::run);
    return true;
  }

  void run() {
    UiFeedbackHost feedback = services.require(IdeHostServices.UI_FEEDBACK);
    File file = services.require(IdeHostServices.EDITOR_HOST).getOpenFile();
    if (file == null || !file.getName().endsWith(EXTENSION)) {
      feedback.toast("Open a .ninja file first");
      return;
    }
    if (!launcher.isInstalled(GUEST_EXECUTABLE)) {
      feedback.toast("Run the Ninja LSP setup first");
      return;
    }
    CodeRunnerHost runner = services.require(IdeHostServices.CODE_RUNNER_HOST);
    String path = file.getAbsolutePath();
    if (runner.isSupported(path)) {
      runner.runFile(path, true);
    } else {
      runner.runShell(GUEST_EXECUTABLE + " run " + quote(path), true);
    }
  }

  private static String quote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }
}
