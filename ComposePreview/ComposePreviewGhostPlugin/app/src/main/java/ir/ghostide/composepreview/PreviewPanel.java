package ir.ghostide.composepreview;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.internal.ComposableLambdaKt;
import androidx.compose.ui.platform.ComposeView;
import androidx.lifecycle.ViewTreeLifecycleOwner;
import androidx.lifecycle.ViewTreeViewModelStoreOwner;
import androidx.savedstate.ViewTreeSavedStateRegistryOwner;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.EditorPanel;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginStateMod;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.theme.M3Theme;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import kotlin.jvm.functions.Function2;

final class PreviewPanel implements EditorPanel {
  private static final String TAG = "ComposePreview";

  private final Context pluginContext;
  private final PluginContext hostContext;
  private PreviewCoordinator coordinator;

  private LinearLayout content;
  private final List<ComposeView> activeComposeViews = new ArrayList<>();
  private final List<PreviewOwner> activeOwners = new ArrayList<>();

  private int state = 0;
  private String pendingFileName = "";
  private String pendingSource = "";
  private CompileOutcome pendingOutcome;

  PreviewPanel(Context androidContext, PluginContext pluginContext) {
    this.pluginContext = androidContext;
    this.hostContext = pluginContext;
    setState(PluginStateMod.BOTTOMSHEETDIALOG);
  }

  void setCoordinator(PreviewCoordinator coordinator) {
    this.coordinator = coordinator;
  }

  @Override
  public String getId() {
    return "ir.ghostide.composepreview.panel";
  }

  @Override
  public String getTitle() {
    return "Compose Preview";
  }

  @Override
  public String getLastPath() {
    return pendingFileName;
  }

  @Override
  public View createView() {
    Context uiContext = uiContext();
    LinearLayout root = new LinearLayout(uiContext);
    root.setOrientation(LinearLayout.VERTICAL);

    ScrollView scrollView = new ScrollView(uiContext);
    scrollView.setFillViewport(true);
    LinearLayout container = new LinearLayout(uiContext);
    container.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(uiContext, 12);
    container.setPadding(pad, pad, pad, pad);
    scrollView.addView(
        container,
        new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    root.addView(
        scrollView,
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    if (content != null) {
      disposeActive();
    }
    content = container;
    renderCurrent();
    return root;
  }

  void showLoading(String fileName, String source) {
    state = 1;
    pendingFileName = fileName == null ? "" : fileName;
    pendingSource = source == null ? "" : source;
    pendingOutcome = null;
    if (content != null) renderCurrent();
  }

  void showOutcome(String source, CompileOutcome outcome) {
    state = outcome != null && outcome.success ? 3 : 2;
    pendingSource = source == null ? "" : source;
    pendingOutcome = outcome;
    if (content != null) renderCurrent();
  }

  private void renderCurrent() {
    if (content == null) return;
    disposeActive();
    content.removeAllViews();
    if (state == 0) {
      addMessage("Press Run on a Kotlin file containing @Preview.", M3Theme.onSurfaceVariant(), false);
    } else if (state == 1) {
      renderLoading();
    } else if (state == 2) {
      String message =
          pendingOutcome == null || pendingOutcome.message.isEmpty()
              ? "Compilation failed."
              : pendingOutcome.message;
      addMessage(message, M3Theme.error(), true);
    } else {
      renderPreviews();
    }
  }

  private void renderLoading() {
    Context ctx = content.getContext();
    ProgressBar progress = new ProgressBar(ctx);
    LinearLayout.LayoutParams progressLp =
        new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 36));
    progressLp.gravity = Gravity.CENTER_HORIZONTAL;
    progressLp.topMargin = dp(ctx, 28);
    content.addView(progress, progressLp);

    TextView label = new TextView(ctx);
    label.setText("Compiling preview" + (pendingFileName.isEmpty() ? "" : " · " + pendingFileName));
    label.setTextColor(M3Theme.onSurfaceVariant());
    label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    label.setGravity(Gravity.CENTER_HORIZONTAL);
    LinearLayout.LayoutParams labelLp =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    labelLp.topMargin = dp(ctx, 12);
    content.addView(label, labelLp);
  }

  private void renderPreviews() {
    if (pendingOutcome == null) return;
    List<PreviewSpec> specs = PreviewParser.parse(pendingSource);
    if (specs.isEmpty()) {
      addMessage("No @Preview composable functions found in this file.", M3Theme.onSurfaceVariant(), false);
      return;
    }
    for (PreviewSpec spec : specs) {
      addPreviewCard(spec, pendingOutcome);
    }
  }

