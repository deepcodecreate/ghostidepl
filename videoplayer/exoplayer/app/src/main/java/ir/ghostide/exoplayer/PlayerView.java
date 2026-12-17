package ir.ghostide.exoplayer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ir.theme.M3Theme;

/**
 * Full-screen ExoPlayer UI built as a plain View so the host can host it inside a
 * FilePanel / Fragment. No layout XML, no media3-ui.
 */
final class PlayerView {

  private final Activity activity;
  private final Context app;
  private final Prefs prefs;
  private final Resume resume;
  private final Handler handler = new Handler(Looper.getMainLooper());

  // colors straight from the host M3 theme (thememanager-release.aar)
  private final int cSurface = nz(M3Theme.surface(), 0xFF141218);
  private final int cSurfaceContainer = nz(M3Theme.surfaceContainer(), 0xFF211F26);
  private final int cOnSurface = nz(M3Theme.onSurface(), 0xFFE6E1E5);
  private final int accent = nz(M3Theme.primary(), 0xFFD0BCFF);
  private final int originalOrientation;
  private final float originalBrightness;

  private List<File> list;
  private int index;
  private ExoPlayer player;
  private File currentFile;
  private boolean locked;
  private boolean controlsVisible;
  private boolean dragging;
  private boolean userTextOff;
  private boolean subtitleDecided;
  private boolean lifecycleRegistered;
  private int tick;
  private int lastMax = -1;

  // pinch zoom / pan
  private float zoom = 1f;
  private float panX, panY, panStartX, panStartY;

  // gestures
  private int gestureMode; // 0 none, 1 seek, 2 brightness, 3 volume, 4 pan
  private long gestureStartPos;
  private long seekTarget = -1;
  private float brightness = 0.5f;
  private float volAcc;
  private boolean longPressActive;
  private float prevSpeed = 1f;

  // views
  private final FrameLayout root;
  private AspectLayout aspect;
  private SurfaceView surface;
  private TextView subText;
  private ImageView subImage;
  private FrameLayout controls;
  private TextView title, tvPos, tvDur, tvSpeed, indicator;
  private SeekBar seek;
  private ImageView btnPlay, btnPrev, btnNext, btnLoop, btnLock, btnUnlock;
  private ProgressBar spinner;
  private LinearLayout errorBox;
  private TextView errorText;
  private ScaleGestureDetector scaleDetector;

  private final Runnable hideControls = this::hideControlsNow;
  private final Runnable hideIndicator = () -> indicator.setVisibility(View.GONE);
  private final Runnable hideUnlock = () -> btnUnlock.setVisibility(View.GONE);
  private final Runnable ticker =
      new Runnable() {
        @Override
        public void run() {
          if (player == null) return;
          updateProgress();
          if (++tick % 12 == 0) savePosition();
          handler.postDelayed(this, 400);
        }
      };
  private final Runnable sleepRunnable =
      () -> {
        if (player != null) {
          player.pause();
          flash(S.t("Sleep timer: paused", "تایمر خواب: متوقف شد"));
        }
      };

  private final Application.ActivityLifecycleCallbacks lifecycle =
      new Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityPaused(Activity a) {
          if (a == activity && player != null) {
            player.pause();
            savePosition();
          }
        }
        @Override public void onActivityDestroyed(Activity a) {
          if (a == activity) releaseAll();
        }
        @Override public void onActivityCreated(Activity a, Bundle b) {}
        @Override public void onActivityStarted(Activity a) {}
        @Override public void onActivityResumed(Activity a) {}
        @Override public void onActivityStopped(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
      };

  PlayerView(Activity activity, Prefs prefs, Resume resume) {
    this.activity = activity;
    this.app = activity.getApplicationContext();
    this.prefs = prefs;
    this.resume = resume;
    this.originalOrientation = activity.getRequestedOrientation();
    this.originalBrightness =
        activity.getWindow() == null
            ? -1f
            : activity.getWindow().getAttributes().screenBrightness;
    this.brightness =
        originalBrightness > 0f ? Math.max(0.05f, Math.min(1f, originalBrightness)) : 0.5f;

    root = (FrameLayout) buildUi();
    root.addOnAttachStateChangeListener(
        new View.OnAttachStateChangeListener() {
          @Override public void onViewAttachedToWindow(View v) {
            enterFullscreen();
            if (list != null && player == null) start();
          }
          @Override public void onViewDetachedFromWindow(View v) {
            exitFullscreen();
            releaseAll();
          }
        });
  }

  Activity activity() {
    return activity;
  }

  View view() {
    return root;
  }

  /** Points the player at the given playlist + index, starting playback if the view is attached. */
  void open(List<File> list, int index) {
    this.list = list;
    this.index = index;
    this.userTextOff = false;
    if (root.isAttachedToWindow()) {
      releaseAll();
      start();
    }
  }

  /** Public release entry point used by HostFragment's back callback. */
  void releaseNow() {
    releaseAll();
  }

  // =====================================================================================
  // window / lifecycle
  // =====================================================================================

  private void enterFullscreen() {
    Window w = activity.getWindow();
    if (w == null) return;
    w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (Build.VERSION.SDK_INT >= 28) {
      WindowManager.LayoutParams lp = w.getAttributes();
      lp.layoutInDisplayCutoutMode =
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      w.setAttributes(lp);
    }
    hideSystemBars();
    if (!lifecycleRegistered) {
      lifecycleRegistered = true;
      try {
        activity.getApplication().registerActivityLifecycleCallbacks(lifecycle);
      } catch (RuntimeException ignored) {
      }
    }
  }

