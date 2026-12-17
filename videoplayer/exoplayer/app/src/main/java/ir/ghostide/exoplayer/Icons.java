package ir.ghostide.exoplayer;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/** Vector-style icons drawn in code (24x24 grid), so no drawable resources are needed. */
final class Icons extends Drawable {

  enum T {
    PLAY,
    PAUSE,
    NEXT,
    PREV,
    REWIND,
    FORWARD,
    BACK,
    CC,
    AUDIO,
    MORE,
    LOCK,
    UNLOCK,
    ROTATE,
    ASPECT,
    LIST,
    LOOP_ONE,
    LOOP_ALL,
    LOOP_OFF,
    PLAY_CIRCLE
  }

  private final T type;
  private final int color;
  private final int size;
  private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
  private int alpha = 255;
  private ColorFilter filter;

  Icons(T type, int color) {
    this(type, color, 48);
  }

  Icons(T type, int color, int sizePx) {
    this.type = type;
    this.color = color;
    this.size = sizePx;
    fill.setStyle(Paint.Style.FILL);
    stroke.setStyle(Paint.Style.STROKE);
    stroke.setStrokeWidth(2f);
    stroke.setStrokeCap(Paint.Cap.ROUND);
    stroke.setStrokeJoin(Paint.Join.ROUND);
    text.setTextAlign(Paint.Align.CENTER);
    text.setTypeface(Typeface.DEFAULT_BOLD);
  }

  @Override
  public int getIntrinsicWidth() {
    return size;
  }

  @Override
  public int getIntrinsicHeight() {
    return size;
  }

  @Override
  public void setAlpha(int a) {
    alpha = a;
    invalidateSelf();
  }

  @Override
  public void setColorFilter(ColorFilter cf) {
    filter = cf;
    invalidateSelf();
  }

