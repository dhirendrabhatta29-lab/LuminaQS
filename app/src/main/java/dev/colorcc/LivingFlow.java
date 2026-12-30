package dev.colorcc;

final class LivingFlow {
    static final long BLOOM_MS = 150;
    static final long FADE_MS = 400;
    static final String KEY = "livingFlow";
    static final int LOOK_PLAIN = 3;
    static final int PLAIN_AUTO = 0;
    static final int PLAIN_BLACK = 2;
    static final int PLAIN_WHITE = 1;
    static final int TONE_DARK = 16777215;
    static final int TONE_LIGHT = 15002879;
    static final int TONE_PLAIN_LIGHT = 8162730;
    static volatile boolean enabled = true;

    static float beamDirection(float f, float f2, float f3) {
        return (f >= f3 * 0.5f || f2 <= f) ? 1.0f : -1.0f;
    }

    static boolean darkSurface(int i, int i2, boolean z) {
        if (i == 3 && i2 == 2) {
            return true;
        }
        return z;
    }

    static boolean inside(float f, float f2, int i, int i2) {
        return f >= 0.0f && f2 >= 0.0f && f <= ((float) i) && f2 <= ((float) i2);
    }

    static float radiusScale(float f, float f2, boolean z) {
        float f3 = z ? 0.16666667f : 0.25f;
        return f3 + ((1.0f - f3) * f) + ((1.0f - f2) * 2.0f);
    }

    static boolean shown(boolean z, boolean z2) {
        return z && z2;
    }

    private LivingFlow() {
    }

    static boolean lightUnder(int i, int i2, boolean z, boolean z2) {
        return z2 || !darkSurface(i, i2, z);
    }

    static int tone(int i, int i2, boolean z) {
        return tone(i, i2, z, false);
    }

    static int tone(int i, int i2, boolean z, boolean z2) {
        if (lightUnder(i, i2, z, z2)) {
            return (z2 || i == 3) ? TONE_PLAIN_LIGHT : TONE_LIGHT;
        }
        return 16777215;
    }

    static float gain(int i, int i2, boolean z) {
        return gain(i, i2, z, false);
    }

    static float gain(int i, int i2, boolean z, boolean z2) {
        if (z2) {
            return 0.9f;
        }
        boolean zDarkSurface = darkSurface(i, i2, z);
        if (i == 3) {
            return zDarkSurface ? 1.0f : 0.8f;
        }
        return zDarkSurface ? 1.0f : 1.35f;
    }

    static int paintAlpha(float f, float f2) {
        float f3 = f * f2;
        if (f3 <= 0.0f) {
            return 0;
        }
        return Math.round(Math.min(1.0f, f3) * 255.0f);
    }

    static float grow(long j) {
        if (j <= 0) {
            return 0.0f;
        }
        return criticalResponse(Math.min(1.0f, j / 150.0f));
    }

    static float fade(long j, long j2, long j3) {
        if (j2 < 0) {
            return 1.0f;
        }
        long jMax = Math.max(j2, j + BLOOM_MS);
        if (j3 <= jMax) {
            return 1.0f;
        }
        return 1.0f - criticalResponse(Math.min(1.0f, (j3 - jMax) / 400.0f));
    }

    private static float criticalResponse(float f) {
        if (f >= 1.0f) {
            return 1.0f;
        }
        double d = ((double) f) * 6.283185307179586d;
        return (float) ((1.0d - ((d + 1.0d) * Math.exp(-d))) / (1.0d - (7.283185307179586d * Math.exp(-6.283185307179586d))));
    }

    static float falloff(float f, boolean z) {
        float f2 = z ? 0.33333334f : 0.2f;
        float fMin = 1.0f - Math.min(1.0f, Math.max(0.0f, f));
        return (((fMin * fMin) * (3.0f - (fMin * 2.0f))) * (((f2 / ((float) Math.sqrt((f2 * f2) + (f * f)))) * 0.5f) + 0.1f)) / 0.6f;
    }

    static float glitterAlpha(float f) {
        return (float) (-Math.expm1(((-Math.log(85.0d)) * ((double) Math.max(0.0f, f))) / 360.0d));
    }

    static boolean animating(long j, long j2, long j3) {
        if (j3 - j >= BLOOM_MS) {
            return j2 >= 0 && fade(j, j2, j3) > 0.0f;
        }
        return true;
    }

    static void stops(int i, int[] iArr) {
        int i2 = i & 16777215;
        iArr[0] = (-16777216) | i2;
        iArr[1] = 1711276032 | i2;
        iArr[2] = i2;
    }
}
