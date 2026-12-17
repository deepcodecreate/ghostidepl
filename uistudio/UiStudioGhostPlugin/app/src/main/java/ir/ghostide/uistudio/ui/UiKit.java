package ir.ghostide.uistudio.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;

import ir.ghostide.uistudio.model.ColorRole;

/**
 * Widget factory for the panel. Only plain android.widget classes are used (no Material
 * components), and every color is read from {@link ColorRole} (= M3Theme) each time the theme is
 * applied, so the whole panel follows the IDE theme live.
 */
final class UiKit {

  enum Tone {
    PRIMARY,
    TONAL,
    NEUTRAL,
    DANGER,
    TERTIARY
  }

  /** A list of "paint me" callbacks; {@link #refresh()} re-runs all of them with the current theme. */
  static final class Themed {
    private final List<Runnable> items = new ArrayList<>();

    void add(Runnable r) {
      items.add(r);
      r.run();
    }

    void refresh() {
      for (Runnable r : new ArrayList<>(items)) r.run();
    }
  }

  /** Label + SeekBar, e.g. "Opacity: 100%". */
  static final class Slider {
    final LinearLayout root;
    final TextView label;
    final SeekBar bar;
    private final IntFunction<String> format;
    Runnable onChange;

    Slider(LinearLayout root, TextView label, SeekBar bar, IntFunction<String> format) {
      this.root = root;
      this.label = label;
      this.bar = bar;
      this.format = format;
    }

    int get() {
      return bar.getProgress();
    }

    void set(int value) {
      bar.setProgress(Math.max(0, Math.min(100, value)));
      label.setText(format.apply(bar.getProgress()));
    }
  }

  private UiKit() {}

  static int dp(Context c, float v) {
    return Math.round(v * c.getResources().getDisplayMetrics().density);
  }

  static int withAlpha(int color, int alpha) {
    return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
  }

  static GradientDrawable rounded(Context c, int fill, float radiusDp, int stroke, float strokeDp) {
    GradientDrawable d = new GradientDrawable();
    d.setShape(GradientDrawable.RECTANGLE);
    d.setColor(fill);
    d.setCornerRadius(dp(c, radiusDp));
    if (strokeDp > 0f) d.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
    return d;
  }

  /** Height for a list inside a dialog, capped so the dialog always fits the screen. */
  static int listHeight(Context c, float wantedDp) {
    int max = Math.round(c.getResources().getDisplayMetrics().heightPixels * 0.42f);
    return Math.min(dp(c, wantedDp), max);
  }

  // ------------------------------------------------------------------ text

  static TextView text(Context c, Themed t, String s, float sp, ColorRole role, boolean bold) {
    TextView v = new TextView(c);
    v.setText(s);
    v.setTextSize(sp);
    if (bold) v.setTypeface(null, Typeface.BOLD);
    t.add(() -> v.setTextColor(role.color()));
    return v;
  }

  static TextView sectionTitle(Context c, Themed t, String s) {
    TextView v = text(c, t, s, 12f, ColorRole.PRIMARY, true);
    v.setPadding(0, 0, 0, dp(c, 6));
    return v;
  }

  // ------------------------------------------------------------------ inputs

