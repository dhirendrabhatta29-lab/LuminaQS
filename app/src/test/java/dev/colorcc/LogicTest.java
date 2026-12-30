package dev.colorcc;

import org.junit.Test;

/** Run with java -ea. Fails loudly, so the build stops on a broken rule. */
public final class LogicTest {
    @Test
    public void runAll() {
        main(new String[0]);
    }

    public static void main(String[] a) {
        check(Logic.kind("Bluetooth") == Logic.BLUETOOTH);
        check(Logic.kind("bt") == Logic.BLUETOOTH);
        // Airplane mode is an ordinary tile in the grid, as on ColorOS.
        check(Logic.kind("airplaneMode") == Logic.OTHER);
        check(Logic.kind("MobileData") == Logic.MOBILE_DATA);
        check(Logic.kind("CELL") == Logic.MOBILE_DATA);
        check(Logic.kind("wifi") == Logic.WIFI);
        check(Logic.kind("internet") == Logic.WIFI);
        check(Logic.kind("custom(com.x/.wifi)") == Logic.OTHER);
        // Only ColorOS's menus: the rest open their settings on a long press.
        check(Logic.menu("Wifi") == Logic.MENU_WIFI);
        check(Logic.menu("MobileData") == Logic.MENU_DATA);
        check(Logic.menu("Hotspot") == Logic.MENU_HOTSPOT);
        check(Logic.menu("Dnd") == Logic.MENU_DND);
        check(Logic.menu("Flashlight") == Logic.MENU_TORCH);
        check(Logic.menu("Location") == Logic.MENU_NONE);
        check(Logic.menu("custom(com.x/.Flashlight)") == Logic.MENU_NONE);
        check(Logic.MENU_WORDS.length == Logic.MENU_OUTPUT + 1);
        check(Logic.kind(null) == Logic.OTHER);

        // Samsung draws glyphs small inside empty padding, and the crop must find exactly the glyph.
        byte[] icon = new byte[5 * 4];
        icon[2 * 5 + 1] = (byte) 200;
        icon[3 * 5 + 3] = (byte) 255;
        icon[0] = 5; // Faint edge noise must not widen the box.
        check(java.util.Arrays.equals(Logic.alphaBounds(icon, 5, 4, 4), new int[] {1, 2, 4, 4}));
        check(Logic.alphaBounds(new byte[16], 4, 4, 4) == null);

        check(Logic.pages(0, 8) == 1);
        check(Logic.pages(8, 8) == 1);
        check(Logic.pages(9, 8) == 2);

        // The tile pages among the cards: within them, never through a card two rows high, and making room below.
        int[][] cardsAt = {{0, 0}, {2, 0}, {0, 1}, {2, 1}};
        int[] cardsTall = {1, 1, 2, 1};
        check(Logic.tilesRow(cardsAt, cardsTall, 0) == 0);
        check(Logic.tilesRow(cardsAt, cardsTall, 2) == 3); // Row 2 cuts through the two-high card at row 1.
        check(Logic.tilesRow(cardsAt, cardsTall, 99) == 3);
        int[][] moved = Logic.below(cardsAt, 1, 4);
        check(moved[0][1] == 0 && moved[2][1] == 5 && moved[3][1] == 5 && cardsAt[2][1] == 1);
        // Tile pages saved above the cards read back there: their place is a row, not four rows the cards are in.
        String withTiles = "wb" + Logic.TILES;
        String saved = Logic.encode(new int[][] {{0, 0}, {2, 0}, {0, 0}}, new int[][] {{2, 2, 4}, {1, 1, 4}});
        int[][] readBack = Logic.spots(saved, withTiles, 4);
        check(readBack[2][1] == 0 && readBack[0][1] == 0 && readBack[1][0] == 2);
        // Blur: a preset reads its own strength, Custom scales Normal's.
        float[] blurs = {1f, 2f, 4f};
        check(Logic.level(blurs, 2, 9f) == 4f && Logic.level(blurs, 3, 1.5f) == 3f);
        // Closing up: a row only an added tile takes stays; an empty one goes, and the pages' row moves with it.
        int[][] kept = Logic.liftWith(new int[][] {{0, 0}, {0, 2}, {2, 1, 2, 1}}, new int[] {1, 1, 1}, 3);
        check(kept[1][1] == 2 && kept[2][1] == 1 && kept[3][1] == 3);
        int[][] closedUp = Logic.liftWith(new int[][] {{0, 0}, {0, 2}}, new int[] {1, 1}, 3);
        check(closedUp[1][1] == 1 && closedUp[2][1] == 2);

        // Glass adjustments: a whole table reads back as saved; anything else is all 1.
        float[][] tuned = Logic.tunes(null, 2, 3);
        check(tuned[1][2] == 1f);
        tuned[0][1] = 0.5f;
        tuned[1][2] = 1.75f;
        float[][] reread = Logic.tunes(Logic.encodeTunes(tuned), 2, 3);
        check(reread[0][1] == 0.5f && reread[1][2] == 1.75f && reread[1][0] == 1f);
        check(Logic.tunes("1,2", 2, 3)[0][1] == 1f);
        check(Logic.tunes("1,x,1,1,1,1", 2, 3)[0][0] == 1f);

        // Regression: the shade's page slide took every horizontal swipe, so tile pages never moved.
        check(Logic.swipeOwner(3f, 2f, 8f, false, true) == Logic.OWNER_UNDECIDED);
        check(Logic.swipeOwner(-20f, 2f, 8f, false, true) == Logic.OWNER_PAGER);
        check(Logic.swipeOwner(20f, 2f, 8f, true, false) == Logic.OWNER_PAGER);
        check(Logic.swipeOwner(20f, 2f, 8f, false, true) == Logic.OWNER_SHADE); // first page, nothing behind it
        check(Logic.swipeOwner(-20f, 2f, 8f, true, false) == Logic.OWNER_SHADE); // last page, nothing after it
        check(Logic.swipeOwner(2f, 30f, 8f, true, true) == Logic.OWNER_SHADE); // vertical still closes the shade

        // Regression: a long drag plus a fling skipped a page.
        check(Logic.pageAfterFling(600, 1000, 500f, 3) == 1);
        check(Logic.pageAfterFling(600, 1000, -500f, 3) == 0);
        check(Logic.pageAfterFling(1200, 1000, -500f, 3) == 1);
        check(Logic.pageAfterFling(2000, 1000, 500f, 3) == 2);

        for (float p = 0; p <= 1f; p += 0.1f) {
            check(Math.abs(Logic.toSlider(Logic.toLinear(p, 0.02f, 0.8f), 0.02f, 0.8f) - p) < 0.001f);
        }
        check(Logic.toLinear(2f, 0.02f, 0.8f) == 0.8f && Logic.toLinear(-1f, 0.02f, 0.8f) == 0.02f);
        // Regression: the slider sat far above Samsung's at low brightness. Half way is half the range.
        check(Math.abs(Logic.toSlider(0.41f, 0.02f, 0.8f) - 0.5f) < 0.001f);
        check(Logic.toSlider(0.5f, 0.5f, 0.5f) == 0f);
        // Regression: frosted glass showed blocks. A lone bright pixel spreads to its neighbours; flat stays flat.
        int[] spot = new int[9];
        java.util.Arrays.fill(spot, 0xFF000000);
        spot[4] = 0xFFFFFFFF;
        Logic.smooth(spot, 3, 3);
        check((spot[4] & 0xFF) == 64 && (spot[1] & 0xFF) == 32 && (spot[0] & 0xFF) == 16 && spot[0] >>> 24 == 0xFF);
        int[] flat = {0x80402010, 0x80402010, 0x80402010, 0x80402010};
        Logic.smooth(flat, 2, 2);
        check(flat[3] == 0x80402010);

        check(Logic.thumb(2) == 0);
        check(Logic.thumb(1) == 1);
        check(Logic.thumb(0) == 2);

        // Regression: the panel covered the notification page and swallowed its swipes.
        check(!Logic.onControlPage(true, false));
        check(Logic.onControlPage(true, true));
        check(Logic.onControlPage(false, false));
        // Regression: the stock panel showed during a page slide, because only the resting state was read.
        check(Logic.controlsPage(2, 0, false));
        check(!Logic.controlsPage(2, 1, true));
        check(Logic.controlsPage(2, -1, true));
        check(Logic.controlsPage(0, 1, true));
        check(!Logic.controlsPage(1, 0, false));
        check(Logic.revealTarget(1f, false) == 0f);
        check(Logic.revealTarget(1f, true) == 1f);
        check(Logic.revealTarget(0.4f, true) == 0.4f);
        check(!Logic.takesTouches(0.5f, 0.5f));
        check(!Logic.takesTouches(1f, 0.5f));
        check(!Logic.takesTouches(0f, 1f));
        check(Logic.takesTouches(1f, 1f));

        // The motion must be real spring physics: overshoot, then settle, at any frame rate.
        for (float hz : new float[] {60f, 120f}) {
            Logic.Spring s = new Logic.Spring(Logic.Spring.BOUNCY);
            s.target = 1f;
            float peak = 0f;
            int frames = 0;
            while (!s.step(1f / hz)) {
                peak = Math.max(peak, s.value);
                check(++frames < hz * 3);
            }
            check(peak > 1f && peak < 1.2f);
            check(s.value == 1f && s.velocity == 0f);
        }
        Logic.Spring flood = new Logic.Spring(Logic.Spring.FLOOD);
        flood.target = 1f;
        int floodFrames = 0;
        while (!flood.step(1f / 60f)) {
            check(flood.value < 1f); // Colour must spread and stop, never bounce back.
            floodFrames++;
        }
        check(floodFrames > 15); // At least 250 ms, or the flood is too fast to see.
        Logic.Spring huge = new Logic.Spring(Logic.Spring.SNAPPY);
        huge.target = 1f;
        huge.step(10f); // A long stall must not make the spring explode.
        check(huge.value > -2f && huge.value < 3f);

        // Reveal order: top-left first, each element after the one before it.
        check(Logic.elementTarget(0.2f, 0) > Logic.elementTarget(0.2f, 12));
        check(Logic.elementTarget(1f, 30) == 1f);
        check(Logic.elementTarget(0f, 0) == 0f);
        // Regression: the background arrived first, and the pull felt slow.
        check(Logic.elementTarget(0.96f, 30) == 1f);
        check(Logic.openingSequence(0f) == 0f);
        check(Logic.openingSequence(0.7f) == 1f);
        // Regression: everything moved at once. Partway, the top is in place and the bottom has not started,
        // so a rising sequence plays top first and a falling one plays bottom first.
        check(Logic.elementTarget(0.4f, 2) == 1f);
        check(Logic.elementTarget(0.4f, 25) == 0f);
        // Regression: closing had no visible animation, because the shade was gone before the sequence finished.
        // Regression: a wobbling finger flipped between opening and closing, so the elements jumped while dragging.
        check(!Logic.closing(false, 0.98f, 1f));
        check(Logic.closing(false, 0.96f, 1f));
        check(Logic.closing(true, 0.97f, 0.96f));
        check(!Logic.closing(true, 1f, 0.96f));
        check(!Logic.closing(true, 0.6f, 0.5f));
        check(Logic.closing(false, 0f, 0.02f));
        check(!Logic.closing(false, 0f, 0f));
        check(Logic.closingSequence(1f) == 1f);
        check(Logic.closingSequence(0.25f) == 0f);
        check(Logic.closingSequence(0f) == 0f);
        check(Math.abs(Logic.closingSequence(0.61f) - 0.5f) < 0.001f);
        Logic.Spring first = new Logic.Spring(Logic.Spring.REVEAL);
        first.target = 1f;
        float firstPeak = 0f;
        int firstFrames = 0;
        while (!first.step(1f / 120f)) {
            firstPeak = Math.max(firstPeak, first.value);
            check(++firstFrames < 120);
        }
        check(firstPeak > 1.03f);

        // The bell must keep swinging for a while after a kick, and the buzz must stop on its own.
        Logic.Spring bell = new Logic.Spring(Logic.Spring.SWING);
        bell.velocity = 620f;
        int crossings = 0;
        float previous = 0f;
        int bellFrames = 0;
        while (!bell.step(1f / 120f)) {
            if (previous * bell.value < 0f) crossings++;
            previous = bell.value;
            check(++bellFrames < 120 * 8);
        }
        check(crossings >= 3);
        Logic.Spring buzz = new Logic.Spring(Logic.Spring.BUZZ);
        buzz.velocity = 80f;
        int buzzFrames = 0;
        while (!buzz.step(1f / 60f)) check(++buzzFrames < 60 * 8);

        // Layout: each card and slider once, in any order, some removed. Rows saved by v0.63 and before still load.
        check(Logic.layout(null).equals("wbmlvsd"));
        check(Logic.layout("dmw").equals("dmw"));
        check(Logic.layout("").equals(""));
        check(Logic.layout("wbw").equals("wbmlvsd"));
        check(Logic.layout("wxb").equals("wbmlvsd"));
        check(Logic.layout("cmrt").equals("wbmlvsd"));
        check(Logic.layout("Cmrt").equals("bwmlvsd"));
        check(Logic.layout("tRM").equals("dslvm"));
        check(Logic.layout("Mt").equals("lvm"));
        check(Logic.layout("t").equals(""));
        check(Logic.layout("ccrt").equals("wbmlvsd"));
        check(Logic.layout("xmrt").equals("wbmlvsd"));
        // Upper case is the other size: kept, but still one of each.
        check(Logic.layout("WmL").equals("WmL"));
        check(Logic.layout("wW").equals("wbmlvsd"));
        // A tap on the corner: wider, then narrowest and a row taller, round to the start; the sound modes stay a row.
        check(java.util.Arrays.equals(Logic.nextSize('w', 2, 1), new int[] {3, 1}));
        check(java.util.Arrays.equals(Logic.nextSize('w', 4, 1), new int[] {1, 2}));
        check(java.util.Arrays.equals(Logic.nextSize('w', 4, 2), new int[] {1, 3}));
        check(java.util.Arrays.equals(Logic.nextSize('w', 4, 4), new int[] {1, 1}));
        check(java.util.Arrays.equals(Logic.nextSize('s', 4, 2), new int[] {2, 1}));
        check(java.util.Arrays.equals(Logic.nextSize('l', 4, 1), new int[] {1, 2}));
        check(Logic.spanW('W') == 1 && Logic.spanH('W') == 1);
        check(Logic.spanW('M') == 4 && Logic.spanH('M') == 2);
        check(Logic.spanW('L') == 2 && Logic.spanH('L') == 2);
        check(Logic.spanW('S') == 4 && Logic.spanH('S') == 1);
        // Rubber band: follows at first, then less and less, and never past the limit.
        check(Logic.rubber(-5f, 100f) == 0f && Logic.rubber(0f, 100f) == 0f);
        check(Logic.rubber(10f, 100f) > 5f && Logic.rubber(10f, 100f) < 10f);
        check(Logic.rubber(1e6f, 100f) < 100f && Logic.rubber(400f, 100f) > Logic.rubber(200f, 100f));
        // Placement on four columns: the ColorOS order rebuilds the ColorOS rows.
        int[][] spans = Logic.spans("wbmlvsd");
        int[][] at = Logic.place(spans[0], spans[1], 4);
        int[][] colorOs = {{0, 0}, {2, 0}, {0, 1}, {2, 1}, {3, 1}, {0, 3}, {2, 3}};
        for (int i = 0; i < colorOs.length; i++) check(java.util.Arrays.equals(at[i], colorOs[i]));
        check(Logic.rows(at, spans[1]) == 4);
        // A card after a slider fills the first gap it fits, and two-wide items start on even columns.
        spans = Logic.spans("lwv");
        at = Logic.place(spans[0], spans[1], 4);
        check(java.util.Arrays.equals(at[0], new int[] {0, 0}));
        check(java.util.Arrays.equals(at[1], new int[] {2, 0}));
        check(java.util.Arrays.equals(at[2], new int[] {1, 0}));
        check(Logic.rows(at, spans[1]) == 2);
        // Media moved up beside Wi-Fi leaves Bluetooth under Wi-Fi.
        spans = Logic.spans("wmb");
        at = Logic.place(spans[0], spans[1], 4);
        check(java.util.Arrays.equals(at[1], new int[] {2, 0}) && java.util.Arrays.equals(at[2], new int[] {0, 1}));
        // Tiles are one cell each: plain reading order.
        at = Logic.place(new int[] {1, 1, 1, 1, 1}, new int[] {1, 1, 1, 1, 1}, 4);
        check(java.util.Arrays.equals(at[4], new int[] {0, 1}));
        check(Logic.rows(new int[0][], new int[0]) == 0);
        // Small cards and a slider fill a row of four; a whole-width item then takes a row of its own.
        spans = Logic.spans("WBDvS");
        at = Logic.place(spans[0], spans[1], 4);
        check(java.util.Arrays.equals(at[2], new int[] {2, 0}) && java.util.Arrays.equals(at[3], new int[] {3, 0}));
        check(java.util.Arrays.equals(at[4], new int[] {0, 2}) && Logic.rows(at, spans[1]) == 3);
        // Dragging tiles: the place under the item's centre, and none while it stays near its own.
        check(Logic.dropIndex(6, 0, 2.5f, 0.5f, 4) == 2);
        check(Logic.dropIndex(6, 0, 1.5f, 1.5f, 4) == 5);
        check(Logic.dropIndex(6, 0, 0.7f, 0.5f, 4) == 0);
        // Cards and sliders keep their own places: the ColorOS ones round-trip, gaps stay, and places that overlap or
        // spill past the edge fall back to packing.
        spans = Logic.spans("wbmlvsd");
        at = Logic.place(spans[0], spans[1], 4);
        check(Logic.encode(at, spans).equals("0021202101222112311203212321"));
        int[][] back = Logic.spots("00200121310323", "wbmlvsd", 4);
        for (int i = 0; i < 7; i++) check(java.util.Arrays.equals(back[i], at[i]));
        back = Logic.spots(Logic.encode(at, spans), "wbmlvsd", 4);
        for (int i = 0; i < 7; i++) check(java.util.Arrays.equals(back[i], at[i]));
        // Free sizes: saved with the place, kept within each component's limits; a size out of them falls back to
        // the letters' sizes.
        int[][] sized = Logic.sizes("00410022", "wl");
        check(sized[0][0] == 4 && sized[1][0] == 1 && sized[0][1] == 2 && sized[1][1] == 2);
        check(Logic.sizes("00150022", "wl")[1][0] == 1 && Logic.sizes("00150022", "wl")[0][0] == 2);
        check(java.util.Arrays.equals(Logic.fit('l', 1, 1), new int[] {1, 2}));
        check(java.util.Arrays.equals(Logic.fit('m', 1, 9), new int[] {2, 4}));
        check(java.util.Arrays.equals(Logic.fit('s', 4, 3), new int[] {4, 2}));
        check(java.util.Arrays.equals(Logic.spots(null, "wbmlvsd", 4)[6], new int[] {2, 3}));
        check(java.util.Arrays.equals(Logic.spots("04200121310323", "wbmlvsd", 4)[0], new int[] {0, 4}));
        check(java.util.Arrays.equals(Logic.spots("00000121310323", "wbmlvsd", 4)[1], new int[] {2, 0}));
        check(java.util.Arrays.equals(Logic.spots("00300121310323", "wbmlvsd", 4)[1], new int[] {2, 0}));
        check(Logic.spots("", "", 4).length == 0);
        // Wi-Fi put on Bluetooth: they swap and nothing else moves. Brightness put on volume: they swap.
        int[][] shoved = Logic.shove(spans[0], spans[1], at, 0, 2, 0, 4);
        check(java.util.Arrays.equals(shoved[0], new int[] {2, 0}) && java.util.Arrays.equals(shoved[1], new int[] {0, 0}));
        for (int i = 2; i < 7; i++) check(java.util.Arrays.equals(shoved[i], at[i]));
        shoved = Logic.shove(spans[0], spans[1], at, 3, 3, 1, 4);
        check(java.util.Arrays.equals(shoved[3], new int[] {3, 1}) && java.util.Arrays.equals(shoved[4], new int[] {2, 1}));
        // Wi-Fi taken below everything leaves its gap: Bluetooth stays where it is.
        shoved = Logic.shove(spans[0], spans[1], at, 0, 0, 4, 4);
        for (int i = 1; i < 7; i++) check(java.util.Arrays.equals(shoved[i], at[i]));
        // An empty row closes up; a gap beside something stays.
        int[][] lifted = Logic.lift(new int[][] {{0, 1}, {2, 3}}, new int[] {1, 2});
        check(java.util.Arrays.equals(lifted[0], new int[] {0, 0}) && java.util.Arrays.equals(lifted[1], new int[] {2, 1}));
        check(java.util.Arrays.equals(Logic.lift(shoved, spans[1])[0], new int[] {0, 4}));
        // A card added back takes the gap nearest the top left.
        int[] wide = {2, 2, 2}, tall = {1, 1, 2};
        check(java.util.Arrays.equals(Logic.nearest(wide, tall, new int[][] {null, {2, 0}, {0, 1}}, 0, new int[] {0, 0}, 4),
                new int[] {0, 0}));
        // The held corner changes cell only once another is clearly nearer, and two-wide cards keep to even columns.
        check(Logic.snap(0.75f, 0, 3, 1) == 0 && Logic.snap(0.9f, 0, 3, 1) == 1);
        check(Logic.snap(1.2f, 0, 2, 2) == 0 && Logic.snap(1.4f, 0, 2, 2) == 2);
        check(Logic.snap(9f, 1, 3, 1) == 3 && Logic.snap(-2f, 2, 3, 1) == 0);
        // Tile animations.
        check(Logic.effect("flashlight") == Logic.FX_FLICKER);
        check(Logic.effect("AirplaneMode") == Logic.FX_FLY);
        check(Logic.effect("RotationLock") == Logic.FX_SPIN);
        check(Logic.effect("Location") == Logic.FX_DROP);
        check(Logic.effect("Dnd") == Logic.FX_SWING);
        check(Logic.effect("WifiHotspot") == Logic.FX_PULSE); // not Wi-Fi's
        check(Logic.effect("Wifi") == Logic.FX_GROW);
        check(Logic.effect("Bluetooth") == Logic.FX_FLIP);
        check(Logic.effect("MobileData") == Logic.FX_BOB);
        check(Logic.effect("DarkMode") == Logic.FX_TURN);
        check(Logic.effect("PowerSaving") == Logic.FX_FILL);
        check(Logic.effect("ScreenRecorder") == Logic.FX_SHUTTER);
        check(Logic.effect("Screenshot") == Logic.FX_SHUTTER);
        check(Logic.effect("SoundMode") == Logic.FX_SHAKE);
        check(Logic.effect("custom(com.google.android.apps.walletnfcrel/.Tile)") == Logic.FX_JUMP);
        check(Logic.effect("Something") == Logic.FX_POP);
        check(Logic.effect(null) == Logic.FX_POP);
        // Tile colours: connections, the hotspot and mobile data among them, keep the default blue of Wi-Fi.
        check(Logic.accent("WifiHotspot", 1) == 1);
        check(Logic.accent("MobileData", 1) == Logic.DATA_GREEN);
        check(Logic.accent("Wifi", 1) == 1);
        check(Logic.accent("Flashlight", 1) == 0xFF4E36FC);
        check(Logic.accent(null, 1) == 1);
        // Media tint: white art becomes a mid grey, a red stays red but darker, and black stays black.
        check(Logic.tone(255f, 255f, 255f) == 0xFF8C8C8C);
        check(Logic.tone(255f, 0f, 0f) == 0xFF8C0000);
        check(Logic.tone(0f, 0f, 0f) == 0xFF000000);
        int[] art = new int[16];
        for (int i = 0; i < 16; i++) art[i] = (i % 4) + (i / 4) < 4 ? 0xFF0000FF : 0xFFFF0000;
        int[] tones = Logic.artTones(art, 4);
        check(tones[0] == Logic.tone(0f, 0f, 255f) && tones[1] == Logic.tone(255f, 0f, 0f));
        check(Logic.clock(187_000).equals("3:07"));
        check(Logic.clock(3_725_000).equals("1:02:05"));
        check(Logic.clock(-5).equals("0:00"));
        // Opening pace: a slow pull keeps its own pace, a flick is capped, between is in proportion.
        check(Logic.openPace(1f) == 1f && Logic.openPace(0f) == 1f);
        check(Logic.openPace(8f) == Logic.openPace(30f) && Logic.openPace(30f) > 1.4f);
        check(Math.abs(Logic.openPace(5f) - 1.25f) < 1e-4f);
        // How much of a flick: none for a slow pull, all for the quickest, half way between.
        check(Logic.flick(Logic.openPace(1f)) == 0f && Logic.flick(Logic.openPace(30f)) == 1f);
        check(Math.abs(Logic.flick(Logic.openPace(5f)) - 0.5f) < 1e-4f);
        // Stretch grows with speed either way, is none at rest and never passes its cap.
        check(Logic.stretch(0f, 0.01f, 0.1f) == 0f && Math.abs(Logic.stretch(-5f, 0.01f, 0.1f) - 0.05f) < 1e-6f && Logic.stretch(900f, 0.01f, 0.1f) == 0.1f);
        // Seek bar colour: grey covers give white; a red one a bright, clear red; a dull purple a light purple.
        check(Logic.seekColor(new int[] {0xFF808080, 0xFF202020}) == 0xFFFFFFFF);
        check(Logic.seekColor(new int[] {0xFF404040, 0xFFC81414}) == 0xFFFF5959);
        int purple = Logic.seekColor(new int[] {0xFF6E5AAA});
        check((purple & 0xFF) == 0xFF && ((purple >> 16) & 0xFF) > ((purple >> 8) & 0xFF) && ((purple >> 8) & 0xFF) < 0xC0);
        // Detail: a plain colour has none; green flipping 0 and 255 along each row is the most; rows do not join.
        check(Logic.detail(new int[] {0xFF336699, 0xFF336699, 0xFF336699, 0xFF336699}, 2) == 0f);
        check(Logic.detail(new int[] {0xFF000000, 0xFF00FF00, 0xFF00FF00, 0xFF000000}, 2) == 255f);
        check(Logic.detail(new int[] {0xFF000000, 0xFF000000, 0xFF00FF00, 0xFF00FF00}, 2) == 0f);
        // Tiles block: added below everything to an old layout, kept where it is in a new one, never doubled.
        String[] old = Logic.withTiles("wbmlvsd", null);
        check(old[0].equals("wbmlvsdg") && Logic.layout(old[0]).equals("wbmlvsdg"));
        int[][] placed = Logic.spots(old[1], old[0], 4);
        int[][] heights = Logic.sizes(old[1], old[0]);
        check(placed[7][0] == 0 && placed[7][1] == Logic.rows(Logic.spots(null, "wbmlvsd", 4), Logic.spans("wbmlvsd")[1]));
        check(heights[0][7] == 4 && heights[1][7] == 4);
        check(Logic.withTiles(old[0], old[1])[1].equals(old[1]));
        check(Logic.layout("wgg").equals("wbmlvsd"));
        // Pinned tiles: round trip, and bad lines left out.
        java.util.Map<String, int[]> pinned = Logic.pins("custom(a/.B)\t2\t5\nbad\nx\t9\t1\ny\t1\tz");
        check(pinned.size() == 1 && java.util.Arrays.equals(pinned.get("custom(a/.B)"), new int[] {2, 5}));
        check(Logic.encodePins(pinned).equals("custom(a/.B)\t2\t5") && Logic.pins(null).isEmpty());
        // Made bigger: kept with its size, and a size that does not fit its column or a tile's limits is left out.
        java.util.Map<String, int[]> big = Logic.pins("loc\t2\t0\t2\t2\nwide\t3\t0\t2\t1\ntall\t0\t0\t1\t5");
        check(big.size() == 1 && Logic.pinSize(big.get("loc"))[0] == 2 && Logic.pinSize(big.get("loc"))[1] == 2);
        check(Logic.encodePins(big).equals("loc\t2\t0\t2\t2") && Logic.pinSize(null)[0] == 1);
        // Cascade: a flicked shade is followed no faster than the whole sequence in CASCADE_S; a slow one as it goes.
        check(Logic.cascade(0f, 1f, 1f / 60f, 1f) < 0.07f);
        check(Logic.cascade(0.2f, 0.25f, 1f / 60f, 1f) == 0.25f);
        check(Logic.cascade(0.5f, 0.3f, 1f / 60f, 1f) == 0.3f);
        check(Logic.cascade(0f, 1f, -1f, 1f) == 0f);
        check(Logic.cascade(0f, 1f, 5f, 1f) < 0.14f);
        // The menu's curve: starts at rest at 0, overshoots at its peak, and matches the stepped spring.
        float[] menu = Logic.Spring.MENU;
        check(Logic.springAt(menu, 0f) == 0f && Logic.springSpeed(menu, 0f) == 0f);
        float peak = Logic.springPeak(menu);
        check(Logic.springAt(menu, peak) > 1f && Math.abs(Logic.springSpeed(menu, peak)) < 1e-3f);
        check(Math.abs(Logic.springAt(menu, Logic.springTimeOf(menu, 0.6f)) - 0.6f) < 1e-3f);
        Logic.Spring stepped = new Logic.Spring(menu);
        stepped.target = 1f;
        for (int i = 0; i < 12; i++) stepped.step(1f / 60f);
        check(Math.abs(stepped.value - Logic.springAt(menu, 12f / 60f)) < 0.01f);
        // The torch's beam: bright over the lens, nothing beside it, gone at the top, green left and blue right low down.
        check(Logic.beam(0f, 0.05f) >>> 24 > 230);
        check(Logic.beam(1.1f, 0.02f) == 0 && Logic.beam(1.1f, 0.5f) == 0);
        check(Logic.beam(0f, 0.99f) >>> 24 < 20);
        int left = Logic.beam(-0.953f, 0.25f), right = Logic.beam(0.953f, 0.25f);
        check((left >> 8 & 0xFF) > (left >> 16 & 0xFF) && (left >> 8 & 0xFF) > (left & 0xFF));
        check((right & 0xFF) > (right >> 16 & 0xFF) && (right & 0xFF) > (right >> 8 & 0xFF));
        // The pull's way back: no bounce at all, as ColorOS's.
        Logic.Spring release = new Logic.Spring(Logic.Spring.PULL);
        release.target = 1f;
        float most = 0f;
        for (int i = 0; i < 120; i++) {
            release.step(1f / 60f);
            most = Math.max(most, release.value);
        }
        check(most <= 1f && release.value == 1f);
        System.out.println("LogicTest ok");
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
}
