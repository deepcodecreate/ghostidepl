package ir.hanzodev1375.javaicons;

/** One resource reference found in the document, resolved to what the editor should draw. */
public final class ResInlay {

  public static final int ICON = 1;
  public static final int COLOR = 2;
  public static final int TEXT = 3;

  public final int kind;
  public final int offset;
  public final String iconPath;
  public final String text;
  public final int color;

  private ResInlay(int kind, int offset, String iconPath, String text, int color) {
    this.kind = kind;
    this.offset = offset;
    this.iconPath = iconPath;
    this.text = text;
    this.color = color;
  }

  static ResInlay icon(int offset, String path) {
    return new ResInlay(ICON, offset, path, null, 0);
  }

  static ResInlay color(int offset, int argb) {
    return new ResInlay(COLOR, offset, null, null, argb);
  }

  static ResInlay text(int offset, String value) {
    return new ResInlay(TEXT, offset, null, value, 0);
  }
}
