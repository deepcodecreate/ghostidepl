package com.ghost.pdfviewer;

import android.content.Context;

import java.io.File;
import java.util.Locale;

import ir.hanzodev1375.ghostide.ide.ui.api.FileClickContext;
import ir.hanzodev1375.ghostide.ide.ui.api.FileClickHandler;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;

/** Claims taps on {@code .pdf} files and opens the full-screen viewer. */
public final class PdfClickHandler implements FileClickHandler {

  private final PluginContext plugin;
  private final Context pluginContext;
  private PdfViewerDialog current;

  public PdfClickHandler(PluginContext plugin, Context pluginContext) {
    this.plugin = plugin;
    this.pluginContext = pluginContext;
  }

  @Override
  public boolean supports(String path, String name, boolean isDirectory) {
    return !isDirectory && name != null && name.toLowerCase(Locale.ROOT).endsWith(".pdf");
  }

  @Override
  public void onFileClick(FileClickContext click) {
    // The host swallows exceptions thrown from here, so never let one escape silently.
    try {
      File file = click.file();
      if (file == null || !file.isFile()) {
        toast("File not found: " + click.name());
        return;
      }
      if (!file.canRead()) {
        toast("Cannot read " + click.name());
        return;
      }
      dismissCurrent();
      current = new PdfViewerDialog(click.context(), pluginContext, file);
      current.show();
    } catch (Throwable error) {
      plugin.getLogger().error("PDF Viewer failed to open " + click.name(), error);
      String m = error.getMessage();
      toast("PDF Viewer error: " + (m != null ? m : error.getClass().getSimpleName()));
    }
  }

  void dismissCurrent() {
    if (current != null) {
      current.dismiss();
      current = null;
    }
  }

  private void toast(String message) {
    UiFeedbackHost feedback = plugin.getServices().get(IdeHostServices.UI_FEEDBACK);
    if (feedback != null) {
      feedback.toast(message);
    }
  }
}
