package ir.ghostide.composepreview;

import android.content.Context;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginIconState;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginIcons;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginUiExtensionPoints;
import ir.hanzodev1375.ghostide.plugin.api.Disposable;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;

public final class ComposePreviewPlugin implements GhostPlugin {
  private PreviewPanel panel;
  private PreviewCoordinator coordinator;

  @Override
  public void activate(PluginContext context) {
    Context androidContext =
        context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    panel = new PreviewPanel(androidContext, context);
    PreviewEngine engine = new PreviewEngine(androidContext, context);
    coordinator = new PreviewCoordinator(context, panel, engine);
    panel.setCoordinator(coordinator);

    String owner = context.getDescriptor().getId();
    Disposable panelReg =
        context
            .getExtensions()
            .register(PluginUiExtensionPoints.EDITOR_PANEL, panel, owner, 0);
    context.registerDisposable(panelReg);

    context.registerDisposable(
        context
            .getExtensions()
            .register(
                PluginUiExtensionPoints.EDITOR_ACTION_HANDLER,
                new RunHandler(coordinator, "ghostide.runFile"),
                owner,
                0));

    context.registerDisposable(
        context
            .getExtensions()
            .register(
                PluginUiExtensionPoints.EDITOR_ACTION_HANDLER,
                new RunHandler(coordinator, "ghostide.runCurrentFile"),
                owner,
                0));

    try {
      PluginIcons.setPluginShowState(
          context,
          PluginIconState.Editor,
          "preview",
          "Compose Preview",
          view -> {
            if (coordinator != null) coordinator.openCurrent();
          },
          new PreviewGlyphDrawable());
    } catch (Throwable ignored) {
    }
  }

  @Override
  public void deactivate() {
    panel = null;
    coordinator = null;
  }
}