  private void exitFullscreen() {
    Window w = activity.getWindow();
    if (w == null) return;
    w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    WindowManager.LayoutParams lp = w.getAttributes();
    lp.screenBrightness = originalBrightness;
    w.setAttributes(lp);
    showSystemBars();
    // Always restore orientation, no matter what order detach/hide runs in.
    try {
      activity.setRequestedOrientation(originalOrientation);
    } catch (RuntimeException ignored) {
    }
    if (lifecycleRegistered) {
      lifecycleRegistered = false;
      try {
        activity.getApplication().unregisterActivityLifecycleCallbacks(lifecycle);
      } catch (RuntimeException ignored) {
      }
    }
  }

  private void hideSystemBars() {
    Window w = activity.getWindow();
    if (w == null) return;
    if (Build.VERSION.SDK_INT >= 30) {
      w.setDecorFitsSystemWindows(false);
      WindowInsetsController c = w.getInsetsController();
      if (c != null) {
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      }
    } else {
      w.getDecorView()
          .setSystemUiVisibility(
              View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                  | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_FULLSCREEN
                  | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                  | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
  }

  private void showSystemBars() {
    Window w = activity.getWindow();
    if (w == null) return;
    if (Build.VERSION.SDK_INT >= 30) {
      w.setDecorFitsSystemWindows(true);
      WindowInsetsController c = w.getInsetsController();
      if (c != null) c.show(WindowInsets.Type.systemBars());
    } else {
      w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
    }
  }

  void close() {
    if (locked) {
      flash(S.t("Locked", "قفل است"));
      return;
    }
    releaseAll();
    try {
      FragmentActivity fa = (FragmentActivity) activity;
      FragmentManager fm = fa.getSupportFragmentManager();
      Fragment f = fm.findFragment(root);
      if (f != null) {
        String tag = f.getTag();
        boolean popped =
            tag != null
                && fm.popBackStackImmediate(tag, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        if (!popped) {
          fm.beginTransaction().remove(f).commitAllowingStateLoss();
        }
        return;
      }
    } catch (Throwable ignored) {
    }
    try {
      activity.onBackPressed();
    } catch (Throwable ignored) {
    }
  }

  private void start() {
    if (player != null || list == null || list.isEmpty()) return;

    DefaultRenderersFactory rf =
        new DefaultRenderersFactory(app)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true);

    DefaultDataSource.Factory ds =
        new DefaultDataSource.Factory(
            app,
            new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setUserAgent("GhostIDE-ExoPlayer/1.0"));

    player =
        new ExoPlayer.Builder(app, rf)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(ds))
            .setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build();
    player.setSeekParameters(prefs.fastSeek() ? SeekParameters.CLOSEST_SYNC : SeekParameters.EXACT);
    player.setVideoSurfaceView(surface);
    player.addListener(listener);

    playIndex(index);
    applyResize();
    refreshLoopIcon();
    updateNavVisibility();
    handler.post(ticker);
    showControls();
  }

  private void playIndex(int i) {
    if (player == null || list == null || i < 0 || i >= list.size()) return;
    savePosition();
    index = i;
    currentFile = list.get(i);
    subtitleDecided = false;
    resetZoom();
    title.setText(currentFile.getName());
    hideError();

    File cache = new File(activity.getCacheDir(), "gpl_exoplayer_subs");
    MediaItem item = Media.itemFor(currentFile, cache, prefs);
    long start = prefs.resume() ? resume.get(currentFile) : 0L;
    player.setMediaItem(item, start > 0 ? start : C.TIME_UNSET);
    player.prepare();
    player.play();
    updateNavVisibility();
  }

  private void releaseAll() {
    handler.removeCallbacksAndMessages(null);
    savePosition();
    if (player != null) {
      player.removeListener(listener);
      player.release();
      player = null;
    }
    // ALWAYS restore orientation & brightness, independent of lifecycleRegistered.
    try {
      activity.setRequestedOrientation(originalOrientation);
    } catch (RuntimeException ignored) {
    }
    Window w = activity.getWindow();
    if (w != null) {
      try {
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = originalBrightness;
        w.setAttributes(lp);
      } catch (RuntimeException ignored) {
      }
    }
    if (lifecycleRegistered) {
      lifecycleRegistered = false;
      try {
        activity.getApplication().unregisterActivityLifecycleCallbacks(lifecycle);
      } catch (RuntimeException ignored) {
      }
    }
  }

  // =====================================================================================
  // player events
  // =====================================================================================

  private final Player.Listener listener =
      new Player.Listener() {
        @Override
        public void onPlaybackStateChanged(int state) {
          spinner.setVisibility(state == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
          if (state == Player.STATE_READY) hideError();
          if (state == Player.STATE_ENDED) onEnded();
          refreshPlayIcon();
        }

        @Override
        public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
          refreshPlayIcon();
          if (!playWhenReady) {
            handler.removeCallbacks(hideControls);
            savePosition();
          } else if (controlsVisible) {
            scheduleHide();
          }
        }

        @Override
        public void onVideoSizeChanged(VideoSize vs) {
          if (vs.width <= 0 || vs.height <= 0) return;
          float ar = vs.width * vs.pixelWidthHeightRatio / vs.height;
          if (vs.unappliedRotationDegrees % 180 != 0) ar = 1f / ar;
          aspect.setVideoAspect(ar);
        }

        @Override
        public void onPlaybackParametersChanged(PlaybackParameters p) {
          tvSpeed.setText(speedText(p.speed));
        }

        @Override
        public void onCues(CueGroup group) {
          SpannableStringBuilder sb = new SpannableStringBuilder();
          Bitmap bmp = null;
          for (Cue c : group.cues) {
            if (c.text != null) {
              if (sb.length() > 0) sb.append('\n');
              sb.append(c.text);
            } else if (c.bitmap != null) {
              bmp = c.bitmap;
            }
          }
          if (sb.length() > 0) {
            subText.setText(sb);
            subText.setVisibility(View.VISIBLE);
          } else {
            subText.setVisibility(View.GONE);
          }
          if (bmp != null) {
            subImage.setImageBitmap(bmp);
            subImage.setVisibility(View.VISIBLE);
          } else {
            subImage.setVisibility(View.GONE);
          }
        }

        @Override
        public void onTracksChanged(Tracks tracks) {
          if (subtitleDecided || !prefs.autoSubtitles() || userTextOff || player == null) return;
          Tracks.Group firstText = null;
          boolean anySelected = false;
          for (Tracks.Group g : tracks.getGroups()) {
            if (g.getType() != C.TRACK_TYPE_TEXT) continue;
            for (int i = 0; i < g.length; i++) {
              if (g.isTrackSupported(i)) {
                if (firstText == null) firstText = g;
                if (g.isTrackSelected(i)) anySelected = true;
              }
            }
          }
          if (firstText == null) return;
          subtitleDecided = true;
          if (!anySelected) {
            for (int i = 0; i < firstText.length; i++) {
              if (firstText.isTrackSupported(i)) {
                selectTrack(C.TRACK_TYPE_TEXT, firstText, i);
                break;
              }
            }
          }
        }

        @Override
        public void onPlayerError(PlaybackException e) {
          spinner.setVisibility(View.GONE);
          showError(S.t("Can't play this file", "این فایل پخش نشد") + "\n" + e.getErrorCodeName());
        }
      };

  private void onEnded() {
    if (currentFile != null) resume.clear(currentFile);
    int loop = prefs.loop();
    if (loop == 1) {
      player.seekTo(0);
      player.play();
    } else if (loop == 2 && list != null && !list.isEmpty()) {
      playIndex((index + 1) % list.size());
    } else if (loop == 0 && list != null && index + 1 < list.size()) {
      playIndex(index + 1);
    } else {
      showControls();
    }
  }

  // =====================================================================================
  // UI construction
  // =====================================================================================

  private int dp(float v) {
    return Math.round(v * activity.getResources().getDisplayMetrics().density);
  }

  private View buildUi() {
    FrameLayout r = new FrameLayout(activity);
    r.setBackgroundColor(cSurface);

    aspect = new AspectLayout(activity);
    surface = new SurfaceView(activity);
    aspect.addView(surface, new FrameLayout.LayoutParams(-1, -1));
    r.addView(aspect, new FrameLayout.LayoutParams(-1, -1));

    subImage = new ImageView(activity);
    subImage.setAdjustViewBounds(true);
    subImage.setVisibility(View.GONE);
    FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    ilp.bottomMargin = dp(24);
    r.addView(subImage, ilp);

    subText = new TextView(activity);
    subText.setTextColor(Color.WHITE);
    subText.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.subtitleSize());
    subText.setGravity(Gravity.CENTER);
    subText.setShadowLayer(6f, 0f, 0f, Color.BLACK);
    subText.setPadding(dp(8), dp(2), dp(8), dp(2));
    subText.setBackgroundColor(0x55000000);
    subText.setVisibility(View.GONE);
    FrameLayout.LayoutParams slp =
        new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
    slp.bottomMargin = dp(28);
    slp.leftMargin = dp(24);
    slp.rightMargin = dp(24);
    r.addView(subText, slp);

    r.addView(buildControls(), new FrameLayout.LayoutParams(-1, -1));

    indicator = new TextView(activity);
    indicator.setTextColor(cOnSurface);
    indicator.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
    indicator.setGravity(Gravity.CENTER);
    indicator.setPadding(dp(18), dp(10), dp(18), dp(10));
    indicator.setBackground(round(alpha(cSurfaceContainer, 0xEE), 12));
    indicator.setVisibility(View.GONE);
    FrameLayout.LayoutParams ind =
        new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
    ind.topMargin = dp(72);
    r.addView(indicator, ind);

    spinner = new ProgressBar(activity);
    spinner.setIndeterminateTintList(ColorStateList.valueOf(accent));
    spinner.setVisibility(View.GONE);
    r.addView(spinner, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));

