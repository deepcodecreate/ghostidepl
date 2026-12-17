package ir.ghostide.uistudio.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import ir.ghostide.uistudio.gen.CodeBuilder;
import ir.ghostide.uistudio.model.ColorRole;
import ir.ghostide.uistudio.model.DesignState;
import ir.ghostide.uistudio.util.CodeSaver;
import ir.ghostide.uistudio.util.Store;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.theme.M3Theme;

/**
 * The whole designer: preview, every control of the original UI Designer app, templates,
 * projects, recent colors, canvas and the Java / XML code output. All colors of the panel come
 * from M3Theme (through ColorRole); all dialogs are drawn inside the panel (see Overlay).
 */
final class DesignerView {

  private static final String[] ORIENTATION_NAMES = {
    "LEFT_RIGHT", "RIGHT_LEFT", "TOP_BOTTOM", "BOTTOM_TOP", "TL_BR", "BL_TR"
  };
  private static final String[] ORIENTATION_LABELS = {
    "LEFT_RIGHT (Left to Right)",
    "RIGHT_LEFT (Right to Left)",
    "TOP_BOTTOM (Top to Bottom)",
    "BOTTOM_TOP (Bottom to Top)",
    "TL_BR (Top-Left to Bottom-Right)",
    "BL_TR (Bottom-Left to Top-Right)"
  };
  private static final String[] SIZE_LABELS = {"wrap_content", "match_parent", "Custom dp"};
  private static final String[] CLICK_LABELS = {
    "None",
    "Ripple (Bounded)",
    "Ripple (Borderless)",
    "Scale Down Animation",
    "Alpha Fade (Transparency)",
    "Elevation Lift",
    "Color Tint Overlay",
    "Border Pulse Highlight",
    "Spring Bounce",
    "Haptic Pulse Feedback"
  };

  private final Context ctx;
  private final PluginContext api;
  private final Store store;
  private final UiKit.Themed themed = new UiKit.Themed();

  private FrameLayout root;
  private Overlay overlay;
  private LinearLayout previewView;
  private FrameLayout previewContainer;
  private boolean ready;

  // canvas: 0 = theme surface, 1 = checkerboard, 2 = custom hex
  private int canvasMode = 0;
  private String canvasHex = "#1A1A1A";

  private int fillType = 0;
  private int widthMode = 0;
  private int heightMode = 0;
  private boolean widthSelected = false;
  private boolean heightSelected = false;
  private int clickEffectType = 0;
  private int orientationIdx = 0;
  private boolean xmlMode = false;

  private Button btnFillType, btnOrientation, btnWidth, btnHeight, btnClickEffect, btnCanvas;
  private Button btnSolidDd, btnGrad1Dd, btnGrad2Dd, btnStrokeDd, btnElevColorDd, btnRippleDd;
  private Button btnRippleBorderDd, btnViewNameDd;
  private LinearLayout solidSection, gradientSection, rippleColorSection, rippleBorderSection;
  private CheckBox cbRadius, cbStroke, cbDimensions, cbElevation, cbPadding, cbMargin;
  private CheckBox cbClickEffect, cbRippleBorder;
  private EditText etViewName, etSolidColor, etGradColor1, etGradColor2;
  private EditText etRadiusAll, etRadiusTl, etRadiusTr, etRadiusBr, etRadiusBl;
  private EditText etStrokeWidth, etStrokeColor, etStrokeL, etStrokeT, etStrokeR, etStrokeB;
  private EditText etElevation, etElevationColor, etRippleColor, etWidthDp, etHeightDp;
  private EditText etRippleBorderWidth, etRippleBorderColor;
  private EditText etPadAll, etPadL, etPadT, etPadR, etPadB;
  private EditText etMarAll, etMarL, etMarT, etMarR, etMarB;
  private UiKit.Slider slOpacity, slRatio, slGradOp1, slGradOp2, slStrokeOp, slShadowOp;
  private UiKit.Slider slRippleOp, slRippleBorderOp;

  DesignerView(Context ctx, PluginContext api) {
    this.ctx = ctx;
    this.api = api;
    this.store = new Store(api);
  }

  /** Re-paints everything with the current M3Theme colors. */
  void onThemeChanged() {
    themed.refresh();
    if (overlay != null) overlay.refresh();
    updatePreview();
  }

  // ======================================================================== build

