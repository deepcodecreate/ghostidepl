package ir.ghostide.exoplayer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * ExoPlayer reads subtitle files as UTF-8. Old Persian/Arabic .srt files are usually
 * windows-1256, which would show as garbage. This writes a UTF-8 copy into the cache.
 */
final class Subtitles {
  private static final int MAX_BYTES = 8 * 1024 * 1024;

  private Subtitles() {}

  static File utf8Copy(File src, File cacheDir) {
    try {
      byte[] b = readAll(src);
      if (b == null || b.length == 0) return src;

      Charset cs;
      int off = 0;
      if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) {
        return src; // UTF-8 with BOM: already fine
      } else if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) {
        cs = StandardCharsets.UTF_16LE;
        off = 2;
      } else if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) {
        cs = StandardCharsets.UTF_16BE;
        off = 2;
      } else {
        try {
          CharsetDecoder dec =
              StandardCharsets.UTF_8
                  .newDecoder()
                  .onMalformedInput(CodingErrorAction.REPORT)
                  .onUnmappableCharacter(CodingErrorAction.REPORT);
          dec.decode(ByteBuffer.wrap(b));
          return src; // valid UTF-8
        } catch (CharacterCodingException notUtf8) {
          String lang = Locale.getDefault().getLanguage();
          boolean arabicScript = "fa".equals(lang) || "ar".equals(lang) || "ur".equals(lang);
          cs = Charset.forName(arabicScript ? "windows-1256" : "windows-1252");
        }
      }

      String text = new String(b, off, b.length - off, cs);
      if (!cacheDir.exists() && !cacheDir.mkdirs()) return src;
      String id =
          Integer.toHexString((src.getAbsolutePath() + src.length() + src.lastModified()).hashCode());
      File out = new File(cacheDir, id + "_" + src.getName());
      if (!out.exists()) {
        try (FileOutputStream os = new FileOutputStream(out)) {
          os.write(text.getBytes(StandardCharsets.UTF_8));
        }
      }
      return out;
    } catch (IOException | RuntimeException e) {
      return src;
    }
  }

  private static byte[] readAll(File f) throws IOException {
    if (f.length() > MAX_BYTES) return null;
    try (InputStream in = new FileInputStream(f)) {
      ByteArrayOutputStream bo = new ByteArrayOutputStream((int) Math.max(f.length(), 16));
      byte[] buf = new byte[16 * 1024];
      int n;
      while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
      return bo.toByteArray();
    }
  }
}
