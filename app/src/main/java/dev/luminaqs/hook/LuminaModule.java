package dev.luminaqs.hook;

import dev.colorcc.unified.Start;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import java.util.concurrent.atomic.AtomicBoolean;

public class LuminaModule extends XposedModule {
    private static final AtomicBoolean uiInstalled = new AtomicBoolean();

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        // LuminaQS hooks SystemUI only.
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if ("com.android.systemui".equals(param.getPackageName())
                && uiInstalled.compareAndSet(false, true)) {
            Start.systemUi(this, param.getClassLoader());
        }
    }
}
