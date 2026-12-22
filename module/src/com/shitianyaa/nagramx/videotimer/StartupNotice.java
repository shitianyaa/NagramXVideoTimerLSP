package com.shitianyaa.nagramx.videotimer;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.Toast;

import com.shitianyaa.nagramx.videotimer.NagramXHooks.InstallResult;
import com.shitianyaa.nagramx.videotimer.core.Xp;

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.libxposed.api.XposedInterface.HookHandle;

/** One notice per main-process launch, attached to the host window. */
final class StartupNotice {
    private static final String[] STAGES = {
            "准备检测", "检查核心组件", "检查播放器", "检查界面组件", "检查视频定时",
            "检查音频定时", "检查播放菜单", "检查消息接口", "启用定时功能"
    };

    private boolean requested;
    private WeakReference<Activity> current = new WeakReference<>(null);
    private final String packageName;
    private final File marker;
    private final String stamp;
    private HookHandle resume;
    private WeakReference<LinearLayout> panel = new WeakReference<>(null);
    private int step;
    private InstallResult result;
    private StartupChecks bindings;
    private boolean toasted;

    StartupNotice(String packageName, ApplicationInfo host, ApplicationInfo module) {
        this.packageName = packageName;
        marker = new File(host.dataDir, "cache/nagramx-video-timer/startup");
        stamp = stamp(host.sourceDir, module.sourceDir, NagramDexProfile.RULE_VERSION);
        requested = !matches(marker, stamp);
        // A cache miss or a failed installation may be reported after the first resume.
        attach();
    }

    // Android assigns fresh APK paths on package replacement, including same-version builds.
    static String stamp(String hostPath, String modulePath, String rules) {
        return hostPath + '\0' + modulePath + '\0' + rules;
    }

