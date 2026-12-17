package ir.ghostide.exoplayer;

import ir.hanzodev1375.ghostide.plugin.api.PluginStorage;

/** Plugin preferences, persisted in PluginStorage. */
final class Prefs {
  private final PluginStorage s;

  Prefs(PluginStorage storage) {
    this.s = storage;
  }

  boolean resume() { return s.getBoolean("resume", true); }
  void setResume(boolean v) { s.putBoolean("resume", v); }

  boolean gestures() { return s.getBoolean("gestures", true); }
  void setGestures(boolean v) { s.putBoolean("gestures", v); }

  boolean autoSubtitles() { return s.getBoolean("autoSubtitles", true); }
  void setAutoSubtitles(boolean v) { s.putBoolean("autoSubtitles", v); }

  boolean fastSeek() { return s.getBoolean("fastSeek", false); }
  void setFastSeek(boolean v) { s.putBoolean("fastSeek", v); }

  boolean fixSubtitleEncoding() { return s.getBoolean("fixSubEnc", true); }
  void setFixSubtitleEncoding(boolean v) { s.putBoolean("fixSubEnc", v); }

  /** 0 fit, 1 fill, 2 zoom, 3 16:9, 4 4:3 */
  int resize() { return s.getInt("resize", 0); }
  void setResize(int v) { s.putInt("resize", v); }

  /** 0 play next, 1 repeat one, 2 repeat folder, 3 stop after this */
  int loop() { return s.getInt("loop", 0); }
  void setLoop(int v) { s.putInt("loop", v); }

  int subtitleSize() { return s.getInt("subSize", 20); }
  void setSubtitleSize(int v) { s.putInt("subSize", v); }
}
