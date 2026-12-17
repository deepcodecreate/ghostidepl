package ir.hanzodev1375.react;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import ir.hanzodev1375.ghostide.ide.api.LspServerConnection;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.ide.ui.api.SyncHost;
import ir.hanzodev1375.ghostide.ide.ui.api.SyncSession;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginLogger;

/**
 * Installs (or refreshes) a project's npm dependencies behind the IDE sync bar instead of the
 * terminal. Used by {@link ReactPlugin} when the dependency list in {@code package.json} changes.
 */
final class ReactSync {

  private static final String[] DEPENDENCY_SECTIONS = {
    "dependencies", "devDependencies", "peerDependencies", "optionalDependencies"
  };

  private static final String EXIT_MARKER = "__react_sync_exit__:";

  private final PluginContext context;
  private final PluginLogger logger;
  private final Context androidContext;

  ReactSync(PluginContext context) {
    this.context = context;
    this.logger = context.getLogger();
    this.androidContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
  }

  /** Whether the host exposes the sync bar and the proot launcher this class needs. */
  boolean isAvailable() {
    return context.getServices().get(IdeHostServices.SYNC_HOST) != null
        && context.getServices().get(IdeHostServices.PROOT_PROCESS_LAUNCHER) != null;
  }

  /** Asks on the sync bar whether the install should run, and starts it on confirmation. */
  void sync(File project) {
    if (project == null) {
      return;
    }
    SyncHost sync = context.getServices().get(IdeHostServices.SYNC_HOST);
    ProotProcessLauncher launcher =
        context.getServices().get(IdeHostServices.PROOT_PROCESS_LAUNCHER);
    if (sync == null || launcher == null) {
      return;
    }

    final SyncSession session = sync.begin(androidContext.getString(R.string.react_sync_title));
    session.prompt(
        androidContext.getString(R.string.react_sync_confirm_message),
        androidContext.getString(R.string.react_sync_confirm_yes),
        androidContext.getString(R.string.react_sync_confirm_no),
        new SyncSession.ActionListener() {
          @Override
          public void onConfirm() {
            session.setProgress(-1);
            session.setMessage(androidContext.getString(R.string.react_sync_message));
            Thread worker = new Thread(() -> install(launcher, project, session), "react-sync");
            worker.setDaemon(true);
            worker.start();
          }

          @Override
          public void onCancel() {
            session.cancel();
          }
        });
  }

  private void install(ProotProcessLauncher launcher, File project, SyncSession session) {
    LspServerConnection connection = null;
    Handler main = new Handler(Looper.getMainLooper());
    Integer exitCode = null;
    String lastLine = null;
    try {
      // stderr is merged into stdout so package-manager errors reach the sync bar instead of
      // disappearing into logcat, and the trailing marker carries the real shell exit status —
      // LspServerConnection exposes neither, so a bare end-of-stream must not be read as success.
      String command =
          "{ " + ReactRunner.syncInstallCommand(project) + " ; } 2>&1; echo \"" + EXIT_MARKER + "$?\"";
      connection =
          launcher.launch(project.getAbsolutePath(), "/bin/sh", List.of("-lc", command));
      connection.start();
      try (InputStream in = connection.getInputStream();
          BufferedReader reader =
              new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
        String line;
        while ((line = reader.readLine()) != null) {
          String trimmed = line.trim();
          if (trimmed.isEmpty()) {
            continue;
          }
          if (trimmed.startsWith(EXIT_MARKER)) {
            exitCode = parseExit(trimmed.substring(EXIT_MARKER.length()));
            continue;
          }
          lastLine = trimmed;
          String message = trimmed;
          main.post(() -> session.setMessage(message));
        }
      }
    } catch (Exception e) {
      logger.error("react: dependency sync failed", e);
      String message =
          e.getMessage() == null
              ? androidContext.getString(R.string.react_sync_failed)
              : e.getMessage();
      main.post(() -> session.fail(message));
      closeQuietly(connection);
      return;
    }
    closeQuietly(connection);

    if (exitCode != null && exitCode == 0) {
      main.post(
          () -> {
            session.setProgress(100);
            session.succeed();
          });
    } else {
      String reason =
          lastLine != null ? lastLine : androidContext.getString(R.string.react_sync_failed);
      main.post(() -> session.fail(reason));
    }
  }

  private static Integer parseExit(String text) {
    try {
      return Integer.parseInt(text.trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static void closeQuietly(LspServerConnection connection) {
    if (connection != null) {
      connection.close();
    }
  }

  /**
   * A stable signature of the dependency list in a {@code package.json} text: every
   * {@code section|name|version} entry, sorted. Returns {@code null} when the text is not valid
   * JSON, so a caller can ignore transient edits mid-typing.
   */
  static String dependencySignature(String jsonText) {
    if (jsonText == null || jsonText.isBlank()) {
      return null;
    }
    JSONObject json;
    try {
      json = new JSONObject(jsonText);
    } catch (JSONException e) {
      return null;
    }
    List<String> entries = new ArrayList<>();
    for (String section : DEPENDENCY_SECTIONS) {
      JSONObject deps = json.optJSONObject(section);
      if (deps == null) {
        continue;
      }
      for (Iterator<String> it = deps.keys(); it.hasNext(); ) {
        String name = it.next();
        entries.add(section + "|" + name + "|" + deps.optString(name, ""));
      }
    }
    Collections.sort(entries);
    return String.join("\n", entries);
  }
}
