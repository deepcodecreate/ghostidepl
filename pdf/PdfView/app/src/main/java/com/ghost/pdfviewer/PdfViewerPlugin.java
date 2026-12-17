package com.ghost.pdfviewer;

import android.content.Context;

import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginUiExtensionPoints;
import ir.hanzodev1375.ghostide.plugin.api.Disposable;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;

/** Entry class of the PDF Viewer plugin. Only needs a file-click handler (same as SVG to PNG). */
public final class PdfViewerPlugin implements GhostPlugin {

  private PdfClickHandler handler;

  @Override
  public void activate(PluginContext context) {
    Context androidContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    handler = new PdfClickHandler(context, androidContext);
    Disposable registration =
        context
            .getExtensions()
            .register(
                PluginUiExtensionPoints.FILE_CLICK_HANDLER,
                handler,
                context.getDescriptor().getId(),
                0);
    context.registerDisposable(registration);
    context.getLogger().info("PDF Viewer activated");
  }

  @Override
  public void deactivate() {
    if (handler != null) {
      handler.dismissCurrent();
      handler = null;
    }
  }
}
