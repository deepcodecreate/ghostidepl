package ir.ghostide.uistudio.gen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ir.ghostide.uistudio.model.DesignState;
import ir.ghostide.uistudio.model.DesignState.Stroke;

/** Turns a {@link DesignState} into Java code (for an existing view) or a shape XML drawable. */
public final class CodeBuilder {

  private CodeBuilder() {}

  // =================================================================== XML

  /** Shape drawable. Dimensions, padding, margin, elevation and click effects have no XML form. */
  public static String xml(DesignState s) {
    StringBuilder x = new StringBuilder();
    x.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
    x.append("<shape xmlns:android=\"http://schemas.android.com/apk/res/android\"\n");
    x.append("    android:shape=\"rectangle\">\n");

    if (s.fillType == 0) {
      x.append("    <solid android:color=\"")
          .append(DesignState.argbString(s.solidColor, s.opacity))
          .append("\" />\n");
    } else {
      String c1 = DesignState.argbString(s.grad1, s.gradOp1);
      String c2 = DesignState.argbString(s.grad2, s.gradOp2);
      float ratio = s.gradRatio / 100f;
      if (ratio <= 0.005f) {
        x.append("    <solid android:color=\"").append(c2).append("\" />\n");
      } else if (ratio >= 0.995f) {
        x.append("    <solid android:color=\"").append(c1).append("\" />\n");
      } else {
        x.append("    <gradient\n");
        x.append("        android:type=\"linear\"\n");
        x.append("        android:angle=\"").append(angle(s.orientation)).append("\"\n");
        x.append("        android:startColor=\"").append(c1).append("\"\n");
        x.append("        android:centerColor=\"").append(c1).append("\"\n");
        x.append("        android:endColor=\"").append(c2).append("\"\n");
        x.append("        android:centerX=\"").append(n(ratio)).append("\"\n");
        x.append("        android:centerY=\"").append(n(ratio)).append("\" />\n");
      }
    }

    float[] r = s.radiiDp();
    if (r != null) {
      if (r[0] == r[1] && r[1] == r[2] && r[2] == r[3]) {
        x.append("    <corners android:radius=\"").append(n(r[0])).append("dp\" />\n");
      } else {
        x.append("    <corners\n");
        x.append("        android:topLeftRadius=\"").append(n(r[0])).append("dp\"\n");
        x.append("        android:topRightRadius=\"").append(n(r[1])).append("dp\"\n");
        x.append("        android:bottomRightRadius=\"").append(n(r[2])).append("dp\"\n");
        x.append("        android:bottomLeftRadius=\"").append(n(r[3])).append("dp\" />\n");
      }
    }

    Stroke st = s.stroke(false);
    if (st != null) {
      float w = st.l > 0 ? st.l : (st.t > 0 ? st.t : (st.r > 0 ? st.r : st.b));
      if (!st.uniform()) {
        x.append("    <!-- shape XML supports one border width only; per-side borders need the Java code -->\n");
      }
      x.append("    <stroke android:width=\"").append(n(w)).append("dp\" android:color=\"")
          .append(st.argb()).append("\" />\n");
    }

    x.append("</shape>\n");
    return x.toString();
  }

  private static String n(float v) {
    String t = f(v);
    return t.substring(0, t.length() - 1);
  }

  private static int angle(String orientation) {
    switch (orientation) {
      case "RIGHT_LEFT":
        return 180;
      case "TOP_BOTTOM":
        return 270;
      case "BOTTOM_TOP":
        return 90;
      case "TL_BR":
        return 315;
      case "BL_TR":
        return 45;
      case "LEFT_RIGHT":
      default:
        return 0;
    }
  }

  // =================================================================== JAVA

