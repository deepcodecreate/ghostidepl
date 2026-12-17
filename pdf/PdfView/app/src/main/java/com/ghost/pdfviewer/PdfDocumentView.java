package com.ghost.pdfviewer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.OverScroller;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Continuous-scroll PDF view with pinch zoom, double-tap zoom, pan, fling, a fast scroller, and
 * sharp re-rendering of the visible area at the current zoom. Uses only framework classes.
 */
final class PdfDocumentView extends View {

  interface Listener {
    void onPageChanged(int page, int total);

    void onTap();

    void onUserScroll();
  }

  private static final float MAX_ZOOM = 6f;
  private static final float DOUBLE_TAP_ZOOM = 2.5f;
  private static final float DETAIL_THRESHOLD = 1.05f;
  private static final int MAX_BASE_DIM = 4096;
  private static final long MAX_DETAIL_PIXELS = 6_000_000L;

  private static final class Detail {
    Bitmap bmp;
    float zoom;
    int left;
    int top;
  }

  private final float density;
  private final float margin;
  private final float gap;
  private final float padBottom;
  private float padTop;

  private PdfEngine engine;
  private int pageCount;
  private float[] ptW;
  private float[] ptH;
  private float[] docTop;
  private float[] docHeight;
  private float[] docLeft;
  private float[] docWidth;
  private float baseW;
  private float docTotalH;
  private float docTotalW;
  private boolean horizontal;
  private boolean flingHandled;
  private int initialPage;

  private float zoom = 1f;
  private float tx;
  private float ty;
  private int viewW;
  private int viewH;

  private final OverScroller scroller;
  private final GestureDetector gestures;
  private final ScaleGestureDetector scaler;
  private ValueAnimator anim;
  private boolean touching;
  private boolean flinging;
  private boolean workPosted;
  private float lastFocusX;
  private float lastFocusY;
  private int lastNotifiedPage = -1;
  private Listener listener;

  private final LruCache<Integer, Bitmap> baseCache;
  private final Map<Integer, PdfEngine.Job> pendingBase = new HashMap<>();
  private final Map<Integer, Detail> details = new HashMap<>();
  private final Map<Integer, PdfEngine.Job> pendingDetail = new HashMap<>();

  private boolean night;
  private int bgColor = 0xFF303030;
  private int accent = 0xFF6750A4;
  private int onAccent = 0xFFFFFFFF;
  private int faintText = 0x66808080;

  private final Paint pagePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
  private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint borderPaint = new Paint();
  private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect = new RectF();
  private final RectF dst = new RectF();
  private final ColorMatrixColorFilter nightFilter;

  // fast scroller
  private final float thumbW;
  private final float thumbH;
  private boolean draggingThumb;
  private long thumbHideAt;

  private final Runnable workRunnable =
      () -> {
        workPosted = false;
        updateWork();
      };
  private final Runnable settleRunnable = this::requestDetails;
  private final Runnable thumbHideRunnable = this::postInvalidateOnAnimation;

  PdfDocumentView(Context context) {
    super(context);
    density = context.getResources().getDisplayMetrics().density;
    margin = 8f * density;
    gap = 10f * density;
    padBottom = 80f * density;
    padTop = 8f * density;
    thumbW = 6f * density;
    thumbH = 56f * density;

    long maxMem = Runtime.getRuntime().maxMemory();
    int cacheBytes = (int) Math.min(72L * 1024 * 1024, maxMem / 6);
    baseCache =
        new LruCache<Integer, Bitmap>(Math.max(cacheBytes, 16 * 1024 * 1024)) {
          @Override
          protected int sizeOf(Integer key, Bitmap value) {
            return value.getByteCount();
          }
        };

    float k = -0.8745f;
    nightFilter =
        new ColorMatrixColorFilter(
            new ColorMatrix(
                new float[] {
                  k, 0, 0, 0, 241,
                  0, k, 0, 0, 241,
                  0, 0, k, 0, 241,
                  0, 0, 0, 1, 0
                }));

    borderPaint.setStyle(Paint.Style.STROKE);
    borderPaint.setStrokeWidth(1f);
    textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setTextSize(14f * density);

    scroller = new OverScroller(context);
    scaler = new ScaleGestureDetector(context, new ScaleListener());
    scaler.setQuickScaleEnabled(false);
    gestures = new GestureDetector(context, new GestureListener());
    gestures.setIsLongpressEnabled(false);
    setWillNotDraw(false);
  }

