package ir.ghostide.uistudio.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import ir.ghostide.uistudio.model.ColorRole;

/**
 * Dialogs drawn inside the panel itself. A plugin has no Activity window of its own, so real
 * AlertDialogs would crash with a bad window token; these are plain views on top of the panel.
 */
final class Overlay {

  final class Dialog {
    final FrameLayout scrim;
    final LinearLayout card;
    final UiKit.Themed themed = new UiKit.Themed();

    private Dialog(String title) {
      scrim = new FrameLayout(ctx);
      scrim.setBackgroundColor(0xAA000000);
      scrim.setClickable(true);
      scrim.setOnClickListener(v -> dismiss());

      card = new LinearLayout(ctx);
      card.setOrientation(LinearLayout.VERTICAL);
      card.setClickable(true);
      themed.add(
          () -> {
            card.setBackground(
                UiKit.rounded(
                    ctx,
                    ColorRole.SURFACE_CONTAINER_HIGH.color(),
                    24f,
                    ColorRole.PRIMARY.color(),
                    1.5f));
            int p = UiKit.dp(ctx, 18);
            card.setPadding(p, p, p, p);
          });
      TextView t = UiKit.text(ctx, themed, title, 18f, ColorRole.PRIMARY, true);
      t.setPadding(0, 0, 0, UiKit.dp(ctx, 12));
      card.addView(t);

      FrameLayout.LayoutParams lp =
          new FrameLayout.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      int m = UiKit.dp(ctx, 16);
      lp.setMargins(m, m, m, m);
      lp.gravity = Gravity.CENTER;
      scrim.addView(card, lp);
    }

    void add(View v) {
      card.addView(v);
    }

    void add(View v, LinearLayout.LayoutParams lp) {
      card.addView(v, lp);
    }

    void dismiss() {
      host.removeView(scrim);
      open.remove(this);
    }
  }

  private final Context ctx;
  private final FrameLayout host;
  private final List<Dialog> open = new ArrayList<>();

  Overlay(Context ctx, FrameLayout host) {
    this.ctx = ctx;
    this.host = host;
  }

  Dialog show(String title) {
    Dialog d = new Dialog(title);
    open.add(d);
    host.addView(
        d.scrim,
        new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    return d;
  }

  void refresh() {
    for (Dialog d : new ArrayList<>(open)) d.themed.refresh();
  }

  void dismissAll() {
    for (Dialog d : new ArrayList<>(open)) d.dismiss();
  }

  /** Message + Cancel / action buttons. */
  void confirm(String title, String message, String action, UiKit.Tone tone, Runnable onYes) {
    Dialog d = show(title);
    TextView msg = UiKit.text(ctx, d.themed, message, 14f, ColorRole.ON_SURFACE, false);
    msg.setPadding(0, 0, 0, UiKit.dp(ctx, 14));
    d.add(msg);
    LinearLayout row = UiKit.row(ctx);
    Button cancel = UiKit.button(ctx, d.themed, "Cancel", UiKit.Tone.NEUTRAL);
    Button yes = UiKit.button(ctx, d.themed, action, tone);
    row.addView(cancel, UiKit.weight(ctx, 1f, 44, 0));
    row.addView(yes, UiKit.weight(ctx, 1f, 44, 10));
    d.add(row);
    cancel.setOnClickListener(v -> d.dismiss());
    yes.setOnClickListener(
        v -> {
          d.dismiss();
          onYes.run();
        });
  }

  /** One-line text prompt. Empty input is rejected by {@code onOk} returning false. */
  void prompt(String title, String hint, String action, java.util.function.Predicate<String> onOk) {
    Dialog d = show(title);
    EditText input = UiKit.field(ctx, d.themed, hint, false);
    d.add(input, UiKit.full(ctx, 46, 0));
    LinearLayout row = UiKit.row(ctx);
    Button cancel = UiKit.button(ctx, d.themed, "Cancel", UiKit.Tone.NEUTRAL);
    Button ok = UiKit.button(ctx, d.themed, action, UiKit.Tone.PRIMARY);
    row.addView(cancel, UiKit.weight(ctx, 1f, 44, 0));
    row.addView(ok, UiKit.weight(ctx, 1f, 44, 10));
    row.setPadding(0, UiKit.dp(ctx, 14), 0, 0);
    d.add(row);
    cancel.setOnClickListener(v -> d.dismiss());
    ok.setOnClickListener(
        v -> {
          if (onOk.test(input.getText().toString().trim())) d.dismiss();
        });
  }

  /** Scrollable text block, e.g. for generated code. */
  ScrollView scrollText(Dialog d, TextView content, float heightDp) {
    ScrollView sv = new ScrollView(ctx);
    sv.addView(content);
    d.add(sv, new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, UiKit.listHeight(ctx, heightDp)));
    return sv;
  }

  static int transparent() {
    return Color.TRANSPARENT;
  }

  void each(Consumer<Dialog> c) {
    for (Dialog d : new ArrayList<>(open)) c.accept(d);
  }
}
