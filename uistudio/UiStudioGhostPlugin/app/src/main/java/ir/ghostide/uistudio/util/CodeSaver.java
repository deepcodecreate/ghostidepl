package ir.ghostide.uistudio.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class CodeSaver {

  public static final File OUTPUT_DIR = new File("/storage/emulated/0/DD");

  private CodeSaver() {}

  /** Writes {@code <name>.java} (view code) and {@code shape_<name>.xml} (drawable). */
  public static List<File> save(String baseName, String javaCode, String shapeXml)
      throws IOException {
    if (!OUTPUT_DIR.exists() && !OUTPUT_DIR.mkdirs()) {
      throw new IOException("Cannot create " + OUTPUT_DIR.getAbsolutePath());
    }
    List<File> written = new ArrayList<>();
    written.add(write(new File(OUTPUT_DIR, baseName + ".java"), javaCode));
    written.add(write(new File(OUTPUT_DIR, "shape_" + baseName + ".xml"), shapeXml));
    return written;
  }

  private static File write(File file, String content) throws IOException {
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(content.getBytes(StandardCharsets.UTF_8));
    }
    return file;
  }
}
