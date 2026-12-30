package dev.colorcc.feedback;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.vibrator.VibratorEnvelopeEffectInfo;
import android.os.vibrator.VibratorFrequencyProfile;
import android.provider.Settings;
import android.view.View;
import dev.colorcc.GlassEffects;
import dev.colorcc.settings.ControlSettings;

public final class TouchHaptics {
    private static final int CLICK = 1;
    private static final int THUD = 2;
    private static final int TICK = 7;
    private static volatile VibrationEffect bottom;
    private static volatile boolean probed;
    private static volatile VibrationEffect richBottom;
    private static volatile VibrationEffect richTop;
    private static volatile VibrationEffect top;
    private static volatile Vibrator vibrator;
    private static final VibrationAttributes TOUCH = VibrationAttributes.createForUsage(18);
    private static final VibrationEffect[] STEPS = new VibrationEffect[16];
    private static final VibrationEffect[] RICH_STEPS = new VibrationEffect[16];
    private static final java.util.concurrent.atomic.AtomicLong lastStep = new java.util.concurrent.atomic.AtomicLong(-4611686018427387904L);
    private static volatile long lastSysCheckMs = 0L;
    private static volatile boolean cachedSysEnabled = true;

    private TouchHaptics() {
    }

    private static boolean richEnabled(Context context) {
        if (context != null) {
            GlassEffects.ensureLoaded(context);
        }
        return GlassEffects.richHaptics;
    }

    private static synchronized void prepare(Context context) {
        VibrationEffect vibrationEffectCreateOneShot;
        if (probed) {
            return;
        }
        probed = true;
        try {
            Vibrator vibrator2 = (Vibrator) context.getSystemService(Vibrator.class);
            vibrator = vibrator2;
            if (vibrator2 != null && vibrator2.hasVibrator()) {
                boolean zAreAllPrimitivesSupported = vibrator.areAllPrimitivesSupported(TICK);
                boolean zAreAllPrimitivesSupported2 = vibrator.areAllPrimitivesSupported(1);
                boolean zAreAllPrimitivesSupported3 = vibrator.areAllPrimitivesSupported(2);
                int i = 0;
                while (true) {
                    VibrationEffect[] vibrationEffectArr = STEPS;
                    if (i >= vibrationEffectArr.length) {
                        break;
                    }
                    float length = i / (vibrationEffectArr.length - 1);
                    float fPow = (((float) Math.pow(length, 1.15d)) * 0.82f) + 0.18f;
                    if (zAreAllPrimitivesSupported) {
                        vibrationEffectCreateOneShot = primitive(TICK, fPow);
                    } else {
                        vibrationEffectCreateOneShot = VibrationEffect.createOneShot(((long) Math.round(6.0f * fPow)) + 7, Math.min(255, Math.round((fPow * 225.0f) + 30.0f)));
                    }
                    vibrationEffectArr[i] = vibrationEffectCreateOneShot;
                    float fAmplitude = TouchProfile.amplitude(length, true);
                    VibrationEffect vibrationEffectEnvelope = envelope(fAmplitude, TouchProfile.frequencyFraction(length, true));
                    VibrationEffect[] vibrationEffectArr2 = RICH_STEPS;
                    if (vibrationEffectEnvelope == null) {
                        vibrationEffectEnvelope = zAreAllPrimitivesSupported ? primitive(TICK, fAmplitude) : null;
                    }
                    vibrationEffectArr2[i] = vibrationEffectEnvelope;
                    i++;
                }
                bottom = endEffect(false, zAreAllPrimitivesSupported2, zAreAllPrimitivesSupported3);
                top = endEffect(true, zAreAllPrimitivesSupported2, zAreAllPrimitivesSupported3);
                richBottom = richEnd(false, zAreAllPrimitivesSupported2, zAreAllPrimitivesSupported3);
                richTop = richEnd(true, zAreAllPrimitivesSupported2, zAreAllPrimitivesSupported3);
                return;
            }
            vibrator = null;
        } catch (LinkageError | RuntimeException unused) {
            vibrator = null;
        }
    }

    public static boolean prepareSlider(Context context) {
        if (!richEnabled(context) || !systemEnabled(context)) {
            return false;
        }
        richEnabled(context);
        prepare(context);
        return true;
    }

    private static boolean systemEnabled(Context context) {
        long now = SystemClock.uptimeMillis();
        if (now - lastSysCheckMs < 2000L) {
            return cachedSysEnabled;
        }
        lastSysCheckMs = now;
        try {
            boolean enabled = Settings.System.getInt(context.getContentResolver(), "haptic_feedback_enabled", 1) != 0;
            cachedSysEnabled = enabled;
            return enabled;
        } catch (RuntimeException unused) {
            return cachedSysEnabled;
        }
    }

