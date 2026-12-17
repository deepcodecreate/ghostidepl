# وضعیت مهاجرت Sora → Ghost Editor

هدف: هیچ پلاگینی به `io.github.rosemoe.sora` وابسته نماند؛ کتابخانه‌های خودمان (`ghosteditor` + `textmate` + `editor-lsp` از مخزن `Ghostide`) جای آن را بگیرند.

## ۱) کتابخانه‌های ساخته‌شده

مبنا: `/storage/emulated/0/AndroidIDEProjects/Ghostide`

| ماژول | خروجی | وضعیت |
|---|---|---|
| `:ghosteditor` | `ghosteditor-release.aar` (471 KB) | ✅ ساخته شد |
| `:textmate` | `textmate-release.aar` (258 KB) | ✅ ساخته شد |
| `:editor-lsp` | `editor-lsp-release.aar` (654 KB) | ✅ ساخته شد |
| `:editor` | `editor-release.aar` (1.56 MB) | ✅ ساخته شد |

هر پلاگین: `editor-0.24.6.aar`، `language-textmate-0.24.6.aar` و `editor-sora-0.24.6.jar` حذف شد؛ `ghosteditor-release.aar` و `textmate-release.aar` جایش آمد. هیچ `compileOnly 'io.github.rosemoe:*'` در build.gradleها نمانده است.

## ۲) بیلد موفق و تحویل در `/storage/emulated/0/DD/`

| پلاگین | پوشه | کار انجام‌شده | خروجی |
|---|---|---|---|
| Angular | `angular/AngularLspGhostPlugin` | فقط تعویض کتابخانه | `angularlsp.gpl` |
| CSS Peek | `csspeek/CssPeekGhostPlugin` | فقط تعویض کتابخانه | `csspeek.gpl` |
| UI Studio | `uistudio/UiStudioGhostPlugin` | حذف `editor-sora-0.24.6.jar` | `uistudio.gpl` |
| Svelte | `svelte/SvelteLspGhostPlugin` | rename + `setLanguage`/`getLanguage` + ساخت TextMate با grammar/configuration | `sveltelsp.gpl` |
| Vue | `vue/VueSupportGhostPlugin` | همان | `vuesupport.gpl` |
| Toml | `toml/TomlLspGhostPlugin` | همان | `tomllsp.gpl` |
| Docker | `docker/DockerLspGhostPlugin` | همان | `dockerlsp.gpl` |
| GLSL | `glsllsp/GLSLlspGhostPlugin` | همان | `glsllsp.gpl` |
| Arduino | `arduino/ArduinoLspGhostPlugin` | همان | `arduinolsp.gpl` |
| Astro | `astro/AstroLspGhostPlugin` | همان | `astrolsp.gpl` |
| Haskell | `haskell/HaskellLspGhostPlugin` | همان | `haskelllsp.gpl` |
| Perl | `perl/PerlLspGhostPlugin` | همان | `perllsp.gpl` |
| PowerShell | `powershell/PowerShellLspGhostPlugin` | همان | `powershelllsp.gpl` |
| R | `r/RLspGhostPlugin` | همان | `rlsp.gpl` |
| CSV | `csv/CsvViewerGhostPlugin` | همان | `csvviewer.gpl` |
| Bootstrap Icons | `bootstrap/BootstrapLspGhostPlugin` | inlay بازنویسی: `IconInlay.at(...)` + `setIconInlays` | `bootstraplsp.gpl` |
| HTML Icons | `htmliconviews/HtmlIconView` | inlay بازنویسی: offset مطلق + `IconInlay` | `htmliconviewer.gpl` |
| Tailwind CSS | `tailwindcss/TailwindCssLspGhostPlugin` | درایور آیکون با `IconInlay` | `tailwindcsslsp.gpl` |
| Java/Android Icons | `androidiconview/JavaIconsGhostPlugin` | حذف کامل hint/renderer سورا؛ `ResInlay` + `IconInlay`/`ColorInlay`/`TextInlay` + `setIconInlays`/`setColorInlays`/`setInlays` | `Androidresourceviewer.gpl` |
| React | `react/ReactLspGhostPlugin` | rename + TextMate با grammar/configuration + بیلد با گردل (res/) | `reactlsp.gpl` |
| CodeSnap | `CodeSnap/CodeSnapGhostPlugin` | rename + بیلد با گردل (res/) | `codesnap.gpl` |
| AutoRenameTag | `autorenametag/AutoRenameTagGhostPlugin` | rename + بیلد با گردل | `autotagrename.gpl` |
| VolumeCursor | `VolumeCursor/GhostVolumeCursor` | rename + `SelectionMovement` در پکیج `text` + بیلد با گردل | `VolumeCursor.gpl` |
| Node UI | `nodeui/NodeUiGhostPlugin` | `TextHighlight` + `setTextHighlights`، لامبد تک‌آرگومان، `TextBuffer` برای ویرایش، پاپ‌آپ `CursorPopup` روی `EditorPopupWindow` | `nodeui.gpl` |
| Composer LSP | `composerlsp/ComposerLspGhostPlugin` | `TextHighlight` + `CursorPopup` + `DependencyMatch` محلی (در `editor-release.aar` نبود) | `app-debug.gpl` |
| JSON to Code | `jsontocode/JsonToCodePlugin` | حذف `LongPressEvent`/`InterceptTarget`؛ `CodeTextView.setOnLongPressListener` + `Cursor.setSelection` | `jsontocode.gpl` |

