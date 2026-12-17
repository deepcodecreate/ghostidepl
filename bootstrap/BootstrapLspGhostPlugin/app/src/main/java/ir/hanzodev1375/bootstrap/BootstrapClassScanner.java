package ir.hanzodev1375.bootstrap;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns Bootstrap class names found inside class="..." attributes into {@link BootstrapIconHint}s. */
final class BootstrapClassScanner {

  private static final Pattern CLASS_ATTR =
      Pattern.compile("(?i)\\bclass\\s*=\\s*([\"'])([^\"']*)\\1");

  private BootstrapClassScanner() {}

  static void scan(String text, Set<String> names, List<BootstrapIconHint> out) {
    if (text == null || text.isEmpty() || names.isEmpty()) return;

    Matcher attr = CLASS_ATTR.matcher(text);
    while (attr.find()) {
      String value = attr.group(2);
      int base = attr.start(2);
      int i = 0;
      while (i < value.length()) {
        while (i < value.length() && Character.isWhitespace(value.charAt(i))) i++;
        int start = i;
        while (i < value.length() && !Character.isWhitespace(value.charAt(i))) i++;
        if (i == start) break;

        String token = value.substring(start, i);
        if (names.contains(token)) {
          out.add(new BootstrapIconHint(base + i));
        }
      }
    }
  }
}
