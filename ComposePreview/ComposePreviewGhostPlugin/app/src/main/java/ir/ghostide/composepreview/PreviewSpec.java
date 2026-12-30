package ir.ghostide.composepreview;

final class PreviewSpec {
  final String functionName;
  final String displayName;
  final int widthDp;
  final int heightDp;
  final boolean showBackground;
  final Integer backgroundColor;

  PreviewSpec(
      String functionName,
      String displayName,
      int widthDp,
      int heightDp,
      boolean showBackground,
      Integer backgroundColor) {
    this.functionName = functionName;
    this.displayName = displayName == null || displayName.isEmpty() ? functionName : displayName;
    this.widthDp = widthDp;
    this.heightDp = heightDp;
    this.showBackground = showBackground;
    this.backgroundColor = backgroundColor;
  }
}
