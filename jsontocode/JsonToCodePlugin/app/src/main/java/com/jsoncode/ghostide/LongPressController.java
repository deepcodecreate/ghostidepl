package com.jsoncode.ghostide;

import android.os.Handler;
import android.os.Looper;

import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;

import java.util.Map;
import java.util.WeakHashMap;

import ir.ghost.codeeditor.apply.widget.CodeEditor;
import ir.ghost.codeeditor.apply.widget.CodeTextView;

final class LongPressController {

  interface HostResolver {
    EditorHost resolve();
  }

  interface Listener {
    void onJsonCaptured(String json);

    void onLongPressRejected(String reason);
  }

  private static final long POLL_INTERVAL_MS = 750L;

  private final Handler main = new Handler(Looper.getMainLooper());
  private final HostResolver hostResolver;
  private final Listener listener;
  private final Map<CodeEditor, CodeTextView.OnLongPressListener> listeners = new WeakHashMap<>();

  private CodeEditor attached;
  private boolean closed;

  private final Runnable pollTask =
      new Runnable() {
        @Override
        public void run() {
          if (closed) {
            return;
          }
          syncWithCurrentEditor();
          if (!closed) {
            main.postDelayed(this, POLL_INTERVAL_MS);
          }
        }
      };

  LongPressController(HostResolver hostResolver, Listener listener) {
    this.hostResolver = hostResolver;
    this.listener = listener;
  }

  void start() {
    syncWithCurrentEditor();
    main.postDelayed(pollTask, POLL_INTERVAL_MS);
  }

  private void syncWithCurrentEditor() {
    CodeEditor current = null;
    EditorHost host = hostResolver.resolve();
    if (host != null) {
      Object rawEditor = host.getEditor();
      if (rawEditor instanceof CodeEditor) {
        current = (CodeEditor) rawEditor;
      }
    }
    if (current == attached) {
      return;
    }
    synchronized (listeners) {
      if (current == attached) {
        return;
      }
      detachLocked();
      if (current == null) {
        return;
      }
      attachLocked(current);
    }
  }

  private void attachLocked(CodeEditor editor) {
    CodeTextView.OnLongPressListener longPress = () -> onLongPress(editor);
    editor.getCodeView().setOnLongPressListener(longPress);
    listeners.put(editor, longPress);
    attached = editor;
  }

  private void detachLocked() {
    for (Map.Entry<CodeEditor, CodeTextView.OnLongPressListener> entry : listeners.entrySet()) {
      CodeTextView view = entry.getKey().getCodeView();
      if (view.getOnLongPressListener() == entry.getValue()) {
        view.setOnLongPressListener(null);
      }
    }
    listeners.clear();
    attached = null;
  }

  private void onLongPress(CodeEditor editor) {
    if (closed) {
      return;
    }
    CharSequence text = editor.getText();
    if (text == null || text.length() == 0) {
      return;
    }

    int index = editor.getCursor().getLeft();
    int[] block = JsonBlockSelector.findEnclosingBlock(text, index);
    if (block == null) {
      listener.onLongPressRejected("Long press inside a JSON object or array.");
      return;
    }

    int start = block[0];
    int end = block[1];
    if (start < 0 || end >= text.length() || start > end) {
      listener.onLongPressRejected("Long press inside a JSON object or array.");
      return;
    }

    String json = text.subSequence(start, end + 1).toString();
    if (!JsonCodeGenerator.isValidJson(json)) {
      listener.onLongPressRejected("That block is not valid JSON.");
      return;
    }

    editor.getCursor().setSelection(start, end + 1);
    editor.invalidate();

    listener.onJsonCaptured(json);
  }

  void close() {
    closed = true;
    main.removeCallbacks(pollTask);
    synchronized (listeners) {
      detachLocked();
    }
  }
}
