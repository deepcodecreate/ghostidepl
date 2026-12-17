package com.ghost.pdfviewer;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Tiny canvas-drawn icon set, so the plugin needs no drawable resources. */
final class Icons {

  static final int BACK = 0;
  static final int MOON = 1;
  static final int SUN = 2;
  static final int FIT = 3;
  static final int GOTO = 4;
  static final int LAYOUT_H = 5;
  static final int LAYOUT_V = 6;

  private Icons() {}

  static Drawable create(int type, int color) {
    return new IconDrawable(type, color);
  }

  private static final class IconDrawable extends Drawable {
    private final int type;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    IconDrawable(int type, int color) {
      this.type = type;
      stroke.setStyle(Paint.Style.STROKE);
      stroke.setStrokeWidth(2.2f);
      stroke.setStrokeCap(Paint.Cap.ROUND);
      stroke.setStrokeJoin(Paint.Join.ROUND);
      stroke.setColor(color);
      fill.setStyle(Paint.Style.FILL);
      fill.setColor(color);
    }

    @Override
    public void draw(Canvas c) {
      Rect b = getBounds();
      float s = Math.min(b.width(), b.height()) / 24f;
      c.save();
      c.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f);
      c.scale(s, s);
      path.reset();
      switch (type) {
        case BACK:
          c.drawLine(20f, 12f, 5f, 12f, stroke);
          path.moveTo(11f, 6f);
          path.lineTo(5f, 12f);
          path.lineTo(11f, 18f);
          c.drawPath(path, stroke);
          break;
        case MOON:
          {
            Path a = new Path();
            a.addCircle(12f, 12f, 8f, Path.Direction.CW);
            Path cut = new Path();
            cut.addCircle(17f, 8.5f, 7f, Path.Direction.CW);
            a.op(cut, Path.Op.DIFFERENCE);
            c.drawPath(a, fill);
            break;
          }
        case SUN:
          c.drawCircle(12f, 12f, 4.2f, fill);
          for (int i = 0; i < 8; i++) {
            double ang = Math.PI / 4.0 * i;
            float cs = (float) Math.cos(ang);
            float sn = (float) Math.sin(ang);
            c.drawLine(12f + cs * 7.2f, 12f + sn * 7.2f, 12f + cs * 9.6f, 12f + sn * 9.6f, stroke);
          }
          break;
        case FIT:
          path.moveTo(4f, 9f);
          path.lineTo(4f, 4f);
          path.lineTo(9f, 4f);
          path.moveTo(15f, 4f);
          path.lineTo(20f, 4f);
          path.lineTo(20f, 9f);
          path.moveTo(20f, 15f);
          path.lineTo(20f, 20f);
          path.lineTo(15f, 20f);
          path.moveTo(9f, 20f);
          path.lineTo(4f, 20f);
          path.lineTo(4f, 15f);
          c.drawPath(path, stroke);
          break;
        case GOTO:
          c.drawRoundRect(new RectF(5f, 3.5f, 19f, 20.5f), 2.5f, 2.5f, stroke);
          c.drawLine(8.5f, 9f, 15.5f, 9f, stroke);
          c.drawLine(8.5f, 13f, 15.5f, 13f, stroke);
          c.drawLine(8.5f, 17f, 12.5f, 17f, stroke);
          break;
        case LAYOUT_H:
          c.drawRoundRect(new RectF(3.5f, 6f, 10.5f, 18f), 2f, 2f, stroke);
          c.drawRoundRect(new RectF(13.5f, 6f, 20.5f, 18f), 2f, 2f, stroke);
          break;
        case LAYOUT_V:
          c.drawRoundRect(new RectF(6f, 3.5f, 18f, 10.5f), 2f, 2f, stroke);
          c.drawRoundRect(new RectF(6f, 13.5f, 18f, 20.5f), 2f, 2f, stroke);
          break;
        default:
          break;
      }
      c.restore();
    }

    @Override
    public void setAlpha(int alpha) {
      stroke.setAlpha(alpha);
      fill.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
      stroke.setColorFilter(colorFilter);
      fill.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
