package ir.ghostide.exoplayer;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.TextView;

import java.io.File;
import java.util.List;

import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;

/** Plain view holder for the full-screen ExoPlayer. Hosted by VideoFileHandler.HostFragment. */
final class PlayerPanel {

  private final PluginContext context;
  private final Prefs prefs;
  private final Resume resume;

  private Activity activity;
  private PlayerView view;
  private List<File> list;
  private int index;

  PlayerPanel(PluginContext context, Prefs prefs, Resume resume) {
    this.context = context;
    this.prefs = prefs;
    this.resume = resume;
  }

  /** Selects the playlist + item to play; call before {@code createView()}. */
  void open(Activity hostActivity, List<File> list, int index) {
    this.activity = hostActivity;
    this.list = list;
    this.index = index;
  }

  String getTitle() {
    File f = list != null && index >= 0 && index < list.size() ? list.get(index) : null;
    return f != null ? f.getName() : "Video";
  }

  View createView() {
    Activity a = activity;
    if (a == null) {
      Context android = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
      a = Media.activity(android);
    }
    if (a == null) {
      Context android = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
      TextView t = new TextView(android);
      t.setText(S.t("Can't open the player here", "پلیر اینجا باز نمیشود"));
      return t;
    }
    if (view == null || view.activity() != a) {
      view = new PlayerView(a, prefs, resume);
    }
    if (list != null) view.open(list, index);
    return view.view();
  }

  /** Releases the player now (stops playback, restores orientation/brightness). */
  void releaseNow() {
    if (view != null) view.releaseNow();
  }

  void destroy() {
    releaseNow();
    view = null;
  }
}