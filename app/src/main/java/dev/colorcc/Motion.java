package dev.colorcc;

import android.view.Choreographer;

import java.util.ArrayList;
import java.util.List;

/** Runs springs on the display's vsync. It stops requesting frames as soon as everything settles. */
final class Motion implements Choreographer.FrameCallback {
    interface Listener {
        void onValue(float value, float velocity);
    }

    final class Value {
        private final Logic.Spring spring;
        private final Listener listener;
        private boolean running;

        Value(float[] params, Listener listener) {
            spring = new Logic.Spring(params);
            this.listener = listener;
        }

        float value() { return spring.value; }
        float velocity() { return spring.velocity; }
        /** Still moving: false already during the last update, when it settles. */
        boolean running() { return running; }

        /** Changes how the spring moves from now on, without moving it. */
        void tune(float[] params) {
            spring.tune(params);
        }

        void to(float target) {
            if (spring.target == target) return;
            spring.target = target;
            start(this);
        }

        void snap(float value) {
            // Listeners redraw, and repeating the same state must not cost a frame.
            if (!running && spring.value == value && spring.target == value) return;
            spring.target = value;
            spring.value = value;
            spring.velocity = 0f;
            running = false;
            active.remove(this);
            listener.onValue(value, 0f);
        }

        /** Adds speed without changing the target, which gives a bump that settles by itself. */
        void kick(float velocity) {
            spring.velocity += velocity;
            start(this);
        }

        /** At rest, takes up a value that was set some other way, so the next move starts from there. */
        void track(float current) {
            if (running) return;
            spring.value = current;
            spring.target = current;
            spring.velocity = 0f;
        }

        /** Moves the value but not the target, at once and keeping its speed, for a view laid out somewhere new. */
        void shift(float delta) {
            spring.value += delta;
            listener.onValue(spring.value, spring.velocity);
            start(this);
        }
    }

    private final Choreographer choreographer = Choreographer.getInstance();
    private final List<Value> active = new ArrayList<>();
    private final List<Value> frame = new ArrayList<>();
    private final Runnable onFailure;
    private boolean scheduled;
    private long lastNanos;

    Motion(Runnable onFailure) {
        this.onFailure = onFailure;
    }

    Value value(float[] params, Listener listener) {
        return new Value(params, listener);
    }

    private void start(Value v) {
        if (!v.running) {
            v.running = true;
            active.add(v);
        }
        if (!scheduled) {
            scheduled = true;
            lastNanos = 0;
            choreographer.postFrameCallback(this);
        }
    }

    void stopAll() {
        for (Value v : active) v.running = false;
        active.clear();
        if (scheduled) choreographer.removeFrameCallback(this);
        scheduled = false;
    }

    /** Puts every moving value at its target. Only stopped, a spring stayed half way, and to() its same target never restarted it. */
    void settleAll() {
        List<Value> moving = new ArrayList<>(active);
        stopAll();
        for (Value v : moving) v.snap(v.spring.target);
    }

    @Override public void doFrame(long nanos) {
        // Stays true during the frame, so a spring started by a listener cannot post a second callback.
        try {
            float dt = lastNanos == 0 ? 1f / 120f : (nanos - lastNanos) / 1e9f;
            lastNanos = nanos;
            frame.clear();
            frame.addAll(active);
            for (Value v : frame) {
                if (!v.running) continue;
                if (v.spring.step(dt)) {
                    v.running = false;
                    active.remove(v);
                }
                v.listener.onValue(v.spring.value, v.spring.velocity);
            }
            scheduled = !active.isEmpty();
            if (scheduled) choreographer.postFrameCallback(this);
        } catch (Throwable t) {
            stopAll();
            Hook.log("motion stopped: " + t);
            onFailure.run();
        }
    }
}
