package com.shitianyaa.nagramx.videotimer;

import android.app.Activity;
import android.widget.Toast;

import com.shitianyaa.nagramx.videotimer.core.Xp;

import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;

import java.lang.reflect.Method;

/**
 * libxposed 模块主入口。
 */
public class ModuleMain extends XposedModule {

    private boolean mainProcess;
    private boolean initializationAttempted;
    private HookHandle toastHook;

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
        NagramXHooks.InstallResult result = installHooks(param);
        if (result == NagramXHooks.InstallResult.FAILED) {
            showStartupFailureToast(param.getPackageName());
        }
    }

    private NagramXHooks.InstallResult installHooks(PackageReadyParam param) {
        try {
            HostProfile profile = HostProfile.discover(param.getPackageName(), param.getClassLoader(),
                    param.getApplicationInfo(), Xp::log);
            if (profile == null) return NagramXHooks.InstallResult.FAILED;
            Xp.log("宿主：" + HostProfile.hostDisplayName(param.getPackageName()) +
                    " (" + param.getPackageName() + ")");
            return new NagramXHooks(this, profile).install();
        } catch (RuntimeException | LinkageError e) {
            Xp.log("安装定时 Hook 失败", e);
            return NagramXHooks.InstallResult.FAILED;
        }
    }

    private void showStartupFailureToast(String packageName) {
        // PackageReady 早于宿主界面，等首个 Activity 恢复再用它的 Context 提示。
        try {
            Method onResume = Activity.class.getDeclaredMethod("onResume");
            toastHook = Xp.hook(onResume, chain -> {
                Object result = chain.proceed();
                Activity activity = (Activity) chain.getThisObject();
                HookHandle registration = toastHook;
                if (registration == null || !packageName.equals(activity.getPackageName())) return result;
                toastHook = null;
                registration.unhook();
                String message = "定时模块启用失败，详情见 LSPosed 日志";
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                Xp.log("启动 Toast：" + message);
                return result;
            });
        } catch (NoSuchMethodException e) {
            Xp.log("无法注册启动 Toast", e);
        }
    }
}