  private void addPreviewCard(PreviewSpec spec, CompileOutcome outcome) {
    Context ctx = content.getContext();
    LinearLayout card = new LinearLayout(ctx);
    card.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable cardBg = new GradientDrawable();
    cardBg.setColor(M3Theme.surfaceContainer());
    cardBg.setCornerRadius(dp(ctx, 12));
    card.setBackground(cardBg);
    int cardPad = dp(ctx, 10);
    card.setPadding(cardPad, cardPad, cardPad, cardPad);

    TextView title = new TextView(ctx);
    title.setText(spec.displayName);
    title.setTextColor(M3Theme.onSurface());
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    LinearLayout.LayoutParams titleLp =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    titleLp.bottomMargin = dp(ctx, 8);
    card.addView(title, titleLp);

    Method method = null;
    Class<?> targetClass = null;
    for (String className : outcome.classNames) {
      try {
        Class<?> clazz = Class.forName(className, false, outcome.classLoader);
        Method candidate = ComposeInvoker.findComposableMethod(clazz, spec.functionName);
        if (candidate != null) {
          targetClass = clazz;
          method = candidate;
          break;
        }
      } catch (Throwable ignored) {
      }
    }

    if (method == null) {
      TextView error = new TextView(ctx);
      error.setText("Composable function not found: " + spec.functionName);
      error.setTextColor(M3Theme.error());
      error.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
      card.addView(
          error,
          new LinearLayout.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      addCard(card);
      return;
    }

    final Method previewMethod = method;
    final Class<?> previewClass = targetClass;
    final int heightDp = spec.heightDp > 0 ? spec.heightDp : 340;
    final int widthDp = spec.widthDp;

    ComposeView composeView = new ComposeView(ctx);
    int background = spec.backgroundColor != null ? spec.backgroundColor : Color.WHITE;
    composeView.setBackgroundColor(background);

    PreviewOwner owner = new PreviewOwner();
    ViewTreeLifecycleOwner.set(composeView, owner);
    ViewTreeViewModelStoreOwner.set(composeView, owner);
    ViewTreeSavedStateRegistryOwner.set(composeView, owner);
    activeOwners.add(owner);
    activeComposeViews.add(composeView);

    LinearLayout.LayoutParams previewLp =
        new LinearLayout.LayoutParams(
            widthDp > 0 ? dp(ctx, widthDp) : ViewGroup.LayoutParams.MATCH_PARENT,
            dp(ctx, heightDp));
    if (widthDp > 0) previewLp.gravity = Gravity.CENTER_HORIZONTAL;
    card.addView(composeView, previewLp);

    TextView errorView = new TextView(ctx);
    errorView.setTextColor(M3Theme.error());
    errorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    errorView.setVisibility(View.GONE);
    LinearLayout.LayoutParams errorLp =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    errorLp.topMargin = dp(ctx, 6);
    card.addView(errorView, errorLp);

    try {
      Function2<Composer, Integer, Unit> block =
          (composer, changed) -> {
            try {
              ComposeInvoker.invoke(previewClass, previewMethod, composer);
            } catch (Throwable t) {
              Log.e(TAG, "Preview render failed for " + spec.functionName, t);
              String message = describe(t);
              composeView.post(
                  () -> {
                    if (errorView.getParent() == null) return;
                    errorView.setText("Render error: " + message);
                    errorView.setVisibility(View.VISIBLE);
                  });
            }
            return Unit.INSTANCE;
          };
      int key = 0x50524556 ^ spec.functionName.hashCode();
      Object lambda = ComposableLambdaKt.composableLambdaInstance(key, true, block);
      @SuppressWarnings("unchecked")
      Function2<Composer, Integer, Unit> content = (Function2<Composer, Integer, Unit>) lambda;
      composeView.setContent(content);
    } catch (Throwable t) {
      Log.e(TAG, "Could not set Compose content for " + spec.functionName, t);
      errorView.setText("Compose setup error: " + describe(t));
      errorView.setVisibility(View.VISIBLE);
    }
    addCard(card);
  }

  private void addCard(View card) {
    Context ctx = content.getContext();
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(ctx, 12);
    content.addView(card, lp);
  }

  private void addMessage(String message, int color, boolean selectable) {
    Context ctx = content.getContext();
    TextView text = new TextView(ctx);
    text.setText(message);
    text.setTextColor(color);
    text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    text.setLineSpacing(0f, 1.15f);
    text.setTypeface(Typeface.MONOSPACE);
    if (selectable) {
      text.setTextIsSelectable(true);
    }
    int pad = dp(ctx, 12);
    text.setPadding(pad, pad, pad, pad);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(M3Theme.surfaceContainer());
    bg.setCornerRadius(dp(ctx, 10));
    text.setBackground(bg);
    content.addView(
        text,
        new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
  }

  private void disposeActive() {
    for (ComposeView view : activeComposeViews) {
      try {
        view.disposeComposition();
      } catch (Throwable ignored) {
      }
    }
    activeComposeViews.clear();
    for (PreviewOwner owner : activeOwners) {
      try {
        owner.dispose();
      } catch (Throwable ignored) {
      }
    }
    activeOwners.clear();
  }

  private Context uiContext() {
    try {
      EditorHost host = hostContext.getServices().get(IdeHostServices.EDITOR_HOST);
      if (host != null && host.getContext() != null) return host.getContext();
    } catch (Throwable ignored) {
    }
    return pluginContext;
  }

  private static int dp(Context context, int value) {
    return Math.round(
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
  }

  private static String describe(Throwable t) {
    Throwable current = t;
    while (current.getCause() != null && current.getCause() != current) {
      if (current instanceof java.lang.reflect.InvocationTargetException) {
        current = current.getCause();
      } else {
        break;
      }
    }
    String message = current.getMessage();
    String type = current.getClass().getSimpleName();
    return message == null || message.isEmpty() ? type : type + ": " + message;
  }
}
