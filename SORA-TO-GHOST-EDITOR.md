# نقشه مهاجرت از Sora Editor به Ghost Editor

هدف: هیچ پلاگینی به `io.github.rosemoe.sora` وابسته نماند. کتابخانه‌ی خودمان (`ghosteditor` + `textmate` + `editor-lsp` از مخزن `Ghostide`) جای آن را می‌گیرد و پلاگین‌ها دوباره به `.gpl` بیلد می‌شوند.

## ۱) کتابخانه‌هایی که فقط باید بیلد شوند

دستور بیلد (فقط ماژول‌های کتابخانه‌ای، بدون بیلد کل اپ):

```bash
cd /storage/emulated/0/AndroidIDEProjects/Ghostide
bash gradlew :ghosteditor:assembleRelease :textmate:assembleRelease :editor-lsp:assembleRelease :editor:assembleRelease
```

خروجی‌ها و جایگزینی در `app/libs` هر پلاگین:

| کتابخانه sora که حذف می‌شود | کتابخانه ما که جایش می‌آید |
|---|---|
| `editor-0.24.6.aar` (هسته sora) | `ghosteditor-release.aar` |
| `editor-sora-0.24.6.jar` (کلاس‌های sora) | `ghosteditor-release.aar` |
| `language-textmate-0.24.6.aar` | `textmate-release.aar` |
| `compileOnly 'io.github.rosemoe:editor:0.24.6'` در build.gradle | حذف خط (compileOnly fileTree موجود کافی است) |
| `compileOnly 'io.github.rosemoe:editor-lsp:0.24.6'` | حذف خط |

نکته: `editor-release.aar` (ماژول `:editor` خودمان) در بعضی پلاگین‌ها از قبل هست و دست نمی‌خورد. پلاگین‌هایی که `ir.hanzodev1375.ghostide.codeeditors.*` استفاده می‌کنند به همان نیاز دارند و حفظ می‌شود.

## ۲) لیست تک‌تک پلاگین‌ها

### الف) فقط کتابخانه عوض می‌شود (کد sora ندارد) — ۳ پلاگین

| پلاگین | پوشه | کتابخانه فعلی | خروجی |
|---|---|---|---|
| Angular | `angular` | editor + textmate 0.24.6 | `angularlsp.gpl` |
| CSS Peek | `csspeek` | editor + textmate 0.24.6 | `csspeek.gpl` |
| UI Studio | `uistudio` | editor-sora jar | (gpl فعلی ندارد، ساخته می‌شود) |

### ب) فقط rename پکیج + جایگزینی کتابخانه — ۱۰ پلاگین

| پلاگین | پوشه | فایل‌های منبع | کتابخانه جدید | خروجی |
|---|---|---|---|---|
| CodeSnap | `CodeSnap` | `CodeSnapPanel.java` | ghosteditor | `codesnap.gpl` |
| VolumeCursor | `VolumeCursor` | `VolumeCursorController.java` | ghosteditor | `VolumeCursor.gpl` |
| AutoRenameTag | `autorenametag` | `AutoRenameTagEngine.java` | ghosteditor | `autotagrename.gpl` |
| Tailwind CSS | `tailwindcss` | ۳ فایل (پلاگین + دو رندرر) | ghosteditor | `tailwindcss.gpl` |
| JSON to Code | `jsontocode` | ۳ فایل | ghosteditor | `jsontocode.gpl` |
| Vue | `vue` | `VuePlugin` + `VueTextmateHost` | ghosteditor + textmate | `vue.gpl` |
| Svelte | `svelte` | `SveltePlugin` + `SvelteGrammarHost` | ghosteditor + textmate | `sveltelsp.gpl` |
| Toml | `toml` | `TomlLspPlugin` + `TomlTextmateHost` | ghosteditor + textmate | `tomllsp.gpl` |
| Docker | `docker` | `DockerPlugin` + `DockerGrammarHost` | ghosteditor + textmate | `dockerlsp.gpl` |
| GLSL | `glsllsp` | `GlslLspPlugin` + `GlslTextmateHost` | ghosteditor + textmate | `glsllsp.gpl` |

### ج) rename + تغییر امضای `TextMateLanguage.create` — ۸ پلاگین

