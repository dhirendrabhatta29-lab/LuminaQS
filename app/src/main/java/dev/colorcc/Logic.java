package dev.colorcc;

/** Android-free rules, kept apart so LogicTest can run them on a desktop JVM. */
final class Logic {
    static final int OTHER = 0, WIFI = 1, BLUETOOTH = 2, MOBILE_DATA = 3;
    static final int OWNER_UNDECIDED = 0, OWNER_PAGER = 1, OWNER_SHADE = 2;

    private static final float FULLY_OPEN = 0.99f;
    private static final float STAGGER_STEP = 0.038f;
    private static final float STAGGER_SPAN = 0.16f;
    private static final int STAGGER_MAX_ORDER = 21;

    static final int MENU_NONE = 0, MENU_WIFI = 1, MENU_BLUETOOTH = 2, MENU_DATA = 3, MENU_HOTSPOT = 4, MENU_DND = 5,
            MENU_TORCH = 6, MENU_OUTPUT = 7;
    /** Each menu's title, as the name of its word in res/values: shown in the phone's language. */
    static final String[] MENU_WORDS = {"", "wifi", "bluetooth", "mobile_data", "hotspot", "dnd", "torch", "media_output"};

    /** Which ColorOS menu a tile's long press opens. ColorOS's other tiles have none and open their settings. */
    static int menu(String spec) {
        int kind = kind(spec);
        if (kind == WIFI) return MENU_WIFI;
        if (kind == BLUETOOTH) return MENU_BLUETOOTH;
        if (kind == MOBILE_DATA) return MENU_DATA;
        String s = spec.toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("custom(")) return MENU_NONE;
        if (s.contains("hotspot")) return MENU_HOTSPOT;
        if (s.equals("dnd") || s.contains("donotdisturb")) return MENU_DND;
        if (s.contains("flash") || s.equals("torch")) return MENU_TORCH;
        return MENU_NONE;
    }

    // These specs are the exact strings in this build's dex. Exact matches keep custom(...) tiles out.
    static int kind(String spec) {
        if ("wifi".equalsIgnoreCase(spec) || "internet".equalsIgnoreCase(spec)) return WIFI;
        if ("bt".equalsIgnoreCase(spec) || "Bluetooth".equalsIgnoreCase(spec)) return BLUETOOTH;
        if ("cell".equalsIgnoreCase(spec) || "cellular".equalsIgnoreCase(spec) || "mobile_data".equalsIgnoreCase(spec)
                || "MobileData".equalsIgnoreCase(spec)) return MOBILE_DATA;
        return OTHER;
    }

    /** {left, top, right, bottom} of the visible pixels in an 8-bit alpha image, or null when it is empty. */
    static int[] alphaBounds(byte[] alpha, int rowBytes, int width, int height) {
        int left = width, top = height, right = -1, bottom = -1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if ((alpha[y * rowBytes + x] & 255) > 16) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    right = Math.max(right, x);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        return right < 0 ? null : new int[] {left, top, right + 1, bottom + 1};
    }

    static int pages(int tiles, int perPage) {
        return tiles <= 0 ? 1 : (tiles + perPage - 1) / perPage;
    }

    /** Who owns a swipe that started on the tile pager. A page edge hands the swipe to the shade. */
    static int swipeOwner(float dx, float dy, float slop, boolean canGoBack, boolean canGoForward) {
        if (Math.abs(dx) <= slop && Math.abs(dy) <= slop) return OWNER_UNDECIDED;
        if (Math.abs(dy) >= Math.abs(dx)) return OWNER_SHADE;
        return (dx < 0 ? canGoForward : canGoBack) ? OWNER_PAGER : OWNER_SHADE;
    }

    /** The next page in the fling's direction, counted from where the drag already reached. */
    static int pageAfterFling(int scrollX, int pageWidth, float velocity, int pages) {
        double at = scrollX / (double) pageWidth;
        int page = (int) (velocity > 0 ? Math.ceil(at) : Math.floor(at));
        return Math.max(0, Math.min(pages - 1, page));
    }

    static float clamp(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    /**
     * One UI's brightness bar is straight across the screen's own range: SecBrightBarViewModel turns the level to
     * settingslib's gamma over that range and back to linear over 0 to 1, and the two curves cancel. A 2.2 curve
     * here put the slider well above Samsung's at low brightness.
     */
    static float toLinear(float slider, float min, float max) {
        return min + clamp(slider) * (max - min);
    }

    static float toSlider(float linear, float min, float max) {
        return max <= min ? 0f : clamp((linear - min) / (max - min));
    }

    /** With notifications and controls split into pages, the panel exists only on the controls page. */
    static boolean onControlPage(boolean splitEnabled, boolean qsState) {
        return !splitEnabled || qsState;
    }

    /** During a page slide (state 2) the page it would land on decides, so the panel reacts once it passes half way. */
    static boolean controlsPage(int state, int heading, boolean isQsState) {
        if (state == 2 && (heading == 0 || heading == 1)) return heading == 0;
        return isQsState;
    }

    static float revealTarget(float expansion, boolean onControlPage) {
        return onControlPage ? clamp(expansion) : 0f;
    }

    /** Touches are taken only when fully open, so notification swipes always get through otherwise. */
    static boolean takesTouches(float expansion, float reveal) {
        return expansion >= FULLY_OPEN && reveal >= FULLY_OPEN;
    }

    /** Each element starts slightly after the previous one, and all reach 1 when reveal is 1. */
    static float elementTarget(float reveal, int order) {
        return clamp((reveal - Math.min(order, STAGGER_MAX_ORDER) * STAGGER_STEP) / STAGGER_SPAN);
    }

    /** The quickest the opening plays, as times its own pace. */
    private static final float MAX_PACE = 1.5f;

    /**
     * How much quicker the opening plays for how fast the shade opens, in its share per second: a slow pull keeps the
     * opening's own pace and a flick plays it up to MAX_PACE times quicker, so the content keeps up with the finger.
     */
    static float openPace(float sharePerSecond) {
        return 1f + (MAX_PACE - 1f) * clamp((sharePerSecond - 2f) / 6f);
    }

    /** How much of a flick the swipe was, from its pace: 0 for a slow pull, 1 for the quickest. */
    static float flick(float pace) {
        return clamp((pace - 1f) / (MAX_PACE - 1f));
    }

    /** Runs ahead of the shade when opening, so the content is in place before the background finishes. */
    static float openingSequence(float reveal) {
        return Math.min(reveal * 1.5f, 1f);
    }

    /**
     * The quickest the whole opening sequence plays, in seconds at its own pace. Following a flicked shade alone, it
     * ran through in about 170 ms and every element came in within 40 ms of the first: all at once.
     */
    static final float CASCADE_S = 0.25f;

    /** The opening sequence after a frame: where the shade has got to, but no further than the cascade allows. */
    static float cascade(float previous, float wanted, float seconds, float pace) {
        // A frame at most: the first one after a long stop must not jump the whole way.
        return Math.min(wanted, previous + Math.max(0f, Math.min(seconds, 1f / 30f)) * pace / CASCADE_S);
    }

    /** Where a spring that starts at rest at 0 is after t seconds on its way to 1. Underdamped springs only. */
    static float springAt(float[] params, float t) {
        float w = (float) Math.sqrt(params[0]), z = params[1], wd = w * (float) Math.sqrt(1f - z * z);
        return 1f - (float) Math.exp(-z * w * t) * ((float) Math.cos(wd * t) + z * w / wd * (float) Math.sin(wd * t));
    }

    /** Its speed at that moment, in values a second. */
    static float springSpeed(float[] params, float t) {
        float w = (float) Math.sqrt(params[0]), z = params[1], wd = w * (float) Math.sqrt(1f - z * z);
        return (float) Math.exp(-z * w * t) * params[0] / wd * (float) Math.sin(wd * t);
    }

    /** When it first reaches its furthest, and stands still for a moment: a close played back from here starts at rest. */
    static float springPeak(float[] params) {
        float w = (float) Math.sqrt(params[0]);
        return (float) Math.PI / (w * (float) Math.sqrt(1f - params[1] * params[1]));
    }

    /** The moment on the way up to the peak where it is at this value. */
    static float springTimeOf(float[] params, float value) {
        float lo = 0f, hi = springPeak(params);
        for (int i = 0; i < 30; i++) {
            float mid = (lo + hi) / 2f;
            if (springAt(params, mid) < value) lo = mid;
            else hi = mid;
        }
        return (lo + hi) / 2f;
    }

    /** How far the shade must move back before opening turns into closing or the other way round. */
    private static final float TURN = 0.03f;

    /**
     * Whether the panel is closing. A finger dragging the shade wobbles, and switching on every wobble flipped
     * the elements between their opening and closing positions, which are far apart mid-way. The extreme is the
     * furthest the shade got in the current direction.
     */
    static boolean closing(boolean wasClosing, float target, float extreme) {
        if (wasClosing) return !(target >= 1f || target > extreme + TURN);
        return target < extreme - TURN || (target <= 0f && extreme > 0f);
    }

    /**
     * Starts as soon as the shade starts to close, and every element has gone by the time it is a quarter open:
     * long enough to watch them leave one after another, as they came.
     */
    static float closingSequence(float reveal) {
        return clamp((reveal - 0.25f) / 0.72f);
    }

    /**
     * The cards and sliders, each placed on its own: w Wi-Fi, b Bluetooth, m media, l brightness, v volume, s sound
     * modes, d mobile data. The order is the user's, a missing one was removed, and the tiles always follow, as on
     * ColorOS. This is the ColorOS order.
     */
    static final String COMPONENTS = "wbmlvsd";

    /**
     * The tile pages, placed on the same grid as the cards, so cards can go below them and the tiles under any card.
     * Four rows high: exactly three rows of tiles. Always in the layout, never removed.
     */
    static final char TILES = 'g';

    /**
     * Tiles placed one by one among the cards, each by its spec with its column and row on the cards' grid, one per
     * line, and its width and height in cells when made bigger than one. Anything unreadable is left out.
     */
    static java.util.LinkedHashMap<String, int[]> pins(String saved) {
        java.util.LinkedHashMap<String, int[]> out = new java.util.LinkedHashMap<>();
        if (saved == null) return out;
        for (String line : saved.split("\n")) {
            String[] part = line.split("\t");
            if ((part.length != 3 && part.length != 5) || part[0].isEmpty()) continue;
            try {
                int col = Integer.parseInt(part[1]), row = Integer.parseInt(part[2]);
                int w = part.length == 5 ? Integer.parseInt(part[3]) : 1, h = part.length == 5 ? Integer.parseInt(part[4]) : 1;
                int[] f = fit(PIN, w, h);
                if (col >= 0 && col + w <= 4 && row >= 0 && f[0] == w && f[1] == h) {
                    out.put(part[0], w == 1 && h == 1 ? new int[] {col, row} : new int[] {col, row, w, h});
                }
            } catch (NumberFormatException ignored) {
                // Left out.
            }
        }
        return out;
    }

    static String encodePins(java.util.Map<String, int[]> pins) {
        StringBuilder out = new StringBuilder();
        for (java.util.Map.Entry<String, int[]> e : pins.entrySet()) {
            if (out.length() > 0) out.append('\n');
            out.append(e.getKey()).append('\t').append(e.getValue()[0]).append('\t').append(e.getValue()[1]);
            int[] size = pinSize(e.getValue());
            if (size[0] != 1 || size[1] != 1) out.append('\t').append(size[0]).append('\t').append(size[1]);
        }
        return out.toString();
    }

    /**
     * The glass adjustments, a row per look, each a multiplier: from their saved form, numbers split by commas, row
     * after row. All 1, as designed, where nothing is saved or what is saved does not read as a whole table.
     */
    static float[][] tunes(String saved, int rows, int cols) {
        float[][] out = new float[rows][cols];
        for (float[] row : out) java.util.Arrays.fill(row, 1f);
        if (saved == null) return out;
        String[] part = saved.split(",");
        if (part.length != rows * cols) return out;
        float[][] read = new float[rows][cols];
        try {
            for (int i = 0; i < part.length; i++) {
                float v = Float.parseFloat(part[i]);
                if (Float.isNaN(v) || Float.isInfinite(v)) return out;
                read[i / cols][i % cols] = v;
            }
        } catch (NumberFormatException e) {
            return out;
        }
        return read;
    }

    static String encodeTunes(float[][] tunes) {
        StringBuilder out = new StringBuilder();
        for (float[] row : tunes) {
            for (float v : row) out.append(out.length() == 0 ? "" : ",").append(v);
        }
        return out.toString();
    }

    /** A tile among the cards: its letter in the editor, sized as a card is, one cell up to the width and two rows. */
    static final char PIN = 'p';

    /** A pinned tile's width and height in cells: one by one unless it was made bigger. */
    static int[] pinSize(int[] pin) {
        return pin != null && pin.length >= 4 ? new int[] {pin[2], pin[3]} : new int[] {1, 1};
    }

    /** A layout saved before the tiles could move, with them added below everything, as they always were. */
    static String[] withTiles(String order, String saved) {
        if (order.indexOf(TILES) >= 0) return new String[] {order, saved};
        int[][] size = sizes(saved, order);
        int[][] at = spots(saved, order, 4);
        int[][] all = java.util.Arrays.copyOf(at, at.length + 1);
        all[at.length] = new int[] {0, rows(at, size[1])};
        int[][] grown = {java.util.Arrays.copyOf(size[0], at.length + 1), java.util.Arrays.copyOf(size[1], at.length + 1)};
        grown[0][at.length] = spanW(TILES);
        grown[1][at.length] = spanH(TILES);
        return new String[] {order + TILES, encode(all, grown)};
    }

    /**
     * The saved order, checked. A letter in upper case is that component at its other size (see {@link #spanW}).
     * Up to v0.63 whole rows were saved instead: c Wi-Fi and Bluetooth, m media and the sliders, r sound modes and
     * mobile data, upper case for a row with its halves swapped, and always a t for the tiles, which no new order
     * has. Anything else falls back to the ColorOS order.
     */
    static String layout(String saved) {
        if (saved == null) return COMPONENTS;
        if (saved.indexOf('t') >= 0) {
            StringBuilder rows = new StringBuilder();
            for (char c : saved.toCharArray()) {
                int at = "cCmMrRt".indexOf(c);
                if (at < 0) return COMPONENTS;
                rows.append(new String[] {"wb", "bw", "mlv", "lvm", "sd", "ds", ""}[at]);
            }
            saved = rows.toString();
        }
        StringBuilder out = new StringBuilder();
        StringBuilder seen = new StringBuilder();
        for (char c : saved.toCharArray()) {
            char id = Character.toLowerCase(c);
            if ((COMPONENTS.indexOf(id) < 0 && id != TILES) || seen.indexOf(String.valueOf(id)) >= 0) return COMPONENTS;
            seen.append(id);
            out.append(c);
        }
        return out.toString();
    }

    /** The next size a tap on the corner gives: one column wider, then back to the narrowest one row taller. */
    static int[] nextSize(char component, int wide, int tall) {
        int[] k = limits(component);
        if (wide < k[1]) return fit(component, wide + 1, tall);
        return fit(component, k[0], tall < k[3] ? tall + 1 : k[2]);
    }

    /**
     * Columns a component takes on the panel's grid of four. Each has two sizes, as iOS lets a control grow or
     * shrink: a card is half the width or one cell, media half or the whole width, a slider a quarter or a half,
     * and the sound modes half or the whole width.
     */
    static int spanW(char component) {
        switch (component) {
            case 'l': case 'v': case 'W': case 'B': case 'D': return 1;
            case 'M': case 'S': case TILES: return 4;
            default: return 2;
        }
    }

    /** Rows a component takes: media and the sliders are as tall as two cards and the gap between them. */
    static int spanH(char component) {
        char id = Character.toLowerCase(component);
        return id == TILES ? 4 : id == 'm' || id == 'l' || id == 'v' ? 2 : 1;
    }

    /**
     * How far content follows a finger pulling it past its end: less and less, never past the limit, as iOS's
     * rubber band. Both in pixels.
     */
    static float rubber(float pull, float limit) {
        // Follows three quarters of the finger at first, so the pull feels light, then gives less and less.
        return pull <= 0f ? 0f : pull * limit * 0.75f / (limit + 0.75f * pull);
    }

    /**
     * Where each item goes, in order, as {column, row}: each takes the first gap it fits, top to bottom and left to
     * right. Two-wide items start on an even column, so they line up with the halves of the panel.
     */
    static int[][] place(int[] wide, int[] tall, int columns) {
        int[][] at = new int[wide.length][];
        java.util.List<boolean[]> used = new java.util.ArrayList<>();
        for (int i = 0; i < wide.length; i++) {
            int w = Math.max(1, Math.min(wide[i], columns)), h = Math.max(1, tall[i]);
            int step = w == 2 ? 2 : 1;
            for (int row = 0; at[i] == null; row++) {
                for (int col = 0; col + w <= columns && at[i] == null; col += step) {
                    if (!free(used, col, row, w, h)) continue;
                    for (int r = row; r < row + h; r++) {
                        while (used.size() <= r) used.add(new boolean[columns]);
                        for (int c = col; c < col + w; c++) used.get(r)[c] = true;
                    }
                    at[i] = new int[] {col, row};
                }
            }
        }
        return at;
    }

    private static boolean free(java.util.List<boolean[]> used, int col, int row, int w, int h) {
        for (int r = row; r < row + h && r < used.size(); r++) {
            for (int c = col; c < col + w; c++) {
                if (used.get(r)[c]) return false;
            }
        }
        return true;
    }

    /** How much nearer, in cells, another place must be before a dragged item moves there. */
    private static final float DROP_MARGIN = 0.3f;

    /**
     * Where a dragged tile belongs in the order: the cell nearest its centre, given in cells. That cell must also be
     * clearly nearer than its own, so a tile held still never flips back and forth.
     */
    static int dropIndex(int count, int from, float heldCol, float heldRow, int columns) {
        float stay = 0f, best = Float.MAX_VALUE;
        int to = from;
        for (int i = 0; i < count; i++) {
            float d = (float) Math.hypot(i % columns + 0.5f - heldCol, i / columns + 0.5f - heldRow);
            if (i == from) stay = d;
            if (d < best) {
                best = d;
                to = i;
            }
        }
        return stay - best > DROP_MARGIN ? to : from;
    }

    /**
     * The cell a held card's corner is over, along one axis, from 0 to max in steps: it changes only once another
     * cell is clearly nearer, so a card held on a border never flips back and forth.
     */
    static int snap(float held, int current, int max, int step) {
        int near = Math.max(0, Math.min(max, Math.round(held / step) * step));
        return Math.abs(held - current) > step / 2f + DROP_MARGIN ? near : current;
    }

    /**
     * Cards and sliders go where they are put, gaps and all, as on iOS: one put at a cell takes it, whatever it
     * would cover moves to the free place nearest where it was, and the rest stay. The others start from home, where
     * they were as the drag began, so they come back once the held card moves on.
     */
    static int[][] shove(int[] wide, int[] tall, int[][] home, int moved, int col, int row, int columns) {
        int[][] at = new int[home.length][];
        at[moved] = new int[] {col, row};
        for (int i = 0; i < home.length; i++) {
            if (i != moved && clear(wide, tall, at, i, home[i][0], home[i][1])) at[i] = home[i];
        }
        for (int i = 0; i < home.length; i++) {
            if (at[i] == null) at[i] = nearest(wide, tall, at, i, home[i], columns);
        }
        return at;
    }

    /** The free place for item i nearest a cell, two-wide items on even columns. Below everything is always free. */
    static int[] nearest(int[] wide, int[] tall, int[][] at, int i, int[] from, int columns) {
        int bottom = 0;
        for (int j = 0; j < at.length; j++) {
            if (at[j] != null && j != i) bottom = Math.max(bottom, at[j][1] + tall[j]);
        }
        int[] best = null;
        double far = Double.MAX_VALUE;
        for (int row = 0; row <= bottom; row++) {
            for (int col = 0; col + wide[i] <= columns; col += wide[i] == 2 ? 2 : 1) {
                double d = Math.hypot(col - from[0], row - from[1]);
                if (d < far && clear(wide, tall, at, i, col, row)) {
                    far = d;
                    best = new int[] {col, row};
                }
            }
        }
        return best;
    }

    /** Whether item i at that cell covers none of the others placed so far; null ones are not placed yet. */
    private static boolean clear(int[] wide, int[] tall, int[][] at, int i, int col, int row) {
        for (int j = 0; j < at.length; j++) {
            if (j == i || at[j] == null) continue;
            if (col < at[j][0] + wide[j] && at[j][0] < col + wide[i]
                    && row < at[j][1] + tall[j] && at[j][1] < row + tall[i]) return false;
        }
        return true;
    }

    /**
     * Cards and the tiles put among them closed up together, the tile pages' row moving with them: the places, then
     * {0, the pages' row}. Closed up apart, a row only an added tile took counted as empty, the cards rose into it, and
     * the tile went to the nearest free cell, down by the pages, wherever it had been put.
     */
    static int[][] liftWith(int[][] at, int[] tall, int tilesRow) {
        int n = at.length;
        int[][] all = java.util.Arrays.copyOf(at, n + 1);
        all[n] = new int[] {0, Math.min(tilesRow, rows(at, tall))};
        // Of no height: the pages' row keeps no row from closing.
        return lift(all, java.util.Arrays.copyOf(tall, n + 1));
    }

    /** The same places with every empty row taken out, so no blank band is left across the panel. */
    static int[][] lift(int[][] at, int[] tall) {
        int[][] out = new int[at.length][];
        for (int i = 0; i < at.length; i++) out[i] = at[i].clone();
        for (int r = rows(at, tall) - 1; r >= 0; r--) {
            boolean empty = true;
            for (int i = 0; i < at.length; i++) empty &= r < at[i][1] || r >= at[i][1] + tall[i];
            if (!empty) continue;
            for (int i = 0; i < at.length; i++) {
                if (at[i][1] > r) out[i][1]--;
            }
        }
        return out;
    }

    /**
     * Where each component of an order sits, as {column, row}: as saved, two base-36 digits each, or packed in order
     * by {@link #place} for a layout saved before v0.69, or places that do not fit its components.
     */
    static int[][] spots(String saved, String order, int columns) {
        int[][] span = sizes(saved, order);
        int n = order.length();
        // Two characters each before sizes were free, four now: column, row, width, height.
        int per = saved == null ? 0 : saved.length() == 4 * n ? 4 : saved.length() == 2 * n ? 2 : 0;
        if (per == 0) return place(span[0], span[1], columns);
        // The tile pages' place is only the row they go in at, between the cards, so they cover none of them.
        int[] tall = span[1].clone();
        int tiles = order.indexOf(TILES);
        if (tiles >= 0) tall[tiles] = 0;
        int[][] at = new int[n][];
        for (int i = 0; i < n; i++) {
            int col = Character.digit(saved.charAt(per * i), 36), row = Character.digit(saved.charAt(per * i + 1), 36);
            if (col < 0 || row < 0 || col + span[0][i] > columns || !clear(span[0], tall, at, i, col, row)) {
                return place(span[0], span[1], columns);
            }
            at[i] = new int[] {col, row};
        }
        return at;
    }

    /** Places and sizes as {@link #spots} and {@link #sizes} read them back. */
    static String encode(int[][] at, int[][] size) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < at.length; i++) {
            out.append(Character.forDigit(at[i][0], 36)).append(Character.forDigit(at[i][1], 36))
                    .append(Character.forDigit(size[0][i], 36)).append(Character.forDigit(size[1][i], 36));
        }
        return out.toString();
    }

    /**
     * The sizes a component may take, as {fewest columns, most columns, fewest rows, most rows}, so the editor
     * resizes freely, as One UI, iOS and ColorOS do: a card is one cell up to the full width and two rows, media at
     * least two by two, a slider anything but a single cell, upright or across, and the sound modes one row.
     */
    static int[] limits(char component) {
        return FreeformLayoutHelper.limits(component);
    }

    /** The nearest size within a component's limits. */
    static int[] fit(char component, int wide, int tall) {
        int[] k = limits(component);
        int w = Math.max(k[0], Math.min(k[1], wide)), h = Math.max(k[2], Math.min(k[3], tall));
        char id = Character.toLowerCase(component);
        // A slider in one cell has no room to slide.
        if ((id == 'l' || id == 'v') && w == 1 && h == 1) h = 2;
        return new int[] {w, h};
    }

    /** Each component's size as {widths, heights}: saved with its place, or else from its letter's case. */
    static int[][] sizes(String saved, String order) {
        int[][] out = spans(order);
        int n = order.length();
        if (saved == null || saved.length() != 4 * n) return out;
        for (int i = 0; i < n; i++) {
            int w = Character.digit(saved.charAt(4 * i + 2), 36), h = Character.digit(saved.charAt(4 * i + 3), 36);
            int[] f = fit(order.charAt(i), w, h);
            if (f[0] != w || f[1] != h) return spans(order);
            out[0][i] = w;
            out[1][i] = h;
        }
        return out;
    }

    /**
     * One pixel of the torch's beam, as ColorOS's: a balloon of warm light, narrow at the lens, widest under halfway
     * up and soft at the top, white-hot just over the lens, with colours along its lower sides as light split by a
     * lens, yellow to green on the left and blue to violet on the right. x runs -1 to 1 across, y from 0 at the lens
     * to 1 at the top. ARGB, not premultiplied.
     */
    static int beam(float x, float y) {
        float widest = 0.42f;
        float wide = y < widest ? 0.15f + 0.85f * (1f - cube(1f - y / widest))
                : (float) Math.sqrt(Math.max(0f, 1f - sq((y - widest) / (1f - widest))));
        float e = wide < 1e-3f ? 2f : Math.abs(x) / wide;
        // Crisp low down, where the colours are, and soft toward the top, where it thins to a haze over the glass.
        float soft = 0.15f + 0.45f * smooth(0.2f, 0.9f, y);
        float body = (1f - smooth(1f - soft, 1f, e)) * 0.92f * (float) Math.exp(-sq(Math.max(0f, y - 0.1f) / 0.38f));
        // Kept inside the light: spilling past it, it showed the edges of the picture as a faint box.
        float core = (float) Math.exp(-(sq(x / 0.75f) + sq((y - 0.08f) / 0.22f))) * (1f - smooth(0.8f, 1.05f, e));
        // The colours: a thin band just outside the light's edge, low down.
        float t = (e - 0.92f) / 0.16f;
        float fringe = t <= 0f || t >= 1f ? 0f
                : (float) Math.sin(Math.PI * t) * smooth(0.03f, 0.1f, y) * (1f - smooth(0.22f, 0.4f, y)) * (1f - core);
        float a = Math.min(1f, Math.max(Math.max(body, core), fringe * 0.55f));
        if (a <= 0.002f) return 0;
        int tint = hue(x < 0f ? 50f + 130f * t : 190f + 90f * t, 0.55f);
        // White low down, warmer as it rises, turned to the fringe's colour where it shows.
        float warmth = smooth(0.05f, 0.5f, y) * (1f - core);
        int rgb = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            float warm = 255f - (shift == 16 ? 0f : shift == 8 ? 18f : 34f) * warmth;
            rgb = rgb << 8 | Math.round(warm + ((tint >> shift & 0xFF) - warm) * fringe * 0.9f);
        }
        return Math.round(a * 255f) << 24 | rgb;
    }

    /** A colour of this hue, in degrees, and saturation, at full brightness: RGB, no alpha. */
    private static int hue(float h, float s) {
        int rgb = 0;
        for (int n = 5; n >= 1; n -= 2) {
            float k = (n + h / 60f) % 6f;
            rgb = rgb << 8 | Math.round(255f * (1f - s * Math.max(0f, Math.min(Math.min(k, 4f - k), 1f))));
        }
        return rgb;
    }

    private static float smooth(float from, float to, float v) {
        float t = clamp((v - from) / (to - from));
        return t * t * (3f - 2f * t);
    }

    private static float sq(float v) { return v * v; }
    private static float cube(float v) { return v * v * v; }

    /** How sharp a picture is: the mean step in green between neighbours along each row, 0 for a plain colour. */
    /** Blurs ARGB pixels in place with a 1 2 1 kernel across and then down, edges held. */
    static void smooth(int[] px, int w, int h) {
        int[] tmp = new int[px.length];
        for (int pass = 0; pass < 2; pass++) {
            int[] from = pass == 0 ? px : tmp, to = pass == 0 ? tmp : px;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    int a = pass == 0 ? y * w + Math.max(0, x - 1) : Math.max(0, y - 1) * w + x;
                    int b = pass == 0 ? y * w + Math.min(w - 1, x + 1) : Math.min(h - 1, y + 1) * w + x;
                    int out = 0;
                    for (int shift = 0; shift < 32; shift += 8) {
                        int c = ((from[a] >>> shift & 0xFF) + 2 * (from[i] >>> shift & 0xFF) + (from[b] >>> shift & 0xFF) + 2) / 4;
                        out |= c << shift;
                    }
                    to[i] = out;
                }
            }
        }
    }

    static float detail(int[] argb, int width) {
        long sum = 0;
        int steps = 0;
        for (int i = 1; i < argb.length; i++) {
            if (i % width == 0) continue;
            sum += Math.abs(((argb[i] >> 8) & 0xFF) - ((argb[i - 1] >> 8) & 0xFF));
            steps++;
        }
        return steps == 0 ? 0f : sum / (float) steps;
    }

    /**
     * The seek bar's colour from the artwork's tones: the most colourful one, made bright enough to glow and kept
     * clearly coloured, its hue unchanged, as the reference player tints its bar pink from a pink cover. A grey
     * cover gives white.
     */
    static int seekColor(int[] tones) {
        int best = 0;
        int bestChroma = 24;
        for (int t : tones) {
            int r = (t >> 16) & 0xFF, g = (t >> 8) & 0xFF, b = t & 0xFF;
            int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            if (chroma > bestChroma) {
                bestChroma = chroma;
                best = t;
            }
        }
        if (best == 0) return 0xFFFFFFFF;
        float r = (best >> 16) & 0xFF, g = (best >> 8) & 0xFF, b = best & 0xFF;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        // Full brightness, and colour between pale and loud, as each channel keeps its place between the others.
        float s = Math.max(0.45f, Math.min(0.65f, (max - min) / max));
        int nr = Math.round(255f * (1f - s * (max - r) / (max - min)));
        int ng = Math.round(255f * (1f - s * (max - g) / (max - min)));
        int nb = Math.round(255f * (1f - s * (max - b) / (max - min)));
        return 0xFF000000 | nr << 16 | ng << 8 | nb;
    }

    /** How many rows placed items fill. */
    /**
     * The row of the cards' grid the tile pages go in at: the one asked for, kept within the cards, and moved down past
     * any card that would cross it, so the pages never cut through a card two rows high.
     */
    static int tilesRow(int[][] at, int[] tall, int wanted) {
        int row = Math.max(0, Math.min(wanted, rows(at, tall)));
        for (boolean moved = true; moved; ) {
            moved = false;
            for (int i = 0; i < at.length; i++) {
                if (at[i][1] < row && at[i][1] + tall[i] > row) {
                    row = at[i][1] + tall[i];
                    moved = true;
                }
            }
        }
        return row;
    }

    /** The places with everything from a row down moved down by some rows, as the tile pages make room there. */
    static int[][] below(int[][] at, int from, int by) {
        int[][] out = new int[at.length][];
        for (int i = 0; i < at.length; i++) out[i] = at[i][1] >= from ? new int[] {at[i][0], at[i][1] + by} : at[i].clone();
        return out;
    }

    /** The editor's blur choice in one of the blur tables: past Strong it is Custom, Normal's times the custom strength. */
    static float level(float[] table, int choice, float custom) {
        return choice < table.length ? table[choice] : table[1] * custom;
    }

    static int rows(int[][] at, int[] tall) {
        int rows = 0;
        for (int i = 0; i < at.length; i++) rows = Math.max(rows, at[i][1] + tall[i]);
        return rows;
    }

    /** The column widths and row heights of each component in a saved order, for {@link #place}. */
    static int[][] spans(String order) {
        int[][] out = new int[2][order.length()];
        for (int i = 0; i < order.length(); i++) {
            out[0][i] = spanW(order.charAt(i));
            out[1][i] = spanH(order.charAt(i));
        }
        return out;
    }

    // Tile icon animations, played on the glyph itself as a tile turns on or off, as ColorOS does.
    static final int FX_POP = 0;
    static final int FX_FLICKER = 1;
    static final int FX_FLY = 2;
    static final int FX_SPIN = 3;
    static final int FX_DROP = 4;
    static final int FX_SWING = 5;
    static final int FX_PULSE = 6;
    static final int FX_GROW = 7;
    static final int FX_FLIP = 8;
    static final int FX_BOB = 9;
    static final int FX_TURN = 10;
    static final int FX_FILL = 11;
    static final int FX_SHUTTER = 12;
    static final int FX_SHAKE = 13;
    static final int FX_JUMP = 14;

    /** What a tile's glyph does when it is toggled, matched on its spec. Earlier checks win. */
    static int effect(String spec) {
        if (spec == null) return FX_POP;
        String s = spec.toLowerCase(java.util.Locale.ROOT);
        if (has(s, "flashlight", "torch")) return FX_FLICKER;
        if (has(s, "airplane", "aeroplane", "flight")) return FX_FLY;
        if (has(s, "rotat")) return FX_SPIN;
        if (has(s, "location", "gps")) return FX_DROP;
        // Before the signal tiles: Google Wallet's spec holds "nfc".
        if (has(s, "wallet", "pay", "home", "device", "multi", "font", "link", "dex")) return FX_JUMP;
        if (has(s, "hotspot", "tether", "nfc", "share", "nearby", "cast", "smartview", "mirror")) return FX_PULSE;
        if (has(s, "wifi", "internet")) return FX_GROW;
        if (has(s, "bluetooth") || s.equals("bt")) return FX_FLIP;
        if (has(s, "data", "cell")) return FX_BOB;
        if (has(s, "dark", "uimode", "invert", "sync")) return FX_TURN;
        if (has(s, "dnd", "disturb", "zen", "night", "bluelight", "eye", "sleep", "bedtime")) return FX_SWING;
        if (has(s, "power", "battery", "saver")) return FX_FILL;
        if (has(s, "record", "screenshot", "capture", "camera", "qr")) return FX_SHUTTER;
        if (has(s, "sound", "vibrat", "mute", "alarm", "ringer")) return FX_SHAKE;
        return FX_POP;
    }

    /**
     * The colour of a tile's glyph when on, as ColorOS gives each its own, read off a ColorOS screenshot. Mobile data
     * is ColorOS's green; the other connections, the hotspot among them, keep the blue of the Wi-Fi and Bluetooth cards.
     */
    static int accent(String spec, int fallback) {
        if (spec == null) return fallback;
        if (kind(spec) == MOBILE_DATA) return DATA_GREEN;
        String s = spec.toLowerCase(java.util.Locale.ROOT);
        if (has(s, "flashlight", "torch", "dnd", "disturb", "zen", "sleep", "bedtime")) return 0xFF4E36FC;
        if (has(s, "airplane", "aeroplane", "flight")) return 0xFFFE7500;
        if (has(s, "rotat", "sound", "vibrat", "mute", "record")) return 0xFFDD1B0F;
        if (has(s, "power", "battery", "saver", "eye", "bluelight")) return 0xFFF1B40E;
        return fallback;
    }

    /** ColorOS's green for mobile data's arrows. */
    static final int DATA_GREEN = 0xFF1FAF55;

    private static boolean has(String s, String... parts) {
        for (String p : parts) {
            if (s.contains(p)) return true;
        }
        return false;
    }

    /**
     * Two colours for the media card, as ColorOS tints it with the artwork: the averages of the top-left and the
     * bottom-right half of an artwork shrunk to size x size, each toned by {@link #tone}.
     */
    static int[] artTones(int[] pixels, int size) {
        long[] sum = new long[6];
        int[] count = new int[2];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int c = pixels[y * size + x];
                int half = x + y < size ? 0 : 1;
                sum[half * 3] += (c >> 16) & 0xFF;
                sum[half * 3 + 1] += (c >> 8) & 0xFF;
                sum[half * 3 + 2] += c & 0xFF;
                count[half]++;
            }
        }
        int[] out = new int[2];
        for (int h = 0; h < 2; h++) {
            int n = Math.max(1, count[h]);
            out[h] = tone(sum[h * 3] / (float) n, sum[h * 3 + 1] / (float) n, sum[h * 3 + 2] / (float) n);
        }
        return out;
    }

    /** A little more saturated and brought to a mid-dark level, so white text stays readable on it. */
    static int tone(float r, float g, float b) {
        float lum = 0.299f * r + 0.587f * g + 0.114f * b;
        float[] c = {lum + (r - lum) * 1.35f, lum + (g - lum) * 1.35f, lum + (b - lum) * 1.35f};
        float max = Math.max(1f, Math.max(c[0], Math.max(c[1], c[2])));
        float k = Math.min(TONE_PEAK / max, 1.6f);
        int out = 0xFF000000;
        for (int i = 0; i < 3; i++) out |= Math.round(Math.max(0f, Math.min(255f, c[i] * k))) << (16 - 8 * i);
        return out;
    }

    private static final float TONE_PEAK = 140f;

    /** Media time as the players show it: 3:07, or 1:02:05 past an hour. */
    static String clock(long ms) {
        long s = Math.max(0L, ms) / 1000;
        long h = s / 3600, m = s / 60 % 60, sec = s % 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(java.util.Locale.ROOT, "%d:%02d", m, sec);
    }

    /** Ringer pill position: 0 sound, 1 vibrate, 2 silent. */
    static int thumb(int ringerMode) {
        return ringerMode == 2 ? 0 : ringerMode == 1 ? 1 : 2;
    }

    /** Damped spring integrated in fixed sub-steps, so the motion is the same at 60 and 120 Hz. */
    static final class Spring {
        /** {stiffness, damping ratio}. */
        static final float[] BOUNCY = {380f, 0.62f};
        static final float[] SNAPPY = {700f, 0.85f};
        static final float[] PRESS = {600f, 0.55f};
        /** A finger going down: there in about 60 ms with no overshoot, so the press answers at once and holds still. */
        static final float[] PRESS_IN = {900f, 1f};
        /** The finger lifting: back up with a little give past its size, as something springy lets go. */
        static final float[] PRESS_OUT = {420f, 0.55f};
        static final float[] REVEAL = {380f, 0.68f};
        /**
         * Each element of the panel coming in as it opens: quick to show, since the cascade now spaces them out, and
         * damped enough that it eases in with a soft landing instead of a quick bounce. At 170 it lagged the shade.
         */
        static final float[] OPEN = {360f, 0.82f};
        /**
         * The panel's give when pulled past open, and its way back: as ColorOS's, which eases back with no bounce at all,
         * halving its distance about every 90 ms. Fitted to its video, frame by frame.
         */
        static final float[] PULL = of(0.37f, -0.15f);
        /**
         * A menu or the large player growing out of what was held: full size in about 210 ms with a 4% overshoot. Its
         * close plays this same curve backwards from the overshoot, so leaving is the opening reversed.
         */
        static final float[] MENU = {260f, 0.72f};

        /** A spring given as ColorOS gives them: the time one swing takes, in seconds, and how much it bounces. */
        static float[] of(float response, float bounce) {
            float w = (float) (2 * Math.PI / response);
            return new float[] {w * w, 1f - bounce};
        }
        /** Barely damped, so a kick rings on like a swinging bell. */
        static final float[] SWING = {420f, 0.12f};
        /** Fast and barely damped, so a kick reads as a phone buzzing. */
        static final float[] BUZZ = {2400f, 0.07f};
        /** Tile pages: quick to land, carrying the fling, with a slight give at the end. At 320 it felt slow. */
        static final float[] PAGE = of(0.28f, 0.12f);
        /** Slow enough to watch the "on" colour spread, with no overshoot. */
        static final float[] FLOOD = {140f, 1f};
        /** Loose, so the slider's liquid surface keeps wobbling after the finger stops. */
        static final float[] SLOSH = {170f, 0.35f};
        /** A kicked glyph swings or bobs a few times and settles, like a toy on a spring. */
        static final float[] WOBBLE = {300f, 0.3f};
        /** Quick and loose, so a kick reads as a shake. */
        static final float[] JITTER = {900f, 0.15f};

        private static final float MAX_DT = 1f / 30f;
        private static final float SUB_STEP = 1f / 240f;

        private float stiffness;
        private float damping;
        float value;
        float velocity;
        float target;

        Spring(float[] params) {
            tune(params);
        }

        void tune(float[] params) {
            stiffness = params[0];
            damping = 2f * params[1] * (float) Math.sqrt(stiffness);
        }

        /** Returns true once settled, with value exactly on target. */
        boolean step(float dt) {
            float left = Math.min(dt, MAX_DT);
            while (left > 0f) {
                float h = Math.min(left, SUB_STEP);
                velocity += (stiffness * (target - value) - damping * velocity) * h;
                value += velocity * h;
                left -= h;
            }
            if (Math.abs(target - value) < 0.0015f && Math.abs(velocity) < 0.02f) {
                value = target;
                velocity = 0f;
                return true;
            }
            return false;
        }
    }

    /** How much a thing stretches along its travel at this speed, whichever way it goes, up to max. */
    static float stretch(float speed, float gain, float max) {
        return Math.min(max, Math.abs(speed) * gain);
    }

    private Logic() {}
}
