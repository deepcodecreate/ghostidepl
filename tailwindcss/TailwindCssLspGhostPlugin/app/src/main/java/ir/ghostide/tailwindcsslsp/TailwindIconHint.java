package ir.ghostide.tailwindcsslsp;

/** A Tailwind class name found in the document and the offset its icon is anchored to. */
public final class TailwindIconHint {

  public static final String TYPE = "ghost.tailwindicon";

  public final int offset;

  public TailwindIconHint(int offset) {
    this.offset = offset;
  }
}