  public static String java(DesignState s) {
    String name = s.viewName == null || s.viewName.trim().isEmpty() ? "linear1" : s.viewName.trim();
    String v = "view_" + s.cleanName();
    boolean[] helper = {false};

    StringBuilder out = new StringBuilder();
    out.append("// ").append(name);
    List<String> props = properties(s);
    if (!props.isEmpty()) {
      out.append(" with ");
      for (int i = 0; i < props.size(); i++) {
        if (i > 0) out.append(", ");
        out.append(props.get(i));
      }
    }
    out.append("\n");
    out.append("// imports: android.graphics.Color, android.graphics.drawable.GradientDrawable,\n");
    out.append("//          android.view.View, android.view.ViewGroup\n\n");

    out.append("View ").append(v).append(" = findViewById(R.id.").append(name.toLowerCase(Locale.US)).append(");\n");
    out.append("float density = ").append(v).append(".getResources().getDisplayMetrics().density;\n\n");

    boolean ripple = s.clickOn && (s.clickType == 1 || s.clickType == 2);
    if (ripple) {
      out.append("if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {\n");
      StringBuilder in = new StringBuilder();
      in.append("int rippleColorValue = Color.parseColor(\"")
          .append(DesignState.argbString(s.rippleColor, s.rippleOpacity))
          .append("\");\n");
      in.append("android.content.res.ColorStateList rippleColor = new android.content.res.ColorStateList(\n");
      in.append("    new int[][] {\n");
      in.append("        new int[] {android.R.attr.state_pressed},\n");
      in.append("        new int[] {android.R.attr.state_focused},\n");
      in.append("        new int[] {}\n");
      in.append("    },\n");
      in.append("    new int[] {rippleColorValue, rippleColorValue, Color.TRANSPARENT}\n");
      in.append(");\n\n");
      drawable(in, s, "defaultDrawable", false);
      in.append("\n");
      drawable(in, s, "pressedDrawable", true);
      in.append("\n");

      float[] radii = s.radiiDp();
      Stroke normal = s.stroke(false);
      boolean normalSides = normal != null && !normal.uniform();
      boolean pressedBorder = s.clickType == 1 && s.rippleBorderOn;

      String normalContent = "defaultDrawable";
      if (normalSides) {
        normalContent = sideBorder("defaultDrawable", normal.l, normal.t, normal.r, normal.b, normal.argb(), radii);
        helper[0] = true;
      }
      String pressedContent = "pressedDrawable";
      if (pressedBorder) {
        float p = s.rippleBorderWidthDp();
        String col = DesignState.argbString(s.rippleBorderHex(), s.rippleBorderOpacity);
        pressedContent = sideBorder("pressedDrawable", p, p, p, p, col, radii);
        helper[0] = true;
      }

      in.append("android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();\n");
      in.append("states.addState(new int[] {android.R.attr.state_pressed}, ").append(pressedContent).append(");\n");
      in.append("states.addState(new int[] {android.R.attr.state_focused}, ").append(pressedContent).append(");\n");
      in.append("states.addState(new int[] {}, ").append(normalContent).append(");\n\n");

      if (s.clickType == 1) {
        in.append("GradientDrawable maskDrawable = new GradientDrawable();\n");
        in.append("maskDrawable.setShape(GradientDrawable.RECTANGLE);\n");
        if (radii != null) {
          in.append("maskDrawable.setCornerRadii(").append(radiiArray(radii)).append(");\n");
        }
        in.append("maskDrawable.setColor(Color.WHITE);\n");
        in.append("android.graphics.drawable.Drawable finalMask = maskDrawable;\n");
        if (s.rippleBorderOn && s.rippleBorderWidthDp() > 0f) {
          in.append("int maskInset = (int) (").append(f(s.rippleBorderWidthDp())).append(" * density);\n");
          in.append("finalMask = new android.graphics.drawable.InsetDrawable(maskDrawable, maskInset, maskInset, maskInset, maskInset);\n");
        }
        in.append("android.graphics.drawable.RippleDrawable ripple = new android.graphics.drawable.RippleDrawable(rippleColor, states, finalMask);\n");
      } else {
        in.append("android.graphics.drawable.RippleDrawable ripple = new android.graphics.drawable.RippleDrawable(rippleColor, states, null);\n");
      }
      in.append(v).append(".setBackground(ripple);\n");
      in.append(v).append(".setClickable(true);\n");
      in.append(v).append(".setFocusable(true);\n");
      out.append(indent(in.toString(), 4));
      out.append("} else {\n");
      StringBuilder fb = new StringBuilder();
      drawable(fb, s, "gd", false);
      fb.append(background(s, v, "gd", helper));
      out.append(indent(fb.toString(), 4));
      out.append("}\n");
    } else {
      drawable(out, s, "gd", false);
      out.append(background(s, v, "gd", helper));
    }

    if (s.elevOn && !DesignState.blank(s.elev)) {
      out.append("\n").append(v).append(".setElevation(").append(f(DesignState.num(s.elev))).append(" * density);\n");
      String shadow = DesignState.cleanHex(s.elevColor, "");
      if (!shadow.isEmpty()) {
        out.append("if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {\n");
        out.append("    int shadowColor = Color.parseColor(\"")
            .append(DesignState.argbString(shadow, s.shadowOpacity)).append("\");\n");
        out.append("    ").append(v).append(".setOutlineAmbientShadowColor(shadowColor);\n");
        out.append("    ").append(v).append(".setOutlineSpotShadowColor(shadowColor);\n");
        out.append("}\n");
      }
    }

    if (s.padOn && (!DesignState.blank(s.padL) || !DesignState.blank(s.padT)
        || !DesignState.blank(s.padR) || !DesignState.blank(s.padB))) {
      out.append("\n").append(v).append(".setPadding(")
          .append(px(s.padL)).append(", ").append(px(s.padT)).append(", ")
          .append(px(s.padR)).append(", ").append(px(s.padB)).append(");\n");
    }

    boolean margins = s.marOn && (!DesignState.blank(s.marL) || !DesignState.blank(s.marT)
        || !DesignState.blank(s.marR) || !DesignState.blank(s.marB));
    if (s.dimOn || margins) {
      out.append("\nViewGroup.LayoutParams lp = ").append(v).append(".getLayoutParams();\n");
      out.append("if (lp != null) {\n");
      if (s.dimOn) {
        out.append("    lp.width = ").append(dimension(s.widthMode, s.widthDp)).append(";\n");
        out.append("    lp.height = ").append(dimension(s.heightMode, s.heightDp)).append(";\n");
      }
      if (margins) {
        out.append("    if (lp instanceof ViewGroup.MarginLayoutParams) {\n");
        out.append("        ((ViewGroup.MarginLayoutParams) lp).setMargins(")
            .append(px(s.marL)).append(", ").append(px(s.marT)).append(", ")
            .append(px(s.marR)).append(", ").append(px(s.marB)).append(");\n");
        out.append("    }\n");
      }
      out.append("    ").append(v).append(".setLayoutParams(lp);\n");
      out.append("}\n");
    }

    if (s.clickOn && s.clickType > 2) {
      out.append("\n// Click effect\n");
      out.append(v).append(".setClickable(true);\n");
      out.append(v).append(".setFocusable(true);\n");
      out.append(v).append(".setOnClickListener(new View.OnClickListener() {\n");
      out.append("    @Override\n");
      out.append("    public void onClick(final View v) {\n");
      out.append(clickEffectBody(s.clickType));
      out.append("    }\n");
      out.append("});\n");
    }

    if (helper[0]) {
      out.append("\n").append(SIDE_BORDER_HELPER);
    }
    return out.toString();
  }

