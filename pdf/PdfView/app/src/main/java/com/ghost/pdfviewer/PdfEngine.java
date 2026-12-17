package com.ghost.pdfviewer;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Owns the PdfRenderer. PdfRenderer is not thread safe and can only keep one page open, so every
 * call runs on one worker thread. Results are delivered on the main thread.
 */
final class PdfEngine {

  interface OpenListener {
    void onOpened(PdfEngine engine);

    void onError(String message);
  }

  interface BitmapListener {
    void onBitmap(Bitmap bitmap);

    default void onFailed() {}
  }

  static final class Job {
    volatile boolean cancelled;

    void cancel() {
      cancelled = true;
    }
  }

  private final File file;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());
  private volatile boolean closed;

  private ParcelFileDescriptor fd;
  private PdfRenderer renderer;

  int pageCount;
  float[] pageWidth;
  float[] pageHeight;

  PdfEngine(File file) {
    this.file = file;
  }

  void open(OpenListener listener) {
    worker.execute(
        () -> {
          try {
            fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            int n = renderer.getPageCount();
            if (n <= 0) {
              throw new IllegalStateException("This PDF has no pages");
            }
            float[] w = new float[n];
            float[] h = new float[n];
            for (int i = 0; i < n; i++) {
              if (closed) {
                return;
              }
              PdfRenderer.Page p = renderer.openPage(i);
              try {
                w[i] = Math.max(1, p.getWidth());
                h[i] = Math.max(1, p.getHeight());
              } finally {
                p.close();
              }
            }
            pageCount = n;
            pageWidth = w;
            pageHeight = h;
            main.post(
                () -> {
                  if (!closed) {
                    listener.onOpened(this);
                  }
                });
          } catch (SecurityException e) {
            releaseNow();
            fail(listener, "This PDF is password protected and can't be opened here.");
          } catch (Throwable e) {
            releaseNow();
            String m = e.getMessage();
            fail(listener, "Could not open PDF" + (m != null && !m.isEmpty() ? ": " + m : "."));
          }
        });
  }

  private void fail(OpenListener listener, String message) {
    main.post(
        () -> {
          if (!closed) {
            listener.onError(message);
          }
        });
  }

  /**
   * Renders a region. {@code scale} is pixels per PDF point; {@code left/top} is the region origin
   * in pixels at that scale, {@code w/h} is the bitmap size.
   */
  Job render(
      final int index,
      final float scale,
      final int left,
      final int top,
      final int w,
      final int h,
      final BitmapListener listener) {
    final Job job = new Job();
    worker.execute(
        () -> {
          if (job.cancelled || closed || renderer == null) {
            return;
          }
          Bitmap bmp = null;
          try {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0xFFFFFFFF);
            PdfRenderer.Page page = renderer.openPage(index);
            try {
              Matrix m = new Matrix();
              m.setScale(scale, scale);
              m.postTranslate(-left, -top);
              page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } finally {
              page.close();
            }
          } catch (Throwable e) {
            bmp = null;
          }
          final Bitmap result = bmp;
          main.post(
              () -> {
                if (closed || job.cancelled) {
                  return;
                }
                if (result == null) {
                  listener.onFailed();
                } else {
                  listener.onBitmap(result);
                }
              });
        });
    return job;
  }

  private void releaseNow() {
    try {
      if (renderer != null) {
        renderer.close();
      }
    } catch (Throwable ignored) {
    }
    try {
      if (fd != null) {
        fd.close();
      }
    } catch (Throwable ignored) {
    }
    renderer = null;
    fd = null;
  }

  void close() {
    closed = true;
    try {
      worker.execute(this::releaseNow);
    } catch (Throwable ignored) {
    }
    worker.shutdown();
  }
}
