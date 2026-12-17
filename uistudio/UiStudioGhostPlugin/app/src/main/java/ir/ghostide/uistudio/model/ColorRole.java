package ir.ghostide.uistudio.model;

import ir.theme.M3Theme;

/**
 * Every color in the plugin comes from here, and every role reads straight from {@link M3Theme}
 * at the moment {@link #color()} is called, so the panel, the preview and the generated code
 * always follow the theme that is active in the IDE right now.
 *
 * <p>The ARGB constants are only a safety net for the case where M3Theme has no theme yet
 * (it returns null). They always have full alpha, so a missing theme can never produce
 * invisible text or backgrounds.
 */
public enum ColorRole {
  NONE("None", 0x00000000),

  SURFACE("Surface", 0xFF141218),
  SURFACE_CONTAINER_LOWEST("Surface Container Lowest", 0xFF0F0D13),
  SURFACE_CONTAINER_LOW("Surface Container Low", 0xFF1D1B20),
  SURFACE_CONTAINER("Surface Container", 0xFF211F26),
  SURFACE_CONTAINER_HIGH("Surface Container High", 0xFF2B2930),
  SURFACE_CONTAINER_HIGHEST("Surface Container Highest", 0xFF36343B),

  PRIMARY("Primary", 0xFFD0BCFF),
  PRIMARY_CONTAINER("Primary Container", 0xFF4F378B),
  SECONDARY("Secondary", 0xFFCCC2DC),
  SECONDARY_CONTAINER("Secondary Container", 0xFF4A4458),
  TERTIARY("Tertiary", 0xFFEFB8C8),
  TERTIARY_CONTAINER("Tertiary Container", 0xFF633B48),
  ERROR("Error", 0xFFF2B8B5),
  ERROR_CONTAINER("Error Container", 0xFF8C1D18),

  ON_SURFACE("On Surface", 0xFFE6E0E9),
  ON_SURFACE_VARIANT("On Surface Variant", 0xFFCAC4D0),
  ON_PRIMARY("On Primary", 0xFF381E72),
  ON_PRIMARY_CONTAINER("On Primary Container", 0xFFEADDFF),
  ON_SECONDARY_CONTAINER("On Secondary Container", 0xFFE8DEF8),
  ON_TERTIARY_CONTAINER("On Tertiary Container", 0xFFFFD8E4),
  ON_ERROR_CONTAINER("On Error Container", 0xFFF9DEDC),

  OUTLINE("Outline", 0xFF938F99),
  OUTLINE_VARIANT("Outline Variant", 0xFF49454F);

  /** Choices for the "Fill color" dropdown. */
  public static final ColorRole[] FILLS = {
    NONE,
    SURFACE,
    SURFACE_CONTAINER,
    SURFACE_CONTAINER_HIGH,
    SURFACE_CONTAINER_LOW,
    PRIMARY_CONTAINER,
    SECONDARY_CONTAINER,
    TERTIARY_CONTAINER,
    ERROR_CONTAINER,
    PRIMARY,
    SECONDARY,
    TERTIARY
  };

  /** Choices for the "Text color" dropdown. */
  public static final ColorRole[] TEXTS = {
    ON_SURFACE,
    ON_SURFACE_VARIANT,
    ON_PRIMARY,
    ON_PRIMARY_CONTAINER,
    ON_SECONDARY_CONTAINER,
    ON_TERTIARY_CONTAINER,
    PRIMARY,
    SECONDARY,
    TERTIARY,
    ERROR,
    ON_ERROR_CONTAINER
  };

  public final String label;
  private final int fallback;

  ColorRole(String label, int fallback) {
    this.label = label;
    this.fallback = fallback;
  }

  /** Current color of this role, read directly from M3Theme. Never transparent by accident. */
  public int color() {
    Integer c = raw();
    return c != null ? c : fallback;
  }

  /** {@code #RRGGBB} form for generated XML text colors. */
  public String hex() {
    return String.format("#%06X", 0xFFFFFF & color());
  }

  /** {@code #AARRGGBB} form for generated XML shapes. */
  public String argb() {
    return String.format("#%08X", color());
  }

  private Integer raw() {
    switch (this) {
      case SURFACE:
        return M3Theme.surface();
      case SURFACE_CONTAINER_LOWEST:
        return M3Theme.surfaceContainerLowest();
      case SURFACE_CONTAINER_LOW:
        return M3Theme.surfaceContainerLow();
      case SURFACE_CONTAINER:
        return M3Theme.surfaceContainer();
      case SURFACE_CONTAINER_HIGH:
        return M3Theme.surfaceContainerHigh();
      case SURFACE_CONTAINER_HIGHEST:
        return M3Theme.surfaceContainerHighest();
      case PRIMARY:
        return M3Theme.primary();
      case PRIMARY_CONTAINER:
        return M3Theme.primaryContainer();
      case SECONDARY:
        return M3Theme.secondary();
      case SECONDARY_CONTAINER:
        return M3Theme.secondaryContainer();
      case TERTIARY:
        return M3Theme.tertiary();
      case TERTIARY_CONTAINER:
        return M3Theme.tertiaryContainer();
      case ERROR:
        return M3Theme.error();
      case ERROR_CONTAINER:
        return M3Theme.errorContainer();
      case ON_SURFACE:
        return M3Theme.onSurface();
      case ON_SURFACE_VARIANT:
        return M3Theme.onSurfaceVariant();
      case ON_PRIMARY:
        return M3Theme.onPrimary();
      case ON_PRIMARY_CONTAINER:
        return M3Theme.onPrimaryContainer();
      case ON_SECONDARY_CONTAINER:
        return M3Theme.onSecondaryContainer();
      case ON_TERTIARY_CONTAINER:
        return M3Theme.onTertiaryContainer();
      case ON_ERROR_CONTAINER:
        return M3Theme.onErrorContainer();
      case OUTLINE:
        return M3Theme.outline();
      case OUTLINE_VARIANT:
        return M3Theme.outlineVariant();
      case NONE:
      default:
        return null;
    }
  }

  public static String[] labels(ColorRole[] roles) {
    String[] out = new String[roles.length];
    for (int i = 0; i < roles.length; i++) out[i] = roles[i].label;
    return out;
  }

  public static ColorRole fromLabel(ColorRole[] roles, String label, ColorRole fallback) {
    for (ColorRole r : roles) {
      if (r.label.equals(label)) return r;
    }
    return fallback;
  }
}
