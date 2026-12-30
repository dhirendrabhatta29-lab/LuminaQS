package dev.colorcc;

import android.animation.ValueAnimator;
import android.view.animation.PathInterpolator;

final class LayeredPullMotion {
    private static final float[] TRACKING_SPRING = {2000.0f, 1.0f};
    private final Motion.Value pull;
    private final ValueAnimator rebound;
    private float reboundFrom;

    LayeredPullMotion(Motion motion, Motion.Listener listener) {
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        this.rebound = valueAnimatorOfFloat;
        this.pull = motion.value(TRACKING_SPRING, listener);
        valueAnimatorOfFloat.setDuration(500L);
        valueAnimatorOfFloat.setInterpolator(new PathInterpolator(0.3f, 0.0f, 0.1f, 1.0f));
        valueAnimatorOfFloat.addUpdateListener(valueAnimator -> this.lambda$new$0(valueAnimator));
    }

    public void lambda$new$0(ValueAnimator valueAnimator) {
        this.pull.snap(this.reboundFrom * (1.0f - valueAnimator.getAnimatedFraction()));
    }

    float value() {
        return this.pull.value();
    }

    void follow(float f) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            reset();
            return;
        }
        if (this.rebound.isStarted()) {
            this.rebound.cancel();
        }
        this.pull.to(f);
    }

    void release() {
        if (this.rebound.isStarted()) {
            return;
        }
        float fValue = this.pull.value();
        this.reboundFrom = fValue;
        this.pull.snap(fValue);
        if (this.reboundFrom <= 0.0f || !ValueAnimator.areAnimatorsEnabled()) {
            this.pull.snap(0.0f);
        } else {
            this.rebound.start();
        }
    }

    void reset() {
        this.rebound.cancel();
        this.pull.snap(0.0f);
    }
}