  private static List<String> properties(DesignState s) {
    List<String> p = new ArrayList<>();
    p.add(s.fillType == 0 ? "solid color" : "gradient color");
    if (s.radiiDp() != null) p.add("corner radius");
    if (s.stroke(false) != null || s.rippleBorderOn) p.add("border stroke");
    if (s.dimOn) p.add("dimensions");
    if (s.elevOn && !DesignState.blank(s.elev)) p.add("elevation");
    if (s.padOn && (!DesignState.blank(s.padL) || !DesignState.blank(s.padT)
        || !DesignState.blank(s.padR) || !DesignState.blank(s.padB))) p.add("padding");
    if (s.marOn && (!DesignState.blank(s.marL) || !DesignState.blank(s.marT)
        || !DesignState.blank(s.marR) || !DesignState.blank(s.marB))) p.add("margin");
    if (s.hasClickEffect()) p.add("click effect");
    return p;
  }

  /** setBackground line(s) for the non-ripple path (and the pre-Lollipop fallback). */
  private static String background(DesignState s, String view, String drawableVar, boolean[] helper) {
    Stroke st = s.stroke(false);
    if (st != null && !st.uniform()) {
      helper[0] = true;
      return view + ".setBackground("
          + sideBorder(drawableVar, st.l, st.t, st.r, st.b, st.argb(), s.radiiDp()) + ");\n";
    }
    return view + ".setBackground(" + drawableVar + ");\n";
  }