    errorBox = new LinearLayout(activity);
    errorBox.setOrientation(LinearLayout.VERTICAL);
    errorBox.setGravity(Gravity.CENTER);
    errorBox.setVisibility(View.GONE);
    errorText = new TextView(activity);
    errorText.setTextColor(cOnSurface);
    errorText.setGravity(Gravity.CENTER);
    errorText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    errorBox.addView(errorText);
    LinearLayout row = new LinearLayout(activity);
    row.setGravity(Gravity.CENTER);
    Button retry = new Button(activity);
    retry.setText(S.t("Retry", "تلاش دوباره"));
    retry.setTextColor(cOnSurface);
    retry.setOnClickListener(v -> {
      hideError();
      if (player != null) player.prepare();
    });
    Button close = new Button(activity);
    close.setText(S.t("Close", "بستن"));
    close.setTextColor(cOnSurface);
    close.setOnClickListener(v -> close());
    row.addView(retry);
    row.addView(close);
    errorBox.addView(row);
    r.addView(errorBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

    btnUnlock = icon(Icons.T.UNLOCK, 52, v -> setLocked(false));
    btnUnlock.setBackground(round(alpha(cSurfaceContainer, 0xEE), 26));
    btnUnlock.setVisibility(View.GONE);
    FrameLayout.LayoutParams ulp =
        new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.START | Gravity.CENTER_VERTICAL);
    ulp.leftMargin = dp(24);
    r.addView(btnUnlock, ulp);

