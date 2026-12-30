package ir.ghostide.composepreview;

import android.content.Context;
import dalvik.system.DexClassLoader;
import ir.hanzodev1375.ghostide.ide.api.LspServerConnection;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.ProotProcessLauncher;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class PreviewEngine {
  interface Callback {
    void onComplete(CompileOutcome outcome);
  }

  private static final String CLASSPATH_VERSION = "compose-1.8.3-v1";
  private static final long COMPILE_TIMEOUT_SECONDS = 180;

  private final Context context;
  private final PluginContext pluginContext;
  private final File rootDir;
  private final File classpathDir;
  private final ExecutorService compileExecutor = Executors.newSingleThreadExecutor();
  private final ExecutorService readExecutor = Executors.newSingleThreadExecutor();
  private volatile boolean classpathReady;

  PreviewEngine(Context context, PluginContext pluginContext) {
    this.context = context;
    this.pluginContext = pluginContext;
    this.rootDir = new File(context.getFilesDir(), "compose_preview");
    this.classpathDir = new File(rootDir, "cp");
  }

  void compile(String source, Callback callback) {
    compileExecutor.execute(
        () -> {
          CompileOutcome outcome;
          try {
            ensureClasspath();
            outcome = compileBlocking(source);
          } catch (Throwable t) {
            outcome = CompileOutcome.failure(describe(t));
          }
          callback.onComplete(outcome);
        });
  }

  private CompileOutcome compileBlocking(String source) throws Exception {
    ProotProcessLauncher launcher = null;
    try {
      launcher = pluginContext.getServices().get(IdeHostServices.PROOT_PROCESS_LAUNCHER);
    } catch (Throwable ignored) {
    }
    if (launcher == null) {
      return CompileOutcome.failure("ProotProcessLauncher service is not available in this host.");
    }
    File workDir = new File(rootDir, "work");
    deleteRecursive(workDir);
    File srcDir = new File(workDir, "src");
    File classesDir = new File(workDir, "classes");
    File dexDir = new File(workDir, "dex");
    if (!srcDir.mkdirs() || !classesDir.mkdirs() || !dexDir.mkdirs()) {
      return CompileOutcome.failure("Could not create compiler work directory.");
    }
    File sourceFile = new File(srcDir, "Main.kt");
    writeText(sourceFile, source);
    File scriptFile = new File(workDir, "compile.sh");
    writeText(scriptFile, buildScript(workDir, sourceFile, classesDir, dexDir));

    String output = runInProot(launcher, workDir, scriptFile);
    if (output == null) output = "";
    String[] lines = output.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);

    int okIndex = findMarker(lines, "===PREVIEW_OK===");
    if (okIndex < 0) {
      String message = extractError(lines, output);
      return CompileOutcome.failure(message);
    }

    List<String> classNames = new ArrayList<>();
    for (int i = okIndex + 1; i < lines.length; i++) {
      String line = lines[i].trim();
      if (line.startsWith("./")) line = line.substring(2);
      if (line.isEmpty()) continue;
      if (line.startsWith("===") || line.startsWith("ERR:")) continue;
      if (!line.endsWith(".class")) continue;
      String className = line.substring(0, line.length() - 6).replace('/', '.');
      if (!classNames.contains(className)) classNames.add(className);
    }
    if (classNames.isEmpty()) {
      return CompileOutcome.failure("Compilation succeeded but no classes were produced.");
    }

    File dexFile = new File(dexDir, "classes.dex");
    if (!dexFile.isFile()) {
      return CompileOutcome.failure("DEX output was not produced.");
    }
    try {
      dexFile.setReadOnly();
    } catch (Throwable ignored) {
    }
    File optDir = new File(context.getCodeCacheDir(), "compose_preview_dexopt");
    if (!optDir.exists()) optDir.mkdirs();
    DexClassLoader loader =
        new DexClassLoader(
            dexFile.getAbsolutePath(),
            optDir.getAbsolutePath(),
            null,
            ComposePreviewPlugin.class.getClassLoader());
    return CompileOutcome.success(classNames, loader);
  }

  private String runInProot(ProotProcessLauncher launcher, File workDir, File scriptFile) throws Exception {
    LspServerConnection connection =
        launcher.launch(
            workDir.getAbsolutePath(),
            "/bin/sh",
            Collections.singletonList(scriptFile.getAbsolutePath()));
    if (connection == null) {
      throw new IOException("Could not launch proot shell.");
    }
    try {
      connection.start();
      try {
        connection.getOutputStream().close();
      } catch (IOException ignored) {
      }
      Future<String> future =
          readExecutor.submit(
              () -> {
                try (InputStream in = connection.getInputStream()) {
                  return readAll(in);
                }
              });
      try {
        return future.get(COMPILE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
      } catch (TimeoutException e) {
        future.cancel(true);
        connection.close();
        return "ERR:Compilation timed out after " + COMPILE_TIMEOUT_SECONDS + "s";
      }
    } finally {
      connection.close();
    }
  }

  private String buildScript(File workDir, File sourceFile, File classesDir, File dexDir) {
    String w = shq(workDir.getAbsolutePath());
    String src = shq(sourceFile.getAbsolutePath());
    String out = shq(classesDir.getAbsolutePath());
    String dexOut = shq(dexDir.getAbsolutePath());
    String cpDir = shq(classpathDir.getAbsolutePath());
    String log = shq(new File(workDir, "compile.log").getAbsolutePath());
    String dexLog = shq(new File(workDir, "dex.log").getAbsolutePath());
    StringBuilder sb = new StringBuilder();
    sb.append("#!/bin/sh\n");
    sb.append("WORK=").append(w).append("\n");
    sb.append("SRC=").append(src).append("\n");
    sb.append("OUT=").append(out).append("\n");
    sb.append("DEXOUT=").append(dexOut).append("\n");
    sb.append("CPDIR=").append(cpDir).append("\n");
    sb.append("CLOG=").append(log).append("\n");
    sb.append("DLOG=").append(dexLog).append("\n");
    sb.append("KOTLINC=\"\"\n");
    sb.append("for c in /opt/kotlin/kotlinc/bin/kotlinc /opt/kotlinc/bin/kotlinc /usr/local/bin/kotlinc /usr/bin/kotlinc; do\n");
    sb.append("  if [ -x \"$c\" ]; then KOTLINC=\"$c\"; break; fi\n");
    sb.append("done\n");
    sb.append("if [ -z \"$KOTLINC\" ]; then KOTLINC=\"$(command -v kotlinc 2>/dev/null)\"; fi\n");
    sb.append("if [ -z \"$KOTLINC\" ] || [ ! -x \"$KOTLINC\" ]; then echo \"ERR:kotlinc not found in Linux environment\"; exit 20; fi\n");
    sb.append("KOTLINC_REAL=$(readlink -f \"$KOTLINC\")\n");
    sb.append("KOTLIN_HOME=$(dirname \"$(dirname \"$KOTLINC_REAL\")\")\n");
    sb.append("COMPOSE_PLUGIN=\"$KOTLIN_HOME/lib/compose-compiler-plugin.jar\"\n");
    sb.append("if [ ! -f \"$COMPOSE_PLUGIN\" ]; then echo \"ERR:compose compiler plugin not found: $COMPOSE_PLUGIN\"; exit 21; fi\n");
    sb.append("ANDROID_JAR=\"\"\n");
    sb.append("for p in /root/Android/sdk /opt/android-sdk /opt/android /root/android-sdk \"$HOME/Android/Sdk\" /usr/lib/android-sdk; do\n");
    sb.append("  C=$(ls -1 \"$p\"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)\n");
    sb.append("  if [ -n \"$C\" ] && [ -f \"$C\" ]; then ANDROID_JAR=\"$C\"; break; fi\n");
    sb.append("done\n");
    sb.append("if [ -z \"$ANDROID_JAR\" ]; then echo \"ERR:android.jar not found in Linux environment\"; exit 22; fi\n");
    sb.append("CP=\"$ANDROID_JAR\"\n");
    sb.append("for j in \"$CPDIR\"/*.jar \"$KOTLIN_HOME\"/lib/kotlin-stdlib.jar \"$KOTLIN_HOME\"/lib/kotlin-stdlib-jdk7.jar \"$KOTLIN_HOME\"/lib/kotlin-stdlib-jdk8.jar; do\n");
    sb.append("  if [ -f \"$j\" ]; then CP=\"$CP:$j\"; fi\n");
    sb.append("done\n");
    sb.append("\"$KOTLIN_HOME/bin/kotlinc\" -Xplugin=\"$COMPOSE_PLUGIN\" -classpath \"$CP\" -d \"$OUT\" -jvm-target 17 \"$SRC\" > \"$CLOG\" 2>&1\n");
    sb.append("RC=$?\n");
    sb.append("if [ $RC -ne 0 ]; then echo \"===KOTLINC_FAILED===\"; cat \"$CLOG\"; exit 10; fi\n");
    sb.append("D8_BIN=\"\"\n");
    sb.append("D8_JAR=\"\"\n");
    sb.append("for b in /root/Android/sdk /opt/android-sdk /opt/android /root/android-sdk \"$HOME/Android/Sdk\" /usr/lib/android-sdk; do\n");
    sb.append("  for f in \"$b\"/build-tools/*/d8; do if [ -x \"$f\" ]; then D8_BIN=\"$f\"; fi; done\n");
    sb.append("  for f in \"$b\"/build-tools/*/lib/d8.jar; do if [ -f \"$f\" ]; then D8_JAR=\"$f\"; fi; done\n");
    sb.append("done\n");
    sb.append("set -- --release --min-api 26 --lib \"$ANDROID_JAR\"\n");
    sb.append("for j in \"$CPDIR\"/*.jar \"$KOTLIN_HOME\"/lib/kotlin-stdlib.jar \"$KOTLIN_HOME\"/lib/kotlin-stdlib-jdk7.jar \"$KOTLIN_HOME\"/lib/kotlin-stdlib-jdk8.jar; do\n");
    sb.append("  if [ -f \"$j\" ]; then set -- \"$@\" --classpath \"$j\"; fi\n");
    sb.append("done\n");
    sb.append("set -- \"$@\" --output \"$DEXOUT\"\n");
    sb.append("OLDIFS=$IFS\n");
    sb.append("IFS='\n'\n");
    sb.append("for f in $(find \"$OUT\" -name '*.class'); do set -- \"$@\" \"$f\"; done\n");
    sb.append("IFS=$OLDIFS\n");
    sb.append("if [ -n \"$D8_BIN\" ]; then\n");
    sb.append("  \"$D8_BIN\" \"$@\" > \"$DLOG\" 2>&1\n");
    sb.append("else\n");
    sb.append("  if [ -z \"$D8_JAR\" ]; then echo \"ERR:d8 not found in Android SDK build-tools\"; exit 23; fi\n");
    sb.append("  java -cp \"$D8_JAR\" com.android.tools.r8.D8 \"$@\" > \"$DLOG\" 2>&1\n");
    sb.append("fi\n");
    sb.append("RC=$?\n");
    sb.append("if [ $RC -ne 0 ] || [ ! -f \"$DEXOUT/classes.dex\" ]; then echo \"===DEX_FAILED===\"; cat \"$DLOG\"; echo \"--- kotlinc log ---\"; cat \"$CLOG\"; exit 11; fi\n");
    sb.append("echo \"===PREVIEW_OK===\"\n");
    sb.append("cd \"$OUT\" && find . -name '*.class'\n");
    sb.append("exit 0\n");
    return sb.toString();
  }

  private void ensureClasspath() throws IOException {
    if (classpathReady) return;
    synchronized (this) {
      if (classpathReady) return;
      File marker = new File(classpathDir, ".version");
      if (marker.isFile()) {
        String current = readText(marker).trim();
        if (CLASSPATH_VERSION.equals(current) && classpathDir.listFiles() != null) {
          classpathReady = true;
          return;
        }
      }
      deleteRecursive(classpathDir);
      if (!classpathDir.mkdirs()) throw new IOException("Could not create classpath directory.");
      try (InputStream raw = context.getAssets().open("compose-classpath.zip");
          ZipInputStream zip = new ZipInputStream(raw)) {
        ZipEntry entry;
        byte[] buffer = new byte[8192];
        while ((entry = zip.getNextEntry()) != null) {
          if (entry.isDirectory()) continue;
          String name = new File(entry.getName()).getName();
          if (!name.endsWith(".jar")) continue;
          File target = new File(classpathDir, name);
          try (FileOutputStream out = new FileOutputStream(target)) {
            int read;
            while ((read = zip.read(buffer)) > 0) {
              out.write(buffer, 0, read);
            }
          }
          zip.closeEntry();
        }
      }
      writeText(marker, CLASSPATH_VERSION + "\n");
      classpathReady = true;
    }
  }

  private static int findMarker(String[] lines, String marker) {
    for (int i = 0; i < lines.length; i++) {
      if (lines[i].trim().equals(marker)) return i;
    }
    return -1;
  }

  private static String extractError(String[] lines, String output) {
    int start = -1;
    for (int i = 0; i < lines.length; i++) {
      String line = lines[i].trim();
      if (line.equals("===KOTLINC_FAILED===")
          || line.equals("===DEX_FAILED===")
          || line.startsWith("ERR:")) {
        start = i;
        break;
      }
    }
    StringBuilder sb = new StringBuilder();
    if (start >= 0) {
      for (int i = start; i < lines.length; i++) {
        String line = lines[i].trim();
        if (line.equals("===KOTLINC_FAILED===") || line.equals("===DEX_FAILED===")) continue;
        if (line.startsWith("ERR:")) line = line.substring(4).trim();
        if (line.isEmpty()) continue;
        if (sb.length() > 0) sb.append('\n');
        sb.append(line);
      }
    } else {
      sb.append(output.trim());
    }
    String message = sb.toString().trim();
    if (message.isEmpty()) message = "Compilation failed with no output.";
    if (message.length() > 12000) message = message.substring(0, 12000) + "\n...";
    return message;
  }

  private static String readAll(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[4096];
    int read;
    while ((read = in.read(buffer)) != -1) {
      out.write(buffer, 0, read);
    }
    return out.toString(StandardCharsets.UTF_8.name());
  }

  private static String readText(File file) throws IOException {
    try (FileInputStream in = new FileInputStream(file)) {
      return readAll(in);
    }
  }

  private static void writeText(File file, String text) throws IOException {
    File parent = file.getParentFile();
    if (parent != null && !parent.exists()) parent.mkdirs();
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(text.getBytes(StandardCharsets.UTF_8));
    }
  }

  private static void deleteRecursive(File file) {
    if (file == null || !file.exists()) return;
    File[] children = file.listFiles();
    if (children != null) {
      for (File child : children) deleteRecursive(child);
    }
    file.delete();
  }

  private static String shq(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }

  private static String describe(Throwable t) {
    String message = t.getMessage();
    return message == null || message.isEmpty() ? t.getClass().getSimpleName() : message;
  }
}
