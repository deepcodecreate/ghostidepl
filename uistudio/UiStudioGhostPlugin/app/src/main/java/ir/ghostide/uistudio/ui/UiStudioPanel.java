package ir.ghostide.uistudio.ui;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.View;

import ir.hanzodev1375.ghostide.ide.ui.api.EditorPanel;
import ir.hanzodev1375.ghostide.ide.ui.api.PluginStateMod;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;
import ir.theme.ThemeBus;

public final class UiStudioPanel implements EditorPanel {

  private final Context pluginContext;
  private final PluginContext api;
  private DesignerView designer;
  private ThemeBus.ThemeChangeListener themeListener;

  public UiStudioPanel(Context host, PluginContext api) {
    // plain framework theme: nothing in this plugin needs a Material theme
    this.pluginContext =
        new ContextThemeWrapper(host, android.R.style.Theme_DeviceDefault_NoActionBar);
    this.api = api;
    setState(PluginStateMod.BOTTOMSHEETDIALOG);
  }

  @Override
  public String getId() {
    return "ir.ghostide.uistudio.panel";
  }

  @Override
  public String getTitle() {
    return "UI Studio";
  }

  @Override
  public View createView() {
    designer = new DesignerView(pluginContext, api);
    View root = designer.build();
    watchTheme(root);
    return root;
  }

  /**
   * Re-paints the panel whenever the IDE theme changes. The listener is registered only while the
   * panel is attached; on every attach it also repaints, since the theme may have changed while
   * the sheet was closed.
   */
  private void watchTheme(View root) {
    final DesignerView target = designer;
    themeListener = (oldTheme, newTheme, animated) -> root.post(target::onThemeChanged);
    root.addOnAttachStateChangeListener(
        new View.OnAttachStateChangeListener() {
          @Override
          public void onViewAttachedToWindow(View v) {
            ThemeBus.getInstance().register(themeListener);
            target.onThemeChanged();
          }

          @Override
          public void onViewDetachedFromWindow(View v) {
            ThemeBus.getInstance().unregister(themeListener);
          }
        });
  }
}
