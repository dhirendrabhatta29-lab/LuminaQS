package dev.colorcc;

import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import dev.colorcc.compat.XposedHelpers;

/**
 * On long-press of a QS tile that has no ColorGlass popup sheet and whose
 * stock longClickIntent opens App Info (or is null for a custom app tile),
 * launches the respective app directly instead of App Info.
 */
public final class TileLongPressHelper {
    private TileLongPressHelper() {
    }

    public static boolean handleLongPress(Panel panel, Object tile, View view) {
        if (panel == null || tile == null) {
            return false;
        }
        try {
            String spec = String.valueOf(XposedHelpers.callMethod(tile, "getTileSpec", new Object[0]));
            if (Logic.menu(spec) != 0) {
                return false;
            }
            Object rawIntent = XposedHelpers.callMethod(tile, "getLongClickIntent", new Object[0]);
            Intent intent = rawIntent instanceof Intent ? (Intent) rawIntent : null;
            boolean isAppInfo = intent == null
                    || Settings.ACTION_APPLICATION_DETAILS_SETTINGS.equals(intent.getAction());
            if (!isAppInfo) {
                return false;
            }

            String pkg = null;
            if (intent != null && intent.getData() != null) {
                pkg = intent.getData().getSchemeSpecificPart();
            }
            if ((pkg == null || pkg.isEmpty()) && spec.startsWith("custom(") && spec.endsWith(")")) {
                String inner = spec.substring(7, spec.length() - 1);
                int slash = inner.indexOf('/');
                pkg = slash > 0 ? inner.substring(0, slash) : inner;
            }
            if (pkg == null || pkg.isEmpty()) {
                return false;
            }

            Intent launch = panel.getContext().getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null) {
                return false;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            panel.startSettings(launch);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
