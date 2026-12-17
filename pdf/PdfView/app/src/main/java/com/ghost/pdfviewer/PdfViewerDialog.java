package com.ghost.pdfviewer;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.shapes.OvalShape;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import java.io.File;

import ir.hanzodev1375.components.sheet.customitemsheet.ui.DialogCompat;
import ir.hanzodev1375.ghostide.ide.ui.views.Box;
import ir.hanzodev1375.ghostide.ide.ui.views.CircularProgress;
import ir.hanzodev1375.ghostide.ide.ui.views.Column;
import ir.hanzodev1375.ghostide.ide.ui.views.IconButton;
import ir.hanzodev1375.ghostide.ide.ui.views.Row;
import ir.hanzodev1375.ghostide.ide.ui.views.Text;
import ir.hanzodev1375.ghostide.ide.ui.views.TextField;
import ir.theme.M3Theme;

/** Full-screen PDF reader built from the theme-aware views of {@code ide-ui-api}. */
public class PdfViewerDialog {

  private static final String PREFS = "ghost_pdf_viewer";

  private final Context activity;
  private final Context pluginContext;
  private final File file;
  private final float density;
  private final Dialog dialog;

  private PdfEngine engine;
  private PdfDocumentView docView;
  private Row topBar;
  private Text title;
  private Text subtitle;
  private Text pagePill;
  private Column loading;
  private CircularProgress spinner;
  private Text loadingText;
  private IconButton nightButton;
  private IconButton modeButton;

  private boolean barsVisible = true;
  private int insetTop;
  private int insetBottom;
  private int topBarContentH;

  private int cSurface;
  private int cBar;
  private int cOnSurface;
  private int cPrimary;
  private int cOnPrimary;
  private int cPillBg;
  private int cOnPill;
  private int cBg;

  PdfViewerDialog(Context activity, Context pluginContext, File file) {
    this.activity = activity;
    this.pluginContext = pluginContext;
    this.file = file;
    this.density = activity.getResources().getDisplayMetrics().density;
    this.dialog =
        new Dialog(activity, android.R.style.Theme_Material_NoActionBar) {
          @Override
          public void onBackPressed() {
            PdfViewerDialog.this.dismiss();
          }
        };
    loadColors();
    build();
  }

  // ------------------------------------------------------------------- helpers

  private static int col(Integer v, int fallback) {
    return v != null ? v : fallback;
  }

  private int dp(int v) {
    return Math.round(v * density);
  }

  private void loadColors() {
    cSurface = col(M3Theme.surface(), 0xFF1C1B1F);
    cBar = col(M3Theme.surfaceContainer(), 0xFF211F26);
    cOnSurface = col(M3Theme.onSurface(), 0xFFE6E1E5);
    cPrimary = col(M3Theme.primary(), 0xFFD0BCFF);
    cOnPrimary = col(M3Theme.onPrimary(), 0xFF381E72);
    cPillBg = col(M3Theme.primaryContainer(), 0xFF4F378B);
    cOnPill = col(M3Theme.onPrimaryContainer(), 0xFFEADDFF);
    cBg = col(M3Theme.surfaceDim(), cSurface);
  }

  private SharedPreferences prefs() {
    try {
      return pluginContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    } catch (Throwable t) {
      return null;
    }
  }

  private String pageKey() {
    return "page:" + file.getAbsolutePath().hashCode();
  }

  // ---------------------------------------------------------------------- build

