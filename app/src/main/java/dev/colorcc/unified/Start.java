package dev.colorcc.unified;

import android.app.Application;
import dev.colorcc.Hook;
import dev.colorcc.compat.XposedBridge;
import dev.colorcc.compat.callbacks.XC_LoadPackage;
import io.github.libxposed.api.XposedInterface;

public final class Start {
    private static final String SUI = "com.android.systemui";
    private static boolean started;

    private Start() {
    }

    public static synchronized void systemUi(XposedInterface xposedInterface, ClassLoader classLoader) {
        if (started) {
            return;
        }
        started = true;
        try {
            String processName = Application.getProcessName();
            if (processName == null || SUI.equals(processName)) {
                XposedInterface wrapped = Report.wrap(xposedInterface);
                Report.begin(wrapped, processName == null ? SUI : processName);
                XposedBridge.init(wrapped);
                Control.preSyncFromModule(wrapped);
                XC_LoadPackage.LoadPackageParam lpparam = new XC_LoadPackage.LoadPackageParam();
                lpparam.packageName = SUI;
                lpparam.processName = processName == null ? SUI : processName;
                lpparam.classLoader = classLoader;
                new Hook().handleLoadPackage(lpparam);
                wrapped.log(4, "LuminaQS", "control centre started in " + lpparam.processName);
                if (SUI.equals(lpparam.processName)) {
                    Control.install(wrapped);
                    NotificationBlurFix.install(wrapped, classLoader);
                    ShadeBlurFix.install(wrapped, classLoader);
                    NotificationFooterHold.install(wrapped, classLoader);
                    dev.colorcc.glyphbar.GlyphbarHook.install(classLoader);
                }
            }
        } catch (Throwable th) {
            xposedInterface.log(6, "LuminaQS", "control centre not started", th);
        }
    }
}
