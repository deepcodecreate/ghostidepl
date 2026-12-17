package ir.ghostide.composerlsp.checker;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ir.ghost.codeeditor.apply.event.TextChangeEvent;
import ir.ghost.codeeditor.apply.event.ScrollEvent;
import ir.ghost.codeeditor.apply.event.CursorChangeEvent;
import ir.ghost.codeeditor.apply.highlight.TextHighlight;
import ir.ghost.codeeditor.apply.text.TextBuffer;
import ir.ghost.codeeditor.apply.widget.CodeEditor;
import ir.ghost.codeeditor.apply.component.EditorPopupWindow;
import ir.ghost.codeeditor.apply.theme.ColorScheme;
import ir.hanzodev1375.ghostide.codeeditors.colorscheme.GhostColorScheme;
import ir.hanzodev1375.ghostide.codeeditors.dependencychecker.DependencyMatch;

/**
 * Highlights Composer dependencies in a {@code composer.json} whose newest Packagist release is not
 * covered by the declared constraint, using the exact same colours as the IDE's built-in Gradle /
 * version-catalog checkers.
 *
 * <p>It is a sibling of the host's {@code DependencyCheckerIde}, not a subclass: that class looks
 * coordinates up in Maven, while Composer packages live on Packagist and are matched with Composer
 * constraint semantics. Only {@code composer.json} is claimed — every other {@code .json} file,
 * including {@code composer.lock}, keeps its plain JSON language server and is left untouched.
 *
 * <p>Highlights are only painted once a real newer release has been confirmed by the registry, and
 * tapping such a token pops up the current/newest pair with a button that rewrites the constraint
 * in place.
 */
public final class ComposerDependencyChecker {

  private static final long PROCESS_DELAY_MS = 120;

  private final CodeEditor editor;

  /** Newest known Packagist release keyed by {@code vendor:name}. */
  private final Map<String, String> updateCache = new HashMap<>();

  private final Set<String> checking = new HashSet<>();

  /** Path of the file this instance currently watches; only composer.json is checked. */
  private String currentFilePath;

  private long lastProcessTime;
  private String lastCoordinates = "";
  private EditorPopupWindow activePopup;

  public ComposerDependencyChecker(CodeEditor editor) {
    this.editor = editor;
  }

  /** True when this checker is responsible for the given file. */
  public static boolean handles(String path) {
    return ComposerManifestParser.handles(path);
  }

  /** Points the checker at a file and repaints; a path it does not handle clears the highlights. */
  public void setFilePath(String path) {
    currentFilePath = handles(path) ? path : null;
    refreshHighlights();
  }

  /** Forgets cached registry answers so the next refresh asks Packagist again. */
  public void resetUpdateCache() {
    updateCache.clear();
  }

  /** Subscribes to the editor events that can change what should be highlighted. */
  public void attach() {
    refreshHighlights();

    editor.subscribeEvent(
        TextChangeEvent.class,
        event -> {
          if (currentFilePath != null) {
            refreshHighlights();
          }
        });

    editor.subscribeEvent(
        ScrollEvent.class,
        event -> {
          if (currentFilePath != null) {
            refreshHighlights();
          }
        });

    editor.subscribeEvent(
        CursorChangeEvent.class,
        event -> {
          if (currentFilePath == null) {
            return;
          }
          long now = System.currentTimeMillis();
          if (now - lastProcessTime < PROCESS_DELAY_MS) {
            return;
          }
          lastProcessTime = now;
          int line = event.getLine();
          int column = event.getColumn();
          editor.post(
              () -> {
                try {
                  handleSelection(line, column);
                } catch (RuntimeException e) {
                  dismissPopup();
                }
              });
        });
  }

  /** Detaches the popup; the editor itself is owned by the host. */
  public void release() {
    dismissPopup();
    checking.clear();
  }

