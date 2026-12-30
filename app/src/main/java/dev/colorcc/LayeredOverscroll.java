package dev.colorcc;

final class LayeredOverscroll {
    static final float FIRST_ROW_PX = 400.0f;
    private static final int LAST_GAP = 12;
    private static final float[] ROW_MULTIPLIERS = rowMultipliers();

    private LayeredOverscroll() {
    }

    static float travel(float f, float f2) {
        float f3 = f2 * 1.5f;
        if (f3 <= 0.0f || f <= 0.0f) {
            return 0.0f;
        }
        float f4 = 0.25f * f3;
        if (f <= f4) {
            return f;
        }
        return f4 + (f3 * 0.45f * ((float) Math.sin(((Math.min(f, f3) - f4) / f3) * 1.5707964f)));
    }

    static float fraction(float f, float f2) {
        return Logic.clamp(travel(f, f2) / FIRST_ROW_PX);
    }

    static float rowOffset(float f, int i) {
        if (i < 0) {
            return 0.0f;
        }
        return f * FIRST_ROW_PX * ROW_MULTIPLIERS[Math.min(i, 12)];
    }

    private static float[] rowMultipliers() {
        float[] fArr = new float[13];
        fArr[0] = 1.0f;
        float f = 0.2f;
        for (int i = 1; i <= 12; i++) {
            fArr[i] = fArr[i - 1] + f;
            f *= 0.9f;
        }
        return fArr;
    }
}
