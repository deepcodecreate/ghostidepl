package ir.ghostide.uistudio.ui;

/** The color presets of the original UI Designer app. */
final class ColorPresets {

  static final class Preset {
    final String name, hex;
    Preset(String name, String hex) { this.name = name; this.hex = hex; }
  }

  static final Preset[] ALL = {
    new Preset("Crimson Red", "#F44336"),
    new Preset("Pink Rose", "#E91E63"),
    new Preset("Purple Violet", "#9C27B0"),
    new Preset("Deep Purple", "#673AB7"),
    new Preset("Indigo Royal", "#3F51B5"),
    new Preset("Material Blue", "#2196F3"),
    new Preset("Light Blue Sky", "#03A9F4"),
    new Preset("Cyan Ocean", "#00BCD4"),
    new Preset("Teal Mint", "#009688"),
    new Preset("Emerald Green", "#4CAF50"),
    new Preset("Light Green Leaf", "#8BC34A"),
    new Preset("Lime Glow", "#CDDC39"),
    new Preset("Sunny Yellow", "#FFEB3B"),
    new Preset("Amber Gold", "#FFC107"),
    new Preset("Vibrant Orange", "#FF9800"),
    new Preset("Deep Orange Flame", "#FF5722"),
    new Preset("Chocolate Brown", "#795548"),
    new Preset("Cool Grey", "#9E9E9E"),
    new Preset("Blue Grey", "#607D8B"),
    new Preset("Pure White", "#FFFFFF"),
    new Preset("Deep Black", "#000000"),
    new Preset("Neon Cyan", "#00E5FF"),
    new Preset("Neon Green", "#00E676"),
    new Preset("Neon Pink", "#F50057"),
    new Preset("Electric Purple", "#651FFF"),
    new Preset("Sunset Coral", "#FF6F61"),
    new Preset("Gold Metallic", "#D4AF37"),
    new Preset("Slate Dark", "#1E1E2F"),
    new Preset("Charcoal", "#222222"),
    new Preset("Pastel Lavender", "#E1BEE7"),
    new Preset("Pastel Peach", "#FFE0B2"),
    new Preset("Pastel Mint", "#C8E6C9"),
    new Preset("Modern Blue", "#3B82F6"),
    new Preset("Modern Indigo", "#6366F1"),
    new Preset("Modern Violet", "#8B5CF6"),
    new Preset("Modern Emerald", "#10B981"),
    new Preset("Modern Amber", "#F59E0B"),
    new Preset("Modern Rose", "#F43F5E"),
    new Preset("Modern Cyan", "#06B6D4"),
    new Preset("Slate Surface", "#0F172A"),
    new Preset("Card Elevated", "#1E293B"),
    new Preset("Dark Theme (#1A1A1A)", "#1A1A1A"),
    new Preset("Pure White (#FFFFFF)", "#FFFFFF"),
    new Preset("Light Gray (#F5F5F5)", "#F5F5F5"),
    new Preset("Slate Dark (#1E1E2F)", "#1E1E2F"),
  };

  private ColorPresets() {}
}