    static boolean matches(File file, String stamp) {
        try {
            return file.isFile() && stamp.equals(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            return false;
        }
    }

    void progress(int stage) {
        step = stage;
        requested = true;
        LinearLayout view = panel.get();
        if (view != null && view.getParent() != null) render(view);
        else showCurrent();
    }

    void installing() {
        if (requested) progress(STAGES.length - 1);
    }

    void finish(InstallResult status, StartupChecks checks) {
        bindings = checks;
        result = status;
        if (!requested && status == InstallResult.ENABLED) {
            detach();
            return;
        }
        requested = true;
        LinearLayout view = panel.get();
        if (view != null && view.getParent() != null) {
            complete((Activity) view.getContext(), view);
        } else {
            showCurrent();
        }
    }

    private void attach() {
        try {
            resume = Xp.hook(Activity.class.getDeclaredMethod("onResume"), chain -> {
                Object value = chain.proceed();
                Activity activity = (Activity) chain.getThisObject();
                if (resume != null && packageName.equals(activity.getPackageName())) {
                    current = new WeakReference<>(activity);
                    activity.getWindow().getDecorView().post(this::showCurrent);
                }
                return value;
            });
        } catch (NoSuchMethodException e) {
            Xp.log("无法注册启动提示", e);
        }
    }

    private void showCurrent() {
        Activity activity = current.get();
        if (!requested || resume == null || activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        LinearLayout view = panel.get();
        if (view != null && view.getContext() == activity && view.getParent() != null) return;
        if (view != null) remove(view);
        float density = activity.getResources().getDisplayMetrics().density;
        java.util.function.IntUnaryOperator dp = value -> Math.round(value * density);
        boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setPadding(dp.applyAsInt(16), dp.applyAsInt(12), dp.applyAsInt(16), dp.applyAsInt(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp.applyAsInt(16));
        bg.setColor(dark ? 0xff202c38 : 0xffffffff);
        card.setBackground(bg);
        card.setElevation(dp.applyAsInt(6));
        TextView label = new TextView(activity);
        label.setTextSize(14);
        label.setTextColor(dark ? 0xfff1f5fa : 0xff162435);
        card.addView(label);
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(STAGES.length);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff3390ec));
        card.addView(bar, ViewGroup.LayoutParams.MATCH_PARENT, dp.applyAsInt(14));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                Math.min(dp.applyAsInt(304), activity.getResources().getDisplayMetrics().widthPixels - dp.applyAsInt(32)),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int spacing = dp.applyAsInt(16);
        params.bottomMargin = spacing;
        card.setOnApplyWindowInsetsListener((panelView, insets) -> {
            int bottom = Build.VERSION.SDK_INT >= 30
                    ? insets.getInsets(WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout()
                            | WindowInsets.Type.ime()).bottom
                    : insets.getSystemWindowInsetBottom();
            if (!(panelView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return insets;
            ViewGroup.MarginLayoutParams layout = (ViewGroup.MarginLayoutParams) panelView.getLayoutParams();
            if (layout.bottomMargin != spacing + bottom) {
                layout.bottomMargin = spacing + bottom;
                panelView.requestLayout();
            }
            return insets;
        });
        activity.addContentView(card, params);
        card.requestApplyInsets();
        panel = new WeakReference<>(card);
        if (result == null) render(card);
        else complete(activity, card);
    }

    private void render(LinearLayout card) {
        TextView label = (TextView) card.getChildAt(0);
        ProgressBar bar = (ProgressBar) card.getChildAt(1);
        label.setText(result == null
                ? "Nagram 定时播放 · " + STAGES[step] + "  " + (step + 1) + "/" + STAGES.length
                : "Nagram 定时播放 · 检测完成");
        bar.setProgress(result == null ? step : STAGES.length);
    }

    private void complete(Activity activity, LinearLayout card) {
        if (result != InstallResult.ENABLED && !toasted) {
            toasted = true;
            Toast.makeText(activity, result.message, Toast.LENGTH_LONG).show();
            Xp.log("启动 Toast：" + result.message);
        }
        render(card);
        int foreground = ((TextView) card.getChildAt(0)).getCurrentTextColor();
        StartupChecks timers = StartupChecks.timers(result);
        addRow(card, foreground, "检测项目", null);
        addRow(card, foreground, "宿主接口", bindings);
        addRow(card, foreground, "定时功能", timers);
        float density = activity.getResources().getDisplayMetrics().density;
        int gap = Math.round(8 * density);
        if (!bindings.failures.isEmpty()) {
            TextView details = new TextView(activity);
            details.setPadding(0, gap, 0, 0);
            details.setTextSize(13);
            details.setTextColor(foreground);
            details.setText("未绑定接口\n" + String.join("\n", bindings.failures));
            ScrollView scroll = new ScrollView(activity) {
                @Override protected void onMeasure(int widthSpec, int heightSpec) {
                    int limit = Math.round(getResources().getDisplayMetrics().heightPixels * 0.24f);
                    if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
                        limit = Math.min(limit, MeasureSpec.getSize(heightSpec));
                    }
                    super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
                }
            };
            scroll.addView(details);
            card.addView(scroll, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBaselineAligned(false);
        TextView status = new TextView(activity);
        status.setTextSize(13);
        status.setTextColor(foreground);
        status.setText(result.message);
        status.setPaddingRelative(0, 0, gap, 0);
        footer.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button dismiss = new Button(activity, null, android.R.attr.borderlessButtonStyle);
        dismiss.setText("知道了");
        boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dismiss.setTextColor(dark ? 0xff78c2ff : 0xff126abd);
        dismiss.setMinWidth(Math.round(64 * density));
        dismiss.setMinHeight(Math.round(48 * density));
        dismiss.setPaddingRelative(gap, 0, gap, 0);
        dismiss.setOnClickListener(v -> acknowledge(card));
        footer.addView(dismiss, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.addView(footer, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        Xp.log("启动进度：宿主接口 " + bindings.summary() + "，定时功能 " + timers.summary());
    }

    private static void addRow(LinearLayout card, int foreground, String name, StartupChecks checks) {
        LinearLayout row = new LinearLayout(card.getContext());
        String[] values = checks == null ? new String[]{name, "总数", "成功", "失败"}
                : new String[]{name, String.valueOf(checks.total), String.valueOf(checks.total - checks.failures.size()),
                        String.valueOf(checks.failures.size())};
        boolean dark = (card.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        for (int i = 0; i < values.length; i++) {
            TextView cell = new TextView(card.getContext());
            cell.setText(values[i]);
            cell.setTextSize(checks == null ? 13 : 15);
            cell.setGravity(i == 0 ? Gravity.START : Gravity.CENTER);
            cell.setTextColor(foreground);
            if (checks != null && i == 2) cell.setTextColor(dark ? 0xff66dbad : 0xff087655);
            if (checks != null && i == 3 && !checks.failures.isEmpty()) {
                cell.setTextColor(dark ? 0xffff9289 : 0xffba3228);
            }
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    i == 0 ? 1.6f : 1f));
        }
        card.addView(row, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void detach() {
        if (resume != null) resume.unhook();
        resume = null;
        current.clear();
    }

    private void acknowledge(LinearLayout card) {
        if (resume == null || panel.get() != card) return;
        detach();
        remove(card);
        try {
            Files.createDirectories(marker.getParentFile().toPath());
            Files.write(marker.toPath(), stamp.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Xp.log("保存启动提示状态失败", e);
        }
    }

    private static void remove(LinearLayout card) {
        if (card.getParent() instanceof ViewGroup) ((ViewGroup) card.getParent()).removeView(card);
    }
}
