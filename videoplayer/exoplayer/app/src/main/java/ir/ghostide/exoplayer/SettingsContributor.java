package ir.ghostide.exoplayer;

import java.util.Arrays;
import java.util.List;

import ir.hanzodev1375.ghostide.ide.ui.api.UiFeedbackHost;
import ir.hanzodev1375.ghostide.plugin.api.PluginSetting;
import ir.hanzodev1375.ghostide.plugin.api.PluginSettingsContributor;

/** Rows shown in the host IDE settings screen. */
final class SettingsContributor implements PluginSettingsContributor {

  private final Prefs prefs;
  private final Resume resume;
  private final UiFeedbackHost ui;

  SettingsContributor(Prefs prefs, Resume resume, UiFeedbackHost ui) {
    this.prefs = prefs;
    this.resume = resume;
    this.ui = ui;
  }

  @Override
  public String getId() {
    return "ir.ghostide.exoplayer.settings";
  }

  @Override
  public String getDisplayName() {
    return S.t("Video Player (ExoPlayer)", "ویدیو پلیر (ExoPlayer)");
  }

  @Override
  public List<PluginSetting> getSettings() {
    return Arrays.<PluginSetting>asList(
        PluginSetting.toggle(
            "resume",
            S.t("Resume playback", "ادامه از آخرین نقطه"),
            S.t(
                "Continue each video from where you stopped",
                "هر ویدیو از جایی که ماندید ادامه پیدا کند"),
            prefs.resume(),
            v -> prefs.setResume(v)),
        PluginSetting.toggle(
            "gestures",
            S.t("Touch gestures", "ژست‌های لمسی"),
            S.t(
                "Swipe: seek, brightness, volume. Double tap: ±10s. Long press: 2x",
                "کشیدن: جلو/عقب، روشنایی، صدا — دابل‌تپ: ±۱۰ ثانیه — نگه‌داشتن: ۲ برابر"),
            prefs.gestures(),
            v -> prefs.setGestures(v)),
        PluginSetting.toggle(
            "autoSubtitles",
            S.t("Auto-select subtitles", "انتخاب خودکار زیرنویس"),
            S.t(
                "Turn on a subtitle file found next to the video",
                "زیرنویس کنار ویدیو خودکار روشن شود"),
            prefs.autoSubtitles(),
            v -> prefs.setAutoSubtitles(v)),
        PluginSetting.toggle(
            "fixSubEnc",
            S.t("Fix subtitle encoding", "اصلاح کدگذاری زیرنویس"),
            S.t(
                "Convert old Persian/Arabic subtitles (windows-1256) to UTF-8",
                "تبدیل زیرنویس‌های قدیمی فارسی/عربی (windows-1256) به UTF-8"),
            prefs.fixSubtitleEncoding(),
            v -> prefs.setFixSubtitleEncoding(v)),
        PluginSetting.toggle(
            "fastSeek",
            S.t("Fast seek (keyframes)", "جامپ سریع (کی‌فریم)"),
            S.t("Faster seeking, less accurate", "جامپ سریع‌تر ولی کم‌دقت‌تر"),
            prefs.fastSeek(),
            v -> prefs.setFastSeek(v)),
        PluginSetting.action(
            "clearResume",
            S.t("Clear resume history", "پاک کردن تاریخچه ادامه پخش"),
            S.t("Forget the saved position of every video", "موقعیت ذخیره‌شده همه ویدیوها پاک شود"),
            () -> {
              resume.clearAll();
              ui.toast(S.t("Resume history cleared", "تاریخچه پاک شد"));
            }));
  }
}
