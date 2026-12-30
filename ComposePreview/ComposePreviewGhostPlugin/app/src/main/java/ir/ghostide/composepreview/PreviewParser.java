package ir.ghostide.composepreview;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PreviewParser {
  private static final Pattern PREVIEW_ANNOTATION = Pattern.compile("@Preview\\b");
  private static final Pattern FUN_PATTERN =
      Pattern.compile("\\bfun\\s+(?:<[^>]*>\\s*)?(?:[A-Za-z_][\\w.]*\\.)?([A-Za-z_]\\w*)\\s*\\(");
  private static final Pattern NAME_PATTERN = Pattern.compile("\\bname\\s*=\\s*\"([^\"]*)\"");
  private static final Pattern WIDTH_PATTERN = Pattern.compile("\\bwidthDp\\s*=\\s*(\\d+)");
  private static final Pattern HEIGHT_PATTERN = Pattern.compile("\\bheightDp\\s*=\\s*(\\d+)");
  private static final Pattern SHOW_BG_PATTERN = Pattern.compile("\\bshowBackground\\s*=\\s*true");
  private static final Pattern BG_COLOR_PATTERN =
      Pattern.compile("\\bbackgroundColor\\s*=\\s*0x([0-9A-Fa-f]+)");

  private PreviewParser() {}

  static boolean hasPreview(String source) {
    if (source == null) return false;
    String clean = stripComments(source);
    return PREVIEW_ANNOTATION.matcher(clean).find()
        && Pattern.compile("@Composable\\b").matcher(clean).find();
  }

  static List<PreviewSpec> parse(String source) {
    List<PreviewSpec> result = new ArrayList<>();
    if (source == null) return result;
    String clean = stripComments(source);
    Matcher matcher = PREVIEW_ANNOTATION.matcher(clean);
    while (matcher.find()) {
      int annotationStart = matcher.start();
      int annotationEnd = matcher.end();
      int cursor = annotationEnd;
      while (cursor < clean.length() && Character.isWhitespace(clean.charAt(cursor))) cursor++;
      String params = "";
      if (cursor < clean.length() && clean.charAt(cursor) == '(') {
        int close = findMatchingParen(clean, cursor);
        if (close < 0) continue;
        params = clean.substring(cursor + 1, close);
        annotationEnd = close + 1;
      }
      Matcher funMatcher = FUN_PATTERN.matcher(clean);
      funMatcher.region(annotationEnd, clean.length());
      if (!funMatcher.find()) continue;
      int funStart = funMatcher.start();
      int nextPreview = clean.indexOf("@Preview", annotationEnd);
      if (nextPreview >= 0 && nextPreview < funStart) continue;
      if (hasBindingBoundary(clean, annotationEnd, funStart)) continue;
      String functionName = funMatcher.group(1);
      result.add(buildSpec(functionName, params));
    }
    return result;
  }

  private static PreviewSpec buildSpec(String functionName, String params) {
    String name = null;
    int widthDp = 0;
    int heightDp = 0;
    boolean showBackground = false;
    Integer backgroundColor = null;

    Matcher m = NAME_PATTERN.matcher(params);
    if (m.find()) name = m.group(1);
    m = WIDTH_PATTERN.matcher(params);
    if (m.find()) widthDp = parseIntSafe(m.group(1));
    m = HEIGHT_PATTERN.matcher(params);
    if (m.find()) heightDp = parseIntSafe(m.group(1));
    if (SHOW_BG_PATTERN.matcher(params).find()) showBackground = true;
    m = BG_COLOR_PATTERN.matcher(params);
    if (m.find()) {
      try {
        long value = Long.parseLong(m.group(1), 16);
        backgroundColor = (int) value;
      } catch (NumberFormatException ignored) {
      }
    }
    return new PreviewSpec(functionName, name, widthDp, heightDp, showBackground, backgroundColor);
  }

  private static boolean hasBindingBoundary(String text, int from, int to) {
    for (int i = from; i < to; i++) {
      char c = text.charAt(i);
      if (c == '{' || c == '}' || c == '=') return true;
    }
    return false;
  }

  private static int findMatchingParen(String text, int openIndex) {
    int depth = 0;
    boolean inString = false;
    boolean inChar = false;
    for (int i = openIndex; i < text.length(); i++) {
      char c = text.charAt(i);
      if (inString) {
        if (c == '\\') {
          i++;
        } else if (c == '"') {
          inString = false;
        }
        continue;
      }
      if (inChar) {
        if (c == '\\') {
          i++;
        } else if (c == '\'') {
          inChar = false;
        }
        continue;
      }
      if (c == '"') {
        inString = true;
      } else if (c == '\'') {
        inChar = true;
      } else if (c == '(') {
        depth++;
      } else if (c == ')') {
        depth--;
        if (depth == 0) return i;
      }
    }
    return -1;
  }

  private static int parseIntSafe(String value) {
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  private static String stripComments(String source) {
    StringBuilder out = new StringBuilder(source.length());
    int n = source.length();
    int i = 0;
    boolean inString = false;
    boolean inChar = false;
    boolean inLineComment = false;
    boolean inBlockComment = false;
    while (i < n) {
      char c = source.charAt(i);
      char next = i + 1 < n ? source.charAt(i + 1) : '\0';
      if (inLineComment) {
        if (c == '\n') {
          inLineComment = false;
          out.append('\n');
        } else {
          out.append(' ');
        }
        i++;
        continue;
      }
      if (inBlockComment) {
        if (c == '*' && next == '/') {
          inBlockComment = false;
          out.append("  ");
          i += 2;
        } else {
          out.append(c == '\n' ? '\n' : ' ');
          i++;
        }
        continue;
      }
      if (inString) {
        out.append(c);
        if (c == '\\' && i + 1 < n) {
          out.append(next);
          i += 2;
          continue;
        }
        if (c == '"' && !(i >= 2 && source.charAt(i - 1) == '"' && source.charAt(i - 2) == '"')) {
          inString = false;
        }
        i++;
        continue;
      }
      if (inChar) {
        out.append(c);
        if (c == '\\' && i + 1 < n) {
          out.append(next);
          i += 2;
          continue;
        }
        if (c == '\'') inChar = false;
        i++;
        continue;
      }
      if (c == '/' && next == '/') {
        inLineComment = true;
        out.append("  ");
        i += 2;
        continue;
      }
      if (c == '/' && next == '*') {
        inBlockComment = true;
        out.append("  ");
        i += 2;
        continue;
      }
      if (c == '"') {
        if (i + 2 < n && source.charAt(i + 1) == '"' && source.charAt(i + 2) == '"') {
          int end = source.indexOf("\"\"\"", i + 3);
          if (end < 0) {
            out.append(source.substring(i));
            break;
          }
          out.append(source, i, end + 3);
          i = end + 3;
          continue;
        }
        inString = true;
      } else if (c == '\'') {
        inChar = true;
      }
      out.append(c);
      i++;
    }
    return out.toString();
  }
}