  @Override
  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }

  @Override
  public void draw(Canvas c) {
    Rect b = getBounds();
    if (b.isEmpty()) return;
    int a = type == T.LOOP_OFF ? alpha * 90 / 255 : alpha;
    for (Paint p : new Paint[] {fill, stroke, text}) {
      p.setColor(color);
      p.setAlpha(a);
      p.setColorFilter(filter);
    }

    float s = Math.min(b.width(), b.height()) / 24f;
    c.save();
    c.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f);
    c.scale(s, s);

    switch (type) {
      case PLAY:
        c.drawPath(poly(8, 5, 19, 12, 8, 19), fill);
        break;
      case PAUSE:
        c.drawRect(6f, 5f, 10f, 19f, fill);
        c.drawRect(14f, 5f, 18f, 19f, fill);
        break;
      case NEXT:
        c.drawPath(poly(6, 5, 15, 12, 6, 19), fill);
        c.drawRect(16.5f, 5f, 19f, 19f, fill);
        break;
      case PREV:
        c.drawPath(poly(18, 5, 9, 12, 18, 19), fill);
        c.drawRect(5f, 5f, 7.5f, 19f, fill);
        break;
      case FORWARD:
        arcArrow(c, 12f, 13f, 7.5f, 20f, 280f);
        label(c, "10", 12f, 15.8f, 7.4f);
        break;
      case REWIND:
        c.save();
        c.scale(-1f, 1f, 12f, 12f);
        arcArrow(c, 12f, 13f, 7.5f, 20f, 280f);
        c.restore();
        label(c, "10", 12f, 15.8f, 7.4f);
        break;
      case BACK:
        stroke.setStrokeWidth(2.2f);
        c.drawLine(19f, 12f, 5f, 12f, stroke);
        c.drawLine(11.5f, 5.5f, 5f, 12f, stroke);
        c.drawLine(5f, 12f, 11.5f, 18.5f, stroke);
        stroke.setStrokeWidth(2f);
        break;
      case CC:
        c.drawRoundRect(new RectF(3f, 5f, 21f, 19f), 3f, 3f, stroke);
        label(c, "CC", 12f, 14.6f, 7.2f);
        break;
      case AUDIO:
        c.drawCircle(8f, 17f, 3f, fill);
        stroke.setStrokeWidth(2.2f);
        c.drawLine(11f, 17f, 11f, 5f, stroke);
        stroke.setStrokeWidth(2f);
        c.drawPath(poly(11, 5, 18, 8, 18, 11.5f), fill);
        break;
      case MORE:
        c.drawCircle(12f, 5f, 2f, fill);
        c.drawCircle(12f, 12f, 2f, fill);
        c.drawCircle(12f, 19f, 2f, fill);
        break;
      case LOCK:
        c.drawRoundRect(new RectF(6f, 11f, 18f, 20.5f), 2f, 2f, fill);
        c.drawArc(new RectF(8f, 3.5f, 16f, 12.5f), 180f, 180f, false, stroke);
        c.drawLine(8f, 8f, 8f, 11f, stroke);
        c.drawLine(16f, 8f, 16f, 11f, stroke);
        break;
      case UNLOCK:
        c.drawRoundRect(new RectF(6f, 11f, 18f, 20.5f), 2f, 2f, fill);
        c.drawArc(new RectF(8f, 1.5f, 16f, 10.5f), 180f, 180f, false, stroke);
        c.drawLine(8f, 6f, 8f, 11f, stroke);
        break;
      case ROTATE:
        c.drawRoundRect(new RectF(3f, 10f, 15f, 20f), 2f, 2f, stroke);
        arcArrow(c, 15f, 9f, 5.5f, 200f, 200f);
        break;
      case ASPECT:
        c.drawPath(line3(4, 9, 4, 4, 9, 4), stroke);
        c.drawPath(line3(15, 4, 20, 4, 20, 9), stroke);
        c.drawPath(line3(20, 15, 20, 20, 15, 20), stroke);
        c.drawPath(line3(9, 20, 4, 20, 4, 15), stroke);
        break;
      case LIST:
        for (int i = 0; i < 3; i++) {
          float y = 7f + i * 5f;
          c.drawCircle(5f, y, 1.4f, fill);
          c.drawLine(9f, y, 20f, y, stroke);
        }
        break;
      case LOOP_ONE:
        arcArrow(c, 12f, 12f, 7.5f, 30f, 280f);
        label(c, "1", 12f, 14.8f, 8f);
        break;
      case LOOP_ALL:
        arcArrow(c, 12f, 12f, 7.5f, 30f, 280f);
        break;
      case LOOP_OFF:
        arcArrow(c, 12f, 12f, 7.5f, 30f, 280f);
        c.drawLine(4.5f, 19.5f, 19.5f, 4.5f, stroke);
        break;
      case PLAY_CIRCLE:
        c.drawCircle(12f, 12f, 9f, stroke);
        c.drawPath(poly(10, 8.2f, 16, 12, 10, 15.8f), fill);
        break;
    }
    c.restore();
  }

  private static Path poly(float... p) {
    Path path = new Path();
    path.moveTo(p[0], p[1]);
    for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
    path.close();
    return path;
  }

  private static Path line3(float x1, float y1, float x2, float y2, float x3, float y3) {
    Path path = new Path();
    path.moveTo(x1, y1);
    path.lineTo(x2, y2);
    path.lineTo(x3, y3);
    return path;
  }

  private void label(Canvas c, String t, float x, float baseline, float size) {
    text.setTextSize(size);
    c.drawText(t, x, baseline, text);
  }

  /** Clockwise arc with an arrow head at its end. */
  private void arcArrow(Canvas c, float cx, float cy, float r, float start, float sweep) {
    c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), start, sweep, false, stroke);
    double a = Math.toRadians(start + sweep);
    float px = cx + r * (float) Math.cos(a);
    float py = cy + r * (float) Math.sin(a);
    float tx = (float) -Math.sin(a), ty = (float) Math.cos(a); // clockwise tangent
    float nx = -ty, ny = tx;
    Path h = new Path();
    h.moveTo(px + tx * 3.2f, py + ty * 3.2f);
    h.lineTo(px - tx * 0.8f + nx * 2.6f, py - ty * 0.8f + ny * 2.6f);
    h.lineTo(px - tx * 0.8f - nx * 2.6f, py - ty * 0.8f - ny * 2.6f);
    h.close();
    c.drawPath(h, fill);
  }
}