این‌ها علاوه بر rename، باید ساخت زبان را از `TextMateLanguage.create(scope, registry, true)` به ساخت با `GrammarDefinition` / `GrammarRegistry.loadLanguageAndLanguageConfiguration(...)` تغییر دهند.

| پلاگین | پوشه | فایل‌های منبع | خروجی |
|---|---|---|---|
| Arduino | `arduino` | `ArduinoLspPlugin` + `ArduinoTextmateHost` | `arduinolsp.gpl` |
| Astro | `astro` | `AstroPlugin` + `AstroTextmateHost` | `astrolsp.gpl` |
| Haskell | `haskell` | `HaskellLspPlugin` + `HaskellTextmateHost` | `haskelllsp.gpl` |
| Perl | `perl` | `PerlLspPlugin` + `PerlTextmateHost` | `perllsp.gpl` |
| PowerShell | `powershell` | `PowerShellLspPlugin` + `PowerShellTextmateHost` | `powershelllsp.gpl` |
| R | `r` | `RLspPlugin` + `RTextmateHost` | `rlsp.gpl` |
| CSV | `csv` | `CsvPlugin` + `CsvTextmateHost` | `csvviewer.gpl` |
| React | `react` | `ReactPlugin` + `ReactTextmateHost` | `reactlsp.gpl` |

### د) بازنویسی inlay hint (بیشترین کار) — ۴ پلاگین

API قدیمی `lang.styling.inlayHint` + `graphics.inlayHint` + `InlayHintRenderer` در Ghost Editor وجود ندارد. باید به مدل `Inlay` / `TextInlay` / `IconInlay` / `ColorInlay` و `CodeEditor.setInlays(...)` / `setIconInlays(...)` / `setColorInlays(...)` منتقل شوند.

| پلاگین | پوشه | فایل‌های منبع | خروجی |
|---|---|---|---|
| Java/Android Icons | `androidiconview` | ۸ فایل | `Androidresourceviewer.gpl` |
| HTML Icons | `htmliconviewviews` → `htmliconviews` | ۳ فایل | `htmliconviewer.gpl` |
| Bootstrap Icons | `bootstrap` | ۳ فایل | `bootstraplsp.gpl` |
| Tailwind Icons | `tailwindcss` | ۳ فایل (همراه با ب) | `tailwindcss.gpl` |

### ه) بازنویسی event / popup / styling — ۴ پلاگین

| پلاگین | پوشه | فایل‌های منبع | کار لازم | خروجی |
|---|---|---|---|---|
| Composer LSP | `composerlsp` | ۳ فایل | `ContentChangeEvent→TextChangeEvent`، `SelectionChangeEvent→CursorChangeEvent`، `HighlightTextContainer`→مدل Styles، `EditorPopupWindow`→`component.EditorPopupWindow`، حذف وابستگی maven sora | `app-debug.gpl` |
| Node UI | `nodeui` | ۲ فایل | همانند Composer | `nodeui.gpl` |
| JSON to Code | `jsontocode` | ۳ فایل | `LongPressEvent`/`InterceptTarget` معادل ندارد؛ انتقال به `CodeTextView.OnLongPressListener` + `CursorChangeEvent` | `jsontocode.gpl` |
| VolumeCursor | `VolumeCursor` | ۱ فایل | `SelectionMovement` به پکیج `text` منتقل شده، eventها rename | `VolumeCursor.gpl` |

جمع: ۲۵ پلاگین (۳ تای آن‌ها فقط کتابخانه).

## ۳) نقشه پکیج‌ها

