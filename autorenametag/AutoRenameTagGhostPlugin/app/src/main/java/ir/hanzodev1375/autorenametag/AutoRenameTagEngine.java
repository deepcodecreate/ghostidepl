package ir.hanzodev1375.autorenametag;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import ir.hanzodev1375.ghostide.codeeditors.IdeEditor;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginLogger;
import ir.ghost.codeeditor.apply.event.TextChangeEvent;
import ir.ghost.codeeditor.apply.event.SubscriptionReceipt;
import ir.ghost.codeeditor.apply.text.TextBuffer;

final class AutoRenameTagEngine {

  private static final long RECONNECT_INTERVAL_MS = 400L;

  private final Handler main = new Handler(Looper.getMainLooper());
  private final Runnable reconnect = this::poll;
  private final AutoRenameTagSettings settings;
  private final PluginLogger logger;

  @Nullable private PluginContext context;
  @Nullable private IdeEditor editor;
  @Nullable private SubscriptionReceipt<TextChangeEvent> receipt;

  private boolean applying;
  private boolean stopped = true;

  AutoRenameTagEngine(AutoRenameTagSettings settings, PluginLogger logger) {
    this.settings = settings;
    this.logger = logger;
  }

  void start(PluginContext context) {
    this.context = context;
    stopped = false;
    main.post(reconnect);
  }

  void stop() {
    stopped = true;
    main.removeCallbacks(reconnect);
    detach();
    context = null;
  }

  private void poll() {
    if (stopped) {
      return;
    }
    IdeEditor current = resolveEditor();
    if (current != editor) {
      detach();
      if (current != null) {
        attach(current);
      }
    }
    main.postDelayed(reconnect, RECONNECT_INTERVAL_MS);
  }

  @Nullable
  private IdeEditor resolveEditor() {
    PluginContext pluginContext = this.context;
    if (pluginContext == null) {
      return null;
    }
    try {
      EditorHost host = pluginContext.getServices().get(IdeHostServices.EDITOR_HOST);
      Object raw = host.getEditor();
      if (raw instanceof IdeEditor ide) {
        return ide;
      }
    } catch (Exception failure) {
      logger.warn("editor host unavailable", failure);
    }
    return null;
  }

  private void attach(IdeEditor target) {
    editor = target;
    receipt = target.subscribeEvent(TextChangeEvent.class, this::onContentChange);
  }

  private void detach() {
    if (receipt != null) {
      receipt.unsubscribe();
      receipt = null;
    }
    editor = null;
    applying = false;
  }

  private void onContentChange(TextChangeEvent event) {
    if (applying || stopped || !settings.enabled()) {
      return;
    }
    int action = event.getAction();
    if (action != TextChangeEvent.ACTION_INSERT && action != TextChangeEvent.ACTION_DELETE) {
      return;
    }
    IdeEditor target = editor;
    if (target == null || !supports(target)) {
      return;
    }
    rename(target, event);
  }

  private boolean supports(IdeEditor target) {
    AutoRenameTagSettings.Scope scope = settings.scope();
    String path = target.getCurrentFilePath();
    String extension = extensionOf(path);
    if (extension.isEmpty()) {
      Object language = target.getLanguage();
      return language != null
          && AutoRenameTagSettings.looksLikeMarkup(language.getClass().getSimpleName());
    }
    return scope.accepts(extension);
  }

  private void rename(IdeEditor target, TextChangeEvent event) {
    TextBuffer buffer = target.getCodeView().getBuffer();
    boolean insert = event.getAction() == TextChangeEvent.ACTION_INSERT;
    CharSequence changed = event.getNewText();
    String text = target.getText().toString();
    TagDocument.Rename plan =
        TagDocument.plan(text, insert, event.getStart(), event.getOldEnd(),
            changed == null ? null : changed.toString());
    if (plan == null) {
      return;
    }
    int caret = insert ? event.getOldEnd() : event.getStart();
    int delta = plan.name.length() - (plan.end - plan.start);
    int expected = plan.start < caret ? caret + delta : caret;
    applying = true;
    try {
      buffer.replaceText(plan.start, plan.end, plan.name, false, 1);
      restoreCursor(buffer, expected);
    } catch (Exception failure) {
      logger.warn("linked rename failed", failure);
    } finally {
      applying = false;
    }
  }

  private static void restoreCursor(TextBuffer buffer, int expected) {
    if (expected < 0 || expected > buffer.length()) {
      return;
    }
    if (buffer.getSelectionStart() == expected) {
      return;
    }
    buffer.setSelection(expected);
  }

  private static String extensionOf(String path) {
    if (path == null) {
      return "";
    }
    int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
    String name = slash < 0 ? path : path.substring(slash + 1);
    int dot = name.lastIndexOf('.');
    if (dot <= 0 || dot == name.length() - 1) {
      return "";
    }
    return name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
  }
}
