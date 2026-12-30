package ir.ghostide.composepreview;

import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import androidx.lifecycle.ViewModelStore;
import androidx.lifecycle.ViewModelStoreOwner;
import androidx.savedstate.SavedStateRegistry;
import androidx.savedstate.SavedStateRegistryController;
import androidx.savedstate.SavedStateRegistryOwner;

final class PreviewOwner implements LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
  private final LifecycleRegistry registry = new LifecycleRegistry(this);
  private final ViewModelStore store = new ViewModelStore();
  private final SavedStateRegistryController savedStateController;

  PreviewOwner() {
    savedStateController = SavedStateRegistryController.create(this);
    savedStateController.performAttach();
    savedStateController.performRestore(null);
    registry.setCurrentState(Lifecycle.State.RESUMED);
  }

  @Override
  public Lifecycle getLifecycle() {
    return registry;
  }

  @Override
  public ViewModelStore getViewModelStore() {
    return store;
  }

  @Override
  public SavedStateRegistry getSavedStateRegistry() {
    return savedStateController.getSavedStateRegistry();
  }

  void dispose() {
    registry.setCurrentState(Lifecycle.State.DESTROYED);
    store.clear();
  }
}