  // ---------------------------------------------------------------- public api

  void setListener(Listener l) {
    listener = l;
  }

  void setColors(int bg, int accentColor, int onAccentColor, int faint) {
    bgColor = bg;
    accent = accentColor;
    onAccent = onAccentColor;
    faintText = faint;
    invalidate();
  }

  void setNightMode(boolean on) {
    night = on;
    invalidate();
  }

  boolean isNightMode() {
    return night;
  }

  void setTopReserve(int px) {
    float p = px + 8f * density;
    if (Math.abs(p - padTop) < 1f) {
      return;
    }
    padTop = p;
    if (engine != null && viewW > 0) {
      relayout(currentPage());
    }
  }

  void setInitialPage(int page) {
    initialPage = Math.max(0, page);
  }

  void setEngine(PdfEngine e) {
    release();
    engine = e;
    pageCount = e.pageCount;
    ptW = e.pageWidth;
    ptH = e.pageHeight;
    docTop = new float[pageCount];
    docHeight = new float[pageCount];
    docLeft = new float[pageCount];
    docWidth = new float[pageCount];
    lastNotifiedPage = -1;
    if (viewW > 0) {
      relayout(initialPage);
    }
  }

  int getPageCount() {
    return pageCount;
  }

  int currentPage() {
    if (pageCount == 0) {
      return 0;
    }
    if (horizontal) {
      return pageAtSlot((viewW / 2f - tx) / zoom);
    }
    return pageAtDocY((viewH / 2f - ty) / zoom);
  }

  void goToPage(int index) {
    if (pageCount == 0) {
      return;
    }
    int i = Math.max(0, Math.min(pageCount - 1, index));
    if (horizontal) {
      tx = -i * (float) viewW * zoom;
    } else {
      ty = i == 0 ? 0f : -(docTop[i] * zoom) + 6f * density;
    }
    changed();
  }

  void resetZoom() {
    animateZoom(1f, viewW / 2f, viewH / 2f);
  }

  void setHorizontal(boolean on) {
    if (horizontal == on) {
      return;
    }
    horizontal = on;
    if (engine != null && viewW > 0) {
      relayout(currentPage());
    }
  }

  boolean isHorizontal() {
    return horizontal;
  }

  /** Horizontal mode at (almost) fit zoom behaves like a pager that snaps to whole pages. */
  private boolean pagingActive() {
    return horizontal && zoom <= 1.02f && pageCount > 0 && viewW > 0;
  }

  private void snapTo(int page) {
    final float target = -page * (float) viewW;
    cancelAnim();
    final float start = tx;
    if (Math.abs(target - start) < 1f) {
      tx = target;
      changed();
      return;
    }
    ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
    a.setDuration(220);
    a.setInterpolator(new DecelerateInterpolator());
    a.addUpdateListener(
        va -> {
          float f = (Float) va.getAnimatedValue();
          tx = start + (target - start) * f;
          changed();
        });
    anim = a;
    a.start();
  }

  void release() {
    removeCallbacks(workRunnable);
    removeCallbacks(settleRunnable);
    cancelAnim();
    for (PdfEngine.Job j : pendingBase.values()) {
      j.cancel();
    }
    for (PdfEngine.Job j : pendingDetail.values()) {
      j.cancel();
    }
    pendingBase.clear();
    pendingDetail.clear();
    details.clear();
    baseCache.evictAll();
    workPosted = false;
  }