## ۳) ادیت‌های انجام‌شده در این دور (۳ پلاگین آخر)

| پلاگین | فایل | تغییر |
|---|---|---|
| Composer LSP | `checker/ComposerManifestParser.java` | امضاها از `Content` به `String[] lines`؛ افزودن `offsetOf(lines, line, column)` |
| Composer LSP | `checker/ComposerDependencyChecker.java` | `HighlightTextContainer`/`EditorColor` → `TextHighlight.outlined` + `setTextHighlights`/`clearTextHighlights`؛ لامبدای `subscribeEvent` تک‌آرگومان؛ حذف `CAUSE_TAP`؛ ویرایش متن با `TextBuffer.replace` + `setSelection` |
| Node UI | `NpmDependencyChecker.java` | همان تغییرات Composer + `collect/findAt` روی `String[] lines` |
| Node UI | `CursorPopup.java` (جدید) | پاپ‌آپ روی مکان‌نما با `EditorPopupWindow` (جای `EditorPopUp` که در کتابخانه نیست) |
| Composer LSP | `CursorPopup.java` (جدید) | همان پاپ‌آپ |
| Composer LSP | `dependencychecker/DependencyMatch.java` (جدید) | رکورد محلی با همان امضای قبلی |
| JSON to Code | `LongPressController.java` | حذف `LongPressEvent`/`InterceptTarget`/`Unsubscribe`؛ اتصال به `CodeEditor.getCodeView().setOnLongPressListener(...)`؛ انتخاب بلوک با `Cursor.setSelection` |
| JSON to Code | `JsonBlockSelector.java` | پارامتر `Content` → `CharSequence` |

`grep -rn "rosemoe" --include=*.java` دیگر هیچ نتیجه‌ای در کد پلاگین‌ها ندارد.

## ۴) در حال انجام / باقی‌مانده

هیچ پلاگینی باقی نمانده است. `grep -rn "rosemoe" --include=*.java` روی کل مخزن خالی است و هیچ `editor-0.24.6.aar` / `language-textmate-0.24.6.aar` / `editor-sora-0.24.6.jar` در `app/libs` پلاگین‌ها نیست.

> `DependencyMatch` و `EditorPopUp` در `editor-release.aar` فعلی وجود ندارند؛ نسخه محلی در خود پلاگین ساخته شد.

## ۵) پلاگین‌های بدون وابستگی sora (دست نمی‌خورند)

`clang`, `go`, `javalsp`, `kotlin`, `kmplsp`, `json`, `css`, `ts`, `php`, `ruby`, `rust`, `shell`, `lua`, `yaml`, `xml`, `markdown`, `pipui`, `composer`, `gitclone`, `pdf`, `jadx`, `videoplayer`, `opencodeai`, `SvgToPng`, `LivePreview`, `androidbuilderforir`, `beardedicon`, `latteicon`, `mochaicon`, `materialicon`

## ۶) نکات API که فقط rename نبودند

1. `CodeEditor.getEditorLanguage()` → `getLanguage()`، `setEditorLanguage()` → `setLanguage()`.
2. `editor.isReleased()` وجود ندارد → `!editor.isAttachedToWindow()`.
3. `TextMateLanguage.create(scope, registry, true)` → `new TextMateLanguage(GrammarRegistry.findGrammar(scope), findLanguageConfiguration(scope))`.
4. `TextChangeEvent` جای `ContentChangeEvent`؛ `CursorChangeEvent` جای `SelectionChangeEvent`؛ `EditorColorScheme` → `theme.ColorScheme`.
5. `subscribeEvent(type, (event, unsub) -> ...)` → `subscribeEvent(type, event -> ...)`؛ `Unsubscribe` حذف.
6. `InlayHint`/`InlayHintsContainer`/`InlayHintRenderer` وجود ندارد → `IconInlay` + `setIconInlays`، `TextInlay` + `setInlays`، `ColorInlay` + `setColorInlays`.
7. `CodeEditor.getText()` مقدار `CharSequence` برمی‌گرداند (نه `Content`)؛ برای ویرایش از `editor.getCodeView().getBuffer()` (`TextBuffer`) استفاده می‌شود.
8. `HighlightTextContainer` وجود ندارد → `List<TextHighlight>` + `setTextHighlights`/`clearTextHighlights` (offset مطلق، پس‌زمینه + حاشیه).
9. `CursorChangeEvent` نه `getLeft()` دارد نه `getCause()`/`CAUSE_TAP` → `getLine()`/`getColumn()`.
10. `LongPressEvent`/`InterceptTarget` وجود ندارد → `editor.getCodeView().setOnLongPressListener(...)`.
