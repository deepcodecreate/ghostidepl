package ir.ghostide.uistudio.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

import ir.ghostide.uistudio.model.ColorRole;
import ir.theme.M3Theme;

/**
 * Paints the panel itself. Only plain android.widget views are used (no Material widgets), so
 * nothing in the plugin depends on a Material theme being present in the plugin context. All colors
 * are read from {@link ColorRole} -> {@link M3Theme} every time {@link #apply(View)} runs.
 */
final class PanelTheme {

  static final String TITLE = "uis_title";
  static final String STATUS = "uis_status";
  static final String LABEL = "uis_label";
  static final String FIELD = "uis_field";
  static final String CARD = "uis_card";
  static final String BTN_PRIMARY = "uis_btn_primary";
  static final String BTN_TONAL = "uis_btn_tonal";
  static final String SWITCH = "uis_switch";

  private PanelTheme() {}

  /** Themes the whole tree under {@code root}; safe to call again on every theme change. */
  static void apply(View root) {
    if (root == null) return;
    root.setBackground(rounded(background(), 28f, true, root));
    walk(root);
  }

  private static void walk(View v) {
    Object tag = v.getTag();
    if (tag instanceof String) {
      switch ((String) tag) {
        case TITLE:
          ((TextView) v).setTextColor(ColorRole.ON_SURFACE.color());
          break;
        case STATUS:
          ((TextView) v).setTextColor(ColorRole.PRIMARY.color());
          break;
        case LABEL:
          ((TextView) v).setTextColor(ColorRole.ON_SURFACE_VARIANT.color());
          break;
        case FIELD:
          field((EditText) v);
          break;
        case CARD:
          GradientDrawable card =
              rounded(ColorRole.SURFACE_CONTAINER_LOWEST.color(), 16f, false, v);
          card.setStroke(dp(v, 1f), ColorRole.OUTLINE_VARIANT.color());
          v.setBackground(card);
          break;
        case BTN_PRIMARY:
          button(
              (Button) v,
              ColorRole.PRIMARY.color(),
              ColorRole.ON_PRIMARY.color());
          break;
        case BTN_TONAL:
          button(
              (Button) v,
              ColorRole.SECONDARY_CONTAINER.color(),
              ColorRole.ON_SECONDARY_CONTAINER.color());
          break;
        case SWITCH:
          toggle((Switch) v);
          break;
        default:
          break;
      }
    }
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i));
    }
  }

  private static int background() {
    int c = ColorRole.SURFACE.color();
    try {
      // keeps the panel readable when the IDE shows a wallpaper behind its screens
      return M3Theme.applyBgAlpha(c);
    } catch (Throwable t) {
      return c;
    }
  }

  private static void field(EditText et) {
    int h = dp(et, 12f);
    int vp = dp(et, 8f);
    GradientDrawable bg = rounded(ColorRole.SURFACE_CONTAINER_HIGH.color(), 10f, false, et);
    bg.setStroke(dp(et, 1f), ColorRole.OUTLINE_VARIANT.color());
    et.setBackground(bg);
    et.setPadding(h, vp, h, vp);
    et.setTextColor(ColorRole.ON_SURFACE.color());
    et.setHintTextColor(ColorRole.ON_SURFACE_VARIANT.color());
    et.setHighlightColor(withAlpha(ColorRole.PRIMARY.color(), 90));
    if (et instanceof AutoCompleteTextView) {
      GradientDrawable pop = rounded(ColorRole.SURFACE_CONTAINER_HIGH.color(), 12f, false, et);
      pop.setStroke(dp(et, 1f), ColorRole.OUTLINE_VARIANT.color());
      ((AutoCompleteTextView) et).setDropDownBackgroundDrawable(pop);
    }
  }

  private static void button(Button b, int fill, int text) {
    GradientDrawable shape = rounded(fill, 20f, false, b);
    int ripple = withAlpha(text, 60);
    b.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
    b.setTextColor(text);
    b.setAllCaps(false);
    b.setStateListAnimator(null);
  }

  private static void toggle(Switch s) {
    int[][] states = {new int[] {android.R.attr.state_checked}, new int[] {}};
    s.setTextColor(ColorRole.ON_SURFACE.color());
    s.setThumbTintList(
        new ColorStateList(
            states, new int[] {ColorRole.ON_PRIMARY.color(), ColorRole.OUTLINE.color()}));
    s.setTrackTintList(
        new ColorStateList(
            states,
            new int[] {ColorRole.PRIMARY.color(), ColorRole.SURFACE_CONTAINER_HIGHEST.color()}));
  }

  /** Dropdown adapter that reads its colors from the theme every time a row is drawn. */
  static ArrayAdapter<String> adapter(Context context, String[] options) {
    return new ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, options) {
      @Override
      public View getView(int position, View convertView, ViewGroup parent) {
        return tint(super.getView(position, convertView, parent));
      }

      @Override
      public View getDropDownView(int position, View convertView, ViewGroup parent) {
        return tint(super.getDropDownView(position, convertView, parent));
      }

      private View tint(View row) {
        if (row instanceof TextView) {
          TextView t = (TextView) row;
          t.setTextColor(ColorRole.ON_SURFACE.color());
          t.setBackgroundColor(Color.TRANSPARENT);
        }
        return row;
      }
    };
  }

  private static GradientDrawable rounded(int color, float radiusDp, boolean topOnly, View ref) {
    GradientDrawable d = new GradientDrawable();
    d.setShape(GradientDrawable.RECTANGLE);
    d.setColor(color);
    float r = dp(ref, radiusDp);
    if (topOnly) {
      d.setCornerRadii(new float[] {r, r, r, r, 0f, 0f, 0f, 0f});
    } else {
      d.setCornerRadius(r);
    }
    return d;
  }

  private static int withAlpha(int color, int alpha) {
    return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
  }

  private static int dp(View v, float value) {
    return Math.round(value * v.getResources().getDisplayMetrics().density);
  }
}
