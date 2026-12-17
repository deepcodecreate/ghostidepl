package ir.ghostide.exoplayer;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.net.Uri;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** File-name helpers: video detection, sibling playlist, external subtitles. */
final class Media {

  // NOTE: "ts" / "mts" are intentionally NOT here — in an IDE they are TypeScript files.
  private static final Set<String> VIDEO =
      new HashSet<>(
          Arrays.asList(
              "mp4", "m4v", "mkv", "webm", "mov", "3gp", "3g2", "m2ts", "flv", "ogv", "mpg", "mpeg",
              "m3u8", "mpd"));

  private static final Pattern LANG = Pattern.compile("^[a-zA-Z]{2,3}(-[a-zA-Z]{2,4})?$");

  private Media() {}

  static String ext(String name) {
    int i = name.lastIndexOf('.');
    return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
  }

  static String baseName(String name) {
    int i = name.lastIndexOf('.');
    return i <= 0 ? name : name.substring(0, i);
  }

  static boolean isVideoName(String name) {
    return VIDEO.contains(ext(name));
  }

  static Activity activity(Context c) {
    while (c instanceof ContextWrapper) {
      if (c instanceof Activity) return (Activity) c;
      c = ((ContextWrapper) c).getBaseContext();
    }
    return null;
  }

  /** All videos in the same folder, natural-sorted; always contains {@code f}. */
  static List<File> siblings(File f) {
    List<File> out = new ArrayList<>();
    File dir = f.getParentFile();
    File[] all = dir == null ? null : dir.listFiles();
    if (all != null) {
      for (File x : all) {
        if (x.isFile() && isVideoName(x.getName())) out.add(x);
      }
    }
    Collections.sort(out, (a, b) -> natural(a.getName(), b.getName()));
    if (!out.contains(f)) out.add(f);
    return out;
  }

  static int natural(String a, String b) {
    int i = 0, j = 0;
    while (i < a.length() && j < b.length()) {
      char c = a.charAt(i), d = b.charAt(j);
      if (Character.isDigit(c) && Character.isDigit(d)) {
        int si = i, sj = j;
        while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
        while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
        String na = stripZeros(a.substring(si, i));
        String nb = stripZeros(b.substring(sj, j));
        if (na.length() != nb.length()) return na.length() - nb.length();
        int cmp = na.compareTo(nb);
        if (cmp != 0) return cmp;
      } else {
        int cmp = Character.compare(Character.toLowerCase(c), Character.toLowerCase(d));
        if (cmp != 0) return cmp;
        i++;
        j++;
      }
    }
    return (a.length() - i) - (b.length() - j);
  }

  private static String stripZeros(String s) {
    int k = 0;
    while (k < s.length() - 1 && s.charAt(k) == '0') k++;
    return s.substring(k);
  }

  private static String subMime(String ext) {
    switch (ext) {
      case "srt":
        return MimeTypes.APPLICATION_SUBRIP;
      case "vtt":
        return MimeTypes.TEXT_VTT;
      case "ass":
      case "ssa":
        return MimeTypes.TEXT_SSA;
      case "ttml":
      case "dfxp":
        return MimeTypes.APPLICATION_TTML;
      default:
        return null;
    }
  }

  /** Builds the MediaItem for a local file, attaching subtitles that sit next to it. */
  static MediaItem itemFor(File video, File cacheDir, Prefs prefs) {
    MediaItem.Builder b =
        new MediaItem.Builder()
            .setUri(Uri.fromFile(video))
            .setMediaId(video.getAbsolutePath())
            .setMediaMetadata(
                new androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(video.getName())
                    .build());
    try {
      List<MediaItem.SubtitleConfiguration> subs = subtitlesFor(video, cacheDir, prefs);
      if (!subs.isEmpty()) b.setSubtitleConfigurations(subs);
    } catch (RuntimeException ignored) {
      // subtitles are optional: never block the video
    }
    return b.build();
  }

  private static List<MediaItem.SubtitleConfiguration> subtitlesFor(
      File video, File cacheDir, Prefs prefs) {
    List<MediaItem.SubtitleConfiguration> out = new ArrayList<>();
    File dir = video.getParentFile();
    File[] fs = dir == null ? null : dir.listFiles();
    if (fs == null) return out;
    Arrays.sort(fs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));

    String base = baseName(video.getName());
    boolean first = true;
    for (File f : fs) {
      if (!f.isFile()) continue;
      String name = f.getName();
      String mime = subMime(ext(name));
      if (mime == null) continue;
      String nb = baseName(name);
      if (!(nb.equals(base) || nb.startsWith(base + "."))) continue;

      String tag = nb.equals(base) ? null : nb.substring(base.length() + 1);
      String lang = null;
      if (tag != null) {
        String head = tag.contains(".") ? tag.substring(0, tag.indexOf('.')) : tag;
        if (LANG.matcher(head).matches()) lang = head;
      }

      File use = prefs.fixSubtitleEncoding() ? Subtitles.utf8Copy(f, cacheDir) : f;
      MediaItem.SubtitleConfiguration.Builder sb =
          new MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(use))
              .setMimeType(mime)
              .setLanguage(lang)
              .setLabel(tag)
              .setSelectionFlags(first && prefs.autoSubtitles() ? C.SELECTION_FLAG_DEFAULT : 0);
      out.add(sb.build());
      first = false;
    }
    return out;
  }
}