  // ------------------------------------------------------------------- layout

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    boolean widthChanged = w != viewW || (horizontal && h != viewH);
    int keep = (engine != null && viewW > 0) ? currentPage() : initialPage;
    viewW = w;
    viewH = h;
    if (engine != null && w > 0) {
      if (widthChanged || docTotalH == 0f) {
        relayout(keep);
      } else {
        changed();
      }
    }
  }

  private void relayout(int keepPage) {
    for (PdfEngine.Job j : pendingBase.values()) {
      j.cancel();
    }
    for (PdfEngine.Job j : pendingDetail.values()) {
      j.cancel();
    }
    pendingBase.clear();
    pendingDetail.clear();
    details.clear();
    baseCache.evictAll();

    baseW = Math.max(1f, viewW - 2 * margin);
    if (!horizontal) {
      float y = padTop;
      for (int i = 0; i < pageCount; i++) {
        docLeft[i] = margin;
        docWidth[i] = baseW;
        docTop[i] = y;
        docHeight[i] = baseW * ptH[i] / ptW[i];
        y += docHeight[i] + gap;
      }
      docTotalH = y - gap + padBottom;
      docTotalW = viewW;
    } else {
      float availH = Math.max(1f, viewH - padTop - 56f * density);
      for (int i = 0; i < pageCount; i++) {
        float sc = Math.min(baseW / ptW[i], availH / ptH[i]);
        float w = ptW[i] * sc;
        float h = ptH[i] * sc;
        docWidth[i] = w;
        docHeight[i] = h;
        docLeft[i] = i * (float) viewW + (viewW - w) / 2f;
        docTop[i] = padTop + (availH - h) / 2f;
      }
      docTotalW = pageCount * (float) viewW;
      docTotalH = viewH;
    }
    zoom = 1f;
    tx = 0f;
    ty = 0f;
    lastNotifiedPage = -1;
    goToPage(keepPage);
  }

  private int pageAtDocY(float y) {
    int lo = 0;
    int hi = pageCount - 1;
    if (hi < 0 || y < docTop[0]) {
      return 0;
    }
    while (lo < hi) {
      int mid = (lo + hi + 1) >>> 1;
      if (docTop[mid] <= y) {
        lo = mid;
      } else {
        hi = mid - 1;
      }
    }
    return lo;
  }

  private int pageAtSlot(float x) {
    return Math.max(0, Math.min(pageCount - 1, (int) Math.floor(x / viewW)));
  }

  private int firstVisible() {
    if (horizontal) {
      return pageAtSlot(-tx / zoom);
    }
    float top = -ty / zoom;
    int f = pageAtDocY(top);
    if (f < pageCount - 1 && docTop[f] + docHeight[f] < top) {
      f++;
    }
    return f;
  }

  private int lastVisible() {
    if (horizontal) {
      return pageAtSlot((viewW - tx) / zoom);
    }
    return pageAtDocY((viewH - ty) / zoom);
  }

  private static float clampF(float v, float lo, float hi) {
    return Math.max(lo, Math.min(hi, v));
  }

  private void clampTranslation() {
    float cw = docTotalW * zoom;
    float ch = docTotalH * zoom;
    tx = clampF(tx, Math.min(0f, viewW - cw), 0f);
    ty = clampF(ty, Math.min(0f, viewH - ch), 0f);
  }

  private boolean scrollable() {
    return !horizontal && docTotalH * zoom > viewH * 1.5f;
  }

  /** Called whenever tx/ty/zoom changed. */
  private void changed() {
    if (pageCount == 0 || viewW == 0) {
      return;
    }
    clampTranslation();
    int cur = currentPage();
    if (cur != lastNotifiedPage) {
      lastNotifiedPage = cur;
      if (listener != null) {
        listener.onPageChanged(cur, pageCount);
      }
    }
    showThumb();
    if (!workPosted) {
      workPosted = true;
      postOnAnimation(workRunnable);
    }
    scheduleSettle();
    invalidate();
  }

  private void scheduleSettle() {
    removeCallbacks(settleRunnable);
    postDelayed(settleRunnable, 130);
  }

  private void showThumb() {
    if (!scrollable()) {
      return;
    }
    thumbHideAt = SystemClock.uptimeMillis() + 1000;
    removeCallbacks(thumbHideRunnable);
    postDelayed(thumbHideRunnable, 1000);
  }

  // ------------------------------------------------------------------ rendering

  private void updateWork() {
    if (engine == null || pageCount == 0 || viewW == 0) {
      return;
    }
    int from = Math.max(0, firstVisible() - 1);
    int to = Math.min(pageCount - 1, lastVisible() + 1);

    Iterator<Map.Entry<Integer, PdfEngine.Job>> it = pendingBase.entrySet().iterator();
    while (it.hasNext()) {
      Map.Entry<Integer, PdfEngine.Job> e = it.next();
      if (e.getKey() < from || e.getKey() > to) {
        e.getValue().cancel();
        it.remove();
      }
    }
    Iterator<Map.Entry<Integer, Detail>> dit = details.entrySet().iterator();
    while (dit.hasNext()) {
      int k = dit.next().getKey();
      if (k < from || k > to) {
        dit.remove();
      }
    }
    Iterator<Map.Entry<Integer, PdfEngine.Job>> pit = pendingDetail.entrySet().iterator();
    while (pit.hasNext()) {
      Map.Entry<Integer, PdfEngine.Job> e = pit.next();
      if (e.getKey() < from || e.getKey() > to) {
        e.getValue().cancel();
        pit.remove();
      }
    }

    int center = Math.max(from, Math.min(to, currentPage()));
    int span = Math.max(center - from, to - center);
    for (int d = 0; d <= span; d++) {
      requestBase(center + d, from, to);
      if (d > 0) {
        requestBase(center - d, from, to);
      }
    }
  }

  private void requestBase(final int i, int from, int to) {
    if (i < from || i > to) {
      return;
    }
    if (baseCache.get(i) != null || pendingBase.containsKey(i)) {
      return;
    }
    int pxW = Math.max(1, Math.round(docWidth[i]));
    float scale = pxW / ptW[i];
    int pxH = Math.max(1, Math.round(ptH[i] * scale));
    if (pxH > MAX_BASE_DIM) {
      scale = MAX_BASE_DIM / ptH[i];
      pxH = MAX_BASE_DIM;
      pxW = Math.max(1, Math.round(ptW[i] * scale));
    }
    PdfEngine.Job job =
        engine.render(
            i,
            scale,
            0,
            0,
            pxW,
            pxH,
            new PdfEngine.BitmapListener() {
              @Override
              public void onBitmap(Bitmap bitmap) {
                pendingBase.remove(i);
                baseCache.put(i, bitmap);
                invalidate();
              }

              @Override
              public void onFailed() {
                pendingBase.remove(i);
              }
            });
    pendingBase.put(i, job);
  }

  private void requestDetails() {
    if (engine == null || pageCount == 0 || viewW == 0) {
      return;
    }
    if (touching || flinging || draggingThumb || (anim != null && anim.isRunning())) {
      scheduleSettle();
      return;
    }
    if (zoom < DETAIL_THRESHOLD) {
      if (!details.isEmpty()) {
        details.clear();
        invalidate();
      }
      for (PdfEngine.Job j : pendingDetail.values()) {
        j.cancel();
      }
      pendingDetail.clear();
      return;
    }
    int first = firstVisible();
    int last = lastVisible();
    float pad = 56f * density;
    for (int i = first; i <= last; i++) {
      final int page = i;
      float pl = tx + docLeft[i] * zoom;
      float pt = ty + docTop[i] * zoom;
      float pw = docWidth[i] * zoom;
      float ph = docHeight[i] * zoom;

      // what is strictly needed (viewport only)
      float nx0 = Math.max(pl, 0f);
      float nx1 = Math.min(pl + pw, (float) viewW);
      float ny0 = Math.max(pt, 0f);
      float ny1 = Math.min(pt + ph, (float) viewH);
      if (nx1 <= nx0 || ny1 <= ny0) {
        continue;
      }
      Detail have = details.get(i);
      if (have != null && Math.abs(have.zoom / zoom - 1f) < 0.01f) {
        float hl = pl + have.left;
        float ht = pt + have.top;
        if (hl <= nx0 + 1f
            && ht <= ny0 + 1f
            && hl + have.bmp.getWidth() >= nx1 - 1f
            && ht + have.bmp.getHeight() >= ny1 - 1f) {
          continue;
        }
      }
      if (pendingDetail.containsKey(i)) {
        pendingDetail.get(i).cancel();
        pendingDetail.remove(i);
      }

      // padded region to render
      float x0 = Math.max(pl, -pad);
      float x1 = Math.min(pl + pw, viewW + pad);
      float y0 = Math.max(pt, -pad);
      float y1 = Math.min(pt + ph, viewH + pad);
      int rl = (int) Math.floor(x0 - pl);
      int rt = (int) Math.floor(y0 - pt);
      int rw = (int) Math.ceil(x1 - pl) - rl;
      int rh = (int) Math.ceil(y1 - pt) - rt;
      if (rw <= 0 || rh <= 0 || (long) rw * rh > MAX_DETAIL_PIXELS) {
        continue;
      }
      final float zoomAtRequest = zoom;
      final int fl = rl;
      final int ft = rt;
      float scale = (docWidth[i] / ptW[i]) * zoom;
      PdfEngine.Job job =
          engine.render(
              i,
              scale,
              rl,
              rt,
              rw,
              rh,
              new PdfEngine.BitmapListener() {
                @Override
                public void onBitmap(Bitmap bitmap) {
                  pendingDetail.remove(page);
                  Detail d = new Detail();
                  d.bmp = bitmap;
                  d.zoom = zoomAtRequest;
                  d.left = fl;
                  d.top = ft;
                  details.put(page, d);
                  invalidate();
                }

                @Override
                public void onFailed() {
                  pendingDetail.remove(page);
                }
              });
      pendingDetail.put(i, job);
    }
  }

  // --------------------------------------------------------------------- drawing

  @Override
  protected void onDraw(Canvas canvas) {
    canvas.drawColor(night ? 0xFF0B0B0D : bgColor);
    if (pageCount == 0 || viewW == 0) {
      return;
    }
    pagePaint.setColorFilter(night ? nightFilter : null);
    int first = firstVisible();
    int last = Math.min(lastVisible(), pageCount - 1);
    for (int i = first; i <= last; i++) {
      drawPage(canvas, i);
    }
    drawScroller(canvas);
  }

  private void drawPage(Canvas canvas, int i) {
    float left = tx + docLeft[i] * zoom;
    float top = ty + docTop[i] * zoom;
    float w = docWidth[i] * zoom;
    float h = docHeight[i] * zoom;
    rect.set(left, top, left + w, top + h);

    borderPaint.setColor(night ? 0x33FFFFFF : 0x33000000);
    canvas.drawRect(
        rect.left - 0.5f, rect.top - 0.5f, rect.right + 0.5f, rect.bottom + 0.5f, borderPaint);

    Bitmap base = baseCache.get(i);
    if (base != null) {
      canvas.drawBitmap(base, null, rect, pagePaint);
    } else {
      fillPaint.setColor(night ? 0xFF1A1A1E : 0xFFFFFFFF);
      canvas.drawRect(rect, fillPaint);
      textPaint.setColor(faintText);
      canvas.drawText(String.valueOf(i + 1), rect.centerX(), rect.centerY(), textPaint);
    }

    Detail d = details.get(i);
    if (d != null && d.bmp != null) {
      float k = zoom / d.zoom;
      if (k > 0.6f && k < 1.7f) {
        dst.set(
            left + d.left * k,
            top + d.top * k,
            left + (d.left + d.bmp.getWidth()) * k,
            top + (d.top + d.bmp.getHeight()) * k);
        canvas.save();
        canvas.clipRect(rect);
        canvas.drawBitmap(d.bmp, null, dst, pagePaint);
        canvas.restore();
      }
    }
  }

  private float thumbTop() {
    float range = docTotalH * zoom - viewH;
    float f = range > 0 ? clampF(-ty / range, 0f, 1f) : 0f;
    return f * (viewH - thumbH);
  }

  private void drawScroller(Canvas canvas) {
    if (!scrollable()) {
      return;
    }
    long now = SystemClock.uptimeMillis();
    int alpha;
    if (draggingThumb || now < thumbHideAt) {
      alpha = 255;
    } else {
      long dt = now - thumbHideAt;
      if (dt >= 250) {
        return;
      }
      alpha = (int) (255 * (1f - dt / 250f));
      postInvalidateOnAnimation();
    }
    float top = thumbTop();
    float right = viewW - 4f * density;
    fillPaint.setColor(accent);
    fillPaint.setAlpha(alpha);
    canvas.drawRoundRect(
        right - thumbW, top, right, top + thumbH, thumbW / 2f, thumbW / 2f, fillPaint);

    if (draggingThumb) {
      String label = (currentPage() + 1) + " / " + pageCount;
      textPaint.setTextSize(15f * density);
      float tw = textPaint.measureText(label);
      float bw = tw + 28f * density;
      float bh = 36f * density;
      float bx1 = right - thumbW - 12f * density;
      float by = clampF(top + thumbH / 2f - bh / 2f, 4f * density, viewH - bh - 4f * density);
      fillPaint.setColor(accent);
      fillPaint.setAlpha(255);
      canvas.drawRoundRect(bx1 - bw, by, bx1, by + bh, bh / 2f, bh / 2f, fillPaint);
      textPaint.setColor(onAccent);
      canvas.drawText(label, bx1 - bw / 2f, by + bh / 2f + 5f * density, textPaint);
      textPaint.setTextSize(14f * density);
    }
    fillPaint.setAlpha(255);
  }

  // ---------------------------------------------------------------------- input

  @Override
  public boolean onTouchEvent(MotionEvent ev) {
    int a = ev.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) {
      touching = true;
      flinging = false;
      flingHandled = false;
      scroller.forceFinished(true);
      cancelAnim();
    }
    boolean consumed = handleThumb(ev);
    if (!consumed) {
      scaler.onTouchEvent(ev);
      gestures.onTouchEvent(ev);
    }
    if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
      touching = false;
      if (pagingActive() && !flingHandled && !scaler.isInProgress() && !draggingThumb) {
        snapTo(pageAtSlot(-tx + viewW / 2f));
      }
      scheduleSettle();
    }
    return true;
  }

  private boolean handleThumb(MotionEvent ev) {
    switch (ev.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        if (scrollable()
            && SystemClock.uptimeMillis() < thumbHideAt
            && ev.getX() >= viewW - 36f * density) {
          float top = thumbTop();
          if (ev.getY() >= top - 16f * density && ev.getY() <= top + thumbH + 16f * density) {
            draggingThumb = true;
            dragThumbTo(ev.getY());
            return true;
          }
        }
        return false;
      case MotionEvent.ACTION_MOVE:
        if (draggingThumb) {
          dragThumbTo(ev.getY());
          return true;
        }
        return false;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        if (draggingThumb) {
          draggingThumb = false;
          showThumb();
          scheduleSettle();
          invalidate();
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  private void dragThumbTo(float y) {
    float track = Math.max(1f, viewH - thumbH);
    float f = clampF((y - thumbH / 2f) / track, 0f, 1f);
    ty = -f * Math.max(0f, docTotalH * zoom - viewH);
    thumbHideAt = Long.MAX_VALUE / 2;
    changed();
    thumbHideAt = SystemClock.uptimeMillis() + 1000;
    if (listener != null) {
      listener.onUserScroll();
    }
  }

  @Override
  public void computeScroll() {
    if (scroller.computeScrollOffset()) {
      tx = -scroller.getCurrX();
      ty = -scroller.getCurrY();
      changed();
      postInvalidateOnAnimation();
    } else if (flinging) {
      flinging = false;
      scheduleSettle();
    }
  }

  private void cancelAnim() {
    if (anim != null) {
      anim.cancel();
      anim = null;
    }
  }

  private void animateZoom(final float target, final float fx, final float fy) {
    if (pageCount == 0) {
      return;
    }
    cancelAnim();
    scroller.forceFinished(true);
    final float startZ = zoom;
    final float docX = (fx - tx) / zoom;
    final float docY = (fy - ty) / zoom;
    ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
    a.setDuration(240);
    a.setInterpolator(new DecelerateInterpolator());
    a.addUpdateListener(
        va -> {
          float f = (Float) va.getAnimatedValue();
          zoom = startZ + (target - startZ) * f;
          tx = fx - docX * zoom;
          ty = fy - docY * zoom;
          changed();
        });
    anim = a;
    a.start();
  }

  private final class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
    @Override
    public boolean onScaleBegin(ScaleGestureDetector d) {
      cancelAnim();
      scroller.forceFinished(true);
      lastFocusX = d.getFocusX();
      lastFocusY = d.getFocusY();
      return pageCount > 0;
    }

    @Override
    public boolean onScale(ScaleGestureDetector d) {
      float fx = d.getFocusX();
      float fy = d.getFocusY();
      float newZ = clampF(zoom * d.getScaleFactor(), 1f, MAX_ZOOM);
      float docX = (fx - tx) / zoom;
      float docY = (fy - ty) / zoom;
      zoom = newZ;
      tx = fx - docX * zoom + (fx - lastFocusX);
      ty = fy - docY * zoom + (fy - lastFocusY);
      lastFocusX = fx;
      lastFocusY = fy;
      changed();
      return true;
    }
  }

  private final class GestureListener extends GestureDetector.SimpleOnGestureListener {
    @Override
    public boolean onDown(MotionEvent e) {
      return true;
    }

    @Override
    public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
      if (scaler.isInProgress()) {
        return false;
      }
      tx -= dx;
      ty -= dy;
      changed();
      if (listener != null && (Math.abs(dy) > 2f || (horizontal && Math.abs(dx) > 2f))) {
        listener.onUserScroll();
      }
      return true;
    }

    @Override
    public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
      if (scaler.isInProgress()) {
        return false;
      }
      if (pagingActive()) {
        int target = pageAtSlot(-tx + viewW / 2f);
        if (vx < -700f) {
          target = Math.min(pageCount - 1, pageAtSlot(-tx) + 1);
        } else if (vx > 700f) {
          target = Math.max(0, pageAtSlot(-tx + viewW - 1f) - 1);
        }
        flingHandled = true;
        snapTo(target);
        return true;
      }
      int cw = Math.round(docTotalW * zoom);
      int ch = Math.round(docTotalH * zoom);
      scroller.fling(
          Math.round(-tx),
          Math.round(-ty),
          Math.round(-vx),
          Math.round(-vy),
          0,
          Math.max(0, cw - viewW),
          0,
          Math.max(0, ch - viewH));
      flinging = true;
      postInvalidateOnAnimation();
      return true;
    }

    @Override
    public boolean onDoubleTap(MotionEvent e) {
      float target = zoom > 1.3f ? 1f : Math.min(DOUBLE_TAP_ZOOM, MAX_ZOOM);
      animateZoom(target, e.getX(), e.getY());
      return true;
    }

    @Override
    public boolean onSingleTapConfirmed(MotionEvent e) {
      if (listener != null) {
        listener.onTap();
      }
      return true;
    }
  }
}
