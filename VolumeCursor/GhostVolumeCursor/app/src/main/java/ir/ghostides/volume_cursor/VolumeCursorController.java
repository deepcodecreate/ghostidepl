package ir.ghostides.volume_cursor;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowInsetsCompat;

import java.util.HashSet;
import java.util.Set;

import ir.ghost.codeeditor.apply.event.EditorKeyEvent;
import ir.ghost.codeeditor.apply.event.SubscriptionReceipt;
import ir.ghost.codeeditor.apply.text.CharPosition;
import ir.ghost.codeeditor.apply.text.SelectionMovement;

import ir.hanzodev1375.ghostide.codeeditors.IdeEditor;

public final class VolumeCursorController {

  private static final String TAG = "VolumeCursor";
  private final VolumeCursorSettings settings;
  private final Set<Integer> pressedVolumeButtons = new HashSet<>();
  private IdeEditor editor;
  private SubscriptionReceipt<EditorKeyEvent> receipt;
  private CharPosition previousPosition;

  public VolumeCursorController(VolumeCursorSettings settings) {
    this.settings = settings;
  }

  public void attach(@NonNull IdeEditor editor) {
    Log.d(TAG, "attach: " + editor + " (editor=" + this.editor + ")");
    if (this.editor == editor) {
      return;
    }
    detach();
    this.editor = editor;
    editor.requestFocus();
    receipt = editor.subscribeEvent(EditorKeyEvent.class, this::onKeyEvent);
  }

  public void detach() {
    if (receipt != null) {
      receipt.unsubscribe();
      receipt = null;
    }
    editor = null;
    pressedVolumeButtons.clear();
    previousPosition = null;
  }

  private void onKeyEvent(EditorKeyEvent event) {
    IdeEditor editor = this.editor;
    if (editor == null) {
      return;
    }
    int keyCode = event.getKeyCode();
    if (keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && keyCode != KeyEvent.KEYCODE_VOLUME_UP) {
      return;
    }
    Log.d(TAG, "volume key: code=" + keyCode + " action=" + event.getEvent().getAction());
    if (settings.onlyKeyboardVisible() && !isKeyboardVisible(editor)) {
      Log.d(TAG, "ignored: keyboard not visible");
      return;
    }

    if (event.getEvent().getAction() != KeyEvent.ACTION_DOWN) {
      pressedVolumeButtons.remove(keyCode);
      return;
    }

    pressedVolumeButtons.add(keyCode);

    if (pressedVolumeButtons.size() == 2) {
      event.markAsConsumed();
      if (previousPosition != null) {
        editor.setCursorPosition(previousPosition.getLine(), previousPosition.getColumn());
      }
      String action = settings.bothButtonAction();
      if ("word".equals(action)) {
        selectCurrentWord(editor);
      } else if ("all".equals(action)) {
        editor.selectAll();
      }
      return;
    }

    event.markAsConsumed();

    boolean wordMovement = "word".equals(settings.movementMode());
    boolean horizontal = settings.cursorDirection().startsWith("horizontal");
    boolean reversed = settings.cursorDirection().endsWith("_reverse");

    SelectionMovement movement;
    if (horizontal && !reversed) {
      movement = horizontalMovement(event, wordMovement, false);
    } else if (horizontal) {
      movement = horizontalMovement(event, wordMovement, true);
    } else if (!reversed) {
      movement = verticalMovement(event, false);
    } else {
      movement = verticalMovement(event, true);
    }

    CharPosition before = editor.getCursor().left();
    int afterOffset = editor.getCursor().positionAfter(movement, before.getIndex());
    if (horizontal && !settings.wrapLines() && crossesLine(editor, before.getIndex(), afterOffset)) {
      previousPosition = before;
      editor.moveOrExtendSelection(
          lineBoundaryMovement(event, reversed), editor.getCursor().isSelected());
      vibrate(editor);
      return;
    }

    previousPosition = before;
    editor.moveOrExtendSelection(movement, editor.getCursor().isSelected());
    vibrate(editor);
  }

  private static boolean crossesLine(IdeEditor editor, int from, int to) {
    int lo = Math.min(from, to);
    int hi = Math.max(from, to);
    CharSequence text = editor.getText();
    hi = Math.min(hi, text.length());
    for (int i = lo; i < hi; i++) {
      if (text.charAt(i) == '\n') {
        return true;
      }
    }
    return false;
  }

  private static void selectCurrentWord(IdeEditor editor) {
    CharSequence text = editor.getText();
    int caret = editor.getCursor().getRight();
    int start = Math.min(caret, text.length());
    int end = start;
    while (start > 0 && isWordChar(text.charAt(start - 1))) {
      start--;
    }
    while (end < text.length() && isWordChar(text.charAt(end))) {
      end++;
    }
    if (start == end) {
      return;
    }
    editor.getCursor().setSelection(start, end);
  }

  private static boolean isWordChar(char c) {
    return Character.isLetterOrDigit(c) || c == '_';
  }

  private static SelectionMovement horizontalMovement(
      EditorKeyEvent event, boolean word, boolean reverse) {
    boolean isMoveLeft =
        (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP && !reverse)
            || (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN && reverse);
    if (isMoveLeft && word) {
      return SelectionMovement.PREVIOUS_WORD_BOUNDARY;
    }
    if (isMoveLeft) {
      return SelectionMovement.LEFT;
    }
    if (word) {
      return SelectionMovement.NEXT_WORD_BOUNDARY;
    }
    return SelectionMovement.RIGHT;
  }

  private static SelectionMovement verticalMovement(EditorKeyEvent event, boolean reverse) {
    boolean isMoveUp =
        (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP && !reverse)
            || (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN && reverse);
    return isMoveUp ? SelectionMovement.UP : SelectionMovement.DOWN;
  }

  private static SelectionMovement lineBoundaryMovement(EditorKeyEvent event, boolean reverse) {
    boolean isMoveLeft =
        (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP && !reverse)
            || (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN && reverse);
    return isMoveLeft ? SelectionMovement.LINE_START : SelectionMovement.LINE_END;
  }

  private static boolean isKeyboardVisible(View view) {
    if (view.getRootWindowInsets() == null) {
      return false;
    }
    WindowInsetsCompat insets =
        WindowInsetsCompat.toWindowInsetsCompat(view.getRootWindowInsets(), view);
    return insets.isVisible(WindowInsetsCompat.Type.ime());
  }

  private void vibrate(@Nullable View view) {
    if (!settings.hapticFeedback()) {
      return;
    }
    try {
      Vibrator vibrator = (Vibrator) view.getContext().getSystemService(Context.VIBRATOR_SERVICE);
      if (vibrator == null || !vibrator.hasVibrator()) {
        return;
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK));
      } else {
        vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE));
      }
    } catch (Exception ignored) {
    }
  }
}
