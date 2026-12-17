package ir.ghostide.uistudio.model;

public final class ViewSpec {

  public String viewType = "LinearLayout";
  public String viewId = "my_view";
  public String text = "Hello";
  public String width = "match_parent";
  public String height = "wrap_content";
  public String orientation = "vertical";
  public ColorRole fill = ColorRole.SURFACE_CONTAINER;
  public ColorRole textColor = ColorRole.ON_SURFACE;
  public boolean gradient = false;
  public float radiusDp = 12f;
  public float strokeDp = 0f;
  public float paddingDp = 16f;
  public float marginDp = 8f;

  public boolean hasFill() {
    return fill != null && fill != ColorRole.NONE;
  }

  public boolean isContainer() {
    return "LinearLayout".equals(viewType) || "FrameLayout".equals(viewType);
  }

  public boolean hasText() {
    return "TextView".equals(viewType)
        || "Button".equals(viewType)
        || "EditText".equals(viewType);
  }

  public String cleanId() {
    String id = viewId == null ? "" : viewId.trim();
    if (id.isEmpty()) id = "my_view";
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < id.length(); i++) {
      char c = id.charAt(i);
      out.append(Character.isLetterOrDigit(c) ? c : '_');
    }
    if (Character.isDigit(out.charAt(0))) out.insert(0, 'v');
    return out.toString();
  }

  public String className() {
    String id = cleanId();
    return Character.toUpperCase(id.charAt(0)) + id.substring(1) + "View";
  }

  public Integer widthLiteral() {
    return dimension(width);
  }

  public Integer heightLiteral() {
    return dimension(height);
  }

  private static Integer dimension(String value) {
    if (value == null) return null;
    if (value.endsWith("dp")) {
      String num = value.substring(0, value.length() - 2).trim();
      try {
        return Math.round(Float.parseFloat(num));
      } catch (NumberFormatException ignored) {
        return null;
      }
    }
    return null;
  }
}
