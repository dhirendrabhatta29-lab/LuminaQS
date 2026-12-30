package dev.colorcc;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import dev.colorcc.compat.XposedHelpers;

/** Material icons (Apache 2.0) drawn from path data, because the module ships no resources. */
final class Icons {
    /** ColorOS's settings gear: 24 small teeth on a thin ring, three spokes to a hub (made by a script, nonzero fill). */
    static final String GEAR = "M11.25,2.43L11.51,1.01L12.49,1.01L12.75,2.43A9.6,9.6 0 0,1 13.75,2.56L13.75,2.56L14.37,1.26L15.32,1.51L15.2,2.95A9.6,9.6 0 0,1 16.13,3.34L16.13,3.34L17.07,2.24L17.92,2.73L17.44,4.09A9.6,9.6 0 0,1 18.23,4.7L18.23,4.7L19.42,3.88L20.12,4.58L19.3,5.77A9.6,9.6 0 0,1 19.91,6.56L19.91,6.56L21.27,6.08L21.76,6.93L20.66,7.87A9.6,9.6 0 0,1 21.05,8.8L21.05,8.8L22.49,8.68L22.74,9.63L21.44,10.25A9.6,9.6 0 0,1 21.57,11.25L21.57,11.25L22.99,11.51L22.99,12.49L21.57,12.75A9.6,9.6 0 0,1 21.44,13.75L21.44,13.75L22.74,14.37L22.49,15.32L21.05,15.2A9.6,9.6 0 0,1 20.66,16.13L20.66,16.13L21.76,17.07L21.27,17.92L19.91,17.44A9.6,9.6 0 0,1 19.3,18.23L19.3,18.23L20.12,19.42L19.42,20.12L18.23,19.3A9.6,9.6 0 0,1 17.44,19.91L17.44,19.91L17.92,21.27L17.07,21.76L16.13,20.66A9.6,9.6 0 0,1 15.2,21.05L15.2,21.05L15.32,22.49L14.37,22.74L13.75,21.44A9.6,9.6 0 0,1 12.75,21.57L12.75,21.57L12.49,22.99L11.51,22.99L11.25,21.57A9.6,9.6 0 0,1 10.25,21.44L10.25,21.44L9.63,22.74L8.68,22.49L8.8,21.05A9.6,9.6 0 0,1 7.87,20.66L7.87,20.66L6.93,21.76L6.08,21.27L6.56,19.91A9.6,9.6 0 0,1 5.77,19.3L5.77,19.3L4.58,20.12L3.88,19.42L4.7,18.23A9.6,9.6 0 0,1 4.09,17.44L4.09,17.44L2.73,17.92L2.24,17.07L3.34,16.13A9.6,9.6 0 0,1 2.95,15.2L2.95,15.2L1.51,15.32L1.26,14.37L2.56,13.75A9.6,9.6 0 0,1 2.43,12.75L2.43,12.75L1.01,12.49L1.01,11.51L2.43,11.25A9.6,9.6 0 0,1 2.56,10.25L2.56,10.25L1.26,9.63L1.51,8.68L2.95,8.8A9.6,9.6 0 0,1 3.34,7.87L3.34,7.87L2.24,6.93L2.73,6.08L4.09,6.56A9.6,9.6 0 0,1 4.7,5.77L4.7,5.77L3.88,4.58L4.58,3.88L5.77,4.7A9.6,9.6 0 0,1 6.56,4.09L6.56,4.09L6.08,2.73L6.93,2.24L7.87,3.34A9.6,9.6 0 0,1 8.8,2.95L8.8,2.95L8.68,1.51L9.63,1.26L10.25,2.56A9.6,9.6 0 0,1 11.25,2.43ZM12,4.1A7.9,7.9 0 1,0 12,19.9A7.9,7.9 0 1,0 12,4.1ZM12,12.5L3.7,12.5L3.7,11.5L12,11.5ZM11.57,11.75L15.72,4.56L16.58,5.06L12.43,12.25ZM12.43,11.75L16.58,18.94L15.72,19.44L11.57,12.25ZM12,10.9A1.1,1.1 0 1,1 12,13.1A1.1,1.1 0 1,1 12,10.9Z";
    static final String PENCIL = "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z";
    static final String BELL_BODY = "M18,16v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z";
    static final String BELL_CLAPPER = "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.9,2 2,2z";
    static final String PHONE = "M16.5,3h-9C6.67,3 6,3.67 6,4.5v15c0,0.83 0.67,1.5 1.5,1.5h9c0.83,0 1.5,-0.67 1.5,-1.5v-15c0,-0.83 -0.67,-1.5 -1.5,-1.5zM16,19H8V5h8v14z";
    static final String WAVES_INNER = "M3,17h2V7H3v10zM19,17h2V7h-2v10z";
    static final String WAVES_OUTER = "M0,15h2V9H0v6zM22,9v6h2V9h-2z";
    static final String MUSIC = "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z";
    static final String OUTPUT = "M21,3H3C1.9,3 1,3.9 1,5v3h2V5h18v14h-7v2h7c1.1,0 2,-0.9 2,-2V5C23,3.9 22.1,3 21,3zM1,18v3h3C4,19.34 2.66,18 1,18zM1,14v2c2.76,0 5,2.24 5,5h2C8,17.13 4.87,14 1,14zM1,10v2c4.97,0 9,4.03 9,9h2C12,14.92 7.07,10 1,10z";
    /** Material icons: high brightness and palette, for the brightness menu's extra brightness and colour tone. */
    static final String BRIGHT_HIGH = "M20,8.69V4h-4.69L12,0.69 8.69,4H4v4.69L0.69,12 4,15.31V20h4.69L12,23.31 15.31,20H20v-4.69L23.31,12 20,8.69zM12,18c-3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6 6,2.69 6,6 -2.69,6 -6,6zM12,8c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4 -1.79,-4 -4,-4z";
    static final String PALETTE = "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z";
    static final String SUN = "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5zM2,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM20,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1h-2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1z"
            // Eight rays, as ColorOS's sun has, not four.
            + "M5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58z"
            + "M18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0 0.39,-0.39 0.39,-1.03 0,-1.41l-1.06,-1.06z"
            + "M19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z"
            + "M7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z";
    /**
     * A speaker without waves, set left so {@link #speaker} has room for three. Rounded, as ColorOS's: Material's
     * sharp one read as crude (user).
     */
    /** A solid box and a straight cone, as ColorOS's volume slider draws it (user screenshot); the rounded one read badly. */
    static final String SPEAKER = "M3.5,9.2h4.3L12.3,5.2c0.45,-0.4 1.2,-0.1 1.2,0.5v12.6c0,0.6 -0.75,0.9 -1.2,0.5L7.8,14.8H3.5c-0.55,0 -1,-0.45 -1,-1v-3.6c0,-0.55 0.45,-1 1,-1z";
    /** Material Icons Round (Apache 2.0): the big player's controls, rounded as in ColorOS's player. */
    static final String PLAY_ROUND = "M8,6.82v10.36c0,0.79 0.87,1.27 1.54,0.84l8.14,-5.18c0.62,-0.39 0.62,-1.29 0,-1.69L9.54,5.98C8.87,5.55 8,6.03 8,6.82z";
    static final String PAUSE_ROUND = "M8,19c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2v10c0,1.1 0.9,2 2,2zM14,7v10c0,1.1 0.9,2 2,2s2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2z";
    static final String REWIND = "M11,16.07V7.93c0,-0.81 -0.91,-1.28 -1.58,-0.82l-5.77,4.07c-0.56,0.4 -0.56,1.24 0,1.63l5.77,4.07c0.67,0.47 1.58,0 1.58,-0.81zM12.66,12.82l5.77,4.07c0.66,0.47 1.58,-0.01 1.58,-0.82V7.93c0,-0.81 -0.91,-1.28 -1.58,-0.82l-5.77,4.07c-0.57,0.4 -0.57,1.24 0,1.64z";
    static final String FORWARD = "M5.58,16.89l5.77,-4.07c0.56,-0.4 0.56,-1.24 0,-1.63L5.58,7.11C4.91,6.65 4,7.12 4,7.93v8.14c0,0.81 0.91,1.28 1.58,0.82zM13,7.93v8.14c0,0.81 0.91,1.28 1.58,0.82l5.77,-4.07c0.56,-0.4 0.56,-1.24 0,-1.63l-5.77,-4.07c-0.67,-0.47 -1.58,0 -1.58,0.81z";
    static final String HEADPHONES = "M12,3c-4.97,0 -9,4.03 -9,9v7c0,1.1 0.9,2 2,2h4v-8H5v-1c0,-3.87 3.13,-7 7,-7s7,3.13 7,7v1h-4v8h4c1.1,0 2,-0.9 2,-2v-7c0,-4.97 -4.03,-9 -9,-9z";
    static final String CLOSE = "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z";
    static final String KEY = "M12.65,10C11.83,7.67 9.61,6 7,6c-3.31,0 -6,2.69 -6,6s2.69,6 6,6c2.61,0 4.83,-1.67 5.65,-4H17v4h4v-4h2v-4H12.65zM7,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z";
    // Material icons: automatic brightness, high brightness, and the half-filled circle of dark mode.
        static final String CONTRAST = "M12,22c5.52,0 10,-4.48 10,-10S17.52,2 12,2 2,6.48 2,12s4.48,10 10,10zM13,4.07c3.94,0.49 7,3.85 7,7.93s-3.05,7.44 -7,7.93V4.07z";
    // Material icons: Wi-Fi, Bluetooth, the moon of Do Not Disturb, and a muted speaker.
    static final String LOCK = "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM9,6c0,-1.66 1.34,-3 3,-3s3,1.34 3,3v2H9V6z";
    static final String WIFI ="M1,9l2,2c4.97,-4.97 13.03,-4.97 18,0l2,-2C16.93,2.93 7.08,2.93 1,9zM9,17l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0zM5,13l2,2c2.76,-2.76 7.24,-2.76 10,0l2,-2C15.14,9.14 8.87,9.14 5,13z";
    static final String BLUETOOTH = "M17.71,7.71L12,2h-1v7.59L6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 11,14.41V22h1l5.71,-5.71 -4.3,-4.29 4.3,-4.29zM13,5.83l1.88,1.88L13,9.59V5.83zM14.88,16.29L13,18.17v-3.76l1.88,1.88z";
    static final String MOON = "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z";
    static final String VOLUME_OFF = "M16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v2.21l2.45,2.45c0.03,-0.2 0.05,-0.41 0.05,-0.63zM19,12c0,0.94 -0.2,1.82 -0.54,2.64l1.51,1.51C20.63,14.91 21,13.5 21,12c0,-4.28 -2.99,-7.86 -7,-8.77v2.06c2.89,0.86 5,3.54 5,6.71zM4.27,3L3,4.27 7.73,9H3v6h4l5,5v-6.73l4.25,4.25c-0.67,0.52 -1.42,0.93 -2.25,1.18v2.06c1.38,-0.31 2.63,-0.95 3.69,-1.81L19.73,21 21,19.73l-9,-9L4.27,3zM12,4L9.91,6.09 12,8.18V4z";
    static final String PLAY ="M8,5v14l11,-7z";
    static final String PAUSE = "M6,19h4V5H6v14zM14,5v14h4V5h-4z";
    static final String PREV = "M6,6h2v12H6zM9.5,12l8.5,6V6z";
    static final String NEXT = "M6,18l8.5,-6L6,6v12zM16,6v12h2V6z";
    /** A speech bubble, for notification sounds. */
    static final String NOTE = "M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z";

