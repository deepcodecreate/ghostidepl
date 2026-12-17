package ir.hanzodev1375.react;

import android.content.Context;

import ir.hanzodev1375.ghostide.plugin.api.PluginCommand;

/** Command-palette entry that starts the React runner. */
public final class ReactRunCommand implements PluginCommand {

  private final ReactRunner runner;
  private final Context context;

  public ReactRunCommand(ReactRunner runner, Context context) {
    this.runner = runner;
    this.context = context;
  }

  @Override
  public String getId() {
    return "ir.hanzodev1375.react.run";
  }

  @Override
  public String getTitle() {
    return context.getString(R.string.react_run_command_title);
  }

  @Override
  public String getDescription() {
    return context.getString(R.string.react_run_command_description);
  }

  @Override
  public void execute() {
    runner.run();
  }
}
