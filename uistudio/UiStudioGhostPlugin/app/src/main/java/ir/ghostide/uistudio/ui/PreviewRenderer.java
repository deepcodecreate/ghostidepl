package ir.ghostide.uistudio.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import ir.ghostide.uistudio.model.DesignState;
import ir.ghostide.uistudio.model.DesignState.Stroke;

/** Paints a {@link DesignState} onto the preview view. Mirrors what CodeBuilder.java() generates. */
final class PreviewRenderer {

  static final int DEFAULT_W_DP = 140;
  static final int DEFAULT_H_DP = 90;

  private PreviewRenderer() {}

  static void render(Context c, View view, DesignState s) {
    float d = c.getResources().getDisplayMetrics().density;

    boolean effect = s.hasClickEffect();
    view.setClickable(effect);
    view.setFocusable(effect);

    if (effect && (s.clickType == 1 || s.clickType == 2)) {
      int rippleInt = DesignState.colorWithOpacity(
          DesignState.cleanHex(s.rippleColor, "#40FFFFFF"), s.rippleOpacity);
      ColorStateList rippleColor =
          new ColorStateList(
              new int[][] {
                new int[] {android.R.attr.state_pressed},
                new int[] {android.R.attr.state_focused},
                new int[] {}
              },
              new int[] {rippleInt, rippleInt, Color.TRANSPARENT});

      view.setClickable(true);
      view.setFocusable(true);

      GradientDrawable normal = styled(s, d, false);
      GradientDrawable pressed = styled(s, d, true);
      float[] radii = radiiPx(s, d);

      if (s.clickType == 1) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        if (radii != null) mask.setCornerRadii(radii);
        mask.setColor(Color.WHITE);
        Drawable finalMask = mask;
        if (s.rippleBorderOn && s.rippleBorderWidthDp() > 0f) {
          int inset = (int) (s.rippleBorderWidthDp() * d);
          finalMask = new InsetDrawable(mask, inset, inset, inset, inset);
        }

        Stroke st = s.stroke(false);
        Drawable normalContent = normal;
        if (st != null && !st.uniform()) {
          normalContent =
              new SideBorderDrawable(
                  normal, st.l * d, st.t * d, st.r * d, st.b * d,
                  DesignState.colorWithOpacity(st.hex, st.opacity), radii);
        }
        Drawable pressedContent = pressed;
        if (s.rippleBorderOn) {
          float p = s.rippleBorderWidthDp() * d;
          pressedContent =
              new SideBorderDrawable(
                  pressed, p, p, p, p,
                  DesignState.colorWithOpacity(s.rippleBorderHex(), s.rippleBorderOpacity), radii);
        }
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, pressedContent);
        states.addState(new int[] {android.R.attr.state_focused}, pressedContent);
        states.addState(new int[] {}, normalContent);
        view.setBackground(new RippleDrawable(rippleColor, states, finalMask));
      } else {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, pressed);
        states.addState(new int[] {android.R.attr.state_focused}, pressed);
        states.addState(new int[] {}, normal);
        view.setBackground(new RippleDrawable(rippleColor, states, null));
      }
      view.jumpDrawablesToCurrentState();
    } else {
      GradientDrawable g = styled(s, d, false);
      Stroke st = s.stroke(false);
      if (st != null && !st.uniform()) {
        view.setBackground(
            new SideBorderDrawable(
                g, st.l * d, st.t * d, st.r * d, st.b * d,
                DesignState.colorWithOpacity(st.hex, st.opacity), radiiPx(s, d)));
      } else {
        view.setBackground(g);
      }
    }

    if (s.elevOn && !DesignState.blank(s.elev)) {
      view.setElevation(DesignState.num(s.elev) * d);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        String shadow = DesignState.cleanHex(s.elevColor, "");
        if (!shadow.isEmpty()) {
          int color = DesignState.colorWithOpacity(shadow, s.shadowOpacity);
          view.setOutlineAmbientShadowColor(color);
          view.setOutlineSpotShadowColor(color);
        }
      }
    } else {
      view.setElevation(0f);
    }

    if (s.padOn) {
      view.setPadding(
          (int) (DesignState.num(s.padL) * d), (int) (DesignState.num(s.padT) * d),
          (int) (DesignState.num(s.padR) * d), (int) (DesignState.num(s.padB) * d));
    } else {
      view.setPadding(0, 0, 0, 0);
    }

    ViewGroup.LayoutParams raw = view.getLayoutParams();
    FrameLayout.LayoutParams lp =
        raw instanceof FrameLayout.LayoutParams
            ? (FrameLayout.LayoutParams) raw
            : new FrameLayout.LayoutParams(0, 0);
    lp.gravity = Gravity.CENTER;
    if (s.dimOn) {
      lp.width = dimension(s.widthMode, s.widthDp, d);
      lp.height = dimension(s.heightMode, s.heightDp, d);
    } else {
      lp.width = (int) (DEFAULT_W_DP * d);
      lp.height = (int) (DEFAULT_H_DP * d);
    }
    if (s.marOn) {
      lp.setMargins(
          (int) (DesignState.num(s.marL) * d), (int) (DesignState.num(s.marT) * d),
          (int) (DesignState.num(s.marR) * d), (int) (DesignState.num(s.marB) * d));
    } else {
      lp.setMargins(0, 0, 0, 0);
    }
    view.setLayoutParams(lp);
  }

  private static int dimension(int mode, String dp, float d) {
    if (mode == 0) return ViewGroup.LayoutParams.WRAP_CONTENT;
    if (mode == 1) return ViewGroup.LayoutParams.MATCH_PARENT;
    float v = DesignState.blank(dp) ? 120f : DesignState.num(dp);
    return (int) (v * d);
  }

  private static float[] radiiPx(DesignState s, float d) {
    float[] r = s.radiiDp();
    if (r == null) return null;
    return new float[] {r[0] * d, r[0] * d, r[1] * d, r[1] * d, r[2] * d, r[2] * d, r[3] * d, r[3] * d};
  }

  /** Fill, corners and (uniform) border. Non-uniform borders are drawn by SideBorderDrawable. */
  private static GradientDrawable styled(DesignState s, float d, boolean pressed) {
    GradientDrawable g = new GradientDrawable();
    g.setShape(GradientDrawable.RECTANGLE);

    if (s.fillType == 0) {
      g.setColor(DesignState.colorWithOpacity(s.solidColor, s.opacity));
    } else {
      int col1 = DesignState.colorWithOpacity(s.grad1, s.gradOp1);
      int col2 = DesignState.colorWithOpacity(s.grad2, s.gradOp2);
      float ratio = s.gradRatio / 100f;
      if (ratio <= 0.005f) {
        g.setColor(col2);
      } else if (ratio >= 0.995f) {
        g.setColor(col1);
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        g.setColors(new int[] {col1, col1, col2}, new float[] {0f, ratio, 1f});
      } else {
        g.setColors(new int[] {col1, col1, col2});
        g.setGradientCenter(ratio, ratio);
      }
      try {
        g.setOrientation(GradientDrawable.Orientation.valueOf(s.orientation));
      } catch (IllegalArgumentException ignored) {
        g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
      }
    }

    float[] radii = radiiPx(s, d);
    if (radii != null) g.setCornerRadii(radii);

    Stroke st = s.stroke(pressed);
    if (st != null && st.uniform()) {
      g.setStroke((int) (st.l * d), DesignState.colorWithOpacity(st.hex, st.opacity));
    }
    return g;
  }

  // ------------------------------------------------------------------ drawables

  /** Chess-board used as a transparent canvas. */
  static final class CheckerboardDrawable extends Drawable {
    private final Paint light = new Paint();
    private final Paint dark = new Paint();
    private final int cell;

    CheckerboardDrawable(float density) {
      light.setColor(Color.parseColor("#E0E0E0"));
      dark.setColor(Color.parseColor("#B0B0B0"));
      cell = Math.max(1, (int) (12 * density));
    }

    @Override
    public void draw(Canvas canvas) {
      Rect b = getBounds();
      boolean darkRow = false;
      for (int y = 0; y < b.height(); y += cell) {
        boolean darkCol = darkRow;
        for (int x = 0; x < b.width(); x += cell) {
          canvas.drawRect(
              x, y, Math.min(x + cell, b.width()), Math.min(y + cell, b.height()),
              darkCol ? dark : light);
          darkCol = !darkCol;
        }
        darkRow = !darkRow;
      }
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter cf) {}

    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
  }

  /** Background plus a border whose four sides can have different widths. */
  static final class SideBorderDrawable extends Drawable {
    private final Drawable bg;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float wL, wT, wR, wB;
    private final float[] radii;

    SideBorderDrawable(Drawable bg, float l, float t, float r, float b, int color, float[] radii) {
      this.bg = bg;
      this.wL = l;
      this.wT = t;
      this.wR = r;
      this.wB = b;
      this.radii = radii;
      paint.setColor(color);
      paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void draw(Canvas canvas) {
      Rect bounds = getBounds();
      bg.setBounds(bounds);
      bg.draw(canvas);
      if (wL <= 0 && wT <= 0 && wR <= 0 && wB <= 0) return;

      canvas.save();
      RectF outer = new RectF(bounds);
      RectF inner = new RectF(bounds.left + wL, bounds.top + wT, bounds.right - wR, bounds.bottom - wB);
      Path outerPath = new Path();
      Path innerPath = new Path();
      if (radii != null && radii.length == 8) {
        outerPath.addRoundRect(outer, radii, Path.Direction.CW);
        float[] side = {wL, wL, wR, wR, wR, wR, wL, wL};
        float[] in = new float[8];
        for (int i = 0; i < 8; i++) in[i] = Math.max(0f, radii[i] - side[i]);
        innerPath.addRoundRect(inner, in, Path.Direction.CW);
      } else {
        outerPath.addRect(outer, Path.Direction.CW);
        innerPath.addRect(inner, Path.Direction.CW);
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        canvas.clipOutPath(innerPath);
      } else {
        canvas.clipPath(innerPath, Region.Op.DIFFERENCE);
      }
      canvas.drawPath(outerPath, paint);
      canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
      paint.setAlpha(alpha);
      bg.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
      paint.setColorFilter(cf);
      bg.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