  static EditText field(Context c, Themed t, String hint, boolean decimal) {
    EditText e = new EditText(c);
    e.setHint(hint);
    e.setSingleLine(true);
    e.setTextSize(13f);
    e.setMinHeight(0);
    e.setMinimumHeight(0);
    if (decimal) {
      e.setInputType(
          InputType.TYPE_CLASS_NUMBER
              | InputType.TYPE_NUMBER_FLAG_DECIMAL);
    }
    t.add(
        () -> {
          e.setBackground(
              rounded(
                  c,
                  ColorRole.SURFACE_CONTAINER_HIGH.color(),
                  10f,
                  ColorRole.OUTLINE_VARIANT.color(),
                  1f));
          e.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8));
          e.setTextColor(ColorRole.ON_SURFACE.color());
          e.setHintTextColor(withAlpha(ColorRole.ON_SURFACE_VARIANT.color(), 150));
          e.setHighlightColor(withAlpha(ColorRole.PRIMARY.color(), 90));
        });
    return e;
  }

  static Button button(Context c, Themed t, String label, Tone tone) {
    Button b = new Button(c);
    b.setText(label);
    b.setTextSize(12f);
    b.setAllCaps(false);
    b.setMinHeight(0);
    b.setMinimumHeight(0);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setStateListAnimator(null);
    b.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8));
    t.add(
        () -> {
          int fill;
          int text;
          switch (tone) {
            case PRIMARY:
              fill = ColorRole.PRIMARY.color();
              text = ColorRole.ON_PRIMARY.color();
              break;
            case TONAL:
              fill = ColorRole.SECONDARY_CONTAINER.color();
              text = ColorRole.ON_SECONDARY_CONTAINER.color();
              break;
            case DANGER:
              fill = ColorRole.ERROR_CONTAINER.color();
              text = ColorRole.ON_ERROR_CONTAINER.color();
              break;
            case TERTIARY:
              fill = ColorRole.TERTIARY_CONTAINER.color();
              text = ColorRole.ON_TERTIARY_CONTAINER.color();
              break;
            case NEUTRAL:
            default:
              fill = ColorRole.SURFACE_CONTAINER_HIGHEST.color();
              text = ColorRole.ON_SURFACE.color();
              break;
          }
          GradientDrawable shape = rounded(c, fill, 10f, 0, 0f);
          b.setBackground(
              new RippleDrawable(ColorStateList.valueOf(withAlpha(text, 60)), shape, null));
          b.setTextColor(text);
        });
    return b;
  }

  static CheckBox check(Context c, Themed t, String label) {
    CheckBox cb = new CheckBox(c);
    cb.setText(label);
    cb.setTextSize(13f);
    cb.setTypeface(null, Typeface.BOLD);
    t.add(
        () -> {
          cb.setTextColor(ColorRole.ON_SURFACE.color());
          cb.setButtonTintList(
              new ColorStateList(
                  new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                  new int[] {ColorRole.PRIMARY.color(), ColorRole.OUTLINE.color()}));
        });
    return cb;
  }

  static Slider slider(Context c, Themed t, int initial, IntFunction<String> format) {
    LinearLayout box = new LinearLayout(c);
    box.setOrientation(LinearLayout.VERTICAL);
    TextView label = text(c, t, format.apply(initial), 12f, ColorRole.ON_SURFACE_VARIANT, false);
    SeekBar bar = new SeekBar(c);
    bar.setMax(100);
    bar.setProgress(initial);
    t.add(
        () -> {
          bar.setProgressTintList(ColorStateList.valueOf(ColorRole.PRIMARY.color()));
          bar.setThumbTintList(ColorStateList.valueOf(ColorRole.PRIMARY.color()));
          bar.setProgressBackgroundTintList(
              ColorStateList.valueOf(ColorRole.OUTLINE_VARIANT.color()));
        });
    box.addView(label);
    box.addView(
        bar,
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    Slider s = new Slider(box, label, bar, format);
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          @Override
          public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
            label.setText(format.apply(progress));
            if (s.onChange != null) s.onChange.run();
          }

          @Override
          public void onStartTrackingTouch(SeekBar seekBar) {}

          @Override
          public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    return s;
  }

  static LinearLayout card(Context c, Themed t, ColorRole fill, float radiusDp, float padDp) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    t.add(
        () -> {
          l.setBackground(
              rounded(c, fill.color(), radiusDp, ColorRole.OUTLINE_VARIANT.color(), 1f));
          int p = dp(c, padDp);
          l.setPadding(p, p, p, p);
        });
    return l;
  }

  static LinearLayout row(Context c) {
    LinearLayout r = new LinearLayout(c);
    r.setOrientation(LinearLayout.HORIZONTAL);
    r.setGravity(Gravity.CENTER_VERTICAL);
    return r;
  }

  static LinearLayout.LayoutParams weight(Context c, float w, int heightDp, int marginStartDp) {
    LinearLayout.LayoutParams p =
        new LinearLayout.LayoutParams(
            0, heightDp > 0 ? dp(c, heightDp) : ViewGroup.LayoutParams.WRAP_CONTENT, w);
    p.setMargins(dp(c, marginStartDp), 0, 0, 0);
    return p;
  }

  static LinearLayout.LayoutParams full(Context c, int heightDp, int topDp) {
    LinearLayout.LayoutParams p =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            heightDp > 0 ? dp(c, heightDp) : ViewGroup.LayoutParams.WRAP_CONTENT);
    p.setMargins(0, dp(c, topDp), 0, 0);
    return p;
  }

  static void onText(EditText e, Consumer<String> action) {
    e.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {
            action.accept(s.toString());
          }

          @Override
          public void afterTextChanged(Editable s) {}
        });
  }

  static void setVisible(View v, boolean visible) {
    v.setVisibility(visible ? View.VISIBLE : View.GONE);
  }
}
