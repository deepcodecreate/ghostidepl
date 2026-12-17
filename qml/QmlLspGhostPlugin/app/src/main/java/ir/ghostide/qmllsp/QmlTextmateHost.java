package ir.ghostide.qmllsp;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import ir.ghost.codeeditor.apply.language.Language;
import ir.ghost.codeeditor.apply.textmate.TextMateLanguage;
import ir.ghost.codeeditor.apply.textmate.registry.GrammarRegistry;
import ir.ghost.codeeditor.apply.textmate.registry.model.DefaultGrammarDefinition;
import ir.ghost.codeeditor.apply.textmate.registry.model.GrammarDefinition;
import ir.ghost.codeeditor.apply.widget.CodeEditor;

import ir.hanzodev1375.ghostide.plugin.api.PluginLogger;

/**
 * Installs the bundled QML TextMate grammar and puts it on the editor.
 *
 * <p>Highlighting has to work the moment a .qml file opens, before the language server has even
 * finished starting (qmlls loads the whole Qt module cache first), and it has to keep working when
 * the server is not installed at all.
 */
public final class QmlTextmateHost {

  public static final String QML_SCOPE = "source.qml";

  private static final String GRAMMAR_ASSET = "grammars/QML.tmLanguage.json";

  private static final long REASSERT_DELAY_1_MS = 300L;
  private static final long REASSERT_DELAY_2_MS = 900L;
  private static final long REASSERT_DELAY_3_MS = 2500L;
  private static final long REASSERT_DELAY_4_MS = 6000L;

  private static volatile QmlTextmateHost instance;

  private final Handler main = new Handler(Looper.getMainLooper());
  private final Context androidContext;
  private final PluginLogger logger;
  private final Set<String> registeredScopes = ConcurrentHashMap.newKeySet();

  private volatile boolean ready;
  private volatile Pending pending;

  private QmlTextmateHost(Context androidContext, PluginLogger logger) {
    this.androidContext = androidContext;
    this.logger = logger;
  }

  public static void create(Context androidContext, PluginLogger logger) {
    instance = new QmlTextmateHost(androidContext, logger);
  }

  public static QmlTextmateHost instance() {
    return instance;
  }

  public void loadAsync() {
    Thread worker = new Thread(this::load, "qml-tm-loader");
    worker.start();
  }

  private void load() {
    List<GrammarDefinition> definitions = new ArrayList<>();
    try {
      if (GrammarRegistry.getInstance().findGrammar(QML_SCOPE) == null) {
        GrammarDefinition definition =
            DefaultGrammarDefinition.withGrammarSource(
                new PluginAssetGrammarSource(androidContext, GRAMMAR_ASSET), "qml", QML_SCOPE);
        definitions.add(definition);
      }
    } catch (Exception e) {
      logger.warn("qml: cannot prepare grammar " + QML_SCOPE, e);
    }

    if (!definitions.isEmpty()) {
      try {
        GrammarRegistry.getInstance().loadGrammars(definitions);
      } catch (Exception e) {
        logger.error("qml: failed to register the bundled QML grammar", e);
      }
    }

    try {
      ready = GrammarRegistry.getInstance().findGrammar(QML_SCOPE) != null;
    } catch (Exception e) {
      ready = false;
    }

    if (ready) {
      logger.info("QML TextMate grammar ready (" + QML_SCOPE + ")");
    } else {
      logger.warn("QML TextMate grammar is not available");
    }
    main.post(this::flushPending);
  }

  public void registerScope(String scope) {
    if (registeredScopes.add(scope)) {
      logger.info("qml: scope " + scope + " requested by the language server");
    }
  }

  public void setWhenReady(CodeEditor editor, String scopeName) {
    main.post(
        () -> {
          if (ready) {
            apply(editor, scopeName);
          } else {
            pending = new Pending(editor, scopeName);
          }
        });
  }

  private void flushPending() {
    Pending waiting = pending;
    if (waiting != null && ready) {
      pending = null;
      apply(waiting.editor, waiting.scopeName);
    }
  }

  private void apply(CodeEditor editor, String scopeName) {
    if (!editor.isAttachedToWindow() || alreadyHandled(editor)) {
      return;
    }
    Language language = newLanguage(scopeName);
    if (language == null) {
      return;
    }
    editor.setLanguage(language);
    reassert(editor, scopeName, REASSERT_DELAY_1_MS);
    reassert(editor, scopeName, REASSERT_DELAY_2_MS);
    reassert(editor, scopeName, REASSERT_DELAY_3_MS);
    reassert(editor, scopeName, REASSERT_DELAY_4_MS);
  }

  private void reassert(CodeEditor editor, String scopeName, long delay) {
    editor.postDelayed(
        () -> {
          if (ready && editor.isAttachedToWindow() && !alreadyHandled(editor)) {
            Language language = newLanguage(scopeName);
            if (language != null) {
              editor.setLanguage(language);
            }
          }
        },
        delay);
  }

  /**
   * A language server session swaps in its own language and throws away a grammar applied a moment
   * earlier, so either a TextMate language or an LSP language means the editor is already taken
   * care of and re-applying would only restart tokenisation.
   */
  private boolean alreadyHandled(CodeEditor editor) {
    Language language = editor.getLanguage();
    if (language == null) {
      return false;
    }
    if (language instanceof TextMateLanguage) {
      return true;
    }
    return language.getClass().getName().startsWith("ir.ghost.codeeditor.lsp.editor.");
  }

  Language newLanguage(String scopeName) {
    String scope = scopeName == null ? "" : scopeName.toLowerCase(Locale.ROOT);
    if (scope.isEmpty()) {
      return null;
    }
    try {
      if (GrammarRegistry.getInstance().findGrammar(scope) == null) {
        logger.warn("qml: no TextMate grammar for scope " + scope);
        return null;
      }
      return new TextMateLanguage(
          GrammarRegistry.getInstance().findGrammar(scope),
          GrammarRegistry.getInstance().findLanguageConfiguration(scope));
    } catch (Exception e) {
      logger.warn("qml: cannot create TextMate language for " + scope, e);
      return null;
    }
  }

  private static final class Pending {
    final CodeEditor editor;
    final String scopeName;

    Pending(CodeEditor editor, String scopeName) {
      this.editor = editor;
      this.scopeName = scopeName;
    }
  }
}