  private static void drawable(StringBuilder sb, DesignState s, String var, boolean pressed) {
    sb.append("GradientDrawable ").append(var).append(" = new GradientDrawable();\n");
    sb.append(var).append(".setShape(GradientDrawable.RECTANGLE);\n");

    if (s.fillType == 0) {
      sb.append(var).append(".setColor(Color.parseColor(\"")
          .append(DesignState.argbString(s.solidColor, s.opacity)).append("\"));\n");
    } else {
      String c1 = DesignState.argbString(s.grad1, s.gradOp1);
      String c2 = DesignState.argbString(s.grad2, s.gradOp2);
      float ratio = s.gradRatio / 100f;
      if (ratio <= 0.005f) {
        sb.append(var).append(".setColor(Color.parseColor(\"").append(c2).append("\"));\n");
      } else if (ratio >= 0.995f) {
        sb.append(var).append(".setColor(Color.parseColor(\"").append(c1).append("\"));\n");
      } else {
        String col1 = "Color.parseColor(\"" + c1 + "\")";
        String col2 = "Color.parseColor(\"" + c2 + "\")";
        sb.append("if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {\n");
        sb.append("    ").append(var).append(".setColors(new int[] {").append(col1).append(", ")
            .append(col1).append(", ").append(col2).append("}, new float[] {0f, ")
            .append(f(ratio)).append(", 1f});\n");
        sb.append("} else {\n");
        sb.append("    ").append(var).append(".setColors(new int[] {").append(col1).append(", ")
            .append(col1).append(", ").append(col2).append("});\n");
        sb.append("    ").append(var).append(".setGradientCenter(").append(f(ratio)).append(", ")
            .append(f(ratio)).append(");\n");
        sb.append("}\n");
      }
      sb.append(var).append(".setOrientation(GradientDrawable.Orientation.")
          .append(s.orientation).append(");\n");
    }

    float[] radii = s.radiiDp();
    if (radii != null) {
      sb.append(var).append(".setCornerRadii(").append(radiiArray(radii)).append(");\n");
    }

    Stroke st = s.stroke(pressed);
    if (st != null && st.uniform()) {
      sb.append(var).append(".setStroke((int) (").append(f(st.l)).append(" * density), Color.parseColor(\"")
          .append(st.argb()).append("\"));\n");
    }
  }

  private static String sideBorder(String drawable, float l, float t, float r, float b, String argb, float[] radii) {
    return "new SideBorderDrawable(" + drawable + ", " + f(l) + " * density, " + f(t) + " * density, "
        + f(r) + " * density, " + f(b) + " * density, Color.parseColor(\"" + argb + "\"), "
        + (radii == null ? "null" : radiiArray(radii)) + ")";
  }

  private static String radiiArray(float[] r) {
    String tl = f(r[0]) + " * density", tr = f(r[1]) + " * density";
    String br = f(r[2]) + " * density", bl = f(r[3]) + " * density";
    return "new float[] {" + tl + ", " + tl + ", " + tr + ", " + tr + ", " + br + ", " + br + ", "
        + bl + ", " + bl + "}";
  }

  private static String px(String dp) {
    if (DesignState.blank(dp)) return "0";
    return "(int) (" + f(DesignState.num(dp)) + " * density)";
  }

  private static String dimension(int mode, String dp) {
    if (mode == 0) return "ViewGroup.LayoutParams.WRAP_CONTENT";
    if (mode == 1) return "ViewGroup.LayoutParams.MATCH_PARENT";
    float v = DesignState.blank(dp) ? 120f : DesignState.num(dp);
    return "(int) (" + f(v) + " * density)";
  }

  private static String f(float v) {
    if (v == Math.rint(v)) return ((int) v) + "f";
    return String.format(Locale.US, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "") + "f";
  }

