package ir.ghostide.exoplayer;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import ir.hanzodev1375.ghostide.ide.ui.api.EditorHost;
import ir.hanzodev1375.ghostide.ide.ui.api.FileClickContext;
import ir.hanzodev1375.ghostide.ide.ui.api.FileClickHandler;
import ir.hanzodev1375.ghostide.ide.ui.api.FileManagerHost;
import ir.hanzodev1375.ghostide.ide.ui.api.IdeHostServices;
import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.PluginContext;

public class VideoFileHandler implements FileClickHandler {

  private static final String TAG = "gpl_exoplayer_player";

  private static volatile PlayerPanel sPanel;

  private final PlayerPanel panel;
  private final PluginContext pluginContext;
  private final UiFeedbackHost ui;

  VideoFileHandler(PlayerPanel panel, PluginContext pluginContext, UiFeedbackHost ui) {
    this.panel = panel;
    this.pluginContext = pluginContext;
    this.ui = ui;
    sPanel = panel;
  }

  @Override
  public boolean supports(String path, String name, boolean isDirectory) {
    return !isDirectory && Media.isVideoName(name);
  }

  @Override
  public void onFileClick(FileClickContext context) {
    Activity activity = findActivity(context);
    if (activity == null || activity.isFinishing()) {
      ui.toast(S.t("Can't open the player here", "پلیر اینجا باز نمی‌شود"));
      return;
    }
    if (!(activity instanceof FragmentActivity)) {
      ui.toast(S.t("Can't open the player here", "پلیر اینجا باز نمی‌شود"));
      return;
    }

    List<File> siblings = Media.siblings(context.file());
    int index = siblings.indexOf(context.file());
    panel.open(activity, siblings, index < 0 ? 0 : index);

    FragmentActivity fa = (FragmentActivity) activity;
    FragmentManager fm = fa.getSupportFragmentManager();
    if (fm.findFragmentByTag(TAG) != null) {
      return;
    }

    HostFragment fragment = new HostFragment();
    Bundle args = new Bundle();
    args.putStringArray("playlist", toPaths(siblings));
    args.putInt("index", index < 0 ? 0 : index);
    fragment.setArguments(args);

    fm.beginTransaction()
        .setReorderingAllowed(true)
        .add(android.R.id.content, fragment, TAG)
        .addToBackStack(TAG)
        .commitAllowingStateLoss();
  }

  private Activity findActivity(FileClickContext ctx) {
    if (ctx.anchor() != null) {
      Activity a = Media.activity(ctx.anchor().getContext());
      if (a != null) return a;
    }
    Activity a = Media.activity(ctx.context());
    if (a != null) return a;
    FileManagerHost fm = pluginContext.getServices().get(IdeHostServices.FILE_MANAGER_HOST);
    if (fm != null && fm.getContext() != null) {
      a = Media.activity(fm.getContext());
      if (a != null) return a;
    }
    EditorHost eh = pluginContext.getServices().get(IdeHostServices.EDITOR_HOST);
    if (eh != null && eh.getContext() != null) {
      a = Media.activity(eh.getContext());
      if (a != null) return a;
    }
    return null;
  }

  private static String[] toPaths(List<File> files) {
    String[] out = new String[files.size()];
    for (int i = 0; i < out.length; i++) out[i] = files.get(i).getAbsolutePath();
    return out;
  }

  public static final class HostFragment extends Fragment {

    private OnBackPressedCallback backCallback;

    public HostFragment() {}

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
      super.onViewCreated(view, savedInstanceState);

      backCallback =
          new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
              PlayerPanel p = sPanel;
              if (p != null) p.releaseNow();

              setEnabled(false);
              closeSelf();

              if (isAdded()) {
                Activity host = getActivity();
                if (host != null && !host.isFinishing()) {
                  host.finish();
                }
              }
            }
          };

      requireActivity()
          .getOnBackPressedDispatcher()
          .addCallback(getViewLifecycleOwner(), backCallback);
    }

    @Override
    public void onDestroyView() {
      super.onDestroyView();
      if (backCallback != null) {
        backCallback.remove();
        backCallback = null;
      }
    }

    private void closeSelf() {
      FragmentManager fm = getParentFragmentManager();
      String tag = getTag();
      if (tag != null
          && fm.popBackStackImmediate(tag, FragmentManager.POP_BACK_STACK_INCLUSIVE)) {
        return;
      }
      fm.beginTransaction().remove(this).commitAllowingStateLoss();
    }

    @Nullable
    @Override
    public View onCreateView(
        @NonNull LayoutInflater inflater,
        @Nullable ViewGroup container,
        @Nullable Bundle savedInstanceState) {

      PlayerPanel panel = sPanel;
      if (panel == null) {
        return new View(requireContext());
      }

      Bundle args = getArguments();
      if (args != null) {
        String[] paths = args.getStringArray("playlist");
        int index = args.getInt("index", 0);
        if (paths != null && paths.length > 0) {
          List<File> list = new ArrayList<>(paths.length);
          for (String p : paths) list.add(new File(p));
          panel.open(requireActivity(), list, index);
        }
      }
      return panel.createView();
    }
  }
}