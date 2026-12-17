package ir.ghostide.exoplayer;

import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginUiExtensionPoints;
import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.CoreExtensionPoints;
import ir.hanzodev1375.ghostide.plugin.api.CoreServices;
import ir.hanzodev1375.ghostide.plugin.api.ExtensionPoint;
import ir.hanzodev1375.ghostide.plugin.api.GhostPlugin;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.hanzodev1375.ghostide.plugin.api.PluginStorage;

/**
 * Video player for the file manager: tapping a local video file opens a full-screen ExoPlayer.
 *
 * <p>FILE_PANEL is intentionally NOT registered: the host's PluginPanelHost.PanelHostFragment is
 * not a public static class, so PanelHostService.showPanel() crashes AndroidX when the popup
 * dispatches to it. We host the panel ourselves inside VideoFileHandler instead.
 */
public final class ExoPlayerPlugin implements GhostPlugin {

  @Override
  public void activate(PluginContext context) {
    String owner = context.getDescriptor().getId();
    PluginStorage storage = context.getServices().require(CoreServices.PLUGIN_STORAGE);
    UiFeedbackHost ui = context.getServices().require(IdeHostServices.UI_FEEDBACK);
    Prefs prefs = new Prefs(storage);
    Resume resume = new Resume(storage);

    PlayerPanel panel = new PlayerPanel(context, prefs, resume);

    // take over taps on video files in the file manager
    register(
        context,
        owner,
        PluginUiExtensionPoints.FILE_CLICK_HANDLER,
        new VideoFileHandler(panel, context, ui));

    // rows in the host settings screen
    register(
        context,
        owner,
        CoreExtensionPoints.PLUGIN_SETTINGS,
        new SettingsContributor(prefs, resume, ui));

    context.getLogger().info("Video Player (ExoPlayer) activated");
  }

  private static <T> void register(
      PluginContext context, String owner, ExtensionPoint<T> point, T extension) {
    context.registerDisposable(context.getExtensions().register(point, extension, owner, 0));
  }
}
