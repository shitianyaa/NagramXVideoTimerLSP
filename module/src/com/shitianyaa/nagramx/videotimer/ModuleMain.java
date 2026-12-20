package com.shitianyaa.nagramx.videotimer;

import android.content.pm.ApplicationInfo;
import android.os.Handler;
import android.os.Looper;

import com.shitianyaa.nagramx.videotimer.core.Xp;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;

/**
 * libxposed 模块主入口。
 */
public class ModuleMain extends XposedModule {

    private boolean mainProcess;
    private boolean initializationAttempted;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        Xp.bind(this);
        mainProcess = HostProfile.isSupportedPackage(param.getProcessName());
        Xp.log("模块已加载：process=" + param.getProcessName() +
                ", framework=" + getFrameworkName() + "/" + getFrameworkVersionCode() +
                ", api=" + getApiVersion());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        Xp.bind(this);
        if (!mainProcess || initializationAttempted || !param.isFirstPackage() ||
                !HostProfile.isSupportedPackage(param.getPackageName())) {
            return;
        }
        initializationAttempted = true;
        String name = param.getPackageName();
        ClassLoader loader = param.getClassLoader();
        ApplicationInfo app = param.getApplicationInfo();
        StartupNotice notice = new StartupNotice(name, app, getModuleApplicationInfo());
        if (!HostProfile.usesDexKit(name)) {
            installHooks(name, loader, null, notice);
        } else if (notice.refresh) {
            // Only DexKit runs off-thread. Host hooks and UI stay on the main looper.
            Handler main = new Handler(Looper.getMainLooper());
            new Thread(() -> {
                NagramDexProfile dex = NagramDexProfile.resolve(app, loader, Xp::log,
                        step -> main.post(() -> notice.progress(step)));
                main.post(() -> {
                    notice.progress(8);
                    installHooks(name, loader, dex, notice);
                });
            }, "NagramTimer-DexKit").start();
        } else {
            NagramDexProfile dex = NagramDexProfile.resolve(app, loader, Xp::log, notice::progress);
            installHooks(name, loader, dex, notice);
        }
    }

    private void installHooks(String name, ClassLoader loader, NagramDexProfile dex, StartupNotice notice) {
        StartupChecks checks = new StartupChecks();
        NagramXHooks.InstallResult status = NagramXHooks.InstallResult.FAILED;
        try {
            HostProfile profile = HostProfile.discover(name, loader, dex, Xp::log);
            if (profile != null) {
                checks = profile.bindingChecks();
                Xp.log("宿主：" + HostProfile.hostDisplayName(name) + " (" + name + ")");
                status = new NagramXHooks(this, profile).install();
            }
        } catch (RuntimeException | LinkageError e) {
            Xp.log("安装定时 Hook 失败", e);
        }
        if (checks.total == 0) checks.record("宿主核心接口解析", false);
        notice.finish(status, checks);
    }
}
