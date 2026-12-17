package ir.ghostide.ninjalsp;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.eclipse.tm4e.core.grammar.IGrammar;
import org.eclipse.tm4e.core.registry.IGrammarSource;
import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration;

import ir.ghost.codeeditor.apply.language.Language;
import ir.ghost.codeeditor.apply.textmate.TextMateLanguage;
import ir.ghost.codeeditor.apply.textmate.registry.GrammarRegistry;
import ir.ghost.codeeditor.apply.textmate.registry.model.DefaultGrammarDefinition;
import ir.ghost.codeeditor.apply.widget.CodeEditor;
import ir.hanzodev1375.ghostide.plugin.api.PluginLogger;

/** Registers the bundled Ninja TextMate grammar and applies it to editors that open .ninja files. */
final class NinjaTextmateHost {

  static final String SCOPE = "source.ninja";

  private static final String GRAMMAR_ASSET = "grammars/ninja.tmLanguage.json";
  private static final String CONFIGURATION_ASSET = "language-configuration.json";
  private static final String LSP_LANGUAGE_PACKAGE = "ir.ghost.codeeditor.lsp.editor.";
  private static final long[] REASSERT_DELAYS_MS = {0L, 300L, 900L, 2500L, 6000L};

  private final Handler main = new Handler(Looper.getMainLooper());
  private final Context context;
  private final PluginLogger logger;

  private volatile boolean ready;
  private volatile LanguageConfiguration configuration;
  private volatile CodeEditor pending;

  NinjaTextmateHost(Context context, PluginLogger logger) {
    this.context = context;
    this.logger = logger;
  }

  void loadAsync() {
    new Thread(this::load, "ninja-tm-loader").start();
  }

  void applyWhenReady(CodeEditor editor) {
    main.post(
        () -> {
          if (ready) {
            apply(editor);
          } else {
            pending = editor;
          }
        });
  }

  private void load() {
    try {
      GrammarRegistry registry = GrammarRegistry.getInstance();
      if (registry.findGrammar(SCOPE) == null) {
        registry.loadGrammars(
            List.of(
                DefaultGrammarDefinition.withGrammarSource(
                    new AssetGrammarSource(context, GRAMMAR_ASSET), "ninja", SCOPE)));
      }
      configuration = readConfiguration();
      ready = registry.findGrammar(SCOPE) != null;
    } catch (RuntimeException e) {
      logger.error("Failed to register the Ninja TextMate grammar", e);
    }
    logger.info(ready ? "Ninja TextMate grammar ready" : "Ninja TextMate grammar unavailable");
    main.post(
        () -> {
          CodeEditor editor = pending;
          pending = null;
          if (ready && editor != null) {
            apply(editor);
          }
        });
  }

  private LanguageConfiguration readConfiguration() {
    try (Reader reader =
        new InputStreamReader(context.getAssets().open(CONFIGURATION_ASSET), StandardCharsets.UTF_8)) {
      return LanguageConfiguration.load(reader);
    } catch (IOException | RuntimeException e) {
      logger.warn("Failed to read " + CONFIGURATION_ASSET, e);
      return null;
    }
  }

  private void apply(CodeEditor editor) {
    for (long delay : REASSERT_DELAYS_MS) {
      editor.postDelayed(() -> setLanguage(editor), delay);
    }
  }

  private void setLanguage(CodeEditor editor) {
    if (!ready || !editor.isAttachedToWindow() || isHandled(editor.getLanguage())) {
      return;
    }
    IGrammar grammar = GrammarRegistry.getInstance().findGrammar(SCOPE);
    if (grammar != null) {
      editor.setLanguage(new TextMateLanguage(grammar, configuration));
    }
  }

  private static boolean isHandled(Language language) {
    return language instanceof TextMateLanguage
        || language != null && language.getClass().getName().startsWith(LSP_LANGUAGE_PACKAGE);
  }

  private static final class AssetGrammarSource implements IGrammarSource {
    private final Context context;
    private final String path;

    AssetGrammarSource(Context context, String path) {
      this.context = context;
      this.path = path;
    }

    @Override
    public Reader getReader() throws IOException {
      InputStream in = context.getAssets().open(path);
      return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    @Override
    public String getFilePath() {
      return path;
    }
  }
}
