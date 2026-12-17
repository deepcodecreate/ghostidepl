package ir.ghostide.uistudio.ui;

import java.util.ArrayList;
import java.util.List;

/** The 30 ready-made styles and their categories (same data as the original UI Designer app). */
final class Templates {

  static final class T {
    final String name, view, solid, g1, g2, radius, strokeW, strokeColor, elev, elevColor;
    final int fill, opacity;

    T(String name, String view, int fill, String solid, int opacity, String g1, String g2, String radius,
      String strokeW, String strokeColor, String elev, String elevColor) {
      this.name = name; this.view = view; this.fill = fill; this.solid = solid; this.opacity = opacity;
      this.g1 = g1; this.g2 = g2; this.radius = radius; this.strokeW = strokeW; this.strokeColor = strokeColor;
      this.elev = elev; this.elevColor = elevColor;
    }
  }

  static final String[] CATEGORY_NAMES = {"All", "Gradients", "Neon", "Glass & Modern", "Solid & Cards"};

  static final T[] ALL = {
    new T("Material 3 FAB Pill", "btnMaterialPill", 0, "#6750A4", -1, "", "", "28", "", "", "6", "#44000000"),
    new T("Neumorphic Soft Card", "cardNeumorph", 0, "#1E1E1E", -1, "", "", "20", "2", "#2C2C2C", "10", "#000000"),
    new T("Cyberpunk Neon Matrix", "btnCyberMatrix", 0, "#0A0A12", -1, "", "", "8", "2", "#00E676", "12", "#00E676"),
    new T("Sunset Horizon Gradient", "cardSunsetHoriz", 1, "", -1, "#FF5722", "#FFEB3B", "16", "", "", "6", "#55000000"),
    new T("Glassmorphism Frosted Panel", "panelGlassFrost", 0, "#33FFFFFF", 65, "", "", "22", "1", "#88FFFFFF", "4", "#22000000"),
    new T("Royal Gold Bullion", "cardGoldBullion", 0, "#D4AF37", -1, "", "", "12", "2", "#FFF8E1", "8", "#B78103"),
    new T("Electric Indigo Pill", "btnElectricIndigo", 0, "#3F51B5", -1, "", "", "32", "1", "#C5CAE9", "6", "#3F51B5"),
    new T("Minimalist Hollow Outline", "boxMinimalOutline", 0, "#00000000", 0, "", "", "14", "2", "#FFFFFF", "", ""),
    new T("Crimson Alert Banner", "bannerCrimsonAlert", 0, "#D32F2F", -1, "", "", "10", "1", "#FF8A80", "8", "#B71C1C"),
    new T("Deep Ocean Abyssal Gradient", "cardAbyssalOcean", 1, "", -1, "#00BCD4", "#303F9F", "18", "", "", "6", "#33000000"),
    new T("Mint Fresh Bio Card", "cardMintFresh", 0, "#009688", -1, "", "", "16", "1", "#E0F2F1", "4", "#004D40"),
    new T("Hot Magenta Sparkle", "btnHotMagenta", 0, "#F50057", -1, "", "", "24", "", "", "10", "#F50057"),
    new T("Midnight Slate Minimal", "cardMidnightSlate", 0, "#121212", -1, "", "", "12", "1", "#333333", "3", "#000000"),
    new T("Retro Vintage Sunset", "cardVintageSunset", 1, "", -1, "#FF9800", "#E91E63", "14", "2", "#FFE0B2", "", ""),
    new T("Emerald Forest Tile", "tileEmeraldForest", 1, "", -1, "#4CAF50", "#1B5E20", "16", "", "", "6", "#003300"),
    new T("Arctic Frost Panel", "panelArcticFrost", 0, "#03A9F4", 45, "", "", "20", "1", "#B3E5FC", "", ""),
    new T("Vibrant Coral Button", "btnVibrantCoral", 0, "#FF6F61", -1, "", "", "26", "", "", "5", "#BF360C"),
    new T("Neon Cyan Cyber Badge", "badgeNeonCyan", 0, "#111111", -1, "", "", "10", "2", "#00E5FF", "8", "#00E5FF"),
    new T("Pastel Lavender Dream", "cardLavenderDream", 0, "#E1BEE7", -1, "", "", "18", "", "", "4", "#4A148C"),
    new T("Golden Hour Luxe Card", "cardGoldenHour", 1, "", -1, "#FFC107", "#FF5722", "16", "", "", "8", "#FF8F00"),
    new T("Graphite Tech Pod", "podGraphiteTech", 0, "#212121", -1, "", "", "12", "2", "#757575", "6", "#000000"),
    new T("Cherry Blossom Pill", "pillCherryBlossom", 0, "#F8BBD0", -1, "", "", "30", "", "", "4", "#880E4F"),
    new T("Deep Space Nebula", "cardSpaceNebula", 1, "", -1, "#651FFF", "#F50057", "20", "", "", "10", "#311B92"),
    new T("Solar Flare Badge", "badgeSolarFlare", 0, "#FF5722", -1, "", "", "8", "2", "#FFEB3B", "6", "#E65100"),
    new T("Aquamarine Lagoon Gradient", "cardAquamarineLagoon", 1, "", -1, "#00E676", "#00BCD4", "16", "", "", "5", "#004D40"),
    new T("Toxic Lime Hazard", "alertToxicLime", 0, "#1A1A1A", -1, "", "", "12", "2", "#CDDC39", "8", "#CDDC39"),
    new T("Amethyst Royal Gradient", "cardAmethystRoyal", 1, "", -1, "#9C27B0", "#3F51B5", "16", "", "", "6", "#4A148C"),
    new T("Coffee Mocha Tile", "tileCoffeeMocha", 0, "#795548", -1, "", "", "14", "1", "#D7CCC8", "5", "#3E2723"),
    new T("Pearl White Minimal", "cardPearlWhite", 0, "#FFFFFF", -1, "", "", "16", "1", "#E0E0E0", "4", "#BDBDBD"),
    new T("Blood Moon Gradient", "cardBloodMoon", 1, "", -1, "#B71C1C", "#000000", "16", "", "", "8", "#500000"),
  };