    public static void sliderStep(Context context, float f) {
        if (!richEnabled(context)) {
            return;
        }
        int iIndex = TouchProfile.index(f);
        VibrationEffect[] vibrationEffectArr = RICH_STEPS;
        if (vibrationEffectArr[iIndex] != null) {
            long jUptimeMillis = SystemClock.uptimeMillis();
            long prev = lastStep.get();
            if (jUptimeMillis - prev < 22L || !lastStep.compareAndSet(prev, jUptimeMillis)) {
                return;
            }
            play(vibrationEffectArr[iIndex]);
        } else {
            play(STEPS[iIndex]);
        }
    }

    public static void sliderEnd(Context context, boolean z) {
        if (!richEnabled(context)) {
            return;
        }
        lastStep.set(SystemClock.uptimeMillis());
        VibrationEffect vibrationEffect = z ? richTop : richBottom;
        if (vibrationEffect == null) {
            vibrationEffect = z ? top : bottom;
        }
        play(vibrationEffect);
    }

    public static void perform(View view, int i) {
        VibrationEffect vibrationEffect;
        if (view != null && view.isHapticFeedbackEnabled()) {
            Context context = view.getContext();
            if (!richEnabled(context)) {
                return;
            }
            if (systemEnabled(context)) {
                prepare(context);
                if (i == 0) {
                    vibrationEffect = richBottom;
                } else if (i == 4) {
                    vibrationEffect = RICH_STEPS[3];
                } else if (i == 16) {
                    vibrationEffect = richTop;
                } else {
                    vibrationEffect = RICH_STEPS[8];
                }
                if (play(vibrationEffect)) {
                    return;
                }
            }
            view.performHapticFeedback(i);
        }
    }

    private static boolean play(VibrationEffect vibrationEffect) {
        Vibrator vibrator2;
        if (vibrationEffect != null && (vibrator2 = vibrator) != null) {
            try {
                vibrator2.vibrate(vibrationEffect, TOUCH);
                return true;
            } catch (RuntimeException unused) {
            }
        }
        return false;
    }

    private static VibrationEffect primitive(int i, float f) {
        return VibrationEffect.startComposition().addPrimitive(i, f).compose();
    }

    private static VibrationEffect richEnd(boolean z, boolean z2, boolean z3) {
        float f = z ? 1.0f : 0.0f;
        float fAmplitude = TouchProfile.amplitude(f, false);
        VibrationEffect vibrationEffectEnvelope = envelope(fAmplitude, TouchProfile.frequencyFraction(f, false));
        if (vibrationEffectEnvelope != null) {
            return vibrationEffectEnvelope;
        }
        if (z2) {
            return z3 ? doubleClick(fAmplitude) : primitive(1, fAmplitude);
        }
        return null;
    }

    private static VibrationEffect endEffect(boolean z, boolean z2, boolean z3) {
        if (z2 && z3) {
            return doubleClick(z ? 1.0f : 0.7f);
        }
        return VibrationEffect.createWaveform(new long[]{0, 12, 18, 16}, new int[]{0, z ? 255 : 190, 0, z ? 150 : 100}, -1);
    }

    private static VibrationEffect doubleClick(float f) {
        return VibrationEffect.startComposition().addPrimitive(1, f).addPrimitive(2, f * 0.85f, 22).compose();
    }

    private static VibrationEffect envelope(float f, float f2) {
        if (Build.VERSION.SDK_INT < 36) {
            return null;
        }
        try {
            if (!vibrator.areEnvelopeEffectsSupported()) {
                return null;
            }
            VibratorFrequencyProfile frequencyProfile = vibrator.getFrequencyProfile();
            VibratorEnvelopeEffectInfo envelopeEffectInfo = vibrator.getEnvelopeEffectInfo();
            if (frequencyProfile != null && envelopeEffectInfo != null && envelopeEffectInfo.getMaxSize() >= 2) {
                long jMax = Math.max(6L, envelopeEffectInfo.getMinControlPointDurationMillis());
                if (jMax <= envelopeEffectInfo.getMaxControlPointDurationMillis() && 2 * jMax <= Math.min(25L, envelopeEffectInfo.getMaxDurationMillis())) {
                    float minFrequencyHz = frequencyProfile.getMinFrequencyHz();
                    float maxFrequencyHz = frequencyProfile.getMaxFrequencyHz() - minFrequencyHz;
                    float f3 = (maxFrequencyHz * f2) + minFrequencyHz;
                    float fMax = minFrequencyHz + (maxFrequencyHz * Math.max(0.0f, f2 - 0.1f));
                    return new VibrationEffect.WaveformEnvelopeBuilder().setInitialFrequencyHz(fMax).addControlPoint(f, f3, jMax).addControlPoint(0.0f, fMax, jMax).build();
                }
            }
        } catch (LinkageError | RuntimeException unused) {
        }
        return null;
    }
}
