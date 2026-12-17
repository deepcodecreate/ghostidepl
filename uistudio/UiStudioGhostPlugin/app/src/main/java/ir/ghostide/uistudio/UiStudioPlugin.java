package ir.ghostide.uistudio;

import android.content.Context;

import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginUiExtensionPoints;
import ir.hanzodev1375.ghostide.plugin.api.Disposable;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.ghostide.uistudio.ui.UiStudioPanel;

public final class UiStudioPlugin implements GhostPlugin {

  private UiStudioPanel panel;

  @Override
  public void activate(PluginContext context) {
    String owner = context.getDescriptor().getId();
    Context androidContext = context.getServices().require(IdeHostServices.PLUGIN_ANDROID_CONTEXT);
    panel = new UiStudioPanel(androidContext, context);

    Disposable registration =
        context.getExtensions().register(
            PluginUiExtensionPoints.EDITOR_PANEL, panel, owner, 0);
    context.registerDisposable(registration);

    context.getLogger().info("UI Studio activated");
  }

  @Override
  public void deactivate() {
    panel = null;
  }
}
