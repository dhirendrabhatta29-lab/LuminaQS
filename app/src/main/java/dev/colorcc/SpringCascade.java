package dev.colorcc;

final class SpringCascade {
    private SpringCascade() {
    }

    static float layerFraction(int i, int i2, boolean z) {
        if (i < 0 || i2 <= 1) {
            return 0.0f;
        }
        int i3 = i2 - 1;
        int iMin = Math.min(i3, i);
        if (z) {
            iMin = i3 - iMin;
        }
        float f = iMin;
        return i2 == 2 ? f * 0.5f : f / i3;
    }

    static float[] tuning(int i, int i2, boolean z, boolean z2) {
        float f;
        float f2;
        float fLayerFraction = layerFraction(i, i2, z);
        if (z2) {
            f = 0.02f * fLayerFraction;
            f2 = 0.015f;
        } else {
            f = 0.24f * fLayerFraction;
            f2 = 0.11f;
        }
        return Logic.Spring.of((fLayerFraction * 0.1f) + 0.35f, f + f2);
    }
}
