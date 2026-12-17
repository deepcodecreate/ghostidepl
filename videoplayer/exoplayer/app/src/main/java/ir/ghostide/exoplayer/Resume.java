package ir.ghostide.exoplayer;

import java.io.File;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import ir.hanzodev1375.ghostide.plugin.api.PluginStorage;

/** Remembers the last position per video (bounded, most-recent-last). */
final class Resume {
  private static final String KEY = "resumeMap";
  private static final int MAX = 300;

  private final PluginStorage storage;

  Resume(PluginStorage storage) {
    this.storage = storage;
  }

  private static String key(File f) {
    return Integer.toHexString(f.getAbsolutePath().hashCode()) + "_" + f.length();
  }

  private synchronized LinkedHashMap<String, Long> load() {
    LinkedHashMap<String, Long> map = new LinkedHashMap<>();
    String raw = storage.getString(KEY, "");
    if (raw == null || raw.isEmpty()) return map;
    for (String line : raw.split("\n")) {
      int i = line.indexOf('=');
      if (i <= 0) continue;
      try {
        map.put(line.substring(0, i), Long.parseLong(line.substring(i + 1)));
      } catch (NumberFormatException ignored) {
      }
    }
    return map;
  }

  private synchronized void save(LinkedHashMap<String, Long> map) {
    Iterator<Map.Entry<String, Long>> it = map.entrySet().iterator();
    while (map.size() > MAX && it.hasNext()) {
      it.next();
      it.remove();
    }
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<String, Long> e : map.entrySet()) {
      sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
    }
    storage.putString(KEY, sb.toString());
  }

  synchronized long get(File f) {
    Long v = load().get(key(f));
    return v == null ? 0L : v;
  }

  synchronized void put(File f, long positionMs) {
    LinkedHashMap<String, Long> map = load();
    String k = key(f);
    map.remove(k);
    map.put(k, positionMs);
    save(map);
  }

  synchronized void clear(File f) {
    LinkedHashMap<String, Long> map = load();
    if (map.remove(key(f)) != null) save(map);
  }

  synchronized void clearAll() {
    storage.remove(KEY);
  }
}
