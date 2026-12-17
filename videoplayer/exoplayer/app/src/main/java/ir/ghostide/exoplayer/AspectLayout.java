package ir.ghostide.exoplayer;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/** Sizes its children to the video aspect ratio according to the chosen resize mode. */
final class AspectLayout extends FrameLayout {
  static final int FIT = 0, FILL = 1, ZOOM = 2, R16_9 = 3, R4_3 = 4;

  private float videoAspect = 0f;
  private int mode = FIT;

  // continuous pinch zoom (>1) and pan offset in pixels
  private float zoom = 1f;
  private float panX = 0f;
  private float panY = 0f;

  AspectLayout(Context c) {
    super(c);
  }

  void setVideoAspect(float aspect) {
    if (Math.abs(aspect - videoAspect) > 0.001f) {
      videoAspect = aspect;
      requestLayout();
    }
  }

  void setMode(int m) {
    if (m != mode) {
      mode = m;
      requestLayout();
    }
  }

  void setZoom(float z) {
    z = Math.max(1f, z);
    if (Math.abs(z - zoom) > 0.001f) {
      zoom = z;
      requestLayout();
    }
  }

  void setPan(float x, float y) {
    if (Math.abs(x - panX) > 0.5f || Math.abs(y - panY) > 0.5f) {
      panX = x;
      panY = y;
      requestLayout();
    }
  }

  void resetZoom() {
    zoom = 1f;
    panX = 0f;
    panY = 0f;
    requestLayout();
  }

  @Override
  protected void onMeasure(int wSpec, int hSpec) {
    int w = MeasureSpec.getSize(wSpec);
    int h = MeasureSpec.getSize(hSpec);
    setMeasuredDimension(w, h);
    if (w <= 0 || h <= 0) return;

    float a = mode == R16_9 ? 16f / 9f : mode == R4_3 ? 4f / 3f : videoAspect;
    float viewAspect = w / (float) h;
    int tw, th;
    if (a <= 0f || mode == FILL) {
      tw = w;
      th = h;
    } else if (mode == ZOOM) {
      if (viewAspect > a) {
        tw = w;
        th = Math.round(w / a);
      } else {
        th = h;
        tw = Math.round(h * a);
      }
    } else {
      if (viewAspect > a) {
        th = h;
        tw = Math.round(h * a);
      } else {
        tw = w;
        th = Math.round(w / a);
      }
    }
    if (zoom > 1f) {
      tw = Math.round(tw * zoom);
      th = Math.round(th * zoom);
    }
    for (int i = 0; i < getChildCount(); i++) {
      getChildAt(i)
          .measure(
              MeasureSpec.makeMeasureSpec(tw, MeasureSpec.EXACTLY),
              MeasureSpec.makeMeasureSpec(th, MeasureSpec.EXACTLY));
    }
  }

  @Override
  protected void onLayout(boolean changed, int l, int t, int r, int b) {
    int w = r - l, h = b - t;
    for (int i = 0; i < getChildCount(); i++) {
      View v = getChildAt(i);
      int cw = v.getMeasuredWidth(), ch = v.getMeasuredHeight();
      int maxX = Math.max(0, (cw - w) / 2);
      int maxY = Math.max(0, (ch - h) / 2);
      int px = Math.round(Math.max(-maxX, Math.min(maxX, panX)));
      int py = Math.round(Math.max(-maxY, Math.min(maxY, panY)));
      int x = (w - cw) / 2 + px, y = (h - ch) / 2 + py;
      v.layout(x, y, x + cw, y + ch);
    }
  }
}