    scaleDetector = new ScaleGestureDetector(activity, scaleListener);
    GestureDetector detector = new GestureDetector(activity, gestureListener);
    r.setOnTouchListener(
        (v, e) -> {
          scaleDetector.onTouchEvent(e);
          if (e.getPointerCount() >= 2 || scaleDetector.isInProgress()) {
            gestureMode = 0;
            seekTarget = -1;
            if (longPressActive && player != null) {
              player.setPlaybackParameters(new PlaybackParameters(prevSpeed));
              longPressActive = false;
            }
            return true;
          }
          detector.onTouchEvent(e);
          int a = e.getActionMasked();
          if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) endGesture();
          return true;
        });
    return r;
  }

  private View buildControls() {
    controls = new FrameLayout(activity);

    LinearLayout top = new LinearLayout(activity);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.setPadding(dp(8), dp(8), dp(8), dp(24));
    top.setBackground(
        gradient(GradientDrawable.Orientation.TOP_BOTTOM, alpha(cSurface, 0xCC), alpha(cSurface, 0x00)));
    top.addView(icon(Icons.T.BACK, 44, v -> close()));
    title = new TextView(activity);
    title.setTextColor(cOnSurface);
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
    title.setMarqueeRepeatLimit(-1);
    title.setSelected(true);
    title.setPadding(dp(8), 0, dp(8), 0);
    top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
    top.addView(icon(Icons.T.CC, 44, v -> showTrackMenu(C.TRACK_TYPE_TEXT)));
    top.addView(icon(Icons.T.AUDIO, 44, v -> showTrackMenu(C.TRACK_TYPE_AUDIO)));
    top.addView(icon(Icons.T.MORE, 44, v -> showMoreMenu()));
    controls.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

    LinearLayout mid = new LinearLayout(activity);
    mid.setGravity(Gravity.CENTER);
    btnPrev = icon(Icons.T.PREV, 52, v -> step(-1));
    mid.addView(btnPrev, new LinearLayout.LayoutParams(dp(52), dp(52)));
    mid.addView(
        icon(Icons.T.REWIND, 56, v -> seekBy(-10_000)), new LinearLayout.LayoutParams(dp(56), dp(56)));
    btnPlay = icon(Icons.T.PAUSE, 72, v -> togglePlay());
    btnPlay.setBackground(round(alpha(cSurfaceContainer, 0xCC), 36));
    LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(72), dp(72));
    plp.leftMargin = dp(12);
    plp.rightMargin = dp(12);
    mid.addView(btnPlay, plp);
    mid.addView(
        icon(Icons.T.FORWARD, 56, v -> seekBy(10_000)), new LinearLayout.LayoutParams(dp(56), dp(56)));
    btnNext = icon(Icons.T.NEXT, 52, v -> step(1));
    mid.addView(btnNext, new LinearLayout.LayoutParams(dp(52), dp(52)));
    controls.addView(mid, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

    LinearLayout bottom = new LinearLayout(activity);
    bottom.setOrientation(LinearLayout.VERTICAL);
    bottom.setPadding(dp(12), dp(24), dp(12), dp(8));
    bottom.setBackground(
        gradient(GradientDrawable.Orientation.BOTTOM_TOP, alpha(cSurface, 0xCC), alpha(cSurface, 0x00)));

    LinearLayout seekRow = new LinearLayout(activity);
    seekRow.setGravity(Gravity.CENTER_VERTICAL);
    tvPos = timeText();
    tvDur = timeText();
    seek = new SeekBar(activity);
    seek.setProgressTintList(ColorStateList.valueOf(accent));
    seek.setThumbTintList(ColorStateList.valueOf(accent));
    seek.setSecondaryProgressTintList(ColorStateList.valueOf(0x66FFFFFF));
    seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
    seek.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
            if (fromUser) tvPos.setText(fmt(p));
          }
          @Override public void onStartTrackingTouch(SeekBar s) {
            dragging = true;
            handler.removeCallbacks(hideControls);
          }
          @Override public void onStopTrackingTouch(SeekBar s) {
            dragging = false;
            if (player != null) player.seekTo(s.getProgress());
            scheduleHide();
          }
        });
    seekRow.addView(tvPos);
    seekRow.addView(seek, new LinearLayout.LayoutParams(0, dp(36), 1f));
    seekRow.addView(tvDur);
    bottom.addView(seekRow);

    LinearLayout actions = new LinearLayout(activity);
    actions.setGravity(Gravity.CENTER_VERTICAL);
    btnLock = icon(Icons.T.LOCK, 44, v -> setLocked(true));
    actions.addView(btnLock, new LinearLayout.LayoutParams(0, dp(44), 1f));

    tvSpeed = new TextView(activity);
    tvSpeed.setText("1x");
    tvSpeed.setTextColor(cOnSurface);
    tvSpeed.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    tvSpeed.setGravity(Gravity.CENTER);
    tvSpeed.setOnClickListener(v -> showSpeedMenu());
    actions.addView(tvSpeed, new LinearLayout.LayoutParams(0, dp(44), 1f));

    btnLoop = icon(Icons.T.LIST, 44, v -> cycleLoop());
    actions.addView(btnLoop, new LinearLayout.LayoutParams(0, dp(44), 1f));
    actions.addView(
        icon(Icons.T.ASPECT, 44, v -> cycleResize()), new LinearLayout.LayoutParams(0, dp(44), 1f));
    actions.addView(
        icon(Icons.T.ROTATE, 44, v -> rotate()), new LinearLayout.LayoutParams(0, dp(44), 1f));
    bottom.addView(actions);
    controls.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

    return controls;
  }

  private ImageView icon(Icons.T t, int sizeDp, View.OnClickListener l) {
    ImageView v = new ImageView(activity);
    v.setImageDrawable(new Icons(t, cOnSurface));
    int pad = dp(sizeDp >= 56 ? 14 : 10);
    v.setPadding(pad, pad, pad, pad);
    v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
    v.setOnClickListener(l);
    v.setBackground(selectable());
    return v;
  }

  private Drawable selectable() {
    return new RippleDrawable(ColorStateList.valueOf(alpha(cOnSurface, 0x33)), null, null);
  }

  private TextView timeText() {
    TextView t = new TextView(activity);
    t.setTextColor(cOnSurface);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    t.setText("00:00");
    t.setPadding(dp(6), 0, dp(6), 0);
    return t;
  }

  private static int nz(Integer c, int fallback) {
    return c != null ? c : fallback;
  }

  private static int alpha(int color, int a) {
    return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
  }

  private static GradientDrawable gradient(GradientDrawable.Orientation o, int from, int to) {
    return new GradientDrawable(o, new int[] {from, to});
  }

  private GradientDrawable round(int color, int radiusDp) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(dp(radiusDp));
    return g;
  }

  // =====================================================================================
  // gestures
  // =====================================================================================

  private final ScaleGestureDetector.OnScaleGestureListener scaleListener =
      new ScaleGestureDetector.SimpleOnScaleGestureListener() {
        @Override
        public boolean onScaleBegin(ScaleGestureDetector d) {
          return !locked && player != null;
        }

        @Override
        public boolean onScale(ScaleGestureDetector d) {
          if (locked || player == null) return false;
          zoom = Math.max(1f, Math.min(5f, zoom * d.getScaleFactor()));
          aspect.setZoom(zoom);
          return true;
        }

        @Override
        public void onScaleEnd(ScaleGestureDetector d) {
          if (zoom <= 1.01f) {
            resetZoom();
          } else {
            flash(S.t("Zoom ", "زوم ") + Math.round(zoom * 100) + "%");
          }
        }
      };

  private final GestureDetector.SimpleOnGestureListener gestureListener =
      new GestureDetector.SimpleOnGestureListener() {
        @Override
        public boolean onDown(MotionEvent e) {
          gestureMode = 0;
          seekTarget = -1;
          return true;
        }

        @Override
        public boolean onSingleTapConfirmed(MotionEvent e) {
          if (locked) {
            btnUnlock.setVisibility(View.VISIBLE);
            handler.removeCallbacks(hideUnlock);
            handler.postDelayed(hideUnlock, 2000);
          } else if (controlsVisible) {
            hideControlsNow();
          } else {
            showControls();
          }
          return true;
        }

        @Override
        public boolean onDoubleTap(MotionEvent e) {
          if (locked || player == null) return true;
          if (zoom > 1.01f) {
            resetZoom();
            flash(S.t("Zoom reset", "زوم بازنشانی شد"));
            return true;
          }
          float x = e.getX() / Math.max(1, root.getWidth());
          if (x < 0.33f) {
            seekBy(-10_000);
            flash("-10s");
          } else if (x > 0.66f) {
            seekBy(10_000);
            flash("+10s");
          } else {
            togglePlay();
          }
          return true;
        }

        @Override
        public void onLongPress(MotionEvent e) {
          if (locked || player == null || !prefs.gestures()) return;
          longPressActive = true;
          prevSpeed = player.getPlaybackParameters().speed;
          player.setPlaybackParameters(new PlaybackParameters(2f));
          flash("2x");
        }

        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
          if (locked || player == null || e1 == null || !prefs.gestures() || longPressActive)
            return false;
          float totalX = e2.getX() - e1.getX();
          float totalY = e2.getY() - e1.getY();
          if (gestureMode == 0) {
            if (Math.max(Math.abs(totalX), Math.abs(totalY)) < dp(14)) return false;
            if (zoom > 1.01f) {
              gestureMode = 4;
              panStartX = panX;
              panStartY = panY;
            } else if (Math.abs(totalX) > Math.abs(totalY)) {
              gestureMode = 1;
              gestureStartPos = player.getCurrentPosition();
            } else if (e1.getX() < root.getWidth() / 2f) {
              gestureMode = 2;
            } else {
              gestureMode = 3;
              AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
              volAcc = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            }
          }
          if (gestureMode == 4) {
            panX = panStartX + totalX;
            panY = panStartY + totalY;
            aspect.setPan(panX, panY);
            return true;
          }
          if (gestureMode == 1) {
            long dur = player.getDuration();
            long target = gestureStartPos + (long) (totalX / Math.max(1, root.getWidth()) * 120_000f);
            target = Math.max(0, dur > 0 ? Math.min(dur, target) : target);
            seekTarget = target;
            long delta = target - gestureStartPos;
            flash((delta >= 0 ? "+" : "-") + fmt(Math.abs(delta)) + "\n" + fmt(target));
          } else if (gestureMode == 2) {
            brightness =
                Math.max(0.02f, Math.min(1f, brightness + dy / Math.max(1, root.getHeight())));
            Window w = activity.getWindow();
            if (w != null) {
              WindowManager.LayoutParams lp = w.getAttributes();
              lp.screenBrightness = brightness;
              w.setAttributes(lp);
            }
            flash(S.t("Brightness ", "روشنایی ") + Math.round(brightness * 100) + "%");
          } else if (gestureMode == 3) {
            AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            volAcc =
                Math.max(0f, Math.min(max, volAcc + dy / Math.max(1, root.getHeight()) * max * 1.4f));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(volAcc), 0);
            flash(S.t("Volume ", "صدا ") + Math.round(volAcc * 100f / max) + "%");
          }
          return true;
        }
      };

  private void endGesture() {
    if (gestureMode == 1 && seekTarget >= 0 && player != null) player.seekTo(seekTarget);
    if (longPressActive && player != null) {
      player.setPlaybackParameters(new PlaybackParameters(prevSpeed));
      longPressActive = false;
    }
    gestureMode = 0;
    seekTarget = -1;
    handler.removeCallbacks(hideIndicator);
    if (indicator.getVisibility() == View.VISIBLE) handler.postDelayed(hideIndicator, 600);
  }

  // =====================================================================================
  // zoom
  // =====================================================================================

  private void resetZoom() {
    zoom = 1f;
    panX = 0f;
    panY = 0f;
    if (aspect != null) aspect.resetZoom();
  }

  private void flash(String text) {
    indicator.setText(text);
    indicator.setVisibility(View.VISIBLE);
    handler.removeCallbacks(hideIndicator);
    handler.postDelayed(hideIndicator, 900);
  }

  // =====================================================================================
  // controls behaviour
  // =====================================================================================

  private void showControls() {
    if (locked) return;
    controlsVisible = true;
    controls.animate().cancel();
    controls.setVisibility(View.VISIBLE);
    controls.animate().alpha(1f).setDuration(150).start();
    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) subText.getLayoutParams();
    lp.bottomMargin = dp(120);
    subText.setLayoutParams(lp);
    scheduleHide();
  }

  private void hideControlsNow() {
    if (player != null
        && !player.isPlaying()
        && player.getPlaybackState() == Player.STATE_ENDED) {
      return;
    }
    controlsVisible = false;
    handler.removeCallbacks(hideControls);
    controls.animate().cancel();
    controls
        .animate()
        .alpha(0f)
        .setDuration(200)
        .withEndAction(
            () -> {
              if (!controlsVisible) controls.setVisibility(View.GONE);
            })
        .start();
    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) subText.getLayoutParams();
    lp.bottomMargin = dp(28);
    subText.setLayoutParams(lp);
  }

  private void scheduleHide() {
    handler.removeCallbacks(hideControls);
    if (player != null && player.getPlayWhenReady() && !dragging) {
      handler.postDelayed(hideControls, 3500);
    }
  }

  private void setLocked(boolean on) {
    locked = on;
    if (on) {
      hideControlsNow();
      btnUnlock.setVisibility(View.VISIBLE);
      handler.removeCallbacks(hideUnlock);
      handler.postDelayed(hideUnlock, 2000);
    } else {
      btnUnlock.setVisibility(View.GONE);
      showControls();
    }
  }

  private void togglePlay() {
    if (player == null) return;
    if (player.getPlaybackState() == Player.STATE_ENDED) {
      player.seekToDefaultPosition();
      player.play();
    } else if (player.getPlayWhenReady()) {
      player.pause();
    } else {
      player.play();
    }
    if (controlsVisible) scheduleHide();
  }

  private void seekBy(long deltaMs) {
    if (player == null) return;
    long dur = player.getDuration();
    long t = player.getCurrentPosition() + deltaMs;
    t = Math.max(0, dur > 0 ? Math.min(dur, t) : t);
    player.seekTo(t);
    if (controlsVisible) scheduleHide();
  }

  private void step(int dir) {
    if (list == null || list.isEmpty()) return;
    int n = index + dir;
    if (n < 0 || n >= list.size()) {
      if (prefs.loop() == 2) n = (n + list.size()) % list.size();
      else return;
    }
    playIndex(n);
  }

  private void updateNavVisibility() {
    boolean multi = list != null && list.size() > 1;
    btnPrev.setVisibility(multi ? View.VISIBLE : View.GONE);
    btnNext.setVisibility(multi ? View.VISIBLE : View.GONE);
    btnLoop.setVisibility(View.VISIBLE);
  }

  private void refreshPlayIcon() {
    if (player == null) return;
    boolean showPause = player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED;
    btnPlay.setImageDrawable(new Icons(showPause ? Icons.T.PAUSE : Icons.T.PLAY, cOnSurface));
  }

  private void cycleLoop() {
    int m = (prefs.loop() + 1) % 4;
    prefs.setLoop(m);
    refreshLoopIcon();
    String[] names = {
      S.t("Play next video", "پخش ویدیوی بعدی"),
      S.t("Repeat one", "تکرار همین ویدیو"),
      S.t("Repeat folder", "تکرار کل پوشه"),
      S.t("Stop after this video", "توقف پس از این ویدیو")
    };
    flash(names[m]);
    if (controlsVisible) scheduleHide();
  }

  private void refreshLoopIcon() {
    Icons.T t;
    switch (prefs.loop()) {
      case 1: t = Icons.T.LOOP_ONE; break;
      case 2: t = Icons.T.LOOP_ALL; break;
      case 3: t = Icons.T.LOOP_OFF; break;
      default: t = Icons.T.LIST; break;
    }
    btnLoop.setImageDrawable(new Icons(t, cOnSurface));
  }

  private void cycleResize() {
    int m = (prefs.resize() + 1) % 5;
    prefs.setResize(m);
    applyResize();
    resetZoom();
    String[] names = {
      S.t("Fit", "متناسب"), S.t("Fill", "کشیده"), S.t("Zoom", "بزرگنمایی"), "16:9", "4:3"
    };
    flash(names[m]);
    if (controlsVisible) scheduleHide();
  }

  private void applyResize() {
    aspect.setMode(prefs.resize());
  }

  private void rotate() {
    boolean land =
        activity.getResources().getConfiguration().orientation
            == Configuration.ORIENTATION_LANDSCAPE;
    activity.setRequestedOrientation(
        land
            ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    resetZoom();
  }

  private void updateProgress() {
    if (player == null || dragging) return;
    long pos = player.getCurrentPosition();
    long dur = player.getDuration();
    boolean known = dur != C.TIME_UNSET && dur > 0;
    int max = known ? (int) Math.min(dur, Integer.MAX_VALUE) : 0;
    if (max != lastMax) {
      seek.setMax(max);
      lastMax = max;
      tvDur.setText(known ? fmt(dur) : "LIVE");
    }
    seek.setProgress((int) Math.min(pos, Integer.MAX_VALUE));
    seek.setSecondaryProgress((int) Math.min(player.getBufferedPosition(), Integer.MAX_VALUE));
    tvPos.setText(fmt(pos));
  }

  private void savePosition() {
    if (player == null || currentFile == null || !prefs.resume()) return;
    if (player.getPlaybackState() == Player.STATE_IDLE) return;
    long pos = player.getCurrentPosition();
    long dur = player.getDuration();
    if (dur > 0 && pos > 5_000 && pos < dur - 8_000) resume.put(currentFile, pos);
    else if (dur > 0 && pos >= dur - 8_000) resume.clear(currentFile);
  }

  private void showError(String msg) {
    errorText.setText(msg);
    errorBox.setVisibility(View.VISIBLE);
    showControls();
  }

  private void hideError() {
    errorBox.setVisibility(View.GONE);
  }

  // =====================================================================================
  // menus
  // =====================================================================================

  private AlertDialog.Builder builder(String title) {
    handler.removeCallbacks(hideControls);
    return new AlertDialog.Builder(activity, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
        .setTitle(title)
        .setOnDismissListener(
            d -> {
              hideSystemBars();
              if (controlsVisible) scheduleHide();
            });
  }

  private void showMoreMenu() {
    if (player == null) return;
    final List<String> labels = new ArrayList<>();
    final List<Runnable> actions = new ArrayList<>();

    labels.add(S.t("Video quality", "کیفیت ویدیو"));
    actions.add(() -> showTrackMenu(C.TRACK_TYPE_VIDEO));
    labels.add(S.t("Playback speed", "سرعت پخش"));
    actions.add(this::showSpeedMenu);
    labels.add(S.t("Reset zoom", "بازنشانی زوم"));
    actions.add(this::resetZoom);
    labels.add(S.t("Sleep timer", "تایمر خواب"));
    actions.add(this::showSleepMenu);
    labels.add(S.t("Subtitle size", "اندازه زیرنویس"));
    actions.add(this::showSubtitleSizeMenu);
    if (list != null && list.size() > 1) {
      labels.add(S.t("Playlist (this folder)", "فهرست پخش (همین پوشه)"));
      actions.add(this::showPlaylist);
    }
    labels.add(S.t("Video info", "اطلاعات ویدیو"));
    actions.add(this::showInfo);

    builder(S.t("More", "بیشتر"))
        .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
        .show();
  }

  private void showSpeedMenu() {
    if (player == null) return;
    final float[] speeds = {0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f};
    String[] names = new String[speeds.length];
    int checked = 3;
    float cur = player.getPlaybackParameters().speed;
    for (int i = 0; i < speeds.length; i++) {
      names[i] = speedText(speeds[i]);
      if (Math.abs(speeds[i] - cur) < 0.01f) checked = i;
    }
    builder(S.t("Playback speed", "سرعت پخش"))
        .setSingleChoiceItems(
            names,
            checked,
            (d, which) -> {
              player.setPlaybackParameters(new PlaybackParameters(speeds[which]));
              d.dismiss();
            })
        .show();
  }

  private void showSleepMenu() {
    final int[] mins = {0, 10, 20, 30, 45, 60, 90};
    String[] names = new String[mins.length];
    for (int i = 0; i < mins.length; i++) {
      names[i] = mins[i] == 0 ? S.t("Off", "خاموش") : mins[i] + S.t(" min", " دقیقه");
    }
    builder(S.t("Sleep timer", "تایمر خواب"))
        .setItems(
            names,
            (d, which) -> {
              handler.removeCallbacks(sleepRunnable);
              if (mins[which] > 0) {
                handler.postDelayed(sleepRunnable, mins[which] * 60_000L);
                flash(names[which]);
              }
            })
        .show();
  }

  private void showSubtitleSizeMenu() {
    final int[] sizes = {14, 16, 18, 20, 24, 28, 32, 40};
    String[] names = new String[sizes.length];
    int checked = 3;
    for (int i = 0; i < sizes.length; i++) {
      names[i] = String.valueOf(sizes[i]);
      if (sizes[i] == prefs.subtitleSize()) checked = i;
    }
    builder(S.t("Subtitle size", "اندازه زیرنویس"))
        .setSingleChoiceItems(
            names,
            checked,
            (d, which) -> {
              prefs.setSubtitleSize(sizes[which]);
              subText.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizes[which]);
              d.dismiss();
            })
        .show();
  }

  private void showPlaylist() {
    if (list == null) return;
    String[] names = new String[list.size()];
    for (int i = 0; i < names.length; i++) names[i] = list.get(i).getName();
    builder(S.t("Playlist", "فهرست پخش"))
        .setSingleChoiceItems(
            names,
            index,
            (d, which) -> {
              d.dismiss();
              playIndex(which);
            })
        .show();
  }

  private void showInfo() {
    if (player == null) return;
    StringBuilder sb = new StringBuilder();
    if (currentFile != null) {
      sb.append(currentFile.getName()).append('\n');
      sb.append(S.t("Size: ", "حجم: "))
          .append(String.format(Locale.US, "%.1f MB", currentFile.length() / 1048576f))
          .append('\n');
    }
    long dur = player.getDuration();
    if (dur > 0) sb.append(S.t("Duration: ", "مدت: ")).append(fmt(dur)).append('\n');
    Format v = player.getVideoFormat();
    if (v != null) {
      sb.append('\n').append(S.t("Video: ", "ویدیو: ")).append(TrackLabels.videoCodec(v.sampleMimeType));
      if (v.width > 0) sb.append("  ").append(v.width).append('x').append(v.height);
      if (v.frameRate > 0) sb.append("  ").append(Math.round(v.frameRate)).append("fps");
      int br = v.bitrate > 0 ? v.bitrate : v.averageBitrate;
      if (br > 0) sb.append("  ").append(String.format(Locale.US, "%.1f Mbps", br / 1_000_000f));
    }
    Format a = player.getAudioFormat();
    if (a != null) {
      sb.append('\n').append(S.t("Audio: ", "صدا: ")).append(TrackLabels.codec(a.sampleMimeType));
      if (a.channelCount > 0) sb.append("  ").append(TrackLabels.channels(a.channelCount));
      if (a.sampleRate > 0) sb.append("  ").append(a.sampleRate).append(" Hz");
    }
    builder(S.t("Video info", "اطلاعات ویدیو"))
        .setMessage(sb.toString())
        .setPositiveButton(android.R.string.ok, null)
        .show();
  }

  private void showTrackMenu(final int type) {
    if (player == null) return;
    final List<Tracks.Group> groups = new ArrayList<>();
    final List<Integer> indices = new ArrayList<>();
    final List<String> names = new ArrayList<>();
    int checked = -1;

    final boolean hasOff = type == C.TRACK_TYPE_TEXT;
    final boolean hasAuto = type == C.TRACK_TYPE_VIDEO;
    if (hasOff) {
      groups.add(null);
      indices.add(-1);
      names.add(S.t("Off", "خاموش"));
    }
    if (hasAuto) {
      groups.add(null);
      indices.add(-1);
      names.add(S.t("Auto", "خودکار"));
    }

    boolean anyOverride = false;
    int ordinal = 0;
    for (Tracks.Group g : player.getCurrentTracks().getGroups()) {
      if (g.getType() != type) continue;
      for (int i = 0; i < g.length; i++) {
        if (!g.isTrackSupported(i)) continue;
        groups.add(g);
        indices.add(i);
        names.add(TrackLabels.of(g.getTrackFormat(i), type, ordinal++));
        if (g.isTrackSelected(i) && !hasAuto) checked = names.size() - 1;
      }
    }
    if (type == C.TRACK_TYPE_VIDEO) {
      for (TrackSelectionOverride o : player.getTrackSelectionParameters().overrides.values()) {
        if (o.getType() == type) anyOverride = true;
      }
      if (!anyOverride) {
        checked = 0;
      } else {
        for (int k = 1; k < groups.size(); k++) {
          if (groups.get(k).isTrackSelected(indices.get(k))) checked = k;
        }
      }
    }
    if (hasOff && (checked < 0 || userTextOff)) checked = 0;

    if (names.size() <= (hasOff || hasAuto ? 1 : 0)) {
      flash(S.t("No tracks available", "ترکی موجود نیست"));
      return;
    }

    String title =
        type == C.TRACK_TYPE_TEXT
            ? S.t("Subtitles", "زیرنویس")
            : type == C.TRACK_TYPE_AUDIO ? S.t("Audio", "صدا") : S.t("Video quality", "کیفیت ویدیو");
    builder(title)
        .setSingleChoiceItems(
            names.toArray(new String[0]),
            checked,
            (d, which) -> {
              Tracks.Group g = groups.get(which);
              if (g == null) {
                if (type == C.TRACK_TYPE_TEXT) {
                  userTextOff = true;
                  player.setTrackSelectionParameters(
                      player
                          .getTrackSelectionParameters()
                          .buildUpon()
                          .clearOverridesOfType(type)
                          .setTrackTypeDisabled(type, true)
                          .build());
                } else {
                  player.setTrackSelectionParameters(
                      player
                          .getTrackSelectionParameters()
                          .buildUpon()
                          .clearOverridesOfType(type)
                          .build());
                }
              } else {
                if (type == C.TRACK_TYPE_TEXT) userTextOff = false;
                selectTrack(type, g, indices.get(which));
              }
              d.dismiss();
            })
        .show();
  }

  private void selectTrack(int type, Tracks.Group group, int trackIndex) {
    if (player == null) return;
    TrackSelectionParameters p =
        player
            .getTrackSelectionParameters()
            .buildUpon()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, false)
            .addOverride(new TrackSelectionOverride(group.getMediaTrackGroup(), trackIndex))
            .build();
    player.setTrackSelectionParameters(p);
  }

  private static String speedText(float s) {
    return (s == Math.round(s) ? String.valueOf((int) s) : String.valueOf(s)) + "x";
  }

  private static String fmt(long ms) {
    if (ms < 0) ms = 0;
    long s = ms / 1000;
    long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
    return h > 0
        ? String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        : String.format(Locale.US, "%02d:%02d", m, sec);
  }
}