| Sora | Ghost Editor |
|---|---|
| `io.github.rosemoe.sora.widget.CodeEditor` | `ir.ghost.codeeditor.apply.widget.CodeEditor` |
| `io.github.rosemoe.sora.text.Content` / `Cursor` / `CharPosition` | `ir.ghost.codeeditor.apply.text.*` |
| `io.github.rosemoe.sora.widget.SelectionMovement` | `ir.ghost.codeeditor.apply.text.SelectionMovement` |
| `io.github.rosemoe.sora.event.SubscriptionReceipt` | `ir.ghost.codeeditor.apply.event.SubscriptionReceipt` |
| `io.github.rosemoe.sora.event.EditorKeyEvent` | `ir.ghost.codeeditor.apply.event.EditorKeyEvent` |
| `io.github.rosemoe.sora.event.ScrollEvent` | `ir.ghost.codeeditor.apply.event.ScrollEvent` |
| `io.github.rosemoe.sora.event.ContentChangeEvent` | `ir.ghost.codeeditor.apply.event.TextChangeEvent` |
| `io.github.rosemoe.sora.event.SelectionChangeEvent` | `ir.ghost.codeeditor.apply.event.CursorChangeEvent` |
| `io.github.rosemoe.sora.event.Unsubscribe` | حذف؛ `receipt.unsubscribe()` |
| `io.github.rosemoe.sora.lang.Language` | `ir.ghost.codeeditor.apply.language.Language` |
| `io.github.rosemoe.sora.widget.schemes.EditorColorScheme` | `ir.ghost.codeeditor.apply.theme.ColorScheme` |
| `io.github.rosemoe.sora.widget.base.EditorPopupWindow` | `ir.ghost.codeeditor.apply.component.EditorPopupWindow` |
| `io.github.rosemoe.sora.lang.styling.inlayHint.InlayHint` | `ir.ghost.codeeditor.apply.inlay.InlayHint` |
| `io.github.rosemoe.sora.lang.styling.inlayHint.TextInlayHint` | `ir.ghost.codeeditor.apply.inlay.TextInlay` |
| `io.github.rosemoe.sora.lang.styling.inlayHint.CharacterSide` | `ir.ghost.codeeditor.apply.inlay.Inlay.Side` |
| `io.github.rosemoe.sora.lang.styling.inlayHint.InlayHintsContainer` | `CodeEditor.setInlays(List<Inlay>)` |
| `io.github.rosemoe.sora.graphics.Paint` | `android.graphics.Paint` |
| `io.github.rosemoe.sora.graphics.InlayHintRenderParams` + `InlayHintRenderer` | حذف؛ رندر داخل `Inlay`/`IconInlay` |
| `io.github.rosemoe.sora.lang.styling.HighlightTextContainer` | `Styles` / `CodeBlock` در `apply.styling` |
| `io.github.rosemoe.sora.langs.textmate.*` | `ir.ghost.codeeditor.apply.textmate.*` |
| رشته‌ی `"io.github.rosemoe.sora.lsp.editor."` | `"ir.ghost.codeeditor.lsp.editor."` |

## ۴) تفاوت‌های API که فقط rename نیستند

1. `CodeEditor.getEditorLanguage()` وجود ندارد → `CodeEditor.getLanguage()`.
2. `TextMateLanguage.create(scope, registry, true)` وجود ندارد → ساخت با `GrammarDefinition` و `GrammarRegistry.loadLanguageAndLanguageConfiguration(...)` سپس `new TextMateLanguage(grammar, configuration)`.
3. `ContentChangeEvent` → `TextChangeEvent` با متدهای `getStartOffset/getOldLength/getNewLength/getAction` (به‌جای `getChangeStart/...`). تمام فایل‌های LSP که برای didChange استفاده می‌کنند باید با امضای جدید هم‌تراز شوند.
4. `SelectionChangeEvent.CAUSE_TAP` وجود ندارد → `CursorChangeEvent` (kind/cause ندارد).
5. `LongPressEvent` + `InterceptTarget.INTERCEPT_LONG_PRESS` وجود ندارد → `CodeEditor.getCodeView().setOnLongPressListener(...)`.
6. `HighlightTextContainer.HighlightText` وجود ندارد → استایل‌ها با `Styles`/`CodeBlock`.
7. `InlayHint` سازنده‌ی متفاوت دارد: `(offset, text, kind, textColor, bgColor[, tooltip, data])`.
8. `EditorColorScheme.DIAGNOSTIC_TOOLTIP_ACTION` در `ColorScheme` وجود ندارد؛ رنگ‌ها از `ColorScheme` و ثابت‌های موجود (`COMPLETION_WND_TEXT_PRIMARY/...`) گرفته می‌شود.

## ۵) خروجی

- همه‌ی `.gpl`ها در `/storage/emulated/0/DD/` با همان نام قبلی (یا نام پوشه برای جدیدها) تحویل می‌شوند.
- بعد از هر پلاگین، خروجی APK به `.gpl` تغییر نام داده می‌شود.
- بیلد هر پلاگین جدا و با گردل خودش؛ بدون دست‌زدن به `build/` مخزن و بدون decompile.
