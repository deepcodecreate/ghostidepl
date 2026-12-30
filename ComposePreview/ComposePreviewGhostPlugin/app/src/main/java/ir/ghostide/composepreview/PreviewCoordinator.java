package ir.ghostide.composepreview;

import android.os.Handler;
import android.os.Looper;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PanelHostService;
import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

final class PreviewCoordinator {
  private final PluginContext pluginContext;
  private final PreviewPanel panel;
  private final PreviewEngine engine;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final AtomicInteger generation = new AtomicInteger();

  PreviewCoordinator(PluginContext pluginContext, PreviewPanel panel, PreviewEngine engine) {
    this.pluginContext = pluginContext;
    this.panel = panel;
    this.engine = engine;
  }

  private EditorHost editorHost() {
    try {
      return pluginContext.getServices().get(IdeHostServices.EDITOR_HOST);
    } catch (Throwable ignored) {
      return null;
    }
  }

  private PanelHostService panelHost() {
    try {
      return pluginContext.getServices().get(IdeHostServices.PANEL_HOST);
    } catch (Throwable ignored) {
      return null;
    }
  }

  private UiFeedbackHost feedback() {
    try {
      return pluginContext.getServices().get(IdeHostServices.UI_FEEDBACK);
    } catch (Throwable ignored) {
      return null;
    }
  }

  boolean openIfPreview(String path) {
    if (path == null || !path.toLowerCase().endsWith(".kt")) return false;
    String source = readSource(path, editorHost());
    if (!PreviewParser.hasPreview(source)) return false;
    openSource(path, source);
    return true;
  }

  void openCurrent() {
    EditorHost host = editorHost();
    if (host == null) {
      toast("Editor is not available.");
      return;
    }
    File open = host.getOpenFile();
    String path = open == null ? null : open.getAbsolutePath();
    if (path == null) {
      toast("Open a Kotlin file first.");
      return;
    }
    String source = host.getEditorText();
    if (source == null || source.isEmpty()) {
      source = readSource(path, host);
    }
    if (!PreviewParser.hasPreview(source)) {
      toast("No @Preview composable found in this file.");
      return;
    }
    openSource(path, source);
  }

  private void openSource(String path, String source) {
    int gen = generation.incrementAndGet();
    panel.showLoading(new File(path).getName(), source);
    PanelHostService host = panelHost();
    if (host != null) {
      mainHandler.post(() -> host.showPanel(panel));
    }
    engine.compile(
        source,
        outcome -> {
          mainHandler.post(
              () -> {
                if (gen != generation.get()) return;
                panel.showOutcome(source, outcome);
              });
        });
  }

  private void toast(String message) {
    UiFeedbackHost host = feedback();
    if (host != null) host.toast(message);
  }

  static String readSource(String path, EditorHost host) {
    if (host != null) {
      try {
        File open = host.getOpenFile();
        if (open != null && open.getAbsolutePath().equals(path)) {
          String text = host.getEditorText();
          if (text != null && !text.isEmpty()) return text;
        }
      } catch (Throwable ignored) {
      }
    }
    return readFile(new File(path));
  }

  private static String readFile(File file) {
    try (InputStream in = new FileInputStream(file)) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
      return out.toString(StandardCharsets.UTF_8.name());
    } catch (Throwable t) {
      return "";
    }
  }
}
