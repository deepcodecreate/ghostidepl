package ir.ghostide.uistudio.gen;

import java.util.Locale;

import ir.ghostide.uistudio.model.ViewSpec;
import ir.ghostide.uistudio.model.ColorRole;

public final class XmlCodeGenerator {

  private XmlCodeGenerator() {}

  public static String shapeName(ViewSpec s) {
    return "shape_" + s.cleanId();
  }

  public static String generateLayout(ViewSpec s) {
    StringBuilder b = new StringBuilder();
    b.append("<").append(s.viewType).append("\n");
    b.append("    xmlns:android=\"http://schemas.android.com/apk/res/android\"\n");
    b.append("    android:id=\"@+id/").append(s.cleanId()).append("\"\n");
    b.append("    android:layout_width=\"").append(s.width).append("\"\n");
    b.append("    android:layout_height=\"").append(s.height).append("\"\n");
    if ("LinearLayout".equals(s.viewType)) {
      b.append("    android:orientation=\"").append(s.orientation).append("\"\n");
    }
    if (s.paddingDp > 0f) {
      b.append("    android:padding=\"").append(dp(s.paddingDp)).append("dp\"\n");
    }
    if (s.marginDp > 0f) {
      b.append("    android:layout_margin=\"").append(dp(s.marginDp)).append("dp\"\n");
    }
    if (s.hasFill()) {
      b.append("    android:background=\"@drawable/").append(shapeName(s)).append("\"\n");
    }
    if (s.hasText()) {
      b.append("    android:text=\"").append(escape(s.text)).append("\"\n");
      b.append("    android:textSize=\"14sp\"\n");
      b.append("    android:textColor=\"").append(s.textColor.hex()).append("\"\n");
      if (s.isContainer() || "Button".equals(s.viewType)) {
        b.append("    android:gravity=\"center\"\n");
      }
    }
    // drop the trailing newline so "/>" sits on the last attribute line
    if (b.charAt(b.length() - 1) == '\n') b.setLength(b.length() - 1);
    b.append(" />\n");
    return b.toString();
  }

  public static String generateShape(ViewSpec s) {
    if (!s.hasFill()) return null;
    ColorRole fill = s.fill;

    StringBuilder b = new StringBuilder();
    b.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
    b.append("<shape xmlns:android=\"http://schemas.android.com/apk/res/android\"\n");
    b.append("    android:shape=\"rectangle\">\n");
    if (s.gradient) {
      b.append("    <gradient\n");
      b.append("        android:startColor=\"").append(fill.argb()).append("\"\n");
      b.append("        android:endColor=\"").append(ColorRole.SECONDARY_CONTAINER.argb()).append("\"\n");
      b.append("        android:angle=\"0\" />\n");
    } else {
      b.append("    <solid android:color=\"").append(fill.argb()).append("\" />\n");
    }
    if (s.radiusDp > 0f) {
      b.append("    <corners android:radius=\"").append(dp(s.radiusDp)).append("dp\" />\n");
    }
    if (s.strokeDp > 0f) {
      b.append("    <stroke android:width=\"").append(dp(s.strokeDp)).append("dp\"");
      b.append(" android:color=\"").append(ColorRole.OUTLINE.argb()).append("\" />\n");
    }
    b.append("</shape>\n");
    return b.toString();
  }

  private static String dp(float value) {
    if (value == Math.rint(value)) return Integer.toString((int) value);
    return String.format(Locale.US, "%.1f", value);
  }

  private static String escape(String text) {
    if (text == null) return "";
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
  }
}
