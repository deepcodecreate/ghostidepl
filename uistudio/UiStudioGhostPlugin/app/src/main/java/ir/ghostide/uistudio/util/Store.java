package ir.ghostide.uistudio.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ir.hanzodev1375.ghostide.plugin.api.CoreServices;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginStorage;

/**
 * Recent colors, recent view names and saved projects. Uses the host's per-plugin PluginStorage
 * (survives restarts); falls back to memory if the host does not provide it.
 */
public final class Store {

  public static final String RECENT_COLORS = "recent_colors";
  public static final String RECENT_VIEW_NAMES = "recent_view_names";
  public static final String SAVED_PROJECTS = "saved_projects_json";

  private final PluginStorage storage;
  private final Map<String, String> memory = new HashMap<>();

  public Store(PluginContext api) {
    PluginStorage s = null;
    try {
      s = api.getServices().get(CoreServices.PLUGIN_STORAGE);
    } catch (Throwable ignored) {
    }
    storage = s;
  }

  public String get(String key) {
    if (storage != null) {
      try {
        return storage.getString(key, "");
      } catch (Throwable ignored) {
      }
    }
    String v = memory.get(key);
    return v == null ? "" : v;
  }

  public void put(String key, String value) {
    memory.put(key, value);
    if (storage != null) {
      try {
        storage.putString(key, value);
      } catch (Throwable ignored) {
      }
    }
  }

  public void remove(String key) {
    memory.remove(key);
    if (storage != null) {
      try {
        storage.remove(key);
      } catch (Throwable ignored) {
      }
    }
  }

  // ---- "a|b|c" lists, newest first

  public List<String> list(String key) {
    List<String> out = new ArrayList<>();
    String raw = get(key);
    if (!raw.isEmpty()) {
      for (String p : raw.split("\\|")) {
        if (!p.trim().isEmpty()) out.add(p);
      }
    }
    return out;
  }

  private void writeList(String key, List<String> items) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < items.size(); i++) {
      if (i > 0) sb.append('|');
      sb.append(items.get(i));
    }
    put(key, sb.toString());
  }

  public void addRecent(String key, String value, int max) {
    if (value == null || value.trim().isEmpty()) return;
    List<String> items = new ArrayList<>();
    for (String p : list(key)) {
      if (!p.equalsIgnoreCase(value)) items.add(p);
    }
    items.add(0, value);
    if (items.size() > max) items = new ArrayList<>(items.subList(0, max));
    writeList(key, items);
  }

  public void removeRecent(String key, String value) {
    List<String> items = new ArrayList<>();
    for (String p : list(key)) {
      if (!p.equalsIgnoreCase(value)) items.add(p);
    }
    writeList(key, items);
  }

  // ---- projects

  public List<String> projectNames() {
    return list(SAVED_PROJECTS);
  }

  public String project(String name) {
    return get("proj_" + name);
  }

  public void saveProject(String name, String data) {
    put("proj_" + name, data);
    addRecent(SAVED_PROJECTS, name, Integer.MAX_VALUE);
  }

  public void deleteProject(String name) {
    remove("proj_" + name);
    removeRecent(SAVED_PROJECTS, name);
  }
}
