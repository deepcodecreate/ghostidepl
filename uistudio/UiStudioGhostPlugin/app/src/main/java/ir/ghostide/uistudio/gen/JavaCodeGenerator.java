package ir.ghostide.uistudio.gen;

import java.util.Locale;

import ir.ghostide.uistudio.model.ViewSpec;
import ir.ghostide.uistudio.model.ColorRole;

public final class JavaCodeGenerator {

  private JavaCodeGenerator() {}

  public static String generate(ViewSpec s) {
    String var = "view_" + s.cleanId();
    boolean hasFill = s.hasFill();
    int fill = s.fill.color();
    int end = ColorRole.SECONDARY_CONTAINER.color();
    int textColor = s.textColor.color();
    int strokeColor = ColorRole.OUTLINE.color();

    StringBuilder b = new StringBuilder();
    b.append("package com.example.ui;\n\n");
    b.append("import android.content.Context;\n");
    if (s.hasFill()) b.append("import android.graphics.drawable.GradientDrawable;\n");
    if (s.hasText() && (s.isContainer() || "Button".equals(s.viewType))) {
      b.append("import android.view.Gravity;\n");
    }
    b.append("import android.view.View;\n");
    b.append("import android.view.ViewGroup;\n");
    appendWidgetImports(b, s.viewType);
    b.append("\n");
    b.append("public final class ").append(s.className()).append(" {\n\n");
    b.append("  private ").append(s.className()).append("() {}\n\n");
    b.append("  public static View build(Context context) {\n");

    if (hasFill) {
      b.append("    int fillColor = 0xFF").append(hex6(fill)).append(";\n");
    }
    if (s.hasText()) {
      b.append("    int textColor = 0xFF").append(hex6(textColor)).append(";\n");
    }
    if (hasFill && s.strokeDp > 0f) {
      b.append("    int strokeColor = 0xFF").append(hex6(strokeColor)).append(";\n");
    }
    if (hasFill && s.gradient) {
      b.append("    int endColor = 0xFF").append(hex6(end)).append(";\n");
    }

    String widgetType = widgetType(s.viewType);
    b.append("\n    ").append(widgetType).append(" ").append(var).append(" = new ")
        .append(widgetType).append("(context);\n");

    if ("LinearLayout".equals(s.viewType)) {
      b.append("    ")
          .append(var)
          .append(".setOrientation(LinearLayout.")
          .append("vertical".equals(s.orientation) ? "VERTICAL" : "HORIZONTAL")
          .append(");\n");
    }

    b.append("    ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(")
        .append(layoutSize(s, true))
        .append(", ")
        .append(layoutSize(s, false))
        .append(");\n");
    if (s.marginDp > 0f) {
      b.append("    int margin = (int) dp(context, ").append(dp(s.marginDp)).append(");\n");
      b.append("    lp.setMargins(margin, margin, margin, margin);\n");
    }
    b.append("    ").append(var).append(".setLayoutParams(lp);\n");

    if (s.paddingDp > 0f) {
      b.append("    int pad = (int) dp(context, ").append(dp(s.paddingDp)).append(");\n");
      b.append("    ").append(var).append(".setPadding(pad, pad, pad, pad);\n");
    }

    if (hasFill) {
      b.append("    GradientDrawable bg = new GradientDrawable();\n");
      b.append("    bg.setShape(GradientDrawable.RECTANGLE);\n");
      if (s.gradient) {
        b.append("    bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);\n");
        b.append("    bg.setColors(new int[] {fillColor, endColor});\n");
      } else {
        b.append("    bg.setColor(fillColor);\n");
      }
      if (s.radiusDp > 0f) {
        b.append("    bg.setCornerRadius(dp(context, ").append(dp(s.radiusDp)).append("));\n");
      }
      if (s.strokeDp > 0f) {
        b.append("    bg.setStroke((int) dp(context, ").append(dp(s.strokeDp)).append("), strokeColor);\n");
      }
      b.append("    ").append(var).append(".setBackground(bg);\n");
    }

    if (s.hasText()) {
      b.append("    ").append(var).append(".setText(\"").append(escape(s.text)).append("\");\n");
      b.append("    ").append(var).append(".setTextSize(14f);\n");
      b.append("    ").append(var).append(".setTextColor(textColor);\n");
      if (s.isContainer() || "Button".equals(s.viewType)) {
        b.append("    ").append(var).append(".setGravity(Gravity.CENTER);\n");
      }
    }

    b.append("\n    return ").append(var).append(";\n");
    b.append("  }\n\n");
    b.append("  private static float dp(Context context, float value) {\n");
    b.append("    return value * context.getResources().getDisplayMetrics().density;\n");
    b.append("  }\n");
    b.append("}\n");
    return b.toString();
  }

  private static void appendWidgetImports(StringBuilder b, String type) {
    switch (type) {
      case "LinearLayout":
        b.append("import android.widget.LinearLayout;\n");
        break;
      case "FrameLayout":
        b.append("import android.widget.FrameLayout;\n");
        break;
      case "TextView":
        b.append("import android.widget.TextView;\n");
        break;
      case "Button":
        b.append("import android.widget.Button;\n");
        break;
      case "EditText":
        b.append("import android.widget.EditText;\n");
        break;
      case "ImageView":
        b.append("import android.widget.ImageView;\n");
        break;
      default:
        b.append("import android.view.View;\n");
    }
  }

  private static String widgetType(String type) {
    switch (type) {
      case "LinearLayout":
      case "FrameLayout":
      case "TextView":
      case "Button":
      case "EditText":
      case "ImageView":
        return type;
      default:
        return "View";
    }
  }

  private static String layoutSize(ViewSpec s, boolean width) {
    String value = width ? s.width : s.height;
    if ("match_parent".equals(value)) return "ViewGroup.LayoutParams.MATCH_PARENT";
    if ("wrap_content".equals(value)) return "ViewGroup.LayoutParams.WRAP_CONTENT";
    Integer literal = width ? s.widthLiteral() : s.heightLiteral();
    if (literal != null) return "(int) dp(context, " + literal + ")";
    return "ViewGroup.LayoutParams.WRAP_CONTENT";
  }

  private static String dp(float value) {
    if (value == Math.rint(value)) return Integer.toString((int) value);
    return String.format(Locale.US, "%.1f", value);
  }

  private static String hex6(int color) {
    return String.format("%06X", 0xFFFFFF & color);
  }

  private static String escape(String text) {
    if (text == null) return "";
    return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
  }
}
