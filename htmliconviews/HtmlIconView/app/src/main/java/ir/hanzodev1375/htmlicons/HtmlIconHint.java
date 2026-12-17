package ir.hanzodev1375.htmlicons;

/** A local image reference in the document and the offset its preview is anchored to. */
public final class HtmlIconHint {

  public static final String TYPE = "ghost.htmlicon";

  public final int offset;
  public final String path;

  public HtmlIconHint(int offset, String path) {
    this.offset = offset;
    this.path = path;
  }
}
