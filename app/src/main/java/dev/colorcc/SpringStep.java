package dev.colorcc;

/** FluidMotion's spring integration: fixed sub-steps, so the motion does not depend on frame length. */
final class SpringStep {
    private static final float SUB_STEP = 1f / 240f;

    /** Advances xv = {position, velocity} by dt seconds. */
    static void step(float[] xv, float target, float stiffness, float damping, float dt) {
        float left = dt;
        while (left > 0f) {
            float h = Math.min(left, SUB_STEP);
            xv[1] += ((target - xv[0]) * stiffness - xv[1] * damping) * h;
            xv[0] += xv[1] * h;
            left -= h;
        }
    }

    private SpringStep() {}
}
