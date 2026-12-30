package ir.ghostide.composepreview;

import java.util.Collections;
import java.util.List;

final class CompileOutcome {
  final boolean success;
  final String message;
  final List<String> classNames;
  final ClassLoader classLoader;

  private CompileOutcome(
      boolean success, String message, List<String> classNames, ClassLoader classLoader) {
    this.success = success;
    this.message = message == null ? "" : message;
    this.classNames = classNames == null ? Collections.emptyList() : classNames;
    this.classLoader = classLoader;
  }

  static CompileOutcome success(List<String> classNames, ClassLoader classLoader) {
    return new CompileOutcome(true, "", classNames, classLoader);
  }

  static CompileOutcome failure(String message) {
    return new CompileOutcome(false, message, Collections.emptyList(), null);
  }
}