  private static String indent(String code, int spaces) {
    StringBuilder pad = new StringBuilder();
    for (int i = 0; i < spaces; i++) pad.append(' ');
    String[] lines = code.split("\n", -1);
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < lines.length; i++) {
      if (!lines[i].isEmpty()) sb.append(pad).append(lines[i]);
      if (i < lines.length - 1) sb.append("\n");
    }
    return sb.toString();
  }

  private static String clickEffectBody(int type) {
    switch (type) {
      case 3:
        return anim("v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(100)",
            "v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();");
      case 4:
        return anim("v.animate().alpha(0.25f).setDuration(100)",
            "v.animate().alpha(1.0f).setDuration(120).start();");
      case 5:
        return "        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {\n"
            + "            v.animate().translationZ(24f * v.getResources().getDisplayMetrics().density).setDuration(100).withEndAction(new Runnable() {\n"
            + "                @Override\n"
            + "                public void run() {\n"
            + "                    v.animate().translationZ(0f).setDuration(120).start();\n"
            + "                }\n"
            + "            }).start();\n"
            + "        }\n";
      case 6:
        return anim("v.animate().alpha(0.5f).setDuration(80)",
            "v.animate().alpha(1.0f).setDuration(100).start();");
      case 7:
        return anim("v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(100)",
            "v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();");
      case 8:
        return anim("v.animate().translationY(-30f).scaleX(1.05f).scaleY(0.95f).setDuration(120)",
            "v.animate().translationY(0f).scaleX(1.0f).scaleY(1.0f).setDuration(150).start();");
      case 9:
        return "        v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);\n"
            + anim("v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60)",
                "v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80).start();");
      default:
        return "";
    }
  }

  private static String anim(String start, String end) {
    return "        " + start + ".withEndAction(new Runnable() {\n"
        + "            @Override\n"
        + "            public void run() {\n"
        + "                " + end + "\n"
        + "            }\n"
        + "        }).start();\n";
  }

  /** Paste-able helper used by the generated code when borders differ per side. */
  private static final String SIDE_BORDER_HELPER =
      "// ---- helper class (put it inside your Activity/Fragment, or in its own file) ----\n"
          + "private static class SideBorderDrawable extends android.graphics.drawable.Drawable {\n"
          + "    private final android.graphics.drawable.Drawable bg;\n"
          + "    private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);\n"
          + "    private final float wL, wT, wR, wB;\n"
          + "    private final float[] radii;\n"
          + "\n"
          + "    SideBorderDrawable(android.graphics.drawable.Drawable bg, float l, float t, float r, float b, int color, float[] radii) {\n"
          + "        this.bg = bg;\n"
          + "        this.wL = l; this.wT = t; this.wR = r; this.wB = b;\n"
          + "        this.radii = radii;\n"
          + "        paint.setColor(color);\n"
          + "        paint.setStyle(android.graphics.Paint.Style.FILL);\n"
          + "    }\n"
          + "\n"
          + "    @Override\n"
          + "    public void draw(android.graphics.Canvas canvas) {\n"
          + "        android.graphics.Rect bounds = getBounds();\n"
          + "        bg.setBounds(bounds);\n"
          + "        bg.draw(canvas);\n"
          + "        if (wL <= 0 && wT <= 0 && wR <= 0 && wB <= 0) return;\n"
          + "        canvas.save();\n"
          + "        android.graphics.RectF outer = new android.graphics.RectF(bounds);\n"
          + "        android.graphics.Path outerPath = new android.graphics.Path();\n"
          + "        android.graphics.Path innerPath = new android.graphics.Path();\n"
          + "        android.graphics.RectF inner = new android.graphics.RectF(bounds.left + wL, bounds.top + wT, bounds.right - wR, bounds.bottom - wB);\n"
          + "        if (radii != null && radii.length == 8) {\n"
          + "            outerPath.addRoundRect(outer, radii, android.graphics.Path.Direction.CW);\n"
          + "            float[] in = new float[8];\n"
          + "            float[] side = {wL, wL, wR, wR, wR, wR, wL, wL};\n"
          + "            for (int i = 0; i < 8; i++) in[i] = Math.max(0, radii[i] - side[i]);\n"
          + "            innerPath.addRoundRect(inner, in, android.graphics.Path.Direction.CW);\n"
          + "        } else {\n"
          + "            outerPath.addRect(outer, android.graphics.Path.Direction.CW);\n"
          + "            innerPath.addRect(inner, android.graphics.Path.Direction.CW);\n"
          + "        }\n"
          + "        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {\n"
          + "            canvas.clipOutPath(innerPath);\n"
          + "        } else {\n"
          + "            canvas.clipPath(innerPath, android.graphics.Region.Op.DIFFERENCE);\n"
          + "        }\n"
          + "        canvas.drawPath(outerPath, paint);\n"
          + "        canvas.restore();\n"
          + "    }\n"
          + "\n"
          + "    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); bg.setAlpha(alpha); }\n"
          + "    @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); bg.setColorFilter(cf); }\n"
          + "    @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }\n"
          + "}\n";
}
