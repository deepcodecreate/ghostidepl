package ir.ghostide.composerlsp.checker;

import android.view.View;

import ir.ghost.codeeditor.apply.component.EditorPopupWindow;
import ir.ghost.codeeditor.apply.text.Cursor;
import ir.ghost.codeeditor.apply.widget.CodeEditor;
import ir.ghost.codeeditor.apply.widget.CodeTextView;

final class CursorPopup {

  private static final int FEATURES =
      EditorPopupWindow.FEATURE_SCROLL_AS_CONTENT
          | EditorPopupWindow.FEATURE_HIDE_WHEN_FAST_SCROLL
          | EditorPopupWindow.FEATURE_SHOW_OUTSIDE_VIEW_ALLOWED;

  private CursorPopup() {}

  static EditorPopupWindow show(CodeEditor editor, View content) {
    CodeTextView view = editor.getCodeView();
    EditorPopupWindow window = new EditorPopupWindow(view, FEATURES);

    content.measure(
        View.MeasureSpec.makeMeasureSpec(view.getWidth(), View.MeasureSpec.AT_MOST),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
    window.setContentView(content);
    window.setSize(content.getMeasuredWidth(), content.getMeasuredHeight());

    Cursor cursor = view.getCursor();
    int line = cursor == null ? 0 : cursor.getLeftLine();
    int column = cursor == null ? 0 : cursor.getLeftColumn();
    int x = Math.round(view.getCharOffsetX(line, column));
    int y = Math.round(view.getCharOffsetY(line, column) + view.getRowHeight());
    window.setLocation(x, y);
    window.show();
    return window;
  }
}
