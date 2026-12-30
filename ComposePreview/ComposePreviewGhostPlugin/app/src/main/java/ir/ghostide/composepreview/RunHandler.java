package ir.ghostide.composepreview;

import ir.hanzodev1375.ghostide.ide.ui.api.EditorActionHandler;
import java.util.List;

final class RunHandler implements EditorActionHandler {
  private final PreviewCoordinator coordinator;
  private final String commandId;

  RunHandler(PreviewCoordinator coordinator, String commandId) {
    this.coordinator = coordinator;
    this.commandId = commandId;
  }

  @Override
  public String getCommandId() {
    return commandId;
  }

  @Override
  public boolean execute(Object editor, String command, List<Object> args) {
    if (args == null || args.isEmpty() || args.get(0) == null) return false;
    String path = String.valueOf(args.get(0));
    if (!path.toLowerCase().endsWith(".kt")) return false;
    return coordinator.openIfPreview(path);
  }
}
