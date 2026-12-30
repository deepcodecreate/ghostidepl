package ir.ghostide.composepreview;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import ir.theme.M3Theme;

final class PreviewGlyphDrawable extends Drawable {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path triangle = new Path();
  private final RectF rect = new RectF();

  @Override
  public void draw(Canvas canvas) {
    Rect bounds = getBounds();
    if (bounds.isEmpty()) return;
    float radius = bounds.width() * 0.24f;
    rect.set(bounds.left, bounds.top, bounds.right, bounds.bottom);
    paint.setColor(M3Theme.primary());
    canvas.drawRoundRect(rect, radius, radius, paint);

    float left = bounds.left + bounds.width() * 0.38f;
    float right = bounds.left + bounds.width() * 0.72f;
    float top = bounds.top + bounds.height() * 0.28f;
    float bottom = bounds.top + bounds.height() * 0.72f;
    triangle.reset();
    triangle.moveTo(left, top);
    triangle.lineTo(right, (top + bottom) / 2f);
    triangle.lineTo(left, bottom);
    triangle.close();
    paint.setColor(M3Theme.onPrimary());
    canvas.drawPath(triangle, paint);
  }

  @Override
  public void setAlpha(int alpha) {
    paint.setAlpha(alpha);
    invalidateSelf();
  }

  @Override
  public void setColorFilter(ColorFilter colorFilter) {
    paint.setColorFilter(colorFilter);
    invalidateSelf();
  }

  @Override
  @SuppressWarnings("deprecation")
  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }

  @Override
  public int getIntrinsicWidth() {
    return 24;
  }

  @Override
  public int getIntrinsicHeight() {
    return 24;
  }
}
