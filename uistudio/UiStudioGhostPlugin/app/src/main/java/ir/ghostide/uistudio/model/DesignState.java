package ir.ghostide.uistudio.model;

import java.util.Locale;

/**
 * Plain snapshot of every control in the designer. No Android classes in here on purpose: the
 * preview renderer and the code generators both read from this one object, so what you see in
 * the preview is exactly what the generated Java / XML describes.
 */
public final class DesignState {

  public String viewName = "linear1";

  /** 0 = solid, 1 = gradient. */
  public int fillType = 0;

  public String solidColor = "#2196F3";
  public int opacity = 100;

  public String grad1 = "#2196F3";
  public String grad2 = "#1976D2";
  public int gradOp1 = 100;
  public int gradOp2 = 100;
  public int gradRatio = 50;
  /** GradientDrawable.Orientation name. */
  public String orientation = "LEFT_RIGHT";

  public boolean radiusOn;
  public String radiusAll = "", tl = "", tr = "", br = "", bl = "";

  public boolean strokeOn;
  public String strokeW = "";
  public String strokeColor = "#FFFFFF";
  public int strokeOpacity = 100;
  public String sL = "", sT = "", sR = "", sB = "";

  public boolean dimOn;
  /** 0 = wrap_content, 1 = match_parent, 2 = custom dp. */
  public int widthMode = 0;
  public int heightMode = 0;
  public String widthDp = "", heightDp = "";

  public boolean elevOn;
  public String elev = "";
  public String elevColor = "#000000";
  public int shadowOpacity = 100;

  public boolean padOn;
  public String padL = "", padT = "", padR = "", padB = "";

  public boolean marOn;
  public String marL = "", marT = "", marR = "", marB = "";

  public boolean clickOn;
  /** 0 none, 1 ripple bounded, 2 ripple borderless, 3..9 animations. */
  public int clickType = 0;

  public String rippleColor = "#40FFFFFF";
  public int rippleOpacity = 25;
  public boolean rippleBorderOn;
  public String rippleBorderW = "";
  public String rippleBorderColor = "";
  public int rippleBorderOpacity = 100;

  // ------------------------------------------------------------------ helpers

  public static boolean blank(String s) {
    return s == null || s.trim().isEmpty();
  }

  /** "#RRGGBB" / "#AARRGGBB" (leading # optional). Anything else gives {@code def}. */
  public static String cleanHex(String input, String def) {
    if (input == null) return def;
    String h = input.trim();
    if (h.isEmpty()) return def;
    if (!h.startsWith("#")) h = "#" + h;
    if (h.matches("#[0-9A-Fa-f]{6}") || h.matches("#[0-9A-Fa-f]{8}")) return h.toUpperCase(Locale.US);
    return def;
  }

  /** The color of {@code hex} with its alpha replaced by {@code percent} (0-100). */
  public static int colorWithOpacity(String hex, int percent) {
    String h = cleanHex(hex, "#FFFFFF");
    long v = Long.parseLong(h.substring(1), 16);
    int rgb = (int) (v & 0xFFFFFF);
    int a = Math.max(0, Math.min(100, percent)) * 255 / 100;
    return (a << 24) | rgb;
  }

  /** {@code #AARRGGBB}, or the typed {@code #RRGGBB} when nothing was changed. */
  public static String argbString(String hex, int percent) {
    String h = cleanHex(hex, "#FFFFFF");
    if (percent >= 100 && h.length() == 7) return h;
    return String.format(Locale.US, "#%08X", colorWithOpacity(h, percent));
  }

  public static float num(String s) {
    if (s == null) return 0f;
    String t = s.trim();
    if (t.isEmpty()) return 0f;
    try {
      float f = Float.parseFloat(t);
      return Float.isNaN(f) || Float.isInfinite(f) ? 0f : f;
    } catch (NumberFormatException e) {
      return 0f;
    }
  }

  /** {tl, tr, br, bl} in dp, or null when corners are off / all zero. */
  public float[] radiiDp() {
    if (!radiusOn) return null;
    float a = num(tl), b = num(tr), c = num(br), d = num(bl);
    if (a > 0 || b > 0 || c > 0 || d > 0) return new float[] {a, b, c, d};
    return null;
  }

  /** One resolved border. Widths in dp. */
  public static final class Stroke {
    public float l, t, r, b;
    public String hex;
    public int opacity;

    public boolean uniform() {
      return l == t && t == r && r == b;
    }

    public String argb() {
      return argbString(hex, opacity);
    }
  }

  /**
   * The border to draw, or null for none. {@code pressedRipple} selects the ripple-border variant
   * that is only used for the pressed state of a bounded ripple.
   */
  public Stroke stroke(boolean pressedRipple) {
    boolean usingRb = rippleBorderOn && clickType == 1 && pressedRipple;
    if (!strokeOn && !usingRb) return null;

    String w = usingRb ? (blank(rippleBorderW) ? "2" : rippleBorderW.trim()) : (blank(strokeW) ? "2" : strokeW.trim());
    Stroke s = new Stroke();
    s.hex = cleanHex(usingRb && !blank(rippleBorderColor) ? rippleBorderColor : strokeColor, "#FFFFFF");
    s.opacity = usingRb ? rippleBorderOpacity : strokeOpacity;
    float all = num(w);
    s.l = usingRb || blank(sL) ? all : num(sL);
    s.t = usingRb || blank(sT) ? all : num(sT);
    s.r = usingRb || blank(sR) ? all : num(sR);
    s.b = usingRb || blank(sB) ? all : num(sB);
    if (s.l <= 0 && s.t <= 0 && s.r <= 0 && s.b <= 0) return null;
    return s;
  }

  /** Ripple-border width in dp (only meaningful when rippleBorderOn). */
  public float rippleBorderWidthDp() {
    return blank(rippleBorderW) ? 2f : num(rippleBorderW);
  }

  public String rippleBorderHex() {
    return cleanHex(!blank(rippleBorderColor) ? rippleBorderColor : strokeColor, "#FFFFFF");
  }

  public boolean hasClickEffect() {
    return clickOn && clickType > 0;
  }

  /** Java identifier / file name derived from the view name. */
  public String cleanName() {
    String id = viewName == null ? "" : viewName.trim();
    if (id.isEmpty()) id = "linear1";
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < id.length(); i++) {
      char c = id.charAt(i);
      out.append(Character.isLetterOrDigit(c) || c == '_' ? c : '_');
    }
    if (Character.isDigit(out.charAt(0))) out.insert(0, 'v');
    return out.toString();
  }
}
