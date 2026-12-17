package ir.hanzodev1375.react;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import ir.ghost.codeeditor.apply.event.TextChangeEvent;
import ir.ghost.codeeditor.apply.event.SubscriptionReceipt;
import ir.ghost.codeeditor.apply.widget.CodeEditor;
import ir.hanzodev1375.ghostide.ide.api.EditorExtensionPoints;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.FileEvent;
import ir.hanzodev1375.ghostide.ide.ui.api.FileEventListener;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeEvents;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginIconState;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginIcons;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.plugin.api.CoreExtensionPoints;
import ir.hanzodev1375.ghostide.plugin.api.Disposable;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginSetupAction;

/**
 * React JS/TS support: a TypeScript-backed language server with JSX awareness, bundled React
 * TextMate grammars and a runner that starts a React project (or a single component) in the IDE
 * terminal.
 */
public final class ReactPlugin implements GhostPlugin {

  private static final String INSTALL_SCRIPT_ASSET = "install-react-lsp.sh";
  private static final String INSTALL_DIR = "/opt/react-lsp";

  private static final long PACKAGE_CHECK_DELAY_MS = 700L;
  private static final long BIND_CHECK_MS = 1500L;

  private PluginContext context;
  private ReactRunner runner;
  private ReactSync sync;
  private Handler debounceHandler;

  private CodeEditor watchedEditor;
  private SubscriptionReceipt<TextChangeEvent> contentReceipt;
  private String watchedPackagePath;
  private String lastDependencySignature;
  private boolean bindCheckScheduled;

  private final Runnable packageCheckRunnable = this::runPackageJsonCheck;
  private final Runnable bindCheckRunnable =
      () -> {
        bindCheckScheduled = false;
        bindPackageWatcher();
        scheduleBindCheck();
      };

  @Override
  public List<PluginSetupAction> getSetupActions() {
    if (context == null) {
      return List.of();
    }
    String body = readAsset(context, INSTALL_SCRIPT_ASSET);
    if (body.isBlank()) {
      return List.of();
    }
    String command =
        "mkdir -p "
            + INSTALL_DIR
            + "\ncat > "
            + INSTALL_DIR
            + "/install.sh <<'INSTALL_EOF'\n"
            + body
            + "\nINSTALL_EOF\nchmod +x "
            + INSTALL_DIR
            + "/install.sh\n"
            + INSTALL_DIR
            + "/install.sh\n";
    Context androidContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    return List.of(
        new PluginSetupAction(
            "install-react-language-server",
            androidContext.getString(R.string.react_setup_title),
            command,
            androidContext.getString(R.string.react_setup_description)));
  }

  @Override
  public void activate(PluginContext context) {
    this.context = context;
    Context androidContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    ProotProcessLauncher launcher =
        context.getServices().require(IdeHostServices.PROOT_PROCESS_LAUNCHER);
    String owner = context.getDescriptor().getId();

    ReactTextmateHost.create(androidContext, context.getLogger());
    ReactTextmateHost host = ReactTextmateHost.instance();
    host.loadAsync();

    Disposable lsp =
        context
            .getExtensions()
            .register(
                EditorExtensionPoints.LSP_SERVER_PROVIDER,
                new ReactLspProvider(launcher, context.getLogger()),
                owner,
                ReactLspProvider.PRIORITY);
    context.registerDisposable(lsp);

    Disposable events =
        context
            .getExtensions()
            .register(IdeEvents.FILE_EVENT, (FileEventListener) this::onFileEvent, owner, 100);
    context.registerDisposable(events);

    runner = new ReactRunner(context);
    sync = new ReactSync(context);
    debounceHandler = new Handler(Looper.getMainLooper());
    debounceHandler.post(this::bindPackageWatcher);
    scheduleBindCheck();
    Disposable command =
        context
            .getExtensions()
            .register(
                CoreExtensionPoints.PLUGIN_COMMAND, new ReactRunCommand(runner, androidContext), owner, 0);
    context.registerDisposable(command);

    PluginIcons.setPluginShowState(
        context,
        PluginIconState.Editor,
        androidContext.getString(R.string.react_icon_label),
        v -> {
          if (runner != null) {
            runner.run();
          }
        },
        loadAssetIcon(androidContext, "react.png"));

    context.getLogger().info("React support activated");
  }

  @Override
  public void deactivate() {
    if (debounceHandler != null && bindCheckScheduled) {
      debounceHandler.removeCallbacks(bindCheckRunnable);
      bindCheckScheduled = false;
    }
    unwatchPackageJson();
    runner = null;
    sync = null;
    debounceHandler = null;
  }

