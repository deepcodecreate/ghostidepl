package ir.ghostide.ninjalsp;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

import ir.hanzodev1375.ghostide.ide.api.EditorExtensionPoints;
import ir.ghost.codeeditor.apply.widget.CodeEditor;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.FileEvent;
import ir.hanzodev1375.ghostide.ide.ui.api.FileEventListener;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeEvents;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginUiExtensionPoints;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.plugin.api.CoreExtensionPoints;
import ir.hanzodev1375.ghostide.plugin.api.Disposable;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginSetupAction;

public final class NinjaLspPlugin implements GhostPlugin {

  private static final String INSTALL_SCRIPT_ASSET = "install-ninja-lsp.sh";
  private static final String[] PAYLOAD = {
    INSTALL_SCRIPT_ASSET, "ninja-core-lsp.jar", "ninja-lsp.jar"
  };

  private static final String NINJA_EXTENSION = ".ninja";

  private PluginContext context;
  private NinjaTextmateHost textmate;

  @Override
  public List<PluginSetupAction> getSetupActions() {
    if (context == null) {
      return List.of();
    }
    File dir = stagePayload();
    if (dir == null) {
      return List.of();
    }
    String path = dir.getAbsolutePath();
    String command =
        "[ -f '" + path + "/" + INSTALL_SCRIPT_ASSET + "' ] || "
            + "{ echo 'error: " + path + " is not visible inside the rootfs' >&2; exit 1; }\n"
            + "bash '" + path + "/" + INSTALL_SCRIPT_ASSET + "' '" + path + "'\n";
    return List.of(
        new PluginSetupAction(
            "install-ninja-lsp",
            "Install Ninja LSP",
            command,
            "Copies the bundled NinjaLang jars into the rootfs, downloads LSP4J and Gson from "
                + "Maven Central, and creates /usr/local/bin/ninja-language-server. Java 17 is "
                + "detected, with an OpenJDK install as fallback."));
  }

  @Override
  public void activate(PluginContext context) {
    this.context = context;
    ProotProcessLauncher launcher =
        context.getServices().require(IdeHostServices.PROOT_PROCESS_LAUNCHER);
    NinjaLspProvider provider = new NinjaLspProvider(launcher);
    Disposable registration =
        context
            .getExtensions()
            .register(
                EditorExtensionPoints.LSP_SERVER_PROVIDER,
                provider,
                context.getDescriptor().getId(),
                NinjaLspProvider.PRIORITY);
    context.registerDisposable(registration);

    NinjaRunner runner = new NinjaRunner(context.getServices(), launcher);
    String pluginId = context.getDescriptor().getId();
    context.registerDisposable(
        context.getExtensions().register(CoreExtensionPoints.PLUGIN_COMMAND, runner, pluginId, 0));
    context.registerDisposable(
        context
            .getExtensions()
            .register(PluginUiExtensionPoints.EDITOR_ACTION_HANDLER, runner, pluginId, 0));

    context.registerDisposable(
        context
            .getExtensions()
            .register(
                PluginUiExtensionPoints.TOOLBAR_ICON,
                new NinjaRunIcon(
                    runner, context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT)),
                pluginId,
                0));

    textmate =
        new NinjaTextmateHost(
            context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT),
            context.getLogger());
    textmate.loadAsync();
    context.registerDisposable(
        context
            .getExtensions()
            .register(
                IdeEvents.FILE_EVENT,
                (FileEventListener) this::onFileEvent,
                context.getDescriptor().getId(),
                100));
    context
        .getLogger()
        .info(
            provider.isInstalled()
                ? "ninja-language-server found in rootfs"
                : "ninja-language-server not installed yet; run the setup action");
  }

  private void onFileEvent(FileEvent event) {
    if (event == null || event.type() != FileEvent.Type.OPENED || event.path() == null) {
      return;
    }
    if (!event.path().toLowerCase(Locale.ROOT).endsWith(NINJA_EXTENSION)) {
      return;
    }
    EditorHost editorHost = context.getServices().require(IdeHostServices.EDITOR_HOST);
    if (editorHost.getEditor() instanceof CodeEditor editor) {
      textmate.applyWhenReady(editor);
    }
  }

  private File stagePayload() {
    Context appContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    File base = appContext.getExternalFilesDir(null);
    if (base == null) {
      base = appContext.getFilesDir();
    }
    File dir = new File(base, "ninja-lsp");
    if (!dir.isDirectory() && !dir.mkdirs()) {
      context.getLogger().error("Failed to create " + dir, null);
      return null;
    }
    try {
      for (String name : PAYLOAD) {
        try (InputStream in = appContext.getAssets().open(name)) {
          Files.copy(in, new File(dir, name).toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
      }
      return dir;
    } catch (IOException | RuntimeException e) {
      context.getLogger().error("Failed to stage plugin payload", e);
      return null;
    }
  }
}
