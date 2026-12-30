package dev.colorcc;

import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import dev.colorcc.compat.XposedHelpers;

/**
 * Injects Liquid Glass into One UI's Notification Music Player
 * (sec_qs_media_controls inside sec_media_carousel_view_pager) and
 * Lockscreen Now Bar cards (NowBarCardStackView) inside com.android.systemui.
 */
public final class NowBarMediaGlass {
    private static final String TAG_ORIG_BG = "glassqs_nowbar_orig_bg";
    private static final String TAG_GLASS = "glassqs_nowbar_glass";
    private static final String TAG_LISTENER = "glassqs_nowbar_listener";
    private static final float ART_GLASS_ALPHA = 0.24f;

    private NowBarMediaGlass() {
    }

    public static void apply(View root) {
        if (root == null) {
            return;
        }
        try {
            GlassEffects.ensureLoaded(root.getContext());
            boolean enabled = GlassEffects.nowBarMediaGlass;
            Resources res = root.getResources();

            // 1. Style every sec_qs_media_controls page inside sec_media_carousel_view_pager
            int pagerId = res.getIdentifier("sec_media_carousel_view_pager", "id", "com.android.systemui");
            if (pagerId != 0) {
                View pager = root.findViewById(pagerId);
                if (pager instanceof ViewGroup vg) {
                    for (int i = 0; i < vg.getChildCount(); i++) {
                        styleMediaCard(vg.getChildAt(i), res, enabled);
                    }
                }
            }

            // Fallback direct lookup in case multiple media hosts exist
            int controlsId = res.getIdentifier("sec_qs_media_controls", "id", "com.android.systemui");
            if (controlsId != 0) {
                View controls = root.findViewById(controlsId);
                if (controls != null) {
                    styleMediaCard(controls, res, enabled);
                }
            }

            // 2. Style Lockscreen Now Bar cards (aodservice plugin hosted in SystemUI)
            findAndStyleNowBar(root, enabled, 0);
        } catch (Throwable ignored) {
        }
    }

    private static void styleMediaCard(View card, Resources res, boolean enabled) {
        if (card == null) {
            return;
        }
        int shadeArtId = res.getIdentifier("shade_album_art", "id", "com.android.systemui");
        int secArtId = res.getIdentifier("sec_album_art", "id", "com.android.systemui");
        int dragId = res.getIdentifier("sec_qs_media_drag_and_drop", "id", "com.android.systemui");

        View shadeArt = shadeArtId != 0 ? card.findViewById(shadeArtId) : null;
        View secArt = secArtId != 0 ? card.findViewById(secArtId) : null;
        View dragLayout = dragId != 0 ? card.findViewById(dragId) : null;

        if (!enabled) {
            restoreBg(card);
            if (dragLayout != null) restoreBg(dragLayout);
            if (shadeArt != null && shadeArt.getAlpha() != 1.0f) shadeArt.setAlpha(1.0f);
            if (secArt != null && secArt.getAlpha() != 1.0f) secArt.setAlpha(1.0f);
            return;
        }

        if (card.getWidth() <= 0 || card.getHeight() <= 0) {
            return;
        }

        // Enable drawing on QSMediaCornerRoundedView so the Liquid Glass background renders
        card.setWillNotDraw(false);
        applyGlassBg(card);

        // Keep inner drag wrapper transparent so it doesn't mask the Glass background
        if (dragLayout != null && dragLayout.getBackground() != null && !(dragLayout.getBackground() instanceof Glass)) {
            if (XposedHelpers.getAdditionalInstanceField(dragLayout, TAG_ORIG_BG) == null) {
                XposedHelpers.setAdditionalInstanceField(dragLayout, TAG_ORIG_BG, dragLayout.getBackground());
            }
            dragLayout.setBackground(null);
        }

        // Soften Samsung's shade_album_art (originImage + circleReveal AGSL + newImage) & sec_album_art
        // so album art subtly tints the Liquid Glass without covering the refractive lens & rim
        if (shadeArt != null && Math.abs(shadeArt.getAlpha() - ART_GLASS_ALPHA) > 0.02f) {
            shadeArt.setAlpha(ART_GLASS_ALPHA);
        }
        if (secArt != null && Math.abs(secArt.getAlpha() - ART_GLASS_ALPHA) > 0.02f) {
            secArt.setAlpha(ART_GLASS_ALPHA);
        }

        // Re-assert glass & album-art alpha whenever Samsung rebinds a new track
        if (XposedHelpers.getAdditionalInstanceField(card, TAG_LISTENER) == null) {
            View.OnLayoutChangeListener listener = (v, l, t, r, b, ol, ot, or, ob) -> {
                if (GlassEffects.nowBarMediaGlass && v.getWidth() > 0 && v.getHeight() > 0) {
                    v.setWillNotDraw(false);
                    if (!(v.getBackground() instanceof Glass)) {
                        applyGlassBg(v);
                    }
                    View sa = shadeArtId != 0 ? v.findViewById(shadeArtId) : null;
                    View aa = secArtId != 0 ? v.findViewById(secArtId) : null;
                    if (sa != null && sa.getAlpha() > ART_GLASS_ALPHA + 0.02f) sa.setAlpha(ART_GLASS_ALPHA);
                    if (aa != null && aa.getAlpha() > ART_GLASS_ALPHA + 0.02f) aa.setAlpha(ART_GLASS_ALPHA);
                }
            };
            card.addOnLayoutChangeListener(listener);
            XposedHelpers.setAdditionalInstanceField(card, TAG_LISTENER, listener);
        }
    }

    private static void findAndStyleNowBar(View v, boolean enabled, int depth) {
        if (v == null || depth > 14) {
            return;
        }
        if ("NowBarCardStackView".equals(v.getClass().getSimpleName())) {
            if (v instanceof ViewGroup vg && vg.getChildCount() > 0) {
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    if (enabled && child.getWidth() > 0 && child.getHeight() > 0) {
                        child.setWillNotDraw(false);
                        applyGlassBg(child);
                    } else if (!enabled) {
                        restoreBg(child);
                    }
                }
            }
            return;
        }
        if (v instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                findAndStyleNowBar(vg.getChildAt(i), enabled, depth + 1);
            }
        }
    }

    private static void applyGlassBg(View target) {
        Drawable curBg = target.getBackground();
        if (curBg instanceof Glass) {
            return;
        }
        if (curBg != null && XposedHelpers.getAdditionalInstanceField(target, TAG_ORIG_BG) == null) {
            XposedHelpers.setAdditionalInstanceField(target, TAG_ORIG_BG, curBg);
        }
        float radius = Math.min(target.getHeight() * 0.45f,
                NotifCards.radius * target.getResources().getDisplayMetrics().density);
        Glass g = (Glass) XposedHelpers.getAdditionalInstanceField(target, TAG_GLASS);
        if (g == null) {
            int baseTint = Glass.dark ? Palette.GLASS_DARK : 0x38FFFFFF;
            g = new Glass(radius, baseTint, baseTint, 0.5f, 0.5f).forNotes();
            XposedHelpers.setAdditionalInstanceField(target, TAG_GLASS, g);
        }
        target.setBackground(g);
        target.setClipToOutline(true);
        target.invalidate();
    }

    private static void restoreBg(View v) {
        Object origBg = XposedHelpers.getAdditionalInstanceField(v, TAG_ORIG_BG);
        if (origBg instanceof Drawable d) {
            v.setBackground(d);
        } else if (v.getBackground() instanceof Glass) {
            v.setBackground(null);
        }
    }
}
