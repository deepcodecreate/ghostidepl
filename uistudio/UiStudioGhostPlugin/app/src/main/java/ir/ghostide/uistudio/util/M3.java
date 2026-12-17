package ir.ghostide.uistudio.util;

import ir.theme.M3Theme;

public final class M3 {

  private M3() {}

  public static final String[] FILL_LABELS = {
    "None",
    "Surface",
    "Surface Container",
    "Surface Container High",
    "Surface Container Low",
    "Primary Container",
    "Secondary Container",
    "Tertiary Container",
    "Error Container",
    "Primary"
  };

  public static final String[] FILL_ROLES = {
    null,
    "surface",
    "surfaceContainer",
    "surfaceContainerHigh",
    "surfaceContainerLow",
    "primaryContainer",
    "secondaryContainer",
    "tertiaryContainer",
    "errorContainer",
    "primary"
  };

  public static final String[] TEXT_LABELS = {
    "On Surface",
    "On Surface Variant",
    "On Primary Container",
    "Primary",
    "Secondary",
    "Error",
    "On Error Container"
  };

  public static final String[] TEXT_ROLES = {
    "onSurface",
    "onSurfaceVariant",
    "onPrimaryContainer",
    "primary",
    "secondary",
    "error",
    "onErrorContainer"
  };

  public static Integer resolve(String role) {
    if (role == null) return null;
    switch (role) {
      case "surface":
        return M3Theme.surface();
      case "surfaceContainer":
        return M3Theme.surfaceContainer();
      case "surfaceContainerHigh":
        return M3Theme.surfaceContainerHigh();
      case "surfaceContainerLow":
        return M3Theme.surfaceContainerLow();
      case "primary":
        return M3Theme.primary();
      case "primaryContainer":
        return M3Theme.primaryContainer();
      case "secondary":
        return M3Theme.secondary();
      case "secondaryContainer":
        return M3Theme.secondaryContainer();
      case "tertiary":
        return M3Theme.tertiary();
      case "tertiaryContainer":
        return M3Theme.tertiaryContainer();
      case "error":
        return M3Theme.error();
      case "errorContainer":
        return M3Theme.errorContainer();
      case "onSurface":
        return M3Theme.onSurface();
      case "onSurfaceVariant":
        return M3Theme.onSurfaceVariant();
      case "onPrimaryContainer":
        return M3Theme.onPrimaryContainer();
      case "onErrorContainer":
        return M3Theme.onErrorContainer();
      case "outline":
        return M3Theme.outline();
      case "outlineVariant":
        return M3Theme.outlineVariant();
      default:
        return M3Theme.surface();
    }
  }

  public static int intOr(Integer color, int fallback) {
    return color != null ? color : fallback;
  }

  public static String hex(Integer color, int fallback) {
    return String.format("#%06X", 0xFFFFFF & intOr(color, fallback));
  }

  public static String argb(Integer color, int fallback) {
    return String.format("#%08X", intOr(color, fallback));
  }
}
