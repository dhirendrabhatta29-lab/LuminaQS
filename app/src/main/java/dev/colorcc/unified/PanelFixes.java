package dev.colorcc.unified;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;

public final class PanelFixes {
    private static volatile boolean hidden;
    private static Field panelField;
    private static Field pinsField;

    private PanelFixes() {
    }

    public static Object panel() {
        try {
            if (panelField == null) {
                Field declaredField = Class.forName("dev.colorcc.Hook").getDeclaredField("panel");
                panelField = declaredField;
                declaredField.setAccessible(true);
            }
            return panelField.get(null);
        } catch (Throwable unused) {
            return null;
        }
    }

    public static int[][] lift(int[][] iArr, int[] iArr2) {
        boolean[] zArrPinnedRows = pinnedRows();
        int[][] iArr3 = new int[iArr.length][];
        int iMax = 0;
        for (int i = 0; i < iArr.length; i++) {
            iArr3[i] = (int[]) iArr[i].clone();
            iMax = Math.max(iMax, iArr[i][1] + iArr2[i]);
        }
        int i2 = iMax - 1;
        while (i2 >= 0) {
            boolean z = i2 >= zArrPinnedRows.length || !zArrPinnedRows[i2];
            for (int i3 = 0; i3 < iArr.length && z; i3++) {
                int i4 = iArr[i3][1];
                if (i2 >= i4 && i2 < i4 + iArr2[i3]) {
                    z = false;
                }
            }
            if (z) {
                for (int i5 = 0; i5 < iArr.length; i5++) {
                    if (iArr[i5][1] > i2) {
                        int[] iArr4 = iArr3[i5];
                        iArr4[1] = iArr4[1] - 1;
                    }
                }
            }
            i2--;
        }
        return iArr3;
    }

    private static boolean[] pinnedRows() {
        boolean[] zArr = new boolean[64];
        try {
            Object objPanel = panel();
            if (objPanel != null) {
                if (pinsField == null) {
                    Field declaredField = objPanel.getClass().getDeclaredField("pins");
                    pinsField = declaredField;
                    declaredField.setAccessible(true);
                }
                Object obj = pinsField.get(objPanel);
                if (obj instanceof Map) {
                    for (Object obj2 : ((Map) obj).values()) {
                        if (obj2 instanceof int[]) {
                            int[] iArr = (int[]) obj2;
                            if (iArr.length >= 2) {
                                int iMax = iArr.length >= 4 ? Math.max(1, iArr[3]) : 1;
                                for (int iMax2 = Math.max(0, iArr[1]); iMax2 < Math.min(64, iArr[1] + iMax); iMax2++) {
                                    zArr[iMax2] = true;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable unused) {
        }
        return zArr;
    }

    public static void hideShadeHeader(View view) {
        View viewFindViewById;
        try {
            Field declaredField = view.getClass().getDeclaredField("statusRow");
            declaredField.setAccessible(true);
            viewFindViewById = (View) declaredField.get(view);
        } catch (Throwable unused) {
            viewFindViewById = null;
        }
        if (viewFindViewById == null) {
            try {
                int identifier = view.getResources().getIdentifier("split_shade_status_bar", "id", "com.android.systemui");
                if (identifier != 0) {
                    viewFindViewById = view.getRootView().findViewById(identifier);
                }
            } catch (Throwable unused2) {
                return;
            }
        }
        if (viewFindViewById == null) {
            return;
        }
        viewFindViewById.setTranslationY(0.0f);
        viewFindViewById.setAlpha(0.0f);
    }

    public static boolean hiddenForScreenOff() {
        return hidden;
    }

    public static void opened(View view) {
        if (hidden) {
            hidden = false;
            if (view.getVisibility() != 0) {
                view.setVisibility(0);
            }
        }
    }

    static BroadcastReceiver screenOff() {
        return new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Object objPanel = PanelFixes.panel();
                if (objPanel instanceof View) {
                    View view = (View) objPanel;
                    if ("android.intent.action.SCREEN_ON".equals(intent.getAction())) {
                        PanelFixes.hidden = false;
                        return;
                    }
                    PanelFixes.hidden = true;
                    if (view.getVisibility() == 0) {
                        view.setVisibility(4);
                    }
                    PanelFixes.hideShadeHeader(view);
                    try {
                        Method declaredMethod = objPanel.getClass().getDeclaredMethod("resetStatusRow", null);
                        declaredMethod.setAccessible(true);
                        declaredMethod.invoke(objPanel, null);
                    } catch (Throwable unused) {
                    }
                }
            }
        };
    }

    static void refreshVolume() {
        // No-op: LuminaQS does not bundle legacy volume UI hooks.
    }
}