  private void build() {
    Box root = new Box(activity);
    root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

    docView = new PdfDocumentView(activity);
    docView.setColors(cBg, cPrimary, cOnPrimary, withAlpha(cOnSurface, 0x55));
    root.addView(docView, new FrameLayout.LayoutParams(-1, -1));

    // loading / error
    loading = new Column(activity);
    loading.setGravity(Gravity.CENTER);
    spinner = new CircularProgress(activity);
    spinner.setIndeterminate(true);
    loading.addView(spinner, new LinearLayout.LayoutParams(dp(44), dp(44)));
    loadingText = new Text(activity);
    loadingText.setAlpha(0.8f);
    loadingText.setTextSize(14f);
    loadingText.setGravity(Gravity.CENTER);
    loadingText.setPadding(dp(32), dp(14), dp(32), 0);
    loadingText.setText("Opening " + file.getName() + "\u2026");
    loading.addView(loadingText, new LinearLayout.LayoutParams(-2, -2));
    root.addView(loading, new FrameLayout.LayoutParams(-1, -1));

    // page pill
    pagePill = new Text(activity);
    pagePill.setTextColor(cOnPill);
    pagePill.setTextSize(13f);
    pagePill.setTypeface(pagePill.getTypeface(), Typeface.BOLD);
    pagePill.setPadding(dp(16), dp(8), dp(16), dp(8));
    GradientDrawable pillBg = new GradientDrawable();
    pillBg.setColor(withAlpha(cPillBg, 0xEE));
    pillBg.setCornerRadius(dp(24));
    pagePill.setBackground(pillBg);
    pagePill.setVisibility(View.GONE);
    pagePill.setOnClickListener(v -> showGoToPage());
    FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(-2, -2);
    pillLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    pillLp.bottomMargin = dp(24);
    root.addView(pagePill, pillLp);

    // top bar
    topBarContentH = dp(56);
    topBar = new Row(activity);
    topBar.setGravity(Gravity.CENTER_VERTICAL);
    topBar.setBackgroundColor(withAlpha(cBar, 0xF2));
    topBar.setElevation(dp(4));
    topBar.setPadding(dp(4), 0, dp(4), 0);

    topBar.addView(
        iconButton(Icons.BACK, v -> dismiss()), new LinearLayout.LayoutParams(dp(48), dp(48)));

    Column titles = new Column(activity);
    titles.setPadding(dp(6), 0, dp(6), 0);
    title = new Text(activity);
    title.setText(file.getName());
    title.setTextSize(16f);
    title.setSingleLine(true);
    title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
    title.setTypeface(title.getTypeface(), Typeface.BOLD);
    subtitle = new Text(activity);
    subtitle.setAlpha(0.67f);
    subtitle.setTextSize(12f);
    subtitle.setSingleLine(true);
    subtitle.setText(Formatter.formatShortFileSize(activity, file.length()));
    titles.addView(title, new LinearLayout.LayoutParams(-1, -2));
    titles.addView(subtitle, new LinearLayout.LayoutParams(-1, -2));
    topBar.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));

    modeButton = iconButton(Icons.LAYOUT_H, v -> toggleMode());
    topBar.addView(modeButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
    topBar.addView(
        iconButton(Icons.FIT, v -> docView.resetZoom()),
        new LinearLayout.LayoutParams(dp(48), dp(48)));
    nightButton = iconButton(Icons.MOON, v -> toggleNight());
    topBar.addView(nightButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

    FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-1, topBarContentH);
    barLp.gravity = Gravity.TOP;
    root.addView(topBar, barLp);

    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          insetTop = insets.getSystemWindowInsetTop();
          insetBottom = insets.getSystemWindowInsetBottom();
          applyInsets();
          return insets;
        });

    docView.setTopReserve(topBarContentH);
    docView.setListener(
        new PdfDocumentView.Listener() {
          @Override
          public void onPageChanged(int page, int total) {
            pagePill.setText((page + 1) + " / " + total);
            SharedPreferences p = prefs();
            if (p != null) {
              p.edit().putInt(pageKey(), page).apply();
            }
          }

          @Override
          public void onTap() {
            setBarsVisible(!barsVisible);
          }

          @Override
          public void onUserScroll() {
            if (barsVisible) {
              setBarsVisible(false);
            }
          }
        });

    SharedPreferences p = prefs();
    boolean night = p != null && p.getBoolean("night", false);
    docView.setNightMode(night);
    updateNightIcon();
    docView.setHorizontal(p != null && p.getBoolean("horizontal", false));
    updateModeIcon();

    dialog.setContentView(root);
    dialog.setOnDismissListener(d -> release());
    dialog.setCancelable(true);
  }

  private IconButton iconButton(int icon, View.OnClickListener click) {
    IconButton b = new IconButton(activity);
    b.setImageDrawable(Icons.create(icon, cOnSurface));
    b.setPadding(dp(12), dp(12), dp(12), dp(12));
    b.setScaleType(ImageView.ScaleType.FIT_CENTER);
    ShapeDrawable mask = new ShapeDrawable(new OvalShape());
    b.setBackground(
        new RippleDrawable(ColorStateList.valueOf(withAlpha(cOnSurface, 0x30)), null, mask));
    b.setOnClickListener(click);
    return b;
  }

  private static int withAlpha(int color, int alpha) {
    return (color & 0x00FFFFFF) | (alpha << 24);
  }

  private void applyInsets() {
    topBar.setPadding(dp(4), insetTop, dp(4), 0);
    ViewGroup.LayoutParams lp = topBar.getLayoutParams();
    lp.height = topBarContentH + insetTop;
    topBar.setLayoutParams(lp);
    FrameLayout.LayoutParams pl = (FrameLayout.LayoutParams) pagePill.getLayoutParams();
    pl.bottomMargin = dp(24) + insetBottom;
    pagePill.setLayoutParams(pl);
    docView.setTopReserve(topBarContentH + insetTop);
  }

  private void setBarsVisible(boolean visible) {
    barsVisible = visible;
    float target = visible ? 0f : -(topBar.getHeight() + dp(8));
    topBar.animate().translationY(target).alpha(visible ? 1f : 0f).setDuration(180).start();
  }

  private void toggleNight() {
    boolean on = !docView.isNightMode();
    docView.setNightMode(on);
    updateNightIcon();
    SharedPreferences p = prefs();
    if (p != null) {
      p.edit().putBoolean("night", on).apply();
    }
  }

  private void toggleMode() {
    boolean on = !docView.isHorizontal();
    docView.setHorizontal(on);
    updateModeIcon();
    SharedPreferences p = prefs();
    if (p != null) {
      p.edit().putBoolean("horizontal", on).apply();
    }
    setBarsVisible(false);
  }

  /** Shows the icon of the mode you will switch to. */
  private void updateModeIcon() {
    modeButton.setImageDrawable(
        Icons.create(docView.isHorizontal() ? Icons.LAYOUT_V : Icons.LAYOUT_H, cOnSurface));
  }

  private void updateNightIcon() {
    nightButton.setImageDrawable(
        Icons.create(docView.isNightMode() ? Icons.SUN : Icons.MOON, cOnSurface));
  }

  private void showGoToPage() {
    final int total = docView.getPageCount();
    if (total <= 0) {
      return;
    }
    final TextField field = new TextField(activity);
    field.setHint("1 - " + total);
    final EditText input = field.getEditText();
    input.setInputType(InputType.TYPE_CLASS_NUMBER);
    input.setSingleLine(true);
    input.setText(String.valueOf(docView.currentPage() + 1));
    input.selectAll();
    Box holder = new Box(activity);
    holder.setPadding(dp(24), dp(8), dp(24), 0);
    holder.addView(field, new FrameLayout.LayoutParams(-1, -2));

    DialogCompat builder =
        new DialogCompat(activity)
            .setTitle("Go to page")
            .setView(holder)
            .setCancelable(true)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Go",
                (d, which) -> {
                  try {
                    int n = Integer.parseInt(input.getText().toString().trim());
                    docView.goToPage(n - 1);
                    setBarsVisible(false);
                  } catch (NumberFormatException ignored) {
                  }
                });
    AlertDialog ad = builder.create();
    ad.show();
  }

  // ------------------------------------------------------------------ lifecycle

  void show() {
    Window w = dialog.getWindow();
    if (w != null) {
      w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
      w.setBackgroundDrawable(new ColorDrawable(cBg));
      try {
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(withAlpha(cBar, 0xFF));
        w.setNavigationBarColor(cBg);
        boolean lightBar = isLight(cBar);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (lightBar) {
          flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
          flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        decor.setSystemUiVisibility(flags);
      } catch (Throwable ignored) {
      }
    }
    dialog.show();

    SharedPreferences p = prefs();
    docView.setInitialPage(p != null ? p.getInt(pageKey(), 0) : 0);

    engine = new PdfEngine(file);
    final PdfEngine opening = engine;
    opening.open(
        new PdfEngine.OpenListener() {
          @Override
          public void onOpened(PdfEngine e) {
            loading.setVisibility(View.GONE);
            docView.setEngine(e);
            pagePill.setVisibility(View.VISIBLE);
            pagePill.setText((docView.currentPage() + 1) + " / " + e.pageCount);
            subtitle.setText(
                e.pageCount
                    + (e.pageCount == 1 ? " page" : " pages")
                    + "  \u00B7  "
                    + Formatter.formatShortFileSize(activity, file.length()));
          }

          @Override
          public void onError(String message) {
            spinner.setVisibility(View.GONE);
            loadingText.setText(message);
          }
        });
  }

  private static boolean isLight(int color) {
    double lum =
        (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
    return lum > 0.6;
  }

  void dismiss() {
    try {
      dialog.dismiss();
    } catch (Throwable ignored) {
    }
  }

  private void release() {
    if (docView != null) {
      docView.release();
    }
    if (engine != null) {
      engine.close();
      engine = null;
    }
  }
}