    /** Hidden API, reachable because the code runs inside platform-signed SystemUI. */
    static Path path(String data) {
        return (Path) XposedHelpers.callStaticMethod(
                XposedHelpers.findClass("android.util.PathParser", null), "createPathFromPathData", data);
    }

    static Drawable of(String pathData) {
        return new PathIcon(path(pathData));
    }

    /** The icon crossed out top left to bottom right, with a gap cut round the slash, as the muted speaker is. */
    static Drawable muted(String pathData) {
        Path icon = path(pathData);
        icon.op(band(4.4f), Path.Op.DIFFERENCE);
        icon.op(band(2f), Path.Op.UNION);
        return new PathIcon(icon);
    }

    /** A rounded bar along the diagonal from (3,3) to (21,21), this wide, in the icons' 24-unit box. */
    private static Path band(float wide) {
        Path p = new Path();
        float half = 12.73f;
        p.addRoundRect(-half, -wide / 2, half, wide / 2, 1f, 1f, Path.Direction.CW);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setRotate(45f);
        m.postTranslate(12f, 12f);
        p.transform(m);
        return p;
    }

    /** A speaker whose three waves come in one by one as its drawable level rises, as on ColorOS's volume slider. */
    static Drawable speaker() {
        return new Speaker();
    }

    /**
     * Two earbuds, heads together and ear tips out, each stem apart under its head: sound going to Bluetooth, as
     * ColorOS's volume slider shows (user screenshot). The tips are lighter, as there.
     */
    static Drawable earbuds() {
        // The left one; the right is its mirror. A round head tapering down to its stem, wider toward the middle.
        Path head = new Path();
        head.addCircle(8f, 8.25f, 3.3f, Path.Direction.CW);
        Path taper = new Path();
        taper.moveTo(4.7f, 8.25f);
        taper.lineTo(11.3f, 8.25f);
        taper.lineTo(8.6f, 12f);
        taper.lineTo(6f, 12f);
        taper.close();
        head.op(taper, Path.Op.UNION);
        Path foot = new Path();
        foot.addRoundRect(6f, 10.5f, 8.6f, 12.6f, 1.2f, 1.2f, Path.Direction.CW);
        head.op(foot, Path.Op.UNION);
        // The grille, a short slash cut through the head.
        Path grille = new Path();
        grille.addRoundRect(-0.85f, -0.45f, 0.85f, 0.45f, 0.45f, 0.45f, Path.Direction.CW);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setRotate(-38f);
        m.postTranslate(8.7f, 7.5f);
        grille.transform(m);
        head.op(grille, Path.Op.DIFFERENCE);
        Path bud = new Path(head);
        Path stem = new Path();
        stem.addRoundRect(6f, 13.4f, 8.6f, 19.1f, 1.2f, 1.2f, Path.Direction.CW);
        bud.op(stem, Path.Op.UNION);
        // The ear tip behind the head, cut clear of it by a thin gap.
        Path tip = new Path();
        tip.addCircle(3.6f, 10.85f, 2.6f, Path.Direction.CW);
        Paint edge = new Paint();
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.2f);
        Path clear = new Path();
        edge.getFillPath(head, clear);
        clear.op(head, Path.Op.UNION);
        tip.op(clear, Path.Op.DIFFERENCE);
        m.setScale(-1f, 1f, 12f, 0f);
        Path buds = new Path(bud), tips = new Path(tip);
        bud.transform(m);
        tip.transform(m);
        buds.op(bud, Path.Op.UNION);
        tips.op(tip, Path.Op.UNION);
        return new PathIcon(buds, tips);
    }

    /** Sound bars, tall and short in turn: where the sound plays, beside the big player's title as on ColorOS. */
    static Drawable bars() {
        Path p = new Path();
        float[] heights = {12f, 5f, 16f, 5f, 12f};
        for (int i = 0; i < heights.length; i++) {
            float x = 4f + 4f * i;
            p.addRoundRect(x - 1f, 12f - heights[i] / 2f, x + 1f, 12f + heights[i] / 2f, 1f, 1f, Path.Direction.CW);
        }
        return new PathIcon(p);
    }

    private static final class Speaker extends Drawable {
        private final Path body = path(SPEAKER);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF arc = new android.graphics.RectF();
        private int color = 0xFFFFFFFF;

        Speaker() {
            paint.setStrokeWidth(2f);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override public int getIntrinsicWidth() { return 72; }
        @Override public int getIntrinsicHeight() { return 72; }

        @Override protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            int save = c.save();
            c.translate(b.left, b.top);
            c.scale(b.width() / 24f, b.height() / 24f);
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
            c.drawPath(body, paint);
            paint.setStyle(Paint.Style.STROKE);
            // Muted: a slash comes in over the last few percent down to zero, and goes as soon as it rises.
            float mute = Math.max(0f, 1f - getLevel() / 10000f * 30f);
            if (mute > 0f) {
                paint.setAlpha(Math.round((color >>> 24) * mute));
                c.drawLine(3f, 3f, 21f, 21f, paint);
            }
            float waves = getLevel() / 10000f * 3f;
            for (int i = 0; i < 3 && waves > i; i++) {
                // Each wave fades in over its third of the range, so they grow smoothly with the slider.
                paint.setAlpha(Math.round((color >>> 24) * Math.min(1f, waves - i)));
                // From the cone's mouth, clear of it.
                float r = 4.5f + 3f * i;
                arc.set(11.5f - r, 12f - r, 11.5f + r, 12f + r);
                c.drawArc(arc, -42f, 84f, false, paint);
            }
            c.restoreToCount(save);
        }

        @Override public void setTintList(android.content.res.ColorStateList tint) {
            if (tint != null) color = tint.getDefaultColor();
            invalidateSelf();
        }

        @Override public void setAlpha(int alpha) {
            color = color & 0xFFFFFF | alpha << 24;
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class PathIcon extends Drawable {
        private final Path path;
        /** Drawn lighter, at half the colour's alpha, if any. */
        private final Path soft;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PathIcon(Path path) {
            this(path, null);
        }

        PathIcon(Path path, Path soft) {
            this.path = path;
            this.soft = soft;
            paint.setColor(0xFFFFFFFF);
        }

        @Override public int getIntrinsicWidth() { return 72; }
        @Override public int getIntrinsicHeight() { return 72; }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            int save = c.save();
            c.translate(b.left, b.top);
            c.scale(b.width() / 24f, b.height() / 24f);
            c.drawPath(path, paint);
            if (soft != null) {
                int alpha = paint.getAlpha();
                paint.setAlpha(alpha / 2);
                c.drawPath(soft, paint);
                paint.setAlpha(alpha);
            }
            c.restoreToCount(save);
        }

        @Override public void setTintList(android.content.res.ColorStateList tint) {
            if (tint != null) paint.setColor(tint.getDefaultColor());
            invalidateSelf();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private Icons() {}
}
