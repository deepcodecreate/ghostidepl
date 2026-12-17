package ir.ghostide.exoplayer;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Human-readable names for audio / video / subtitle tracks. */
final class TrackLabels {
  private TrackLabels() {}

  static String of(Format f, int type, int ordinal) {
    List<String> parts = new ArrayList<>();

    if (f.label != null && !f.label.isEmpty()) parts.add(f.label);
    if (f.language != null && !"und".equals(f.language)) {
      String name = new Locale(f.language).getDisplayLanguage();
      if (name != null && !name.isEmpty() && !parts.contains(name)) parts.add(name);
    }

    if (type == C.TRACK_TYPE_AUDIO) {
      if (f.channelCount > 0) parts.add(channels(f.channelCount));
      String codec = codec(f.sampleMimeType);
      if (codec != null) parts.add(codec);
    } else if (type == C.TRACK_TYPE_VIDEO) {
      if (f.height > 0) parts.add(f.height + "p");
      if (f.frameRate > 0) parts.add(Math.round(f.frameRate) + "fps");
      int br = f.bitrate > 0 ? f.bitrate : f.averageBitrate;
      if (br > 0) parts.add(String.format(Locale.US, "%.1f Mbps", br / 1_000_000f));
    }

    if (parts.isEmpty()) return S.t("Track ", "ترک ") + (ordinal + 1);
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < parts.size(); i++) {
      if (i > 0) sb.append(" · ");
      sb.append(parts.get(i));
    }
    return sb.toString();
  }

  static String channels(int n) {
    switch (n) {
      case 1: return "Mono";
      case 2: return "Stereo";
      case 6: return "5.1";
      case 8: return "7.1";
      default: return n + "ch";
    }
  }

  static String codec(String mime) {
    if (mime == null) return null;
    switch (mime) {
      case MimeTypes.AUDIO_AAC: return "AAC";
      case MimeTypes.AUDIO_AC3: return "AC3";
      case MimeTypes.AUDIO_E_AC3:
      case MimeTypes.AUDIO_E_AC3_JOC: return "E-AC3";
      case MimeTypes.AUDIO_DTS:
      case MimeTypes.AUDIO_DTS_HD: return "DTS";
      case MimeTypes.AUDIO_OPUS: return "Opus";
      case MimeTypes.AUDIO_VORBIS: return "Vorbis";
      case MimeTypes.AUDIO_MPEG: return "MP3";
      case MimeTypes.AUDIO_FLAC: return "FLAC";
      case MimeTypes.AUDIO_TRUEHD: return "TrueHD";
      default:
        int i = mime.indexOf('/');
        return i < 0 ? mime : mime.substring(i + 1).toUpperCase(Locale.ROOT);
    }
  }

  static String videoCodec(String mime) {
    if (mime == null) return "?";
    switch (mime) {
      case MimeTypes.VIDEO_H264: return "H.264";
      case MimeTypes.VIDEO_H265: return "H.265 / HEVC";
      case MimeTypes.VIDEO_VP9: return "VP9";
      case MimeTypes.VIDEO_VP8: return "VP8";
      case MimeTypes.VIDEO_AV1: return "AV1";
      case MimeTypes.VIDEO_MPEG2: return "MPEG-2";
      case MimeTypes.VIDEO_MP4V: return "MPEG-4";
      default:
        int i = mime.indexOf('/');
        return i < 0 ? mime : mime.substring(i + 1).toUpperCase(Locale.ROOT);
    }
  }
}