  View build() {
    root = new FrameLayout(ctx);
    root.setLayoutParams(
        new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    themed.add(
        () -> {
          int c = ColorRole.SURFACE.color();
          try {
            c = M3Theme.applyBgAlpha(c);
          } catch (Throwable ignored) {
          }
          GradientDrawable bg = new GradientDrawable();
          bg.setColor(c);
          float r = UiKit.dp(ctx, 28);
          bg.setCornerRadii(new float[] {r, r, r, r, 0f, 0f, 0f, 0f});
          root.setBackground(bg);
        });
    overlay = new Overlay(ctx, root);

    LinearLayout main = new LinearLayout(ctx);
    main.setOrientation(LinearLayout.VERTICAL);
    int pad = UiKit.dp(ctx, 14);
    main.setPadding(pad, UiKit.dp(ctx, 12), pad, UiKit.dp(ctx, 10));
    root.addView(
        main,
        new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    // ---- header
    TextView title = UiKit.text(ctx, themed, "UI Studio", 20f, ColorRole.ON_SURFACE, true);
    main.addView(title);
    TextView sub =
        UiKit.text(ctx, themed, "Design a view background, copy the Java / XML", 12f,
            ColorRole.ON_SURFACE_VARIANT, false);
    sub.setPadding(0, 0, 0, UiKit.dp(ctx, 8));
    main.addView(sub);

    LinearLayout top = UiKit.row(ctx);
    Button btnTemplates = UiKit.button(ctx, themed, "Templates", UiKit.Tone.TONAL);
    Button btnProjects = UiKit.button(ctx, themed, "Projects", UiKit.Tone.TONAL);
    btnCanvas = UiKit.button(ctx, themed, "Canvas: Theme", UiKit.Tone.NEUTRAL);
    top.addView(btnTemplates, UiKit.weight(ctx, 1f, 38, 0));
    top.addView(btnProjects, UiKit.weight(ctx, 1f, 38, 8));
    top.addView(btnCanvas, UiKit.weight(ctx, 1.3f, 38, 8));
    main.addView(top);

    // ---- preview
    previewContainer = new FrameLayout(ctx);
    previewContainer.setClipChildren(false);
    previewContainer.setClipToPadding(false);
    previewContainer.setPadding(UiKit.dp(ctx, 16), UiKit.dp(ctx, 16), UiKit.dp(ctx, 16), UiKit.dp(ctx, 16));
    previewView = new LinearLayout(ctx);
    previewView.setMinimumWidth(UiKit.dp(ctx, 40));
    previewView.setMinimumHeight(UiKit.dp(ctx, 40));
    previewContainer.addView(
        previewView,
        new FrameLayout.LayoutParams(
            UiKit.dp(ctx, PreviewRenderer.DEFAULT_W_DP),
            UiKit.dp(ctx, PreviewRenderer.DEFAULT_H_DP),
            Gravity.CENTER));
    main.addView(previewContainer, UiKit.full(ctx, 190, 10));
    themed.add(this::applyCanvas);

    // ---- controls
    ScrollView scroll = new ScrollView(ctx);
    scroll.setFillViewport(false);
    LinearLayout body = new LinearLayout(ctx);
    body.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(body);
    LinearLayout.LayoutParams sp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    sp.setMargins(0, UiKit.dp(ctx, 4), 0, 0);
    main.addView(scroll, sp);

    buildViewName(body);
    buildFill(body);
    buildRadius(body);
    buildStroke(body);
    buildDimensions(body);
    buildElevation(body);
    buildPadding(body);
    buildMargin(body);
    buildClickEffect(body);

    // ---- bottom bar
    LinearLayout bar = UiKit.row(ctx);
    Button btnViewCode = UiKit.button(ctx, themed, "View Code", UiKit.Tone.TONAL);
    Button btnCopy = UiKit.button(ctx, themed, "Copy Code", UiKit.Tone.PRIMARY);
    bar.addView(btnViewCode, UiKit.weight(ctx, 1f, 44, 0));
    bar.addView(btnCopy, UiKit.weight(ctx, 1f, 44, 10));
    main.addView(bar, UiKit.full(ctx, 0, 8));

    setDefaults();
    attachListeners();

    btnTemplates.setOnClickListener(v -> showTemplatesDialog());
    btnProjects.setOnClickListener(v -> showProjectsDialog());
    btnCanvas.setOnClickListener(v -> showCanvasDialog());
    btnViewCode.setOnClickListener(v -> showViewCodeDialog());
    btnCopy.setOnClickListener(v -> showCopyOptionsDialog());

    ready = true;
    updatePreview();
    return root;
  }

  // ---- sections

  private LinearLayout section(LinearLayout body) {
    LinearLayout c = UiKit.card(ctx, themed, ColorRole.SURFACE_CONTAINER, 16f, 12f);
    body.addView(c, UiKit.full(ctx, 0, 10));
    return c;
  }

  private Button dropdown() {
    return UiKit.button(ctx, themed, "\u25BE", UiKit.Tone.TONAL);
  }

  private LinearLayout colorRow(LinearLayout parent, EditText et, Button dd, int topDp) {
    LinearLayout r = UiKit.row(ctx);
    r.addView(et, UiKit.weight(ctx, 1f, 42, 0));
    r.addView(dd, new LinearLayout.LayoutParams(UiKit.dp(ctx, 44), UiKit.dp(ctx, 42)));
    ((LinearLayout.LayoutParams) dd.getLayoutParams()).setMargins(UiKit.dp(ctx, 8), 0, 0, 0);
    parent.addView(r, UiKit.full(ctx, 0, topDp));
    return r;
  }

  private void quad(LinearLayout parent, EditText a, EditText b, EditText c, EditText d, int topDp) {
    LinearLayout r = UiKit.row(ctx);
    r.addView(a, UiKit.weight(ctx, 1f, 42, 0));
    r.addView(b, UiKit.weight(ctx, 1f, 42, 6));
    r.addView(c, UiKit.weight(ctx, 1f, 42, 6));
    r.addView(d, UiKit.weight(ctx, 1f, 42, 6));
    parent.addView(r, UiKit.full(ctx, 0, topDp));
  }

  private void buildViewName(LinearLayout body) {
    LinearLayout s = section(body);
    s.addView(UiKit.sectionTitle(ctx, themed, "VIEW"));
    etViewName = UiKit.field(ctx, themed, "View name (e.g. linear1)", false);
    btnViewNameDd = dropdown();
    colorRow(s, etViewName, btnViewNameDd, 0);
  }

  private void buildFill(LinearLayout body) {
    LinearLayout s = section(body);
    s.addView(UiKit.sectionTitle(ctx, themed, "FILL"));
    btnFillType = UiKit.button(ctx, themed, "Solid Color", UiKit.Tone.NEUTRAL);
    s.addView(btnFillType, UiKit.full(ctx, 40, 0));

    solidSection = new LinearLayout(ctx);
    solidSection.setOrientation(LinearLayout.VERTICAL);
    etSolidColor = UiKit.field(ctx, themed, "#RRGGBB or #AARRGGBB", false);
    btnSolidDd = dropdown();
    colorRow(solidSection, etSolidColor, btnSolidDd, 8);
    slOpacity = UiKit.slider(ctx, themed, 100, p -> "Opacity: " + p + "%");
    solidSection.addView(slOpacity.root, UiKit.full(ctx, 0, 4));
    s.addView(solidSection);

    gradientSection = new LinearLayout(ctx);
    gradientSection.setOrientation(LinearLayout.VERTICAL);
    btnOrientation = UiKit.button(ctx, themed, ORIENTATION_LABELS[0], UiKit.Tone.NEUTRAL);
    gradientSection.addView(btnOrientation, UiKit.full(ctx, 40, 8));
    etGradColor1 = UiKit.field(ctx, themed, "Color 1", false);
    btnGrad1Dd = dropdown();
    colorRow(gradientSection, etGradColor1, btnGrad1Dd, 8);
    slGradOp1 = UiKit.slider(ctx, themed, 100, p -> "Color 1 Opacity: " + p + "%");
    gradientSection.addView(slGradOp1.root, UiKit.full(ctx, 0, 4));
    etGradColor2 = UiKit.field(ctx, themed, "Color 2", false);
    btnGrad2Dd = dropdown();
    colorRow(gradientSection, etGradColor2, btnGrad2Dd, 8);
    slGradOp2 = UiKit.slider(ctx, themed, 100, p -> "Color 2 Opacity: " + p + "%");
    gradientSection.addView(slGradOp2.root, UiKit.full(ctx, 0, 4));
    slRatio = UiKit.slider(ctx, themed, 50, p -> "Color 1: " + p + "% | Color 2: " + (100 - p) + "%");
    gradientSection.addView(slRatio.root, UiKit.full(ctx, 0, 4));
    gradientSection.setVisibility(View.GONE);
    s.addView(gradientSection);
  }

  private void buildRadius(LinearLayout body) {
    LinearLayout s = section(body);
    cbRadius = UiKit.check(ctx, themed, "Corner radius (dp)");
    s.addView(cbRadius);
    etRadiusAll = UiKit.field(ctx, themed, "All corners", true);
    s.addView(etRadiusAll, UiKit.full(ctx, 42, 4));
    etRadiusTl = UiKit.field(ctx, themed, "TL", true);
    etRadiusTr = UiKit.field(ctx, themed, "TR", true);
    etRadiusBr = UiKit.field(ctx, themed, "BR", true);
    etRadiusBl = UiKit.field(ctx, themed, "BL", true);
    quad(s, etRadiusTl, etRadiusTr, etRadiusBr, etRadiusBl, 8);
  }

  private void buildStroke(LinearLayout body) {
    LinearLayout s = section(body);
    cbStroke = UiKit.check(ctx, themed, "Stroke");
    s.addView(cbStroke);
    etStrokeWidth = UiKit.field(ctx, themed, "Width (dp)", true);
    s.addView(etStrokeWidth, UiKit.full(ctx, 42, 4));
    etStrokeColor = UiKit.field(ctx, themed, "Stroke color", false);
    btnStrokeDd = dropdown();
    colorRow(s, etStrokeColor, btnStrokeDd, 8);
    slStrokeOp = UiKit.slider(ctx, themed, 100, p -> "Stroke Color Opacity: " + p + "%");
    s.addView(slStrokeOp.root, UiKit.full(ctx, 0, 4));
    etStrokeL = UiKit.field(ctx, themed, "L", true);
    etStrokeT = UiKit.field(ctx, themed, "T", true);
    etStrokeR = UiKit.field(ctx, themed, "R", true);
    etStrokeB = UiKit.field(ctx, themed, "B", true);
    quad(s, etStrokeL, etStrokeT, etStrokeR, etStrokeB, 8);
  }

  private void buildDimensions(LinearLayout body) {
    LinearLayout s = section(body);
    cbDimensions = UiKit.check(ctx, themed, "Dimensions");
    s.addView(cbDimensions);
    btnWidth = UiKit.button(ctx, themed, "Width: wrap_content", UiKit.Tone.NEUTRAL);
    etWidthDp = UiKit.field(ctx, themed, "dp", true);
    LinearLayout w = UiKit.row(ctx);
    w.addView(btnWidth, UiKit.weight(ctx, 1f, 40, 0));
    w.addView(etWidthDp, UiKit.weight(ctx, 0.6f, 42, 8));
    s.addView(w, UiKit.full(ctx, 0, 4));
    btnHeight = UiKit.button(ctx, themed, "Height: wrap_content", UiKit.Tone.NEUTRAL);
    etHeightDp = UiKit.field(ctx, themed, "dp", true);
    LinearLayout h = UiKit.row(ctx);
    h.addView(btnHeight, UiKit.weight(ctx, 1f, 40, 0));
    h.addView(etHeightDp, UiKit.weight(ctx, 0.6f, 42, 8));
    s.addView(h, UiKit.full(ctx, 0, 8));
    etWidthDp.setVisibility(View.GONE);
    etHeightDp.setVisibility(View.GONE);
  }

  private void buildElevation(LinearLayout body) {
    LinearLayout s = section(body);
    cbElevation = UiKit.check(ctx, themed, "Elevation & shadow");
    s.addView(cbElevation);
    etElevation = UiKit.field(ctx, themed, "Elevation (dp)", true);
    s.addView(etElevation, UiKit.full(ctx, 42, 4));
    etElevationColor = UiKit.field(ctx, themed, "Shadow color", false);
    btnElevColorDd = dropdown();
    colorRow(s, etElevationColor, btnElevColorDd, 8);
    slShadowOp = UiKit.slider(ctx, themed, 100, p -> "Shadow Color Opacity: " + p + "%");
    s.addView(slShadowOp.root, UiKit.full(ctx, 0, 4));
  }

  private void buildPadding(LinearLayout body) {
    LinearLayout s = section(body);
    cbPadding = UiKit.check(ctx, themed, "Padding (dp)");
    s.addView(cbPadding);
    etPadAll = UiKit.field(ctx, themed, "All sides", true);
    s.addView(etPadAll, UiKit.full(ctx, 42, 4));
    etPadL = UiKit.field(ctx, themed, "L", true);
    etPadT = UiKit.field(ctx, themed, "T", true);
    etPadR = UiKit.field(ctx, themed, "R", true);
    etPadB = UiKit.field(ctx, themed, "B", true);
    quad(s, etPadL, etPadT, etPadR, etPadB, 8);
  }

  private void buildMargin(LinearLayout body) {
    LinearLayout s = section(body);
    cbMargin = UiKit.check(ctx, themed, "Margin (dp)");
    s.addView(cbMargin);
    etMarAll = UiKit.field(ctx, themed, "All sides", true);
    s.addView(etMarAll, UiKit.full(ctx, 42, 4));
    etMarL = UiKit.field(ctx, themed, "L", true);
    etMarT = UiKit.field(ctx, themed, "T", true);
    etMarR = UiKit.field(ctx, themed, "R", true);
    etMarB = UiKit.field(ctx, themed, "B", true);
    quad(s, etMarL, etMarT, etMarR, etMarB, 8);
  }

  private void buildClickEffect(LinearLayout body) {
    LinearLayout s = section(body);
    cbClickEffect = UiKit.check(ctx, themed, "Click effect");
    s.addView(cbClickEffect);
    btnClickEffect = UiKit.button(ctx, themed, CLICK_LABELS[0], UiKit.Tone.NEUTRAL);
    s.addView(btnClickEffect, UiKit.full(ctx, 40, 4));

    rippleColorSection = new LinearLayout(ctx);
    rippleColorSection.setOrientation(LinearLayout.VERTICAL);
    etRippleColor = UiKit.field(ctx, themed, "Ripple color", false);
    btnRippleDd = dropdown();
    colorRow(rippleColorSection, etRippleColor, btnRippleDd, 8);
    slRippleOp = UiKit.slider(ctx, themed, 25, p -> "Ripple Color Opacity: " + p + "%");
    rippleColorSection.addView(slRippleOp.root, UiKit.full(ctx, 0, 4));
    rippleColorSection.setVisibility(View.GONE);
    s.addView(rippleColorSection);

    rippleBorderSection = new LinearLayout(ctx);
    rippleBorderSection.setOrientation(LinearLayout.VERTICAL);
    cbRippleBorder = UiKit.check(ctx, themed, "Border while pressed");
    rippleBorderSection.addView(cbRippleBorder, UiKit.full(ctx, 0, 6));
    etRippleBorderWidth = UiKit.field(ctx, themed, "Border width (dp)", true);
    rippleBorderSection.addView(etRippleBorderWidth, UiKit.full(ctx, 42, 4));
    etRippleBorderColor = UiKit.field(ctx, themed, "Border color", false);
    btnRippleBorderDd = dropdown();
    colorRow(rippleBorderSection, etRippleBorderColor, btnRippleBorderDd, 8);
    slRippleBorderOp = UiKit.slider(ctx, themed, 100, p -> "Ripple Border Opacity: " + p + "%");
    rippleBorderSection.addView(slRippleBorderOp.root, UiKit.full(ctx, 0, 4));
    rippleBorderSection.setVisibility(View.GONE);
    s.addView(rippleBorderSection);
  }

  private void setDefaults() {
    etViewName.setText("linear1");
    etSolidColor.setText("#2196F3");
    etGradColor1.setText("#2196F3");
    etGradColor2.setText("#1976D2");
    etRippleColor.setText("#40FFFFFF");
  }

  // ======================================================================== state

  private static String t(EditText e) {
    return e.getText().toString();
  }

  DesignState readState() {
    DesignState s = new DesignState();
    s.viewName = t(etViewName).trim();
    s.fillType = fillType;
    s.solidColor = t(etSolidColor);
    s.opacity = slOpacity.get();
    s.grad1 = t(etGradColor1);
    s.grad2 = t(etGradColor2);
    s.gradOp1 = slGradOp1.get();
    s.gradOp2 = slGradOp2.get();
    s.gradRatio = slRatio.get();
    s.orientation = ORIENTATION_NAMES[orientationIdx];

    s.radiusOn = cbRadius.isChecked();
    s.radiusAll = t(etRadiusAll);
    s.tl = t(etRadiusTl);
    s.tr = t(etRadiusTr);
    s.br = t(etRadiusBr);
    s.bl = t(etRadiusBl);

    s.strokeOn = cbStroke.isChecked();
    s.strokeW = t(etStrokeWidth);
    s.strokeColor = t(etStrokeColor);
    s.strokeOpacity = slStrokeOp.get();
    s.sL = t(etStrokeL);
    s.sT = t(etStrokeT);
    s.sR = t(etStrokeR);
    s.sB = t(etStrokeB);

    s.dimOn = cbDimensions.isChecked();
    s.widthMode = widthMode;
    s.heightMode = heightMode;
    s.widthDp = t(etWidthDp);
    s.heightDp = t(etHeightDp);

    s.elevOn = cbElevation.isChecked();
    s.elev = t(etElevation);
    s.elevColor = t(etElevationColor);
    s.shadowOpacity = slShadowOp.get();

    s.padOn = cbPadding.isChecked();
    s.padL = t(etPadL);
    s.padT = t(etPadT);
    s.padR = t(etPadR);
    s.padB = t(etPadB);

    s.marOn = cbMargin.isChecked();
    s.marL = t(etMarL);
    s.marT = t(etMarT);
    s.marR = t(etMarR);
    s.marB = t(etMarB);

    s.clickOn = cbClickEffect.isChecked();
    s.clickType = clickEffectType;
    s.rippleColor = t(etRippleColor);
    s.rippleOpacity = slRippleOp.get();
    s.rippleBorderOn = cbRippleBorder.isChecked();
    s.rippleBorderW = t(etRippleBorderWidth);
    s.rippleBorderColor = t(etRippleBorderColor);
    s.rippleBorderOpacity = slRippleBorderOp.get();
    return s;
  }

  private void updatePreview() {
    if (!ready || previewView == null) return;
    try {
      PreviewRenderer.render(ctx, previewView, readState());
    } catch (Exception ignored) {
    }
  }

  private void applyCanvas() {
    if (previewContainer == null) return;
    if (canvasMode == 1) {
      previewContainer.setBackground(new PreviewRenderer.CheckerboardDrawable(ctx.getResources().getDisplayMetrics().density));
      btnCanvas.setText("Canvas: Grid");
      return;
    }
    int color =
        canvasMode == 2
            ? DesignState.colorWithOpacity(DesignState.cleanHex(canvasHex, "#1A1A1A"), 100)
            : ColorRole.SURFACE_CONTAINER_LOWEST.color();
    previewContainer.setBackground(
        UiKit.rounded(ctx, color, 16f, ColorRole.OUTLINE_VARIANT.color(), 1f));
    btnCanvas.setText(canvasMode == 2 ? "Canvas: " + canvasHex : "Canvas: Theme");
  }

  private void setCanvasColor(String hex) {
    String clean = DesignState.cleanHex(hex, "#1A1A1A");
    canvasMode = 2;
    canvasHex = clean;
    applyCanvas();
    store.addRecent(Store.RECENT_COLORS, clean, 30);
  }

  private void applyFillUi() {
    UiKit.setVisible(solidSection, fillType == 0);
    UiKit.setVisible(gradientSection, fillType == 1);
    btnFillType.setText(fillType == 0 ? "Solid Color" : "Gradient");
  }

  private void applyClickUi() {
    btnClickEffect.setText(CLICK_LABELS[clickEffectType]);
    UiKit.setVisible(rippleColorSection, clickEffectType == 1 || clickEffectType == 2);
    UiKit.setVisible(rippleBorderSection, clickEffectType == 1);
  }

  private void applySizeUi() {
    btnWidth.setText("Width: " + SIZE_LABELS[widthMode]);
    btnHeight.setText("Height: " + SIZE_LABELS[heightMode]);
    UiKit.setVisible(etWidthDp, widthMode == 2);
    UiKit.setVisible(etHeightDp, heightMode == 2);
  }

  private void rememberColor(EditText source) {
    String hex = DesignState.cleanHex(t(source), "");
    if (!hex.isEmpty()) store.addRecent(Store.RECENT_COLORS, hex, 30);
  }

  // ======================================================================== listeners

  private void attachListeners() {
    btnSolidDd.setOnClickListener(v -> showColorPresetDialog(etSolidColor, null, false, ""));
    btnGrad1Dd.setOnClickListener(v -> showColorPresetDialog(etGradColor1, null, false, ""));
    btnGrad2Dd.setOnClickListener(v -> showColorPresetDialog(etGradColor2, null, false, ""));
    btnStrokeDd.setOnClickListener(v -> showColorPresetDialog(etStrokeColor, cbStroke, false, ""));
    btnElevColorDd.setOnClickListener(v -> showColorPresetDialog(etElevationColor, cbElevation, true, "#000000"));
    btnRippleDd.setOnClickListener(v -> showColorPresetDialog(etRippleColor, cbClickEffect, true, "#40FFFFFF"));
    btnRippleBorderDd.setOnClickListener(v -> showColorPresetDialog(etRippleBorderColor, cbRippleBorder, false, ""));
    btnViewNameDd.setOnClickListener(v -> showViewNameDialog());

    btnFillType.setOnClickListener(
        v ->
            choice("Select Fill Type", new String[] {"Solid Color", "Gradient"},
                i -> {
                  fillType = i;
                  applyFillUi();
                  updatePreview();
                }));
    btnOrientation.setOnClickListener(
        v ->
            choice("Select Gradient Orientation", ORIENTATION_LABELS,
                i -> {
                  orientationIdx = i;
                  btnOrientation.setText(ORIENTATION_LABELS[i]);
                  updatePreview();
                }));
    btnWidth.setOnClickListener(
        v ->
            choice("Select View Width", SIZE_LABELS,
                i -> {
                  widthMode = i;
                  widthSelected = true;
                  applySizeUi();
                  cbDimensions.setChecked(true);
                  updatePreview();
                }));
    btnHeight.setOnClickListener(
        v ->
            choice("Select View Height", SIZE_LABELS,
                i -> {
                  heightMode = i;
                  heightSelected = true;
                  applySizeUi();
                  cbDimensions.setChecked(true);
                  updatePreview();
                }));
    btnClickEffect.setOnClickListener(
        v ->
            choice("Select Click Effect", CLICK_LABELS,
                i -> {
                  clickEffectType = i;
                  cbClickEffect.setChecked(i > 0);
                  applyClickUi();
                  updatePreview();
                }));

    previewView.setOnTouchListener(
        (v, event) -> {
          if (!cbClickEffect.isChecked() || clickEffectType <= 0) return false;
          switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
              v.setPressed(true);
              break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
              v.setPressed(false);
              if (event.getAction() == MotionEvent.ACTION_UP) v.performClick();
              break;
            default:
              break;
          }
          return false;
        });
    previewView.setOnClickListener(this::playClickEffect);

    cbRadius.setOnCheckedChangeListener(
        (b, on) -> {
          if (on && t(etRadiusAll).trim().isEmpty() && t(etRadiusTl).trim().isEmpty()) {
            etRadiusAll.setText("16");
          }
          updatePreview();
        });
    cbStroke.setOnCheckedChangeListener(
        (b, on) -> {
          if (on) {
            boolean sidesEmpty =
                t(etStrokeL).trim().isEmpty() && t(etStrokeT).trim().isEmpty()
                    && t(etStrokeR).trim().isEmpty() && t(etStrokeB).trim().isEmpty();
            if (t(etStrokeWidth).trim().isEmpty() && sidesEmpty) etStrokeWidth.setText("2");
            if (t(etStrokeColor).trim().isEmpty()) etStrokeColor.setText("#FFFFFF");
          }
          updatePreview();
        });
    cbDimensions.setOnCheckedChangeListener(
        (b, on) -> {
          if (on) {
            if (!widthSelected || (widthMode == 2 && t(etWidthDp).trim().isEmpty())) {
              widthMode = 1;
              widthSelected = true;
            }
            if (!heightSelected || (heightMode == 2 && t(etHeightDp).trim().isEmpty())) {
              heightMode = 1;
              heightSelected = true;
            }
            applySizeUi();
          }
          updatePreview();
        });
    cbElevation.setOnCheckedChangeListener(
        (b, on) -> {
          if (on) {
            if (t(etElevation).trim().isEmpty()) etElevation.setText("6");
            if (t(etElevationColor).trim().isEmpty()) etElevationColor.setText("#000000");
          }
          updatePreview();
        });
    cbPadding.setOnCheckedChangeListener(
        (b, on) -> {
          if (on && t(etPadAll).trim().isEmpty()) etPadAll.setText("12");
          updatePreview();
        });
    cbMargin.setOnCheckedChangeListener(
        (b, on) -> {
          if (on && t(etMarAll).trim().isEmpty()) etMarAll.setText("8");
          updatePreview();
        });
    cbClickEffect.setOnCheckedChangeListener(
        (b, on) -> {
          if (on && clickEffectType == 0) {
            clickEffectType = 1;
            applyClickUi();
          }
          updatePreview();
        });
    cbRippleBorder.setOnCheckedChangeListener(
        (b, on) -> {
          if (on) {
            if (t(etRippleBorderWidth).trim().isEmpty()) etRippleBorderWidth.setText("2");
            if (t(etRippleBorderColor).trim().isEmpty()) etRippleBorderColor.setText("#FFFFFF");
          }
          updatePreview();
        });

    for (EditText e : new EditText[] {etSolidColor, etGradColor1, etGradColor2, etRippleColor}) {
      UiKit.onText(
          e,
          s -> {
            rememberColor(e);
            updatePreview();
          });
    }

    UiKit.onText(
        etRadiusAll,
        s -> {
          if (!s.isEmpty()) {
            etRadiusTl.setText(s);
            etRadiusTr.setText(s);
            etRadiusBr.setText(s);
            etRadiusBl.setText(s);
            cbRadius.setChecked(true);
          }
        });
    for (EditText e : new EditText[] {etRadiusTl, etRadiusTr, etRadiusBr, etRadiusBl}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbRadius.setChecked(true);
            updatePreview();
          });
    }

