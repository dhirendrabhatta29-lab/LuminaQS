package dev.colorcc.feedback;

final class TouchProfile {
    static final int STEP_COUNT = 16;
    static final long STEP_GAP_MS = 25;

    static float amplitude(float f, boolean z) {
        float f2;
        float f3;
        if (z) {
            f3 = 0.5f;
            f2 = f * 0.5f;
        } else {
            f2 = f * 0.16f;
            f3 = 0.52f;
        }
        return f2 + f3;
    }

    static float frequencyFraction(float f, boolean z) {
        float f2;
        float f3;
        if (z) {
            f2 = f * 0.15f;
            f3 = 0.75f;
        } else {
            f2 = f * 0.07f;
            f3 = 0.48f;
        }
        return f2 + f3;
    }

    private TouchProfile() {
    }

    static int index(float f) {
        return Math.round(Math.max(0.0f, Math.min(1.0f, f)) * 15.0f);
    }
}