  /**
   * Repaints the update highlights for every visible line. Lines whose newest release is not yet
   * known are registered for a background lookup; nothing is painted before the registry confirms a
   * newer version, so a failed lookup simply leaves the file untouched.
   */
  public void refreshHighlights() {
    if (currentFilePath == null) {
      editor.clearTextHighlights();
      return;
    }

    String[] lines = editor.getText().toString().split("\n", -1);
    int last = Math.min(lines.length - 1, editor.getFirstVisibleLine()
        + editor.getCodeView().getVisibleRowCount());
    int first = Math.max(0, editor.getFirstVisibleLine());
    if (last < first) {
      editor.clearTextHighlights();
      return;
    }
    boolean[] dependencyLines = ComposerManifestParser.dependencyLines(lines, first, last);
    List<TextHighlight> highlights = new ArrayList<>();
    int accent = editor.getColorScheme().getColor(GhostColorScheme.DEPENDENCY_UPDATE_AVAILABLE);
    int accentBackground =
        editor.getColorScheme().getColor(GhostColorScheme.DEPENDENCY_UPDATE_AVAILABLE_BG);

    for (int line = first; line <= last; line++) {
      if (!dependencyLines[line - first]) {
        continue;
      }
      List<DependencyMatch> dependencies = new ArrayList<>(1);
      ComposerManifestParser.collectLine(lines[line], line, dependencies);
      for (DependencyMatch dependency : dependencies) {
        if (dependency.versionStart() >= dependency.versionEnd()) {
          continue;
        }
        String coordinates = dependency.coordinates();
        String newest = updateCache.get(coordinates);
        if (newest != null && ComposerConstraint.isUpdateAvailable(dependency.version(), newest)) {
          highlights.add(
              TextHighlight.outlined(
                  ComposerManifestParser.offsetOf(lines, line, dependency.fullStart()),
                  ComposerManifestParser.offsetOf(lines, line, dependency.fullEnd()),
                  accentBackground,
                  accent));
        }
        checkInBackground(coordinates, dependency.group(), dependency.name());
      }
    }

    editor.setTextHighlights(highlights.isEmpty() ? null : highlights);
  }

  /** Asks Packagist for the newest release once per package and repaints when the answer lands. */
  private void checkInBackground(String coordinates, String vendor, String name) {
    if (!checking.add(coordinates)) {
      return;
    }
    PackagistVersionChecker.check(
        vendor,
        name,
        newest ->
            editor.post(
                () -> {
                  updateCache.put(coordinates, newest == null ? "" : newest);
                  checking.remove(coordinates);
                  if (currentFilePath != null) {
                    refreshHighlights();
                  }
                }));
  }

  // ── Tap handling ─────────────────────────────────────────────────────────

  private void handleSelection(int line, int column) {
    if (editor.getCursor().isSelected()) {
      dismissPopup();
      lastCoordinates = "";
      return;
    }

    String[] lines = editor.getText().toString().split("\n", -1);
    DependencyMatch match = ComposerManifestParser.findAt(lines, line, column);
    if (match == null) {
      dismissPopup();
      lastCoordinates = "";
      return;
    }

    String coordinates = match.coordinates();
    if (coordinates.equals(lastCoordinates) && activePopup != null && activePopup.isShowing()) {
      return;
    }
    lastCoordinates = coordinates;

    String cached = updateCache.get(coordinates);
    if (cached != null && !cached.isEmpty()) {
      showResult(match, cached);
      return;
    }

    showLoading(match);
    PackagistVersionChecker.check(
        match.group(),
        match.name(),
        newest -> {
          if (newest != null && !newest.isEmpty()) {
            updateCache.put(coordinates, newest);
          }
          editor.post(() -> showResult(match, newest));
        });
  }

  private void showLoading(DependencyMatch match) {
    dismissPopup();
    LinearLayout root = makeRoot();
    root.addView(titleLine("Checking Packagist…"));
    root.addView(infoLine(match.coordinates()));
    activePopup = CursorPopup.show(editor, root);
  }

