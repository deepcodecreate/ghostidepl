package ir.ghostide.exoplayer;

import java.util.Locale;

/** Tiny two-language string helper (English / Persian). No Android resources needed. */
final class S {
  private static final boolean FA = "fa".equals(Locale.getDefault().getLanguage());

  private S() {}

  static String t(String en, String fa) {
    return FA ? fa : en;
  }

  static boolean isFa() {
    return FA;
  }
}
