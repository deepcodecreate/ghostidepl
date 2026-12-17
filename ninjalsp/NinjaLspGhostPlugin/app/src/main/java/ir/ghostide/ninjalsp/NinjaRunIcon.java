package ir.ghostide.ninjalsp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import ir.hanzodev1375.ghostide.ide.ui.api.PluginIconState;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginToolbarIcon;

/** Run button shown in the editor toolbar. */
final class NinjaRunIcon implements PluginToolbarIcon {

  private final NinjaRunner runner;
  private final Drawable icon;

  NinjaRunIcon(NinjaRunner runner, Context context) {
    this.runner = runner;
    this.icon = new PlayDrawable(context.getResources().getDisplayMetrics().density);
  }

  @Override
  public String getId() {
    return "ir.ghostide.ninjalsp.run";
  }

  @Override
  public String getTitle() {
    return "Run Ninja file";
  }

  @Override
  public PluginIconState getState() {
    return PluginIconState.Editor;
  }

  @Override
  public Drawable getIcon() {
    return icon;
  }

  @Override
  public void onClick(View anchor) {
    runner.run();
  }

  private static final class PlayDrawable extends Drawable {
    private static final int COLOR = 0xFF5B9BF8;
    private static final int SIZE_DP = 24;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int size;

    PlayDrawable(float density) {
      paint.setColor(COLOR);
      paint.setStyle(Paint.Style.FILL);
      size = Math.round(SIZE_DP * density);
    }

    @Override
    public void draw(Canvas canvas) {
      Rect bounds = getBounds();
      float side = Math.min(bounds.width(), bounds.height()) * 0.5f;
      float left = bounds.exactCenterX() - side * 0.4f;
      float top = bounds.exactCenterY() - side / 2f;
      path.reset();
      path.moveTo(left, top);
      path.lineTo(left, top + side);
      path.lineTo(left + side * 0.87f, top + side / 2f);
      path.close();
      canvas.drawPath(path, paint);
    }

    @Override
    public void setAlpha(int alpha) {
      paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
      paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
      return size;
    }

    @Override
    public int getIntrinsicHeight() {
      return size;
    }
  }
}
