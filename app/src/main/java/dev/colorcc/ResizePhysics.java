package dev.colorcc;

public final class ResizePhysics {
    public static final float ATTACH_BOUNCE = 0.2f;
    public static final float ATTACH_RESPONSE = 0.4f;
    private static final float CURVE_RATIO = 0.55f;
    public static final float DRAG_BOUNCE = 0.15f;
    public static final float DRAG_RESPONSE = 0.15f;
    private static final float MAX_EXCESS = 20.0f;
    public static final float MIN_DISTANCE = 8.0f;
    public static final float TRACKING_VELOCITY = 12000.0f;
    public static final float TRANSFER_VELOCITY = 2000.0f;

    private static float excess(float f) {
        return (1.0f - (1.0f / (((f * CURVE_RATIO) / 20.0f) + 1.0f))) * 20.0f;
    }

    private ResizePhysics() {
    }

    public static float constrain(float f, float f2, float f3) {
        if (f < f2) {
            return f2 - excess(f2 - f);
        }
        return f > f3 ? f3 + excess(f - f3) : f;
    }

    public static float transfer(float f) {
        return Math.max(-2000.0f, Math.min(2000.0f, f));
    }

    public static int target(float f, float f2, float f3, float f4, float[][] fArr) {
        float f5 = Float.POSITIVE_INFINITY;
        int i = 0;
        float f6 = Float.POSITIVE_INFINITY;
        for (int i2 = 0; i2 < fArr.length; i2++) {
            float fDistance = distance(f, f2, fArr[i2]);
            if (fDistance < f6) {
                i = i2;
                f6 = fDistance;
            }
        }
        boolean z = Math.abs(f3) >= 2000.0f;
        boolean z2 = Math.abs(f4) >= 2000.0f;
        if (!z && !z2) {
            return i;
        }
        int i3 = i;
        for (int i4 = 0; i4 < fArr.length; i4++) {
            float[] fArr2 = fArr[i4];
            float f7 = fArr2[0];
            float[] fArr3 = fArr[i];
            float f8 = fArr3[0];
            float f9 = f7 - f8;
            float f10 = fArr2[1];
            float f11 = fArr3[1];
            float f12 = f10 - f11;
            if ((!z || f9 * f3 >= 0.0f) && ((!z2 || f12 * f4 >= 0.0f) && ((z && f9 != 0.0f) || (z2 && f12 != 0.0f)))) {
                float fDistance2 = distance(f8, f11, fArr2);
                if (fDistance2 < f5) {
                    i3 = i4;
                    f5 = fDistance2;
                }
            }
        }
        return i3;
    }

    private static float distance(float f, float f2, float[] fArr) {
        float f3 = fArr[0] - f;
        float f4 = fArr[1] - f2;
        return (f3 * f3) + (f4 * f4);
    }
}
