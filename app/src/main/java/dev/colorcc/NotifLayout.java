package dev.colorcc;

final class NotifLayout {
    private static final int ALPHA_FAR = 165;
    private static final int ALPHA_NEAR = 235;
    private static final float BELL = 84.0f;
    private static final float CLOCK = 80.0f;
    private static final float DATE = 30.0f;
    static final int DEFAULT_RADIUS = 34;
    private static final float HEADER = 300.0f;
    private static final float LAYER1_OF_TWO = 17.0f;
    private static final float MARGIN = 52.0f;
    private static final float MAX_SCALE = 1.2f;
    static final int MAX_STACK = 2;
    private static final float MIN_SCALE = 0.8f;
    private static final float PILL_BOTTOM = 103.0f;
    private static final float PILL_H = 94.0f;
    private static final float PILL_W = 190.0f;
    private static final float REFERENCE_WIDTH_DP = 360.0f;
    private static final float REF_WIDTH = 918.0f;
    private static final float STACK_INSET = 42.0f;
    private static final float STACK_INSET_FAR = 76.0f;
    private static final float STACK_OFFSET = 26.0f;
    private static final float STATUS = 26.0f;
    private static final float STATUS_TOP = 250.0f;
    private static final float X_ICON = 36.0f;

    static boolean showsChrome(boolean z, boolean z2, boolean z3, boolean z4, boolean z5, boolean z6, boolean z7) {
        return (!z || !z2 || !z3 || z4 || (z5 && !z6) || z7) ? false : true;
    }

    static int stackAlpha(int i) {
        return i >= 2 ? ALPHA_FAR : ALPHA_NEAR;
    }

    static int stackDepth(int i) {
        return i >= 3 ? 2 : 1;
    }

    private static float unit(int i, float f) {
        return Math.max(0.8f, Math.min(MAX_SCALE, (i / Math.max(0.1f, f)) / REFERENCE_WIDTH_DP)) * 0.39215687f * f;
    }

    static float cardRadius(int i, int i2) {
        return (Math.max(0, i2) * i) / REFERENCE_WIDTH_DP;
    }

    static float timeInTransform(float f, float f2, float f3) {
        return f + (f3 * (f2 != 0.0f ? Math.max(0.0f, Math.min(1.0f, 1.0f - (f / f2))) : 1.0f));
    }

    static float stackOffset(int i, float f) {
        return unit(i, f) * 26.0f;
    }

    static float stackInset(int i, float f) {
        return unit(i, f) * STACK_INSET;
    }

    static float stackPeek(int i, float f, int i2, int i3, float f2) {
        if (i2 < 1 || i2 > Math.min(i3, 2)) {
            return 0.0f;
        }
        return ((i3 < 2 || i2 != 1) ? 26.0f : LAYER1_OF_TWO) * unit(i, f) * Math.max(0.0f, Math.min(MAX_SCALE, f2));
    }

    static float stackLayerInset(int i, float f, int i2) {
        return (i2 >= 2 ? STACK_INSET_FAR : STACK_INSET) * unit(i, f);
    }

    static final class Box {
        float bell;
        float clockText;
        float dateText;
        float headerHeight;
        float margin;
        float pillBottom;
        float pillH;
        float pillW;
        float statusText;
        float statusTop;
        float xIcon;

        Box() {
        }
    }

    private NotifLayout() {
    }

    static Box compute(int i, float f, float f2) {
        float fUnit = unit(i, f);
        float fMax = Math.max(0.5f, f2) * fUnit;
        Box box = new Box();
        box.margin = MARGIN * fUnit;
        box.dateText = 30.0f * fMax;
        box.clockText = CLOCK * fMax;
        box.bell = BELL * fUnit;
        box.statusTop = STATUS_TOP * fUnit;
        box.statusText = 26.0f * fMax;
        box.headerHeight = (HEADER * fUnit) + ((fMax - fUnit) * 136.0f);
        box.pillW = PILL_W * fUnit;
        box.pillH = PILL_H * fUnit;
        box.pillBottom = PILL_BOTTOM * fUnit;
        box.xIcon = fUnit * X_ICON;
        return box;
    }

    static float chromeAlpha(float f) {
        return 1.0f - Math.max(0.0f, Math.min(1.0f, f));
    }

    static boolean clockFits(Box box, float f, int i) {
        return (box.margin + f) + box.margin <= (((float) i) - box.margin) - box.bell;
    }
}
