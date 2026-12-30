package dev.colorcc;

public final class GlassTokens {
    public static final int DARK_BACKDROP_MAX = 130;
    private static final int DARK_BOTTOM = 1932537904;
    private static final int DARK_IDLE = 1375731712;
    private static final int DARK_TOP = 1931879974;
    public static final int FROSTED = 1;
    public static final int INK_LIGHT_BACKDROP_MAX = 160;
    private static final int INK_LIGHT_BOTTOM = 1798320176;
    private static final int INK_LIGHT_IDLE = 1797662246;
    private static final int INK_LIGHT_TOP = 1797662246;
    private static final int LIGHT_BOTTOM = -1377376538;
    private static final int LIGHT_IDLE = -1377376538;
    private static final int LIGHT_TOP = -1192827162;
    public static final int LIQUID = 0;
    public static final float MIN_CONTRAST = 4.5f;
    public static final int OPAQUE = 2;
    public static final int PLAIN = 3;
    public static final int SHADE_MEDIA_CONTRAST_WASH = -1006632960;
    public static final int WIDGET_BACKDROP_MIN = 90;
    private static final int WIDGET_LIGHT_IDLE = 1978066662;

    public static int body(boolean z, boolean z2) {
        if (z) {
            return z2 ? DARK_TOP : DARK_BOTTOM;
        }
        if (z2) {
            return LIGHT_TOP;
        }
        return -1377376538;
    }

    public static int icon(boolean z) {
        if (z) {
            return -1;
        }
        return Palette.ICON_DARK_OPAQUE;
    }

    public static int idle(boolean z) {
        if (z) {
            return DARK_IDLE;
        }
        return -1377376538;
    }

    public static int inkIdle(boolean z) {
        return DARK_IDLE;
    }

    public static boolean isInkIdle(int i) {
        return i == DARK_IDLE;
    }

    public static int rim(boolean z, boolean z2) {
        if (!z) {
            return z2 ? -855638017 : 939524096;
        }
        if (z2) {
            return 1946157055;
        }
        return Palette.GLASS_DARK;
    }

    public static int shadow(boolean z) {
        return z ? 1493172224 : 637534208;
    }

    public static int sheen(boolean z) {
        if (z) {
            return 0x24FFFFFF;
        }
        return 1509949439;
    }

    public static int textPrimary(boolean z) {
        return z ? -1 : -15000801;
    }

    public static int textSecondary(boolean z) {
        return z ? -1907992 : -13421765;
    }

    public static boolean usesBackdrop(int i) {
        return i == 0 || i == 1;
    }

    public static int widgetIdle(boolean z) {
        return z ? DARK_IDLE : WIDGET_LIGHT_IDLE;
    }

    private GlassTokens() {
    }

    public static int inkBody(boolean z, boolean z2) {
        if (z) {
            return body(true, z2);
        }
        if (z2) {
            return 1797662246;
        }
        return INK_LIGHT_BOTTOM;
    }

    public static int inkFlat(boolean z) {
        return inkBody(z, false);
    }

    public static int inkRim(boolean z) {
        return rim(true, z);
    }

    public static int flat(boolean z) {
        return body(z, false);
    }

    public static int ghost(boolean z) {
        int iIdle = idle(z);
        return (iIdle & 0x00FFFFFF) | (Math.round((iIdle >>> 24) * 0.85f) << 24);
    }

    public static int plain(int i, int i2, boolean z, boolean z2) {
        boolean z3 = i2 == 2 || (i2 == 0 && z);
        if (z2) {
            return (Math.min(255, (i >>> 24) + 51) << 24) | (z3 ? 0 : 6316128);
        }
        return (i & 0xFF000000) | (z3 ? 14211288 : 0x00FFFFFF);
    }

    public static int opaque(int i, boolean z) {
        return over(i, z ? -13619152 : -1644826);
    }

    public static int scaleAlpha(int i, float f) {
        return (i & 0x00FFFFFF) | (Math.max(0, Math.min(255, Math.round((i >>> 24) * f))) << 24);
    }

    public static int flatWash(int i, int i2, int i3, boolean z, boolean z2, float f) {
        if (i2 == 3) {
            return plain(i, i3, z, z2);
        }
        if (i2 == 2) {
            return opaque(i, z2);
        }
        return scaleAlpha((i & 0x00FFFFFF) | (Math.min(255, (i >>> 24) + (i2 == 1 ? 40 : 0)) << 24), f);
    }

    public static int over(int i, int i2) {
        float f = (i >>> 24) / 255.0f;
        float f2 = 1.0f - f;
        return Math.round(((i & 255) * f) + ((i2 & 255) * f2)) | (-16777216) | (Math.round((((i >> 16) & 255) * f) + (((i2 >> 16) & 255) * f2)) << 16) | (Math.round((((i >> 8) & 255) * f) + (((i2 >> 8) & 255) * f2)) << 8);
    }

    public static float luminance(int i) {
        return (lin((i >> 16) & 255) * 0.2126f) + (lin((i >> 8) & 255) * 0.7152f) + (lin(i & 255) * 0.0722f);
    }

    private static float lin(int i) {
        float f = i / 255.0f;
        return f <= 0.03928f ? f / 12.92f : (float) Math.pow((f + 0.055f) / 1.055f, 2.4d);
    }

    public static float contrast(int i, int i2) {
        float fLuminance = luminance(i);
        float fLuminance2 = luminance(i2);
        return (Math.max(fLuminance, fLuminance2) + 0.05f) / (Math.min(fLuminance, fLuminance2) + 0.05f);
    }

    public static int readable(boolean z, int i) {
        int iTextPrimary = textPrimary(z);
        if (contrast(iTextPrimary, i) >= 4.5f) {
            return iTextPrimary;
        }
        if (contrast(-1, i) >= contrast(0xFF000000, i)) {
            return -1;
        }
        return 0xFF000000;
    }
}