    UiKit.onText(
        etStrokeWidth,
        s -> {
          if (!s.isEmpty()) {
            etStrokeL.setText(s);
            etStrokeT.setText(s);
            etStrokeR.setText(s);
            etStrokeB.setText(s);
            cbStroke.setChecked(true);
          }
          rememberColor(etStrokeColor);
          updatePreview();
        });
    for (EditText e : new EditText[] {etStrokeL, etStrokeT, etStrokeR, etStrokeB, etStrokeColor}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbStroke.setChecked(true);
            rememberColor(etStrokeColor);
            updatePreview();
          });
    }

    for (EditText e : new EditText[] {etElevation, etElevationColor}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbElevation.setChecked(true);
            rememberColor(etElevationColor);
            updatePreview();
          });
    }

    for (EditText e : new EditText[] {etRippleBorderWidth, etRippleBorderColor}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbRippleBorder.setChecked(true);
            rememberColor(etRippleBorderColor);
            updatePreview();
          });
    }

    for (EditText e : new EditText[] {etWidthDp, etHeightDp}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbDimensions.setChecked(true);
            updatePreview();
          });
    }

    UiKit.onText(
        etPadAll,
        s -> {
          if (!s.isEmpty()) {
            etPadL.setText(s);
            etPadT.setText(s);
            etPadR.setText(s);
            etPadB.setText(s);
            cbPadding.setChecked(true);
          }
        });
    for (EditText e : new EditText[] {etPadL, etPadT, etPadR, etPadB}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbPadding.setChecked(true);
            updatePreview();
          });
    }

    UiKit.onText(
        etMarAll,
        s -> {
          if (!s.isEmpty()) {
            etMarL.setText(s);
            etMarT.setText(s);
            etMarR.setText(s);
            etMarB.setText(s);
            cbMargin.setChecked(true);
          }
        });
    for (EditText e : new EditText[] {etMarL, etMarT, etMarR, etMarB}) {
      UiKit.onText(
          e,
          s -> {
            if (!s.isEmpty()) cbMargin.setChecked(true);
            updatePreview();
          });
    }

    UiKit.onText(etViewName, s -> updatePreview());

    for (UiKit.Slider sl :
        new UiKit.Slider[] {slOpacity, slRatio, slGradOp1, slGradOp2, slStrokeOp, slShadowOp,
          slRippleOp, slRippleBorderOp}) {
      sl.onChange = this::updatePreview;
    }
  }

  /** What tapping the preview does for the selected click effect (ripples are drawn by the background). */
  private void playClickEffect(View v) {
    if (!cbClickEffect.isChecked() || clickEffectType <= 0) return;
    switch (clickEffectType) {
      case 3:
        v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(100)
            .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
        break;
      case 4:
        v.animate().alpha(0.25f).setDuration(100)
            .withEndAction(() -> v.animate().alpha(1f).setDuration(120).start()).start();
        break;
      case 5:
        v.animate().translationZ(24f * v.getResources().getDisplayMetrics().density).setDuration(100)
            .withEndAction(() -> v.animate().translationZ(0f).setDuration(120).start()).start();
        break;
      case 6:
        v.animate().alpha(0.5f).setDuration(80)
            .withEndAction(() -> v.animate().alpha(1f).setDuration(100).start()).start();
        break;
      case 7:
        v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(100)
            .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
        break;
      case 8:
        v.animate().translationY(-30f).scaleX(1.05f).scaleY(0.95f).setDuration(120)
            .withEndAction(
                () -> v.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(150).start())
            .start();
        break;
      case 9:
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60)
            .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()).start();
        break;
      default:
        break;
    }
  }

  // ======================================================================== dialogs

  private void toast(String msg) {
    try {
      UiFeedbackHost host = api.getServices().get(IdeHostServices.UI_FEEDBACK);
      if (host != null) {
        host.toast(msg);
        return;
      }
    } catch (Throwable ignored) {
    }
    try {
      Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    } catch (Throwable ignored) {
    }
  }

  private void copyToClipboard(String label, String text) {
    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
  }

  /** Plain rows of text. */
  private final class TextAdapter extends BaseAdapter {
    private final List<String> items;
    private final boolean numbered;
    private final float sp;

    TextAdapter(List<String> items, boolean numbered, float sp) {
      this.items = items;
      this.numbered = numbered;
      this.sp = sp;
    }

    @Override public int getCount() { return items.size(); }

    @Override public Object getItem(int i) { return items.get(i); }

    @Override public long getItemId(int i) { return i; }

    @Override
    public View getView(int i, View convert, ViewGroup parent) {
      TextView tv = convert instanceof TextView ? (TextView) convert : new TextView(ctx);
      tv.setTextSize(sp);
      tv.setTextColor(ColorRole.ON_SURFACE.color());
      int h = UiKit.dp(ctx, 14);
      int v = UiKit.dp(ctx, 13);
      tv.setPadding(h, v, h, v);
      tv.setText(numbered ? (i + 1) + ". " + items.get(i) : items.get(i));
      return tv;
    }
  }

  /** Rows with a color swatch, a name and a hex line. row = {name, sub, hex | "GRID" | ""}. */
  private final class SwatchAdapter extends BaseAdapter {
    private final List<String[]> rows;

    SwatchAdapter(List<String[]> rows) {
      this.rows = rows;
    }

    @Override public int getCount() { return rows.size(); }

    @Override public Object getItem(int i) { return rows.get(i); }

    @Override public long getItemId(int i) { return i; }

    @Override
    public View getView(int i, View convert, ViewGroup parent) {
      LinearLayout row;
      if (convert instanceof LinearLayout) {
        row = (LinearLayout) convert;
      } else {
        row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UiKit.dp(ctx, 10), UiKit.dp(ctx, 10), UiKit.dp(ctx, 10), UiKit.dp(ctx, 10));
        View swatch = new View(ctx);
        row.addView(swatch, new LinearLayout.LayoutParams(UiKit.dp(ctx, 34), UiKit.dp(ctx, 34)));
        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.setMargins(UiKit.dp(ctx, 14), 0, 0, 0);
        TextView name = new TextView(ctx);
        name.setTextSize(15f);
        name.setTypeface(null, Typeface.BOLD);
        TextView sub = new TextView(ctx);
        sub.setTextSize(12f);
        texts.addView(name);
        texts.addView(sub);
        row.addView(texts, tp);
      }
      String[] r = rows.get(i);
      View swatch = row.getChildAt(0);
      LinearLayout texts = (LinearLayout) row.getChildAt(1);
      TextView name = (TextView) texts.getChildAt(0);
      TextView sub = (TextView) texts.getChildAt(1);
      name.setText(r[0]);
      sub.setText(r[1]);
      name.setTextColor(ColorRole.ON_SURFACE.color());
      sub.setTextColor(ColorRole.ON_SURFACE_VARIANT.color());
      if ("GRID".equals(r[2])) {
        swatch.setBackground(new PreviewRenderer.CheckerboardDrawable(ctx.getResources().getDisplayMetrics().density));
      } else {
        String hex = DesignState.cleanHex(r[2], "");
        int fill = hex.isEmpty() ? ColorRole.SURFACE_CONTAINER_HIGHEST.color()
            : DesignState.colorWithOpacity(hex, 100);
        if (!hex.isEmpty() && hex.length() == 9) fill = (int) Long.parseLong(hex.substring(1), 16);
        swatch.setBackground(UiKit.rounded(ctx, fill, 8f, ColorRole.OUTLINE.color(), 1f));
      }
      return row;
    }
  }

  private ListView listView(Overlay.Dialog d, BaseAdapter adapter, float heightDp) {
    ListView lv = new ListView(ctx);
    lv.setDivider(null);
    lv.setAdapter(adapter);
    lv.setSelector(new android.graphics.drawable.ColorDrawable(UiKit.withAlpha(ColorRole.PRIMARY.color(), 40)));
    d.add(lv, new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, UiKit.listHeight(ctx, heightDp)));
    return lv;
  }

  private Button chip(Overlay.Dialog d, String label, java.util.function.BooleanSupplier selected) {
    Button b = new Button(ctx);
    b.setText(label);
    b.setTextSize(11f);
    b.setAllCaps(false);
    b.setMinHeight(0);
    b.setMinimumHeight(0);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setStateListAnimator(null);
    b.setPadding(UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 4), 0);
    d.themed.add(
        () -> {
          boolean sel = selected.getAsBoolean();
          b.setBackground(
              UiKit.rounded(ctx,
                  sel ? ColorRole.PRIMARY.color() : ColorRole.SURFACE_CONTAINER_HIGHEST.color(),
                  10f, 0, 0f));
          b.setTextColor(sel ? ColorRole.ON_PRIMARY.color() : ColorRole.ON_SURFACE.color());
        });
    return b;
  }

  private void choice(String title, String[] options, IntConsumer onPick) {
    Overlay.Dialog d = overlay.show(title);
    List<String> items = new ArrayList<>();
    for (String o : options) items.add(o);
    ListView lv = listView(d, new TextAdapter(items, true, 15f), 56f * options.length);
    lv.setOnItemClickListener(
        (p, v, pos, id) -> {
          d.dismiss();
          onPick.accept(pos);
        });
  }

  private Button closeButton(Overlay.Dialog d, String label, UiKit.Tone tone) {
    Button b = UiKit.button(ctx, d.themed, label, tone);
    b.setOnClickListener(v -> d.dismiss());
    return b;
  }

  // ---- color presets / recent

  private void showColorPresetDialog(EditText target, CheckBox targetCb, boolean hasDefault, String defaultHex) {
    Overlay.Dialog d = overlay.show("Select Color Preset");
    List<String[]> rows = new ArrayList<>();
    if (hasDefault) rows.add(new String[] {"Default Color", defaultHex, defaultHex});
    for (ColorPresets.Preset p : ColorPresets.ALL) rows.add(new String[] {p.name, p.hex, p.hex});
    ListView lv = listView(d, new SwatchAdapter(rows), 280f);

    LinearLayout bar = UiKit.row(ctx);
    Button close = closeButton(d, "Close", UiKit.Tone.NEUTRAL);
    Button recent = UiKit.button(ctx, d.themed, "Recent", UiKit.Tone.TERTIARY);
    bar.addView(close, UiKit.weight(ctx, 1f, 44, 0));
    bar.addView(recent, UiKit.weight(ctx, 1f, 44, 10));
    bar.setPadding(0, UiKit.dp(ctx, 12), 0, 0);
    d.add(bar);

    recent.setOnClickListener(
        v -> {
          d.dismiss();
          showRecentColorsDialog(target, targetCb, hasDefault, defaultHex);
        });
    lv.setOnItemClickListener(
        (p, v, pos, id) -> {
          String hex = rows.get(pos)[2];
          if (targetCb != null) targetCb.setChecked(true);
          target.setText(hex);
          if (!hex.equalsIgnoreCase(defaultHex)) store.addRecent(Store.RECENT_COLORS, hex, 30);
          updatePreview();
          d.dismiss();
        });
  }

  private void showRecentColorsDialog(EditText target, CheckBox targetCb, boolean hasDefault, String defaultHex) {
    Overlay.Dialog d = overlay.show("Recent Colors");
    List<String[]> rows = new ArrayList<>();
    for (String hex : store.list(Store.RECENT_COLORS)) rows.add(new String[] {"Recent Color", hex, hex});

    ListView lv = null;
    if (rows.isEmpty()) {
      TextView empty = UiKit.text(ctx, d.themed, "No recent colors found.", 14f, ColorRole.ON_SURFACE_VARIANT, false);
      empty.setGravity(Gravity.CENTER);
      empty.setPadding(0, UiKit.dp(ctx, 20), 0, UiKit.dp(ctx, 20));
      d.add(empty);
    } else {
      lv = listView(d, new SwatchAdapter(rows), 280f);
    }
    Button back = UiKit.button(ctx, d.themed, "Back", UiKit.Tone.NEUTRAL);
    d.add(back, UiKit.full(ctx, 44, 12));
    back.setOnClickListener(
        v -> {
          d.dismiss();
          if (target != null) showColorPresetDialog(target, targetCb, hasDefault, defaultHex);
          else showCanvasDialog();
        });

    if (lv != null) {
      lv.setOnItemClickListener(
          (p, v, pos, id) -> {
            String hex = rows.get(pos)[2];
            if (target != null) {
              if (targetCb != null) targetCb.setChecked(true);
              target.setText(hex);
              updatePreview();
            } else {
              setCanvasColor(hex);
            }
            d.dismiss();
          });
      lv.setOnItemLongClickListener(
          (p, v, pos, id) -> {
            String hex = rows.get(pos)[2];
            overlay.confirm("Delete Recent Color", "Remove " + hex + " from recent history?", "Delete",
                UiKit.Tone.DANGER,
                () -> {
                  store.removeRecent(Store.RECENT_COLORS, hex);
                  d.dismiss();
                  showRecentColorsDialog(target, targetCb, hasDefault, defaultHex);
                  toast("Color removed");
                });
            return true;
          });
    }
  }

  // ---- canvas

  private void showCanvasDialog() {
    Overlay.Dialog d = overlay.show("Canvas Background & Themes");
    List<String[]> rows = new ArrayList<>();
    rows.add(new String[] {"Theme surface", "Follows the IDE theme", ""});
    rows.add(new String[] {"Checkerboard Grid", "Transparent preview grid", "GRID"});
    rows.add(new String[] {"Custom Hex Color...", "Input any hex code", ""});
    rows.add(new String[] {"Dark Theme", "#1A1A1A", "#1A1A1A"});
    rows.add(new String[] {"Pure White", "#FFFFFF", "#FFFFFF"});
    rows.add(new String[] {"Light Gray", "#F5F5F5", "#F5F5F5"});
    rows.add(new String[] {"Slate Dark", "#1E1E2F", "#1E1E2F"});
    for (ColorPresets.Preset p : ColorPresets.ALL) rows.add(new String[] {p.name, p.hex, p.hex});
    ListView lv = listView(d, new SwatchAdapter(rows), 260f);

    LinearLayout bar = UiKit.row(ctx);
    Button close = closeButton(d, "Close", UiKit.Tone.NEUTRAL);
    Button recent = UiKit.button(ctx, d.themed, "Recent", UiKit.Tone.TERTIARY);
    bar.addView(close, UiKit.weight(ctx, 1f, 44, 0));
    bar.addView(recent, UiKit.weight(ctx, 1f, 44, 10));
    bar.setPadding(0, UiKit.dp(ctx, 12), 0, 0);
    d.add(bar);
    recent.setOnClickListener(
        v -> {
          d.dismiss();
          showRecentColorsDialog(null, null, false, "");
        });

    lv.setOnItemClickListener(
        (p, v, pos, id) -> {
          d.dismiss();
          if (pos == 0) {
            canvasMode = 0;
            applyCanvas();
          } else if (pos == 1) {
            canvasMode = 1;
            applyCanvas();
          } else if (pos == 2) {
            overlay.prompt("Custom Canvas Color", "#Hex Color (e.g. #1A1A1A)", "Apply",
                text -> {
                  String hex = DesignState.cleanHex(text, "");
                  if (hex.isEmpty()) {
                    toast(text.isEmpty() ? "Please enter a hex color" : "Invalid Hex Color");
                    return false;
                  }
                  setCanvasColor(hex);
                  return true;
                });
          } else {
            setCanvasColor(rows.get(pos)[2]);
          }
        });
  }

  // ---- view names

  private void showViewNameDialog() {
    Overlay.Dialog d = overlay.show("Select View Name");
    EditText search = UiKit.field(ctx, d.themed, "Search view names...", false);
    d.add(search, UiKit.full(ctx, 44, 0));

    List<String> shown = new ArrayList<>();
    TextAdapter adapter = new TextAdapter(shown, false, 15f);
    Runnable refill =
        () -> {
          shown.clear();
          String q = t(search).toLowerCase().trim();
          List<String> all = store.list(Store.RECENT_VIEW_NAMES);
          if (!all.contains("linear1")) all.add(0, "linear1");
          for (String n : all) if (q.isEmpty() || n.toLowerCase().contains(q)) shown.add(n);
          adapter.notifyDataSetChanged();
        };
    refill.run();
    UiKit.onText(search, s -> refill.run());
    ListView lv = listView(d, adapter, 280f);
    d.add(closeButton(d, "Close", UiKit.Tone.NEUTRAL), UiKit.full(ctx, 44, 12));

    lv.setOnItemClickListener(
        (p, v, pos, id) -> {
          String name = shown.get(pos);
          etViewName.setText(name);
          store.addRecent(Store.RECENT_VIEW_NAMES, name, 30);
          updatePreview();
          d.dismiss();
        });
    lv.setOnItemLongClickListener(
        (p, v, pos, id) -> {
          String name = shown.get(pos);
          overlay.confirm("Delete View Name", "Delete \"" + name + "\" from recent history?", "Delete",
              UiKit.Tone.DANGER,
              () -> {
                store.removeRecent(Store.RECENT_VIEW_NAMES, name);
                refill.run();
                toast("Deleted successfully");
              });
          return true;
        });
  }

  // ---- templates

  private void showTemplatesDialog() {
    Overlay.Dialog d = overlay.show("Pre-built Templates");
    EditText search = UiKit.field(ctx, d.themed, "Search templates...", false);
    d.add(search, UiKit.full(ctx, 42, 0));

    final int[] cat = {0};
    LinearLayout row1 = UiKit.row(ctx);
    LinearLayout row2 = UiKit.row(ctx);
    List<Button> chips = new ArrayList<>();
    List<String> shown = new ArrayList<>();
    TextAdapter adapter = new TextAdapter(shown, true, 14f);
    Runnable refill =
        () -> {
          shown.clear();
          shown.addAll(Templates.filter(cat[0], t(search)));
          adapter.notifyDataSetChanged();
        };
    for (int i = 0; i < Templates.CATEGORY_NAMES.length; i++) {
      final int idx = i;
      Button b = chip(d, Templates.CATEGORY_NAMES[i], () -> cat[0] == idx);
      chips.add(b);
      (i < 3 ? row1 : row2).addView(b, UiKit.weight(ctx, 1f, 34, i % 3 == 0 ? 0 : 6));
      b.setOnClickListener(
          v -> {
            cat[0] = idx;
            search.setText("");
            refill.run();
            d.themed.refresh();
          });
    }
    row1.setPadding(0, UiKit.dp(ctx, 8), 0, UiKit.dp(ctx, 6));
    row2.setPadding(0, 0, 0, UiKit.dp(ctx, 8));
    d.add(row1);
    d.add(row2);
    refill.run();
    UiKit.onText(search, s -> refill.run());
    ListView lv = listView(d, adapter, 220f);
    d.add(closeButton(d, "Close", UiKit.Tone.NEUTRAL), UiKit.full(ctx, 44, 10));

    lv.setOnItemClickListener(
        (p, v, pos, id) -> {
          Templates.T tpl = Templates.byName(shown.get(pos));
          d.dismiss();
          if (tpl != null) {
            applyTemplate(tpl);
            toast("Template applied: " + tpl.name);
          }
        });
  }

  private void applyTemplate(Templates.T t) {
    ready = false;
    fillType = 0;
    cbRadius.setChecked(false);
    cbStroke.setChecked(false);
    cbElevation.setChecked(false);
    slOpacity.set(100);

    etViewName.setText(t.view);
    if (t.fill == 1) {
      fillType = 1;
      if (!t.g1.isEmpty()) etGradColor1.setText(t.g1);
      if (!t.g2.isEmpty()) etGradColor2.setText(t.g2);
    } else if (!t.solid.isEmpty()) {
      etSolidColor.setText(t.solid);
    }
    if (t.opacity >= 0) slOpacity.set(t.opacity);
    if (!t.radius.isEmpty()) {
      cbRadius.setChecked(true);
      etRadiusAll.setText(t.radius);
    }
    if (!t.strokeW.isEmpty()) {
      cbStroke.setChecked(true);
      etStrokeWidth.setText(t.strokeW);
      if (!t.strokeColor.isEmpty()) etStrokeColor.setText(t.strokeColor);
    }
    if (!t.elev.isEmpty()) {
      cbElevation.setChecked(true);
      etElevation.setText(t.elev);
      if (!t.elevColor.isEmpty()) etElevationColor.setText(t.elevColor);
    }
    applyFillUi();
    ready = true;
    updatePreview();
  }

  // ---- projects

  private void showProjectsDialog() {
    Overlay.Dialog d = overlay.show("Saved Projects");
    EditText search = UiKit.field(ctx, d.themed, "Search projects...", false);
    d.add(search, UiKit.full(ctx, 42, 0));

    List<String> shown = new ArrayList<>();
    TextAdapter adapter = new TextAdapter(shown, false, 15f);
    Runnable refill =
        () -> {
          shown.clear();
          String q = t(search).toLowerCase().trim();
          for (String n : store.projectNames()) if (q.isEmpty() || n.toLowerCase().contains(q)) shown.add(n);
          adapter.notifyDataSetChanged();
        };
    refill.run();
    UiKit.onText(search, s -> refill.run());
    ListView lv = listView(d, adapter, 200f);

    LinearLayout bar = UiKit.row(ctx);
    Button save = UiKit.button(ctx, d.themed, "Save Current", UiKit.Tone.PRIMARY);
    Button close = closeButton(d, "Close", UiKit.Tone.NEUTRAL);
    bar.addView(save, UiKit.weight(ctx, 1f, 44, 0));
    bar.addView(close, UiKit.weight(ctx, 1f, 44, 10));
    bar.setPadding(0, UiKit.dp(ctx, 12), 0, 0);
    d.add(bar);

    save.setOnClickListener(
        v -> {
          d.dismiss();
          overlay.prompt("Save Project", "Project name (e.g. MyCustomButton)", "Save",
              name -> {
                if (name.isEmpty()) {
                  toast("Enter a project name");
                  return false;
                }
                saveCurrentProject(name);
                toast("Project saved!");
                return true;
              });
        });
    lv.setOnItemClickListener(
        (p, v, pos, id) -> {
          String name = shown.get(pos);
          loadProject(name);
          d.dismiss();
          toast("Loaded project: " + name);
        });
    lv.setOnItemLongClickListener(
        (p, v, pos, id) -> {
          String name = shown.get(pos);
          overlay.confirm("Delete Project", "Delete saved project \"" + name + "\"?", "Delete",
              UiKit.Tone.DANGER,
              () -> {
                store.deleteProject(name);
                d.dismiss();
                showProjectsDialog();
                toast("Project deleted");
              });
          return true;
        });
  }

  private static final String SEP = "\u00A7";

  private void saveCurrentProject(String rawName) {
    String name = rawName.replace("|", "_").replace(SEP, "_");
    String[] f = {
      t(etViewName), String.valueOf(fillType), t(etSolidColor), String.valueOf(slOpacity.get()),
      t(etGradColor1), t(etGradColor2), String.valueOf(slRatio.get()), ORIENTATION_NAMES[orientationIdx],
      t(etRadiusAll), t(etRadiusTl), t(etRadiusTr), t(etRadiusBr), t(etRadiusBl),
      t(etStrokeWidth), t(etStrokeColor),
      String.valueOf(widthMode), t(etWidthDp), String.valueOf(heightMode), t(etHeightDp),
      t(etElevation), t(etElevationColor),
      t(etPadAll), t(etPadL), t(etPadT), t(etPadR), t(etPadB),
      t(etMarAll), t(etMarL), t(etMarT), t(etMarR), t(etMarB),
      String.valueOf(clickEffectType), t(etRippleColor), t(etRippleBorderWidth), t(etRippleBorderColor),
      t(etStrokeL), t(etStrokeT), t(etStrokeR), t(etStrokeB),
      String.valueOf(slGradOp1.get()), String.valueOf(slGradOp2.get()), String.valueOf(slStrokeOp.get()),
      String.valueOf(slShadowOp.get()), String.valueOf(slRippleOp.get()), String.valueOf(slRippleBorderOp.get())
    };
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < f.length; i++) {
      if (i > 0) sb.append(SEP);
      sb.append(f[i].replace(SEP, ""));
    }
    store.saveProject(name, sb.toString());
  }

  private static int toInt(String s, int def) {
    try {
      return Integer.parseInt(s.trim());
    } catch (Exception e) {
      return def;
    }
  }

  private void loadProject(String name) {
    String data = store.project(name);
    if (data.isEmpty()) return;
    String[] raw = data.split(SEP, -1);
    String[] p = new String[45];
    for (int i = 0; i < p.length; i++) p[i] = i < raw.length ? raw[i] : "";

    ready = false;
    etViewName.setText(p[0]);
    fillType = Math.max(0, Math.min(1, toInt(p[1], 0)));
    applyFillUi();
    etSolidColor.setText(p[2]);
    if (!p[3].isEmpty()) slOpacity.set(toInt(p[3], 100));
    etGradColor1.setText(p[4]);
    etGradColor2.setText(p[5]);
    if (!p[6].isEmpty()) slRatio.set(toInt(p[6], 50));
    orientationIdx = 0;
    for (int i = 0; i < ORIENTATION_NAMES.length; i++) if (ORIENTATION_NAMES[i].equals(p[7])) orientationIdx = i;
    btnOrientation.setText(ORIENTATION_LABELS[orientationIdx]);

    etRadiusAll.setText(p[8]);
    etRadiusTl.setText(p[9]);
    etRadiusTr.setText(p[10]);
    etRadiusBr.setText(p[11]);
    etRadiusBl.setText(p[12]);
    cbRadius.setChecked(!p[8].isEmpty() || !p[9].isEmpty() || !p[10].isEmpty() || !p[11].isEmpty() || !p[12].isEmpty());

    etStrokeWidth.setText(p[13]);
    etStrokeColor.setText(p[14]);
    etStrokeL.setText(p[35]);
    etStrokeT.setText(p[36]);
    etStrokeR.setText(p[37]);
    etStrokeB.setText(p[38]);
    cbStroke.setChecked(!p[13].isEmpty() || !p[14].isEmpty() || !p[35].isEmpty() || !p[36].isEmpty()
        || !p[37].isEmpty() || !p[38].isEmpty());

    if (!p[15].isEmpty()) {
      widthMode = Math.max(0, Math.min(2, toInt(p[15], 0)));
      widthSelected = true;
    }
    if (!p[17].isEmpty()) {
      heightMode = Math.max(0, Math.min(2, toInt(p[17], 0)));
      heightSelected = true;
    }
    etWidthDp.setText(p[16]);
    etHeightDp.setText(p[18]);
    applySizeUi();
    cbDimensions.setChecked(widthMode > 0 || heightMode > 0 || !p[16].isEmpty() || !p[18].isEmpty());

    etElevation.setText(p[19]);
    etElevationColor.setText(p[20]);
    cbElevation.setChecked(!p[19].isEmpty() || !p[20].isEmpty());

    etPadAll.setText(p[21]);
    etPadL.setText(p[22]);
    etPadT.setText(p[23]);
    etPadR.setText(p[24]);
    etPadB.setText(p[25]);
    cbPadding.setChecked(!p[21].isEmpty() || !p[22].isEmpty() || !p[23].isEmpty() || !p[24].isEmpty() || !p[25].isEmpty());

    etMarAll.setText(p[26]);
    etMarL.setText(p[27]);
    etMarT.setText(p[28]);
    etMarR.setText(p[29]);
    etMarB.setText(p[30]);
    cbMargin.setChecked(!p[26].isEmpty() || !p[27].isEmpty() || !p[28].isEmpty() || !p[29].isEmpty() || !p[30].isEmpty());

    clickEffectType = Math.max(0, Math.min(CLICK_LABELS.length - 1, toInt(p[31], 0)));
    etRippleColor.setText(p[32].isEmpty() ? "#40FFFFFF" : p[32]);
    etRippleBorderWidth.setText(p[33]);
    etRippleBorderColor.setText(p[34]);
    cbClickEffect.setChecked(clickEffectType > 0);
    cbRippleBorder.setChecked(!p[33].isEmpty() || !p[34].isEmpty());
    applyClickUi();

    if (!p[39].isEmpty()) slGradOp1.set(toInt(p[39], 100));
    if (!p[40].isEmpty()) slGradOp2.set(toInt(p[40], 100));
    if (!p[41].isEmpty()) slStrokeOp.set(toInt(p[41], 100));
    if (!p[42].isEmpty()) slShadowOp.set(toInt(p[42], 100));
    if (!p[43].isEmpty()) slRippleOp.set(toInt(p[43], 25));
    if (!p[44].isEmpty()) slRippleBorderOp.set(toInt(p[44], 100));

    ready = true;
    updatePreview();
  }

  // ---- code

  private String currentCode() {
    DesignState s = readState();
    return xmlMode ? CodeBuilder.xml(s) : CodeBuilder.java(s);
  }

  private void showViewCodeDialog() {
    Overlay.Dialog d = overlay.show("Generated Code");
    TextView code = UiKit.text(ctx, d.themed, currentCode(), 11f, ColorRole.ON_SURFACE, false);
    code.setTypeface(Typeface.MONOSPACE);
    code.setTextIsSelectable(true);
    overlay.scrollText(d, code, 280f);

    LinearLayout bar = UiKit.row(ctx);
    Button toggle = UiKit.button(ctx, d.themed, xmlMode ? "Java" : "XML", UiKit.Tone.TERTIARY);
    Button close = closeButton(d, "Close", UiKit.Tone.NEUTRAL);
    Button copy = UiKit.button(ctx, d.themed, "Copy", UiKit.Tone.PRIMARY);
    bar.addView(toggle, UiKit.weight(ctx, 1f, 44, 0));
    bar.addView(close, UiKit.weight(ctx, 1f, 44, 8));
    bar.addView(copy, UiKit.weight(ctx, 1f, 44, 8));
    bar.setPadding(0, UiKit.dp(ctx, 12), 0, 0);
    d.add(bar);

    toggle.setOnClickListener(
        v -> {
          xmlMode = !xmlMode;
          toggle.setText(xmlMode ? "Java" : "XML");
          code.setText(currentCode());
        });
    copy.setOnClickListener(
        v -> {
          copyToClipboard("UI Studio Code", currentCode());
          toast((xmlMode ? "XML" : "Java") + " code copied to clipboard");
          d.dismiss();
          if (xmlMode) showShapeXmlInfoDialog();
        });
  }

  private void showCopyOptionsDialog() {
    Overlay.Dialog d = overlay.show("Copy Options");
    Button xml = UiKit.button(ctx, d.themed, "Copy Shape XML Code", UiKit.Tone.TERTIARY);
    Button java = UiKit.button(ctx, d.themed, "Copy Java Code", UiKit.Tone.PRIMARY);
    Button save = UiKit.button(ctx, d.themed, "Save files to /storage/emulated/0/DD", UiKit.Tone.TONAL);
    Button close = closeButton(d, "Close", UiKit.Tone.NEUTRAL);
    d.add(xml, UiKit.full(ctx, 46, 0));
    d.add(java, UiKit.full(ctx, 46, 8));
    d.add(save, UiKit.full(ctx, 46, 8));
    d.add(close, UiKit.full(ctx, 46, 8));

    xml.setOnClickListener(
        v -> {
          copyToClipboard("UI Studio Shape XML", CodeBuilder.xml(readState()));
          toast("Shape XML code copied!");
          d.dismiss();
          showShapeXmlInfoDialog();
        });
    java.setOnClickListener(
        v -> {
          copyToClipboard("UI Studio Java Code", CodeBuilder.java(readState()));
          toast("Java code copied to clipboard!");
          d.dismiss();
        });
    save.setOnClickListener(
        v -> {
          DesignState s = readState();
          try {
            List<File> files = CodeSaver.save(s.cleanName(), CodeBuilder.java(s), CodeBuilder.xml(s));
            toast("Saved " + files.size() + " files to " + CodeSaver.OUTPUT_DIR.getAbsolutePath());
            d.dismiss();
          } catch (IOException e) {
            toast("Could not save: " + e.getMessage());
          }
        });
  }

  private void showShapeXmlInfoDialog() {
    Overlay.Dialog d = overlay.show("Shape XML Guide & Limitations");
    TextView info =
        UiKit.text(ctx, d.themed,
            "Not supported by shape XML:\n"
                + "\u2022 View dimensions (width / height)\n"
                + "\u2022 Padding & margins\n"
                + "\u2022 Elevation & shadow colors\n"
                + "\u2022 Click effects & ripples\n"
                + "\u2022 Different border width per side (use the Java code)\n\n"
                + "How to use:\n"
                + "1. Create an XML file in res/drawable/ (e.g. custom_bg.xml).\n"
                + "2. Paste the copied shape code inside.\n"
                + "3. Apply it with android:background=\"@drawable/custom_bg\"",
            13f, ColorRole.ON_SURFACE, false);
    overlay.scrollText(d, info, 220f);
    Button ok = UiKit.button(ctx, d.themed, "Got It & Close", UiKit.Tone.PRIMARY);
    ok.setOnClickListener(v -> d.dismiss());
    d.add(ok, UiKit.full(ctx, 46, 12));
  }
}