  private void showResult(DependencyMatch match, String newest) {
    // The user may have moved to another token while the lookup was running.
    if (!match.coordinates().equals(lastCoordinates)) {
      return;
    }
    dismissPopup();

    String current = match.version();
    LinearLayout root = makeRoot();

    if (newest == null || newest.isEmpty()) {
      root.addView(titleLine("No release found"));
      root.addView(infoLine("Current: " + current));
      activePopup = CursorPopup.show(editor, root);
      return;
    }

    if (ComposerConstraint.isUpdateAvailable(current, newest)) {
      root.addView(titleLine("Current: " + current));
      root.addView(infoLine("Newest: " + newest));
      root.addView(buildUpdateButton(match, current, newest));
    } else {
      root.addView(titleLine("Up to date"));
      root.addView(infoLine("Current: " + current));
    }
    activePopup = CursorPopup.show(editor, root);
  }

  private View buildUpdateButton(DependencyMatch match, String current, String newest) {
    int accent = editor.getColorScheme().getColor(GhostColorScheme.DEPENDENCY_UPDATE_AVAILABLE);
    if (accent == 0) {
      accent = editor.getColorScheme().getColor(ColorScheme.DIAGNOSTIC_TOOLTIP_ACTION);
    }

    Button button = new Button(editor.getContext());
    button.setText("Update to " + newest);
    button.setTextColor(contrastText(accent));
    button.setAllCaps(false);
    GradientDrawable background = new GradientDrawable();
    background.setCornerRadius(dp(12));
    background.setColor(accent);
    button.setBackground(background);

    LinearLayout.LayoutParams params =
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    params.topMargin = dp(10);
    button.setLayoutParams(params);
    button.setOnClickListener(v -> applyUpdate(match, ComposerConstraint.bump(current, newest)));
    return button;
  }

  /** Replaces the constraint token in the document, keeping the operator the author used. */
  private void applyUpdate(DependencyMatch match, String replacement) {
    int line = match.versionLine();
    try {
      String[] lines = editor.getText().toString().split("\n", -1);
      int startOffset = ComposerManifestParser.offsetOf(lines, line, match.versionStart());
      int endOffset = ComposerManifestParser.offsetOf(lines, line, match.versionEnd());

      TextBuffer buffer = editor.getCodeView().getBuffer();
      buffer.replace(startOffset, endOffset, replacement);
      buffer.setSelection(startOffset + replacement.length());
      editor.invalidate();
    } catch (RuntimeException ignored) {
      // The document moved under us; the user can retry from the popup.
    }
    dismissPopup();
    lastCoordinates = "";
  }

  // ── View helpers ─────────────────────────────────────────────────────────

  private void dismissPopup() {
    if (activePopup != null) {
      try {
        activePopup.dismiss();
      } catch (RuntimeException ignored) {
        // The popup window is already gone.
      }
      activePopup = null;
    }
  }

  private LinearLayout makeRoot() {
    LinearLayout root = new LinearLayout(editor.getContext());
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(14), dp(12), dp(14), dp(12));
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    return root;
  }

  private TextView titleLine(String text) {
    TextView view = new TextView(editor.getContext());
    view.setGravity(Gravity.CENTER);
    view.setTextSize(13);
    view.setTypeface(Typeface.DEFAULT_BOLD);
    view.setTextColor(
        editor.getColorScheme().getColor(ColorScheme.COMPLETION_WND_TEXT_PRIMARY));
    view.setText(text);
    return view;
  }

  private TextView infoLine(String text) {
    TextView view = new TextView(editor.getContext());
    view.setGravity(Gravity.CENTER);
    view.setTextSize(12);
    view.setPadding(0, dp(4), 0, 0);
    view.setTextColor(
        editor.getColorScheme().getColor(ColorScheme.COMPLETION_WND_TEXT_SECONDARY));
    view.setText(text);
    return view;
  }

  /** Black or white, whichever stays readable on the accent colour. */
  private static int contrastText(int background) {
    float luminance =
        (0.299f * Color.red(background)
                + 0.587f * Color.green(background)
                + 0.114f * Color.blue(background))
            / 255f;
    return luminance > 0.5f ? Color.BLACK : Color.WHITE;
  }

  private int dp(int value) {
    float density = editor.getContext().getResources().getDisplayMetrics().density;
    return (int) (value * density);
  }
}