  /** Names per category; index 0 is "All". */
  static final String[][] CATEGORIES = {
    {"Material 3 FAB Pill", "Neumorphic Soft Card", "Cyberpunk Neon Matrix", "Sunset Horizon Gradient", "Glassmorphism Frosted Panel", "Royal Gold Bullion", "Electric Indigo Pill", "Minimalist Hollow Outline", "Crimson Alert Banner", "Deep Ocean Abyssal Gradient", "Mint Fresh Bio Card", "Hot Magenta Sparkle", "Midnight Slate Minimal", "Retro Vintage Sunset", "Emerald Forest Tile", "Arctic Frost Panel", "Vibrant Coral Button", "Neon Cyan Cyber Badge", "Pastel Lavender Dream", "Golden Hour Luxe Card", "Graphite Tech Pod", "Cherry Blossom Pill", "Deep Space Nebula", "Solar Flare Badge", "Aquamarine Lagoon Gradient", "Toxic Lime Hazard", "Amethyst Royal Gradient", "Coffee Mocha Tile", "Pearl White Minimal", "Blood Moon Gradient"},
    {"Sunset Horizon Gradient", "Deep Ocean Abyssal Gradient", "Retro Vintage Sunset", "Emerald Forest Tile", "Golden Hour Luxe Card", "Deep Space Nebula", "Aquamarine Lagoon Gradient", "Amethyst Royal Gradient", "Blood Moon Gradient"},
    {"Cyberpunk Neon Matrix", "Hot Magenta Sparkle", "Neon Cyan Cyber Badge", "Toxic Lime Hazard"},
    {"Glassmorphism Frosted Panel", "Minimalist Hollow Outline", "Arctic Frost Panel", "Vibrant Coral Button"},
    {"Material 3 FAB Pill", "Neumorphic Soft Card", "Royal Gold Bullion", "Electric Indigo Pill", "Crimson Alert Banner", "Mint Fresh Bio Card", "Midnight Slate Minimal", "Graphite Tech Pod", "Coffee Mocha Tile", "Pearl White Minimal"},
  };

  static T byName(String name) {
    for (T t : ALL) if (t.name.equals(name)) return t;
    return null;
  }

  static List<String> filter(int category, String query) {
    List<String> out = new ArrayList<>();
    String q = query == null ? "" : query.toLowerCase().trim();
    for (String n : CATEGORIES[category]) {
      if (q.isEmpty() || n.toLowerCase().contains(q)) out.add(n);
    }
    return out;
  }

  private Templates() {}
}
