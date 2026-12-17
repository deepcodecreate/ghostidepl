package ir.ghostide.uistudio.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import ir.ghostide.uistudio.model.ColorRole;
import ir.ghostide.uistudio.model.ViewSpec;

public final class PreviewBuilder {

  private PreviewBuilder() {}

  public static View build(Context context, ViewSpec s) {
    View view = newView(context, s.viewType);
    if (view instanceof LinearLayout && "LinearLayout".equals(s.viewType)) {
      ((LinearLayout) view)
          .setOrientation(
              "vertical".equals(s.orientation) ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    }

    FrameLayout.LayoutParams lp =
        new FrameLayout.LayoutParams(size(context, s.width), size(context, s.height));
    if (s.marginDp > 0f) {
      int m = dp(context, s.marginDp);
      lp.setMargins(m, m, m, m);
    }
    view.setLayoutParams(lp);

    if (s.paddingDp > 0f) {
      int pad = dp(context, s.paddingDp);
      view.setPadding(pad, pad, pad, pad);
    }

    if (s.hasFill()) {
      int fill = s.fill.color();
      GradientDrawable bg = new GradientDrawable();
      bg.setShape(GradientDrawable.RECTANGLE);
      if (s.gradient) {
        bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        bg.setColors(new int[] {fill, ColorRole.SECONDARY_CONTAINER.color()});
      } else {
        bg.setColor(fill);
      }
      if (s.radiusDp > 0f) bg.setCornerRadius(dp(context, s.radiusDp));
      if (s.strokeDp > 0f) {
        bg.setStroke(dp(context, s.strokeDp), ColorRole.OUTLINE.color());
      }
      view.setBackground(bg);
    }

    if (s.hasText()) {
      TextView text = (TextView) view;
      text.setText(s.text);
      text.setTextSize(14f);
      text.setTextColor(s.textColor.color());
      text.setHintTextColor(ColorRole.ON_SURFACE_VARIANT.color());
      if (s.isContainer() || "Button".equals(s.viewType)) {
        text.setGravity(Gravity.CENTER);
      }
    }
    return view;
  }

  private static View newView(Context context, String type) {
    switch (type) {
      case "FrameLayout":
        return new FrameLayout(context);
      case "TextView":
        return new TextView(context);
      case "Button":
        return new Button(context);
      case "EditText":
        return new EditText(context);
      case "ImageView":
        return new ImageView(context);
      case "LinearLayout":
      default:
        return new LinearLayout(context);
    }
  }

  private static int size(Context context, String value) {
    if ("match_parent".equals(value)) return ViewGroup.LayoutParams.MATCH_PARENT;
    if ("wrap_content".equals(value)) return ViewGroup.LayoutParams.WRAP_CONTENT;
    if (value != null && value.endsWith("dp")) {
      try {
        return dp(context, Float.parseFloat(value.substring(0, value.length() - 2).trim()));
      } catch (NumberFormatException ignored) {
        return ViewGroup.LayoutParams.WRAP_CONTENT;
      }
    }
    return ViewGroup.LayoutParams.WRAP_CONTENT;
  }

  private static int dp(Context context, float value) {
    return Math.round(value * context.getResources().getDisplayMetrics().density);
  }
}
