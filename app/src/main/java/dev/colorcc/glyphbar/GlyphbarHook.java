package dev.colorcc.glyphbar;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.Log;
import dev.colorcc.compat.XC_MethodHook;
import dev.colorcc.compat.XposedHelpers;
import dev.colorcc.compat.callbacks.XC_LoadPackage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class GlyphbarHook {
    private static final String TAG = "LuminaQS-Glyphbar";
    private static final String MODULE_PKG = "dev.luminaqs";
    private static final String SUI_PKG = "com.android.systemui";
    private static final ConcurrentHashMap<Integer, String> ID_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_HOOK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static volatile Resources moduleRes;
    private static volatile boolean installed;

    private GlyphbarHook() {
    }

    public static synchronized void install(ClassLoader classLoader) {
        if (installed) {
            return;
        }
        installed = true;
        try {
            hookResources();
            XC_LoadPackage.LoadPackageParam lpparam = new XC_LoadPackage.LoadPackageParam();
            lpparam.packageName = SUI_PKG;
            lpparam.processName = SUI_PKG;
            lpparam.classLoader = classLoader;
            if (Prefs.isBatteryEnabled()) {
                BatteryHook.INSTANCE.install(lpparam);
            }
            if (Prefs.isChargingChipEnabled()) {
                ChargingChipHook.INSTANCE.install(lpparam);
            }
            if (Prefs.isChargingRippleEnabled()) {
                ChargingRippleHook.INSTANCE.install(lpparam);
            }
            Log.i(TAG, "Glyphbar hooks installed");
        } catch (Throwable t) {
            Log.e(TAG, "Glyphbar install failed", t);
        }
    }

    private static Resources getModuleResources() {
        Resources res = moduleRes;
        if (res != null) {
            return res;
        }
        try {
            Context ctx = Prefs.appContext();
            if (ctx != null) {
                Context modCtx = ctx.createPackageContext(MODULE_PKG, Context.CONTEXT_IGNORE_SECURITY);
                res = modCtx.getResources();
                moduleRes = res;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not load LuminaQS resources: " + t.getMessage());
        }
        return res;
    }

    private static void hookResources() {
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getDrawable",
                int.class,
                Resources.Theme.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        handleGetDrawable(param, (Resources) param.thisObject, (Integer) param.args[0], 0, (Resources.Theme) param.args[1]);
                    }
                });

        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getDrawableForDensity",
                int.class,
                int.class,
                Resources.Theme.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        handleGetDrawable(param, (Resources) param.thisObject, (Integer) param.args[0], (Integer) param.args[1], (Resources.Theme) param.args[2]);
                    }
                });
    }

    private static void handleGetDrawable(XC_MethodHook.MethodHookParam param, Resources res, int id, int density, Resources.Theme theme) {
        if (id == 0 || Boolean.TRUE.equals(IN_HOOK.get()) || !Prefs.isEnabled()) {
            return;
        }
        Resources ours = getModuleResources();
        if (ours == null || res == ours) {
            return;
        }
        String entryName = ID_CACHE.get(id);
        if (entryName == null) {
            try {
                if (!SUI_PKG.equals(res.getResourcePackageName(id))) {
                    ID_CACHE.putIfAbsent(id, "");
                    return;
                }
                String name = res.getResourceEntryName(id);
                entryName = IconMap.INSTANCE.getICONS().containsKey(name) ? name : "";
                ID_CACHE.putIfAbsent(id, entryName);
            } catch (Throwable ignored) {
                ID_CACHE.putIfAbsent(id, "");
                return;
            }
        }
        if (entryName.isEmpty()) {
            return;
        }
        Integer baseIdObj = IconMap.INSTANCE.getICONS().get(entryName);
        if (baseIdObj == null) {
            return;
        }
        IN_HOOK.set(Boolean.TRUE);
        try {
            int baseId = baseIdObj;
            int styledId = IconStyle.resolve(ours, baseId);
            int percent = IconStyle.size(ours, baseId);
            Drawable d = density > 0
                    ? ours.getDrawableForDensity(styledId, density, theme)
                    : ours.getDrawable(styledId, theme);
            if (d != null) {
                if (percent != 100) {
                    d = new ScaledIcon(d.mutate(), percent / 100f);
                }
                param.setResult(d);
            }
        } catch (Throwable ignored) {
        } finally {
            IN_HOOK.set(Boolean.FALSE);
        }
    }
}