  private void onFileEvent(FileEvent event) {
    if (event == null || event.path() == null) {
      return;
    }
    String path = event.path();
    FileEvent.Type type = event.type();
    Handler handler = debounceHandler;
    if (type == FileEvent.Type.CLOSED) {
      if (path.equals(watchedPackagePath) && handler != null) {
        handler.post(this::unwatchPackageJson);
      }
      return;
    }
    if ("package.json".equals(new File(path).getName()) && handler != null) {
      handler.post(this::bindPackageWatcher);
    }
    if (type != FileEvent.Type.OPENED) {
      return;
    }
    File file = new File(path);
    String extension = ReactProject.extension(file.getName());
    String scope = ReactTextmateHost.scopeForExtension(extension);
    if (scope == null) {
      return;
    }
    // Plain .ts/.js only get React highlighting inside a React project, so the built-in
    // TypeScript grammar keeps working everywhere else.
    if (!"tsx".equals(extension) && !"jsx".equals(extension)) {
      if (ReactProject.findRoot(file, null) == null) {
        return;
      }
    }
    EditorHost editorHost = context.getServices().require(IdeHostServices.EDITOR_HOST);
    Object rawEditor = editorHost.getEditor();
    if (!(rawEditor instanceof CodeEditor)) {
      return;
    }
    ReactTextmateHost host = ReactTextmateHost.instance();
    if (host != null) {
      host.setWhenReady((CodeEditor) rawEditor, scope);
    }
  }

  /**
   * Watches the open {@code package.json} through the Sora editor: whenever its text settles on a
   * different dependency list (a library added or removed), the project is synced behind the IDE
   * sync bar.
   *
   * <p>File events can arrive on a background thread and before the new tab's editor becomes the
   * active one, so the binding is only ever resolved from the current {@link EditorHost} on the
   * main thread — either from {@code onFileEvent} or from the {@link #bindCheckRunnable} heartbeat
   * that rebinds whenever a different editor takes focus.
   */
  private void bindPackageWatcher() {
    EditorHost editorHost = context.getServices().get(IdeHostServices.EDITOR_HOST);
    if (editorHost == null) {
      return;
    }
    File open = editorHost.getOpenFile();
    if (open == null || !"package.json".equals(open.getName())) {
      return;
    }
    Object rawEditor = editorHost.getEditor();
    if (!(rawEditor instanceof CodeEditor)) {
      return;
    }
    CodeEditor editor = (CodeEditor) rawEditor;
    String path = open.getAbsolutePath();
    if (editor == watchedEditor && path.equals(watchedPackagePath)) {
      return;
    }
    unwatchPackageJson();
    watchedEditor = editor;
    watchedPackagePath = path;
    lastDependencySignature = ReactSync.dependencySignature(editor.getText().toString());
    contentReceipt =
        editor.subscribeEvent(
            TextChangeEvent.class,
            event -> {
              if (editor.getCodeView().getBuffer().isLastEditReplacedAll()) {
                return;
              }
              schedulePackageJsonCheck();
            });
  }

  private void scheduleBindCheck() {
    if (bindCheckScheduled || debounceHandler == null) {
      return;
    }
    bindCheckScheduled = true;
    debounceHandler.postDelayed(bindCheckRunnable, BIND_CHECK_MS);
  }

  private void schedulePackageJsonCheck() {
    if (debounceHandler == null) {
      return;
    }
    debounceHandler.removeCallbacks(packageCheckRunnable);
    debounceHandler.postDelayed(packageCheckRunnable, PACKAGE_CHECK_DELAY_MS);
  }

  private void runPackageJsonCheck() {
    CodeEditor editor = watchedEditor;
    if (editor == null) {
      return;
    }
    String signature = ReactSync.dependencySignature(editor.getText().toString());
    if (signature == null || signature.equals(lastDependencySignature)) {
      return;
    }
    lastDependencySignature = signature;
    File dir = watchedPackagePath != null ? new File(watchedPackagePath).getParentFile() : null;
    if (dir == null || sync == null) {
      return;
    }
    if (!sync.isAvailable()) {
      context.getLogger().warn("react: package.json changed but the sync bar is unavailable");
      return;
    }
    context.getLogger().info("react: package.json dependencies changed, syncing " + dir);
    sync.sync(dir);
  }

  private void unwatchPackageJson() {
    if (contentReceipt != null) {
      contentReceipt.unsubscribe();
      contentReceipt = null;
    }
    if (debounceHandler != null) {
      debounceHandler.removeCallbacks(packageCheckRunnable);
    }
    watchedEditor = null;
    watchedPackagePath = null;
    lastDependencySignature = null;
  }

  private static Drawable loadAssetIcon(Context context, String assetName) {
    try (InputStream in = context.getAssets().open(assetName)) {
      return new BitmapDrawable(context.getResources(), BitmapFactory.decodeStream(in));
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  private static String readAsset(PluginContext context, String name) {
    Context appContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    try (InputStream in = appContext.getAssets().open(name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException | RuntimeException e) {
      context.getLogger().error("Failed to read asset: " + name, e);
      return "";
    }
  }
}
