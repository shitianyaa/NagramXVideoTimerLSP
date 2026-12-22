package com.shitianyaa.nagramx.videotimer;

import java.util.ArrayList;
import java.util.List;

/** Count each capability once, including bindings resolved through a fallback. */
final class StartupChecks {
    int total;
    final List<String> failures = new ArrayList<>();

    void record(String name, boolean available) {
        total++;
        if (!available) failures.add(name);
    }

    String describeGaps() {
        return failures.isEmpty() ? "无" : String.join(", ", failures);
    }

    String summary() {
        return "共 " + total + " 项，成功 " + (total - failures.size()) + " 项，失败 " + failures.size() + " 项";
    }

    static StartupChecks timers(NagramXHooks.InstallResult status) {
        StartupChecks checks = new StartupChecks();
        checks.record("音频定时", status == NagramXHooks.InstallResult.ENABLED || status == NagramXHooks.InstallResult.AUDIO_ONLY);
        checks.record("视频定时", status == NagramXHooks.InstallResult.ENABLED || status == NagramXHooks.InstallResult.VIDEO_ONLY);
        return checks;
    }
}
