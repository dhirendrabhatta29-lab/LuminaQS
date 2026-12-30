package dev.colorcc.compat.callbacks;

import android.content.pm.ApplicationInfo;

public final class XC_LoadPackage {

    public static final class LoadPackageParam {
        public ApplicationInfo appInfo;
        public ClassLoader classLoader;
        public boolean isFirstApplication = true;
        public String packageName;
        public String processName;
    }

    private XC_LoadPackage() {
    }
}
