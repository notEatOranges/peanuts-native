package dev.nxnative.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Arrays;

/**
 * The on-screen controls over the game's SurfaceView: a virtual Pro Controller drawn by the launcher and driven by the host. The view lays the controls out in dp around
 * the letterboxed 16:9 picture, hands the layout to the host (nxhost_touch_controls_set) and passes every touch on (nxhost_input_touch); the host decides what each touch
 * drives, a control (its buttons and sticks go to the game as the handheld controller, dm_input_set) or the game's touchscreen, so a touch on a control never reaches the
 * touchscreen. The view reads back what each control holds to draw it and to give a haptic tick on each press.
 * The small button at the top centre (faint, its touch area larger than its drawing) shows or hides the controls; holding it opens the in-game panel. Settings ›
 * Show / hide button (and the panel's controls rows) turns it off: the controls then always show (in Auto, while no gamepad is connected). They hide by themselves
 * while a gamepad is connected and come back when the last one goes.
 * The "虚拟按键" setting (Settings, the in-game panel; for every game): Auto (the default) draws nothing while a gamepad is connected, not even the show /
 * hide button or the panel's handle (Back or the gamepad's Home button opens the panel), and everything comes back when the last one goes; On keeps them with a gamepad
 * too; Off never draws them, and every touch is the game's touchscreen.
 */
final class TouchControls extends View {
    // DM_BTN_* (dm/host/dm_input.h, nn::hid::NpadButton order)
    private static final long A = 1, B = 1 << 1, X = 1 << 2, Y = 1 << 3, LS = 1 << 4, RS = 1 << 5, L = 1 << 6, R = 1 << 7, ZL = 1 << 8, ZR = 1 << 9,
            PLUS = 1 << 10, MINUS = 1 << 11, LEFT = 1 << 12, UP = 1 << 13, RIGHT = 1 << 14, DOWN = 1 << 15;
    private static final int BUTTON = 0, STICK = 1, DPAD = 2, STICK_DYNAMIC = 3, MAX = 24;   // input_map.h NXT_*, NXT_MAX
    private static final int SHAPE_ROUND = 0, SHAPE_SHOULDER = 1;

    private final boolean input;   // the host takes touches (nxhost_input_touch)
    private SharedPreferences prefs() { return Prefs.open(getContext(), "touch_controls"); }   // read again when the other process wrote it (Prefs.open)
    private boolean available;     // the host takes a layout (nxhost_touch_controls_set): the controls can be drawn
    private boolean shown = true, gamepad;
    private boolean button = true;   // the show / hide button is there (toggleButton): without it the controls are never hidden by it
    private int mode = MODE_AUTO;   // the "虚拟按键" setting (setMode)
    private float opacity, scale;
    private boolean haptics;

    // The layout in pixels, as the host has it
    private int n;
    private final int[] kind = new int[MAX], stick = new int[MAX], shape = new int[MAX];
    private final long[] buttons = new long[MAX];
    private final float[] cx = new float[MAX], cy = new float[MAX], r = new float[MAX];
    /** What a floating stick is DRAWN at: its grab radius is deliberately bigger than the stick (a thumb does not aim), so the two are kept apart — the grab
     *  zone is how far from the stick a touch still takes it, the drawn size is what the player sees */
    private final float[] drawn = new float[MAX];
    /** Where the automatic layout puts each control, before the user's moves */
    private final float[] layoutX = new float[MAX], layoutY = new float[MAX];
    /** A floating stick's live centre (where the thumb landed) and whether one is down, per stick (0 left, 1 right): both sticks float, as on a phone game,
     *  so each needs its own finger, its own centre and its own drawn ring */
    private final float[] dynCx = new float[2], dynCy = new float[2];
    private final boolean[] dynHeld = new boolean[2];
    private final int[] dynId = new int[] {-1, -1}, dynK = new int[] {-1, -1};   // the pointer on each floating stick, and which control it is
    /** 点按锁定: a button that stays held with no finger on it — ZL (the shield) and ZR (the bow) — so the same thumb can walk the stick or turn the camera
     *  while the guard is up. A short touch on the button flips it; the host holds the button between taps (nxin_touch_latch) */
    private final boolean[] latched = new boolean[MAX];
    private int tapId = -1, tapCtl = -1;
    private long tapNs;
    private float tapX, tapY;
    private static final long TAP_MS = 280;   // longer than this, or a drag further than TAP_SLOP, and it was a press, not a tap
    private final String[] label = new String[MAX];
    private float tx, ty, tr;      // the show / hide button
    private float picX, picY, picW = 1, picH = 1;   // the game's picture in the view, normalized

    // The user's layout, one per screen shape (prof: the view's size in steps of 40 units, so a foldable's two screens keep one each): each group (the left stick with L3,
    // the D-pad, the face buttons, the right stick with R3, the left and the right shoulders with − / +) moved by (gdx, gdy) units and scaled by gsc around its centre,
    // and where the picture sits in the free space (placeX, placeY: 0 left / top, 0.5 centred, 1 right / bottom; nxhost_picture_place)
    private static final int GROUPS = 6;
    private static final String[] GROUP_NAME = {"左摇杆", "D-pad", "A B X Y", "右摇杆", "ZL L −", "ZR R +"};
    private String prof;
    private final float[] gdx = new float[GROUPS], gdy = new float[GROUPS], gsc = new float[GROUPS];
    private float placeX = 0.5f, placeY = 0.5f;
    private boolean stretch;   // the replay stretches the picture over the whole view (DM_VK_STRETCH)
    private int pictureSize = PictureFit.SIZE_MAX;   // the picture's share of its fitted or stretched size (DM_VK_PICTURE_SIZE), %
    /** Stretch to screen and the picture size (GameActivity: from the game's environment at start, and the in-game panel's Picture rows while it runs, which send the
     *  host the same values): touches map to the rectangle the present draws (PictureFit.rect) */
    private float aspect = 16f / 9f;   // the picture's shape when fitted (DM_VK_PICTURE_ASPECT: 4:3 with Game settings › Aspect ratio 4:3)
    void setAspect(float a) { if (a > 0 && a != aspect) { aspect = a; layout(getWidth(), getHeight()); invalidate(); } }
    void setPicture(boolean on, int sizePct) {
        int sz = PictureFit.size(sizePct);
        if (stretch == on && pictureSize == sz) return;
        stretch = on; pictureSize = sz;
        layout(getWidth(), getHeight()); invalidate();
    }
    private final RectF[] gbox = new RectF[GROUPS];
    // The layout editor (startEditLayout): touches move the groups and the picture instead of going to the host
    private boolean editing;
    private int dragG = -1, dragId = -1, pinchId = -1;   // dragG: a group, GROUPS for the picture
    private float lastX, lastY, pinchD0, pinchS0;
    private final RectF[] tool = new RectF[5];   // the editor's buttons: Top, Centre, Bottom, Reset, Done
    private static final String[] TOOL = {"顶部", "居中", "底部", "重置", "完成"};

    private final long[] pressed = new long[MAX], prev = new long[MAX];
    private final float[] sticks = new float[4];
    private int toggleId = -1;
    private boolean toggleLong;
    private final Runnable longPress = () -> { toggleLong = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); settings(); };

    // ---- PEANUTS(touch-game): the phone-first layout ----
    // The console layout above is a Pro Controller on glass: a fixed stick you must find, and every button the pad has. On a tablet that is the wrong shape — a
    // thumb cannot find a circle it cannot see, and half the pad's buttons are idle. The mobile layout instead gives the left half to a floating stick (it is where
    // the thumb lands) and the right half to the camera (a drag looks around, as in any phone game), then puts only the buttons a game actually needs within the
    // right thumb's reach.
    static final int STYLE_CONSOLE = 0, STYLE_MOBILE = 1;
    static final String[] STYLE_NAMES = {"手柄式", "手游式"};
    /**
     * The games whose mobile layout is the default. Empty (2026-12-05, user's call): the phone layout stays available in the panel, but no game starts on it —
     * Breath of the Wild was the only entry and its owner asked for the classic pad back, which a hardcoded default would silently undo on a reinstall or a
     * cleared data (the choice then has nothing saved and falls through to this list). Any game can still be switched by hand (controlRows).
     */
    static final String[] MOBILE_BY_DEFAULT = {};
    private int style = STYLE_CONSOLE;
    private String title;
    // The feel, four knobs the panel turns while the game runs and Native.touchTune applies to the host at once: a floating stick's full-tilt distance, its sprint
    // threshold, the share of that threshold the run survives at (the thumb comes in off the rim to steer), and the look area's speed (screen heights a second for
    // a full stick — lower turns the camera faster). Kept for every game; the compiled defaults are the same numbers in input_map.h
    static final float DYN_FULL = 0.200f, DYN_RUN = 0.95f, RUN_KEEP = 0.65f, LOOK_FULL = 0.32f;
    private float dynFull = DYN_FULL, dynRun = DYN_RUN, runKeep = RUN_KEEP, lookFull = LOOK_FULL;
    /** A floating stick is drawn at this share of its grab radius (the grab zone is a whole corner; the stick must read as a stick) */
    static final float DYNAMIC_DRAWN = 0.42f;
    // The skin: the console layout's plain white rings, the Sheikah Slate's dark glass with a cyan glow (the phone layout's default look), or frosted glass
    // (2026-12-05, user's pick): a soft translucent pane with a lit top edge and a 1 px rim, no outlines, nothing neon — the pad reads as a sheet of smoked
    // glass laid over the picture, so it never competes with the game's own art
    static final int SKIN_CLASSIC = 0, SKIN_SHEIKAH = 1, SKIN_FROST = 2;
    static final String[] SKIN_NAMES = {"经典白", "希卡（旷野之息）", "磨砂玻璃"};
    private int skin = SKIN_CLASSIC;
    // How far apart the clusters sit: a thumb is not the same on an 8" tablet as on a phone (the panel's "间距", kept for every game)
    static final String[] SPREAD_NAMES = {"紧凑", "标准", "宽松"};
    private int spread = 1;
    private float spreadF() { return spread == 0 ? 0.86f : spread == 2 ? 1.15f : 1f; }
    /** The game this view runs (GameActivity): a mobile layout is picked by it, and kept per game */
    void setTitle(String id) {
        if (id == null || id.equals(title)) return;
        title = id; style = style(getContext(), id);
        if (prof != null) relayout();
    }
    static int style(Context c, String titleId) {
        String v = Prefs.open(c, "touch_controls").getString(titleId == null ? "style" : "style@" + titleId, null);
        if (v != null) return "mobile".equals(v) ? STYLE_MOBILE : STYLE_CONSOLE;
        // Nothing chosen yet: a game the mobile layout was tuned on starts with it, the rest with the console layout they have always had
        if (titleId != null) for (String t : MOBILE_BY_DEFAULT) if (t.equals(titleId)) return STYLE_MOBILE;
        return STYLE_CONSOLE;
    }
    static void style(Context c, String titleId, int s) {
        Prefs.open(c, "touch_controls").edit().putString(titleId == null ? "style" : "style@" + titleId, s == STYLE_MOBILE ? "mobile" : "console").commit();
    }
    /** The look area of a mobile layout, in the view's normalized coordinates; w <= 0 when the console layout is on */
    private float lookX, lookY, lookW, lookH;
    /** A look finger's frame loop: Native.touchTick turns the finger's movement into the right stick once a frame while it is down */
    private int lookId = -1;      // the pointer that is turning the camera: only its own lift stops the loop, not any other finger's
    private long lookLastNs;
    private boolean lookWanted;   // a look finger is down: the loop runs
    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!lookWanted) return;
            long now = System.nanoTime();
            float dt = lookLastNs == 0 ? 1 / 60f : (now - lookLastNs) / 1e9f;
            lookLastNs = now;
            if (dt > 0.1f) dt = 0.1f;   // a stall must not snap the camera
            if (input) Native.touchTick(dt);
            postFrame();
        }
    };
    private void postFrame() { if (lookWanted) postOnAnimation(frame); }
    private void lookLoop(boolean on) {
        if (lookWanted == on) return;
        lookWanted = on; lookLastNs = 0;
        if (on) postFrame(); else { removeCallbacks(frame); if (input) Native.touchTick(0); invalidate(); }
    }
    /** A look finger let go: the loop stops only when it is the one that was turning the camera (another finger lifting must not freeze the view) */
    private void lookEnd(int id) {
        if (id != lookId) return;
        lookId = -1; lookLoop(false);
    }
    /** Whether a touch landed in the look area: the view then runs the frame loop and draws nothing there */
    private boolean inLook(float x, float y) {
        if (lookW <= 0 || x < lookX * getWidth() || x >= (lookX + lookW) * getWidth() || y < lookY * getHeight() || y >= (lookY + lookH) * getHeight()) return false;
        // A button that pokes into the area keeps its own touch: the host gives buttons the first say, so the loop must not start over one either
        // (the same aspect-corrected distance the host uses, input_map.c dist())
        float a = getHeight() > 0 ? getWidth() / getHeight() : 1;
        for (int i = 0; i < n; i++) {
            if (kind[i] == STICK_DYNAMIC) continue;
            float dx = (x - cx[i]) * a, dy = y - cy[i];
            if (Math.sqrt(dx * dx + dy * dy) <= r[i]) return false;
        }
        return true;
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    TouchControls(Context c, boolean input) {
        super(c);
        this.input = input;
        opacity = prefs().getFloat("opacity", 0.6f);
        scale = prefs().getFloat("scale", 1f);
        haptics = prefs().getBoolean("haptics", true);
        shown = prefs().getBoolean("shown", true);
        skin = prefs().getInt("skin", -1);   // -1: never picked, so the layout's own look (below)
        spread = prefs().getInt("spread", 1);
        dynFull = prefs().getFloat("dyn_full", DYN_FULL);
        dynRun = prefs().getFloat("dyn_run", DYN_RUN);
        runKeep = prefs().getFloat("run_keep", RUN_KEEP);
        lookFull = prefs().getFloat("look_full", LOOK_FULL);
        line.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFakeBoldText(true);
        setHapticFeedbackEnabled(true);
    }

    /** The skin in use: the console layout's plain white rings, the Sheikah Slate's dark glass with a cyan glow, or frosted glass. Until the user picks one,
     *  the phone-first layout wears the Slate's look (it was drawn for this game) and the console layout its plain rings */
    private boolean sheikah() { return skin < 0 ? style == STYLE_MOBILE : skin == SKIN_SHEIKAH; }
    private boolean frost() { return skin == SKIN_FROST; }
    /** The skin the panel's radio row shows as checked: the picked one, or the one in use when it was never picked */
    private int skinChoice() { return skin >= 0 ? skin : sheikah() ? SKIN_SHEIKAH : SKIN_CLASSIC; }


    /** A gamepad connected (the controls hide) or the last one gone (they come back, unless the user hid them) */
    void setGamepad(boolean connected) {
        if (gamepad == connected) return;
        gamepad = connected;
        Native.note("on-screen controls " + (active() ? "shown" : "hidden") + (connected ? ": a gamepad is connected" : ": no gamepad"));
        tell();
        apply();
    }

    private boolean active() { return visible() && (shown || !button) && (mode == MODE_ON || !gamepad); }

    static final int MODE_AUTO = 0, MODE_ON = 1, MODE_OFF = 2;
    static final String[] MODE_NAMES = {"自动", "开", "关"};
    /** The "虚拟按键" setting, kept for every game: Auto (hidden while a gamepad is connected), On or Off */
    static int mode(Context c) { int m = Prefs.open(c, "touch_controls").getInt("mode", MODE_AUTO); return m >= 0 && m < MODE_NAMES.length ? m : MODE_AUTO; }
    static void mode(Context c, int m) { Prefs.open(c, "touch_controls").edit().putInt("mode", m).commit(); }
    /** Settings › Show / hide button: the small button at the top centre that shows or hides the controls (on by default), for every game */
    static boolean toggleButton(Context c) { return Prefs.open(c, "touch_controls").getBoolean("button", true); }
    static void toggleButton(Context c, boolean on) { Prefs.open(c, "touch_controls").edit().putBoolean("button", on).commit(); }
    /** The in-game panel's switch: kept, and applied at once */
    void setToggleButton(boolean on) {
        toggleButton(getContext(), on);
        button = on;
        Native.note("on-screen controls: show / hide button " + (on ? "开" : "off"));
        apply();
    }

    /** Whether anything is drawn, the show / hide button included; onSwitch gets each change (GameActivity: the panel's handle) */
    private boolean visible() { return available && (mode == MODE_ON || mode == MODE_AUTO && !gamepad); }
    java.util.function.Consumer<Boolean> onSwitch;
    private boolean told = true;
    private void tell() { boolean v = mode == MODE_ON || mode == MODE_AUTO && !gamepad; if (v != told) { told = v; if (onSwitch != null) onSwitch.accept(v); } }

    void setMode(int m) {
        mode = m;
        Native.note("on-screen controls: " + MODE_NAMES[m] + " (" + (active() ? "shown" : "hidden") + ")");
        tell();
        apply();
    }

    private void apply() {
        if (input) Native.touchControlsEnable(active() && !editing);   // off: every touch in the picture is the game's touchscreen
        Arrays.fill(pressed, 0); Arrays.fill(prev, 0); Arrays.fill(sticks, 0);
        invalidate();
    }

    private void toggle() {
        shown = !shown;
        prefs().edit().putBoolean("shown", shown).commit();
        Native.note("on-screen controls " + (active() ? "shown" : "hidden") + " by the user");
        apply();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layout(w, h);
    }

    // ---- Layout: in units of 1/135 inch, scaled by the user's size, anchored to the screen's sides and its bottom, so the controls sit in the letterbox bars as far as they fit ----
    private int add(int k, long b, int s, int sh, float x, float y, float rad, String lb) {
        if (n >= MAX) return -1;
        kind[n] = k; buttons[n] = b; stick[n] = s; shape[n] = sh; cx[n] = x; cy[n] = y; r[n] = rad; label[n] = lb;
        drawn[n] = rad;
        layoutX[n] = x; layoutY[n] = y;
        return n++;
    }
    /** Same, with the drawn size given apart from the grab radius (a floating stick: a generous grab zone, a smaller stick) */
    private int add(int k, long b, int s, int sh, float x, float y, float grab, float draw, String lb) {
        int i = add(k, b, s, sh, x, y, grab, lb);
        if (i >= 0) drawn[i] = draw;
        return i;
    }

    /** Pixels per layout unit: 1/135 inch from the screen's physical dpi, which is a dp on the phone the layout was tuned on (Honor PNM-N49's outer screen, 405 dpi at
     *  density 3), so the controls keep their physical size whatever the display size setting; the dp when the screen reports a dpi far from its density */
    private float unit() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float ppi = (dm.xdpi + dm.ydpi) / 2, u = ppi / 135f;
        return u > dm.density * 0.6f && u < dm.density * 1.6f ? u : dm.density;
    }

    /** Where the picture sits in the free space by default: the middle; in a portrait window (Settings › Screen rotation: Automatic) the top, so the controls have the free area below it */
    private float defY() { return getHeight() > getWidth() ? 0f : 0.5f; }

    /**
     * The phone-first layout: a floating stick over the whole left half, the camera over the right half, and the buttons a game needs inside the right thumb's
     * arc. Coordinates are fractions of the view; radii are in the console layout's units (so the size setting works the same).
     * Breath of the Wild: A attack (big, bottom right), B sprint (in the stick's own push), X jump, Y interact, plus the two buttons a player presses constantly and
     * cannot reach through a menu — R the bow, ZR to draw it, L the rune/shield, ZL to raise it, and the D-pad's four as the quick-menu picks.
     * An 8.8" tablet in landscape is held with the thumbs at the lower corners, and its screen is far wider than a phone's: laying the clusters out in fractions of
     * the width throws them to the far edges, out of reach. So every distance here is measured from the thumb's rest point at a fixed number of screen HEIGHTS
     * (which is how far a thumb actually is), then the "间距" knob opens it up or tightens it. What stays in fractions of the width is only what must hug an edge:
     * the stick's zone and the look area.
     */
    private void layoutMobile(int w, int h, float u, float dp) {
        // The look area is the right 42 % of the screen from the top down to just above the shoulders: a thumb's whole natural arc, and never over a button
        lookX = 0.58f; lookY = 0; lookW = 0.42f; lookH = 0.545f;
        if (input) Native.touchSetLook(lookX, lookY, lookW, lookH);
        // On a short screen everything shrinks with it, as the console layout does
        float fit = Math.min(1f, h / u / 340f), d = u * scale * fit;
        float rBig = 30 * d, rMid = 22 * d, rSmall = 17 * d, rTiny = 15 * d;
        // Distances are in screen heights: a thumb reaches about a third of the height from its corner whichever way the screen is shaped
        float sp = spreadF();
        n = 0;
        // The floating stick's grab zone: the left half below the top strip, so a thumb anywhere there starts walking. Its radius is only ever a grab
        // radius (never a circle to find), so it is large and drawn faintly. Kept clear of the D-pad and L / ZL at the far left: those sit outside it
        float grabR = Math.min(0.30f * h, 0.26f * w);
        add(STICK_DYNAMIC, B, 0, SHAPE_ROUND, 0.30f * w, 0.72f * h, grabR, "");
        // The buttons: a diamond under the right thumb with A (attack / confirm) the big one on the right, the Switch's own arrangement — B below, X above,
        // Y to the left. B is also the sprint at the stick's full push, but it keeps a button of its own: it is the menu's cancel / back too, and a menu has no
        // stick to push. Everything is measured from the bottom right corner in screen heights, never in fractions of the width: on this screen 0.91 of the width
        // was 2770 px, twice a thumb's reach, which is exactly what made the buttons feel out of the way
        float off = 2 * rMid + 5 * d;   // the diamond's arm: two mid buttons clear of each other, plus a gap for the thumb
        float bx = w - 0.030f * h * sp - rBig, by = h - 0.135f * h;   // A's centre
        add(BUTTON, A, 0, SHAPE_ROUND, bx, by, rBig, "A");
        add(BUTTON, B, 0, SHAPE_ROUND, bx - off, by + off, rMid, "B");
        add(BUTTON, X, 0, SHAPE_ROUND, bx - off, by - off, rMid, "X");
        add(BUTTON, Y, 0, SHAPE_ROUND, bx - 2 * off, by, rMid, "Y");
        // The shoulders just above the diamond, still inside the right thumb's reach: R the weapon to the right, ZR the bow above it
        add(BUTTON, R, 0, SHAPE_ROUND, bx - off, by - 2 * off, rMid, "R");
        add(BUTTON, ZR, 0, SHAPE_ROUND, bx, by - 2 * off - off * 0.55f, rSmall, "ZR");
        // R3 (the camera's own press) to the left of the diamond, where the right thumb can flick to it without leaving the buttons
        add(BUTTON, RS, 0, SHAPE_ROUND, bx - 3 * off, by, rTiny, "R3");
        // The left hand's own extras, up out of the way but reachable: L (shield) with L3 (the map's own press) beside it, ZL (raise) under them
        float sx2 = 0.030f * h * sp + rMid, sy2 = 0.20f * h;
        add(BUTTON, L, 0, SHAPE_ROUND, sx2, sy2, rMid, "L");
        add(BUTTON, LS, 0, SHAPE_ROUND, sx2 + off, sy2, rTiny, "L3");
        add(BUTTON, ZL, 0, SHAPE_ROUND, sx2, sy2 + off, rSmall, "ZL");
        // The D-pad as one small cluster at the left edge below the stick's zone: rarely pressed, so small, and never inside the floating stick's grab area
        float doff = rSmall * 1.85f * sp, dcx = 0.045f * h + doff, dcy = 0.63f * h;
        add(BUTTON, UP, 0, SHAPE_ROUND, dcx, dcy - doff, rSmall, "↑");
        add(BUTTON, DOWN, 0, SHAPE_ROUND, dcx, dcy + doff, rSmall, "↓");
        add(BUTTON, LEFT, 0, SHAPE_ROUND, dcx - doff, dcy, rSmall, "←");
        add(BUTTON, RIGHT, 0, SHAPE_ROUND, dcx + doff, dcy, rSmall, "→");
        // − / + at the top, out of every thumb's path
        add(BUTTON, MINUS, 0, SHAPE_ROUND, 0.44f * w, 0.055f * h, rSmall, "−");
        add(BUTTON, PLUS, 0, SHAPE_ROUND, 0.56f * w, 0.055f * h, rSmall, "+");
        groups(w, h, u);
        tr = 10 * u; tx = w / 2f; ty = 14 * u + tr;
        float[] f = new float[n * 6];
        for (int i = 0; i < n; i++) {
            f[6 * i] = kind[i]; f[6 * i + 1] = buttons[i]; f[6 * i + 2] = stick[i];
            f[6 * i + 3] = cx[i] / w; f[6 * i + 4] = cy[i] / h; f[6 * i + 5] = r[i] / h;
        }
        int kept = input ? Native.touchControlsSet(f) : -1;
        boolean was = available;
        available = kept == n;
        if (!available && was != available) Native.note("on-screen controls: this host takes no layout (" + kept + "): not drawn");
        if (!editing) Native.note(String.format(java.util.Locale.ROOT, "on-screen controls: mobile layout, %d in a %dx%d view (%.1f dp high, look %.2f %.2f %.2f %.2f, screen %s%s), %s",
                n, w, h, h / dp, lookX, lookY, lookW, lookH, prof, custom() ? ", the user's layout" : "", active() ? "shown" : "hidden"));
        apply();
    }

    private void layout(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float dp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, getResources().getDisplayMetrics()), u = unit();
        String key = Math.round(w / u / 40) + "x" + Math.round(h / u / 40);
        if (!key.equals(prof)) { prof = key; load(); }   // a new screen shape (a fold, an unfold): its own layout
        // A relayout replaces every control, so a latched guard's index means nothing any more: let them go before the host takes the new layout
        if (n > 0) { java.util.Arrays.fill(latched, false); tapId = -1; tapCtl = -1; }
        float[] p = PictureFit.rect(w, h, placeX, placeY, stretch, pictureSize, aspect);
        picX = p[0]; picY = p[1]; picW = p[2]; picH = p[3];
        if (input) { Native.picturePlace(placeX, placeY); Native.touchLayout(w, h, picX, picY, picW, picH); }
        if (style == STYLE_MOBILE) {
            if (input) Native.touchTune(dynFull, dynRun, runKeep, lookFull);   // the saved feel, before the first touch reaches the host
            layoutMobile(w, h, u, dp);
            return;
        }
        lookW = 0;
        if (input) Native.touchSetLook(0, 0, 0, 0);
        // The console layout's sticks are floating now, and a floating stick's full tilt is measured from where the thumb landed (NXT_DYNAMIC_FULL of the screen
        // height), not from a ring. So the feel knobs are written to the host for this layout too, in the stick's own terms, or the two layouts would disagree
        if (input) Native.touchTune(dynFull, dynRun, runKeep, lookFull);
        // On a short screen (under 340 units high) everything shrinks with it
        float fit = Math.min(1f, h / u / 340f), d = u * scale * fit, m = 14 * u;
        // The controls take a band along the bottom no taller than a phone held in landscape (380 units, 2.8 inches): on a taller screen (a foldable's inner screen,
        // a tablet) they stay where the thumbs are, in the bottom corners, instead of spreading over its height
        float y0 = Math.max(0, h - 380 * d), bh = h - y0;
        float bar = picX * w;   // the width of each letterbox bar
        float rStick = 60 * d, rRight = 54 * d, rPad = 50 * d, rFace = 25 * d, rSh = 25 * d, rSmall = 17 * d, rClick = 17 * d, off = 1.65f * rFace;
        n = 0;
        // Shoulders in the band's top corners, ZL / ZR outside, L / R inside, minus / plus next to them
        float shY = y0 + m + 0.7f * rSh;
        add(BUTTON, ZL, 0, SHAPE_SHOULDER, m + rSh, shY, rSh, "ZL");
        add(BUTTON, L, 0, SHAPE_SHOULDER, m + 3 * rSh + 10 * d, shY, rSh, "L");
        add(BUTTON, ZR, 0, SHAPE_SHOULDER, w - m - rSh, shY, rSh, "ZR");
        add(BUTTON, R, 0, SHAPE_SHOULDER, w - m - 3 * rSh - 10 * d, shY, rSh, "R");
        add(BUTTON, MINUS, 0, SHAPE_ROUND, m + 4 * rSh + 22 * d + rSmall, shY, rSmall, "−");
        add(BUTTON, PLUS, 0, SHAPE_ROUND, w - m - 4 * rSh - 22 * d - rSmall, shY, rSmall, "+");
        // Left: the stick as a floating one too (2026-12-05, user's ask: both sticks follow the thumb, as in Honor of Kings / PUBG), with its home in the same
        // place a fixed one sat; the D-pad low, centred in the bar when it is wide enough
        float top = shY + rSh + 10 * d;
        float lx = Math.max(m + rStick, bar / 2), ly = Math.max(y0 + bh * 0.45f, top + rStick);
        // its grab radius is generous (a thumb does not aim): 1.35x the drawn stick, still clear of the D-pad and of ZL / L in the band's top corners. The stick
        // itself is drawn 15 % larger than a fixed one was — the old dial was too small to aim at on a 12" tablet
        add(STICK_DYNAMIC, 0, 0, SHAPE_ROUND, lx, ly, rStick * 1.26f, rStick * 1.15f, "");
        add(DPAD, UP | DOWN | LEFT | RIGHT, 0, SHAPE_ROUND, Math.max(m + rPad, bar / 2), h - m - rPad, rPad, "");
        float diag = (rStick + rClick + 6 * d) * 0.7071f;
        add(BUTTON, LS, 0, SHAPE_ROUND, lx + diag, ly + diag, rClick, "L3");
        // Right: the face buttons high (A right, B bottom, X top, Y left, as on a Switch), the right stick low — floating as well
        float fx = Math.min(w - m - rFace - off, w - bar / 2), fy = ly;
        add(BUTTON, A, 0, SHAPE_ROUND, fx + off, fy, rFace, "A");
        add(BUTTON, B, 0, SHAPE_ROUND, fx, fy + off, rFace, "B");
        add(BUTTON, X, 0, SHAPE_ROUND, fx, fy - off, rFace, "X");
        add(BUTTON, Y, 0, SHAPE_ROUND, fx - off, fy, rFace, "Y");
        float rx = Math.min(w - m - rRight, w - bar / 2), ry = h - m - rRight;
        add(STICK_DYNAMIC, 0, 1, SHAPE_ROUND, rx, ry, rRight * 1.26f, rRight * 1.15f, "");
        float diagR = (rRight + rClick + 6 * d) * 0.7071f;
        add(BUTTON, RS, 0, SHAPE_ROUND, rx - diagR, ry - diagR, rClick, "R3");
        // Push apart what still overlaps (a large size on a small screen): the later control moves towards the middle
        for (int pass = 0; pass < 4; pass++)
            for (int j = 0; j < n; j++)
                for (int i = 0; i < j; i++) {
                    float dx = cx[j] - cx[i], dy = cy[j] - cy[i], need = r[i] + r[j] + 2 * d;
                    if (dx * dx + dy * dy >= need * need) continue;
                    float move = (float) Math.sqrt(Math.max(0, need * need - dy * dy)) - Math.abs(dx);
                    cx[j] += cx[j] < w / 2f ? move : -move;
                }
        groups(w, h, u);
        tr = 10 * u; tx = w / 2f; ty = m + tr;   // small and faint (onDraw); its touch area is larger (onToggle)
        // The host's units: centres normalized to the view, radii in units of its height; a stick's grab ring is its own (input_map.c)
        float[] f = new float[n * 6];
        for (int i = 0; i < n; i++) {
            f[6 * i] = kind[i]; f[6 * i + 1] = buttons[i]; f[6 * i + 2] = stick[i];
            f[6 * i + 3] = cx[i] / w; f[6 * i + 4] = cy[i] / h; f[6 * i + 5] = r[i] / h;
        }
        int kept = input ? Native.touchControlsSet(f) : -1;
        boolean was = available;
        available = kept == n;
        if (!available && was != available) Native.note("on-screen controls: this host takes no layout (" + kept + "): not drawn");
        if (!editing) Native.note(String.format(java.util.Locale.ROOT, "on-screen controls: %d in a %dx%d view (%.1f dp high, %.2f px a unit, band from y %.0f, screen %s%s), picture x %.3f y %.3f, size %.2f, opacity %.2f, %s",
                n, w, h, h / dp, u, y0, prof, custom() ? ", the user's layout" : "", picX, picY, scale, opacity, active() ? "shown" : "hidden")
                + (stretch || pictureSize < PictureFit.SIZE_MAX ? ", picture " + (stretch ? "stretched" : "fitted") + " at " + pictureSize + " %" : ""));
        apply();
    }

    // ---- The user's layout: groups moved and scaled, the picture placed, kept per screen shape ----
    private int groupOf(int i) {
        long b = buttons[i];
        if (kind[i] == STICK || kind[i] == STICK_DYNAMIC) return stick[i] == 0 ? 0 : 3;
        if (kind[i] == DPAD) return 1;
        if (b == LS) return 0;
        if (b == RS) return 3;
        if ((b & (A | B | X | Y)) != 0) return 2;
        if ((b & (ZL | L | MINUS)) != 0) return 4;
        return 5;
    }

    /** Moves and scales each group as the user left it, around the centre of where the automatic layout put it, kept inside the view; gbox gets each group's bounds */
    private void groups(int w, int h, float u) {
        for (int g = 0; g < GROUPS; g++) {
            float sx = 0, sy = 0; int k = 0;
            for (int i = 0; i < n; i++) if (groupOf(i) == g) { sx += cx[i]; sy += cy[i]; k++; }
            if (k == 0) { gbox[g] = null; continue; }
            float mx = sx / k, my = sy / k, sc = gsc[g];
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                if (groupOf(i) != g) continue;
                cx[i] = mx + (cx[i] - mx) * sc + gdx[g] * u; cy[i] = my + (cy[i] - my) * sc + gdy[g] * u; r[i] *= sc; drawn[i] *= sc;
                // A floating stick's r is its GRAB zone (a whole corner of the screen): the editor must frame the stick it draws, or its frame would cover
                // every other control in that corner and none of them could be picked up
                float rb = kind[i] == STICK_DYNAMIC ? drawn[i] : r[i];
                x0 = Math.min(x0, cx[i] - rb); y0 = Math.min(y0, cy[i] - rb); x1 = Math.max(x1, cx[i] + rb); y1 = Math.max(y1, cy[i] + rb);
            }
            float ox = x0 < 0 ? -x0 : x1 > w ? w - x1 : 0, oy = y0 < 0 ? -y0 : y1 > h ? h - y1 : 0;   // off the view: back inside
            if (ox != 0 || oy != 0) for (int i = 0; i < n; i++) if (groupOf(i) == g) { cx[i] += ox; cy[i] += oy; }
            gbox[g] = new RectF(x0 + ox, y0 + oy, x1 + ox, y1 + oy);
        }
    }

    private boolean custom() {
        for (int g = 0; g < GROUPS; g++) if (gdx[g] != 0 || gdy[g] != 0 || gsc[g] != 1) return true;
        return placeX != 0.5f || placeY != defY();
    }

    private void load() {
        button = toggleButton(getContext());
        for (int g = 0; g < GROUPS; g++) {
            String[] v = prefs().getString("group" + g + "@" + prof, "0 0 1").split(" ");
            try { gdx[g] = Float.parseFloat(v[0]); gdy[g] = Float.parseFloat(v[1]); gsc[g] = Float.parseFloat(v[2]); }
            catch (RuntimeException e) { gdx[g] = 0; gdy[g] = 0; gsc[g] = 1; }
        }
        String[] v = prefs().getString("picture@" + prof, "0.5 " + defY()).split(" ");
        try { placeX = Float.parseFloat(v[0]); placeY = Float.parseFloat(v[1]); } catch (RuntimeException e) { placeX = 0.5f; placeY = defY(); }
    }

    private void saveLayout() {
        SharedPreferences.Editor e = prefs().edit();
        for (int g = 0; g < GROUPS; g++) e.putString("group" + g + "@" + prof, gdx[g] + " " + gdy[g] + " " + gsc[g]);
        e.putString("picture@" + prof, placeX + " " + placeY).commit();   // commit: the game process may end right after (Stop)
    }

    private void relayout() { layout(getWidth(), getHeight()); }

    /** Where the picture sits vertically on this screen: 0 top, 0.5 centred, 1 bottom (the panel's Picture row); never scaled or cropped */
    float picturePosition() { return placeY; }
    void setPicturePosition(float y) {
        if (prof == null) return;   // not laid out yet
        placeY = Math.max(0, Math.min(1, y));
        relayout(); saveLayout();
        Native.note(String.format(java.util.Locale.ROOT, "picture placed at y %.2f of the free space on screen %s", placeY, prof));
    }

    /** Run when the editor opens, before it draws: closes what opened it (the in-game panel sets it to its close) and hides what lies over the controls (Paused) */
    Runnable onEditStart;
    /** Run when the editor closes (Done): shows again what onEditStart hid */
    Runnable onEditEnd;

    boolean editing() { return editing; }

    /** The layout editor: drag a group of controls to move it, pinch it to resize it, drag the picture to move it into the black bars; Done keeps it for this screen shape */
    void startEditLayout() {
        if (editing || prof == null) return;
        if (onEditStart != null) onEditStart.run();
        editing = true; shown = true; gamepad = false;
        Native.note("on-screen controls: the layout editor is open (screen " + prof + ")");
        apply();
    }

    private void endEditLayout() {
        editing = false; dragG = -1; dragId = -1; pinchId = -1;
        saveLayout(); relayout();
        if (onEditEnd != null) onEditEnd.run();
    }

    private void resetLayout() {
        Arrays.fill(gdx, 0); Arrays.fill(gdy, 0); Arrays.fill(gsc, 1); placeX = 0.5f; placeY = defY();
        relayout(); saveLayout();
    }

    /** The picture's position on this screen (the in-game panel's Picture rows): Top / Centre / Bottom of the free space */
    void positionRows(Context ctx, LinearLayout box) {
        TextView t = new TextView(ctx);
        t.setText("位置（本屏）");
        android.widget.RadioGroup rg = new android.widget.RadioGroup(ctx);
        rg.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"顶部", "居中", "底部"};
        float[] at = {0, 0.5f, 1};
        for (int i = 0; i < 3; i++) {
            android.widget.RadioButton b = new android.widget.RadioButton(ctx);
            b.setText(names[i]); b.setId(4100 + i);   // fixed: the panel is built again on each open and each look change (generateViewId would climb into the other rows' ids)
            rg.addView(b);
            if (Math.abs(placeY - at[i]) < 0.01f) b.setChecked(true);
            float y = at[i];
            b.setOnCheckedChangeListener((v, on) -> { if (on) setPicturePosition(y); });
        }
        box.addView(t); box.addView(rg);
    }

    // ---- The editor's touches ----
    private boolean editTouch(MotionEvent e) {
        int act = e.getActionMasked(), i = e.getActionIndex(), id = e.getPointerId(i);
        float x = e.getX(i), y = e.getY(i);
        switch (act) {
            case MotionEvent.ACTION_DOWN: {
                for (int k = 0; k < tool.length; k++) if (tool[k] != null && tool[k].contains(x, y)) { toolTap(k); return true; }
                dragG = -1;
                float pad = 10 * unit();
                for (int g = 0; g < GROUPS; g++)
                    if (gbox[g] != null && x >= gbox[g].left - pad && x <= gbox[g].right + pad && y >= gbox[g].top - pad && y <= gbox[g].bottom + pad) { dragG = g; break; }
                if (dragG < 0 && x >= picX * getWidth() && x <= (picX + picW) * getWidth() && y >= picY * getHeight() && y <= (picY + picH) * getHeight()) dragG = GROUPS;
                dragId = id; lastX = x; lastY = y;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (dragG >= 0 && dragG < GROUPS && pinchId < 0) {
                    int j = e.findPointerIndex(dragId);
                    if (j < 0) return true;
                    pinchId = id; pinchD0 = (float) Math.hypot(x - e.getX(j), y - e.getY(j)); pinchS0 = gsc[dragG];
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                int j = e.findPointerIndex(dragId);
                if (dragG < 0 || j < 0) return true;
                float mx = e.getX(j), my = e.getY(j), u = unit();
                if (pinchId >= 0) {
                    int q = e.findPointerIndex(pinchId);
                    if (q >= 0 && pinchD0 > 0) gsc[dragG] = Math.max(0.5f, Math.min(2f, pinchS0 * (float) Math.hypot(mx - e.getX(q), my - e.getY(q)) / pinchD0));
                } else if (dragG < GROUPS) {
                    gdx[dragG] += (mx - lastX) / u; gdy[dragG] += (my - lastY) / u;
                } else {
                    float fx = getWidth() * (1 - picW), fy = getHeight() * (1 - picH);
                    if (fx > 1) placeX = snap(placeX + (mx - lastX) / fx);
                    if (fy > 1) placeY = snap(placeY + (my - lastY) / fy);
                }
                lastX = mx; lastY = my;
                relayout();
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (id == pinchId) pinchId = -1;
                else if (id == dragId) { dragG = -1; dragId = -1; pinchId = -1; }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragG == GROUPS) { placeX = snapEnd(placeX); placeY = snapEnd(placeY); relayout(); }
                dragG = -1; dragId = -1; pinchId = -1;
                saveLayout(); invalidate();
                return true;
            default:
                return true;
        }
    }

    // The picture's position: free while dragged (clamped), pulled to the top, the centre and the bottom near them
    private static float snap(float v) { return Math.max(0, Math.min(1, v)); }
    private static float snapEnd(float v) {
        for (float t : new float[] {0, 0.5f, 1}) if (Math.abs(v - t) < 0.06f) return t;
        return v;
    }

    private void toolTap(int k) {
        if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (k <= 2) { placeY = k * 0.5f; relayout(); saveLayout(); }
        else if (k == 3) resetLayout();
        else { endEditLayout(); Native.note("on-screen controls: layout kept for screen " + prof + (custom() ? "" : " (the automatic one)")); }
        invalidate();
    }

    // ---- Touches: the show / hide button is the launcher's; every other pointer goes to the host ----
    /** The control a touch landed on, or -1: the host hit-tests the same way (input_map.c, hit — buttons first, the floating stick's zone last) */
    private int ctlAt(float x, float y) {
        float a = getHeight() > 0 ? getWidth() / getHeight() : 1;
        for (int i = 0; i < n; i++) {   // every button / D-pad first, so a floating stick's zone never takes one of them (guards included: a tapped ZL must latch)
            if (kind[i] == STICK_DYNAMIC) continue;
            float dx = (x - cx[i]) * a, dy = y - cy[i];
            if (Math.sqrt(dx * dx + dy * dy) <= r[i]) return i;
        }
        for (int i = 0; i < n; i++) {
            if (kind[i] != STICK_DYNAMIC) continue;
            if (dynAt(x, y) == i) return i;
        }
        return -1;
    }
    /** Whether a control is one of the two a tap can latch: a button holding ZL or ZR, and nothing else */
    private boolean latchable(int k) {
        return k >= 0 && kind[k] == BUTTON && (buttons[k] & (ZL | ZR)) != 0;
    }
    private void send(int action, int id, float x, float y) {
        // A floating stick's centre is where the thumb lands, and the host places it too (nxin_touch_event): the view follows it here so the drawing matches.
        // Both sticks float, so each keeps its own pointer: two thumbs on the two sticks at once is the whole point (walk and look together).
        boolean down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN;
        boolean up = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL;
        if (down) {
            int k = dynAt(x, y);
            if (k >= 0) {
                int s = stick[k];
                dynId[s] = id; dynK[s] = k; dynCx[s] = x; dynCy[s] = y; dynHeld[s] = true;
            }
        } else if (up) {
            for (int s = 0; s < 2; s++) if (dynId[s] == id) { dynId[s] = -1; dynK[s] = -1; dynHeld[s] = false; }
        }
        // A short touch on ZL / ZR latches it (or lets it go): a press-and-hold still presses it as a pad does, and a tap is what a thumb that wants to keep
        // walking or turning the camera needs. The host does the holding, so the guard stays up between taps
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int k = ctlAt(x, y);
            if (latchable(k)) { tapId = id; tapCtl = k; tapNs = System.nanoTime(); tapX = x; tapY = y; }
            else if (tapId < 0) { tapCtl = -1; }
        } else if (id == tapId && tapCtl >= 0) {
            if (action == MotionEvent.ACTION_MOVE) {
                float slop = 0.02f * getHeight();
                if (Math.abs(x - tapX) > slop || Math.abs(y - tapY) > slop) tapCtl = -1;   // a drag: a press, not a tap
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
                long ms = (System.nanoTime() - tapNs) / 1000000L;
                if (ms <= TAP_MS) latch(tapCtl, !latched[tapCtl]);
                tapId = -1; tapCtl = -1;
            } else if (action == MotionEvent.ACTION_CANCEL) { tapId = -1; tapCtl = -1; }
        }
        if (input) Native.touch(action, id, x / getWidth(), y / getHeight());
    }
    /** Flips a guard's latch: the host holds its button from now on (or lets it go), and the drawing shows it */
    private void latch(int k, boolean on) {
        if (k < 0 || k >= n || !latchable(k)) return;
        latched[k] = on;
        if (input) Native.touchLatch(k, on);
        if (haptics) performHapticFeedback(on ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.KEYBOARD_TAP);
        Native.note("on-screen controls: " + label[k] + (on ? " latched" : " let go"));
        invalidate();
    }
    /** Every latch let go (the layout is about to change, or the controls go away): the host clears them with the layout */
    private void clearLatches() {
        for (int i = 0; i < n; i++) if (latched[i]) { latched[i] = false; if (input) Native.touchLatch(i, false); }
        tapId = -1; tapCtl = -1;
    }

    /** The floating stick a touch lands on, or -1: the host hit-tests the same zone (input_map.c, nxin_touch_event) */
    private int dynAt(float x, float y) {
        // Buttons first, exactly as the host does: a floating stick's zone covers a whole corner, so a touch meant for the D-pad or L must not move it
        float a = getHeight() > 0 ? getWidth() / getHeight() : 1;
        for (int i = 0; i < n; i++) {
            if (kind[i] == STICK_DYNAMIC) continue;
            float dx = (x - cx[i]) * a, dy = y - cy[i];
            if (Math.sqrt(dx * dx + dy * dy) <= r[i]) return -1;
        }
        for (int i = 0; i < n; i++) {
            if (kind[i] != STICK_DYNAMIC) continue;
            float dx = x - cx[i], dy = y - cy[i], grab = r[i] * 1.4f;   // STICK_GRAB
            if (dx * dx + dy * dy <= grab * grab) return i;
        }
        return -1;
    }

    private boolean onToggle(float x, float y) { float dx = x - tx, dy = y - ty, g = tr * 2.4f; return button && visible() && dx * dx + dy * dy <= g * g; }   // 24 units: a 48 dp target

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (editing) return editTouch(e);
        int act = e.getActionMasked();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex(), id = e.getPointerId(i);
                if (toggleId < 0 && onToggle(e.getX(i), e.getY(i))) {
                    toggleId = id; toggleLong = false;
                    postDelayed(longPress, 600);
                    if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    return true;
                }
                send(act, id, e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) if (e.getPointerId(i) != toggleId) send(act, e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex(), id = e.getPointerId(i);
                if (id == toggleId) {
                    toggleId = -1;
                    removeCallbacks(longPress);
                    if (!toggleLong && onToggle(e.getX(i), e.getY(i))) toggle();
                    return true;
                }
                send(act, id, e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                toggleId = -1;
                removeCallbacks(longPress);
                send(act, 0, 0, 0);
                lookId = -1;
                lookLoop(false);
                break;
            default:
                return true;
        }
        // A finger in the look area turns the camera: the host keeps its movement and the frame loop here turns it into the right stick once a frame
        if (lookW > 0) {
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
                int i = e.getActionIndex(), id = e.getPointerId(i);
                if (lookId < 0 && inLook(e.getX(i), e.getY(i))) { lookId = id; lookLoop(true); }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) {
                lookEnd(e.getPointerId(e.getActionIndex()));
            } else if (act == MotionEvent.ACTION_CANCEL) {
                lookId = -1; lookLoop(false);
            }
        }
        poll();
        return true;
    }

    /** What the controls hold after a touch: a tick for each new press, a redraw when anything changed */
    private void poll() {
        if (!active()) return;
        float s0 = sticks[0], s1 = sticks[1], s2 = sticks[2], s3 = sticks[3];
        Native.touchControlsState(pressed, sticks);
        boolean changed = s0 != sticks[0] || s1 != sticks[1] || s2 != sticks[2] || s3 != sticks[3], tick = false;
        for (int i = 0; i < n; i++) {
            if (pressed[i] != prev[i]) changed = true;
            if ((pressed[i] & ~prev[i]) != 0) tick = true;
            prev[i] = pressed[i];
        }
        if (tick && haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (changed) invalidate();
    }

    // ---- Drawing ----
    private int alpha(float a) { return Math.max(0, Math.min(255, Math.round(255 * a * opacity))); }

    // The three skins' colours, resolved once a frame (palette). Classic: a white ring and a dim disc, as the launcher has always drawn them. Sheikah: the Slate's
    // dark teal glass with a cyan edge that lights up when pressed, the same colour the runes glow with in Breath of the Wild. Frost: a smoked-glass pane whose
    // top edge catches the light (a vertical gradient, lit above, denser below) under a 1 px rim, with no outline and no glow — it must read as glass, not as a ring
    private int cFill, cFillHeld, cLine, cLineHeld, cText, cTextHeld, cGlow;
    private int frostTop, frostBot, frostTopHeld, frostBotHeld, frostRim, frostRimHeld;
    private final Paint frostPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int SHEIKAH = 0xFF7FE7F0, SHEIKAH_HOT = 0xFFB8FAFF, SHEIKAH_GLASS = 0xFF0A2A33;
    private void palette() {
        if (frost()) {
            // Smoked glass: white at 6 % over the picture in the light (the top of the pane), 13 % at the bottom where the glass thickens, and a 42 % rim. Pressed:
            // the pane brightens rather than floods, so the button reads as touched without going white (a white fill over bright grass is unreadable)
            frostTop = Color.argb(alpha(0.07f), 255, 255, 255);
            frostBot = Color.argb(alpha(0.15f), 232, 240, 250);
            frostTopHeld = Color.argb(alpha(0.26f), 255, 255, 255);
            frostBotHeld = Color.argb(alpha(0.34f), 240, 248, 255);
            frostRim = Color.argb(alpha(0.42f), 255, 255, 255);
            frostRimHeld = Color.argb(alpha(0.78f), 255, 255, 255);
            cFill = frostBot; cFillHeld = frostBotHeld;
            cLine = frostRim; cLineHeld = frostRimHeld;
            cText = Color.argb(alpha(0.96f), 255, 255, 255);
            cTextHeld = Color.argb(alpha(1f), 255, 255, 255);
            cGlow = Color.TRANSPARENT;
        } else if (sheikah()) {
            cFill = Color.argb(alpha(0.30f), 0x06, 0x24, 0x2C);
            cFillHeld = Color.argb(alpha(0.72f), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH));
            cLine = Color.argb(alpha(0.92f), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH));
            cLineHeld = Color.argb(alpha(1f), Color.red(SHEIKAH_HOT), Color.green(SHEIKAH_HOT), Color.blue(SHEIKAH_HOT));
            cText = Color.argb(alpha(1f), 0xE8, 0xFC, 0xFF);
            cTextHeld = Color.argb(alpha(1f), 0x03, 0x1A, 0x20);
            cGlow = Color.argb(Math.round(alpha(0.30f)), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH));
        } else {
            cFill = Color.argb(alpha(0.35f), 0, 0, 0);
            cFillHeld = Color.argb(alpha(0.55f), 255, 255, 255);
            cLine = Color.argb(alpha(0.9f), 255, 255, 255);
            cLineHeld = cLine;
            cText = Color.argb(alpha(1f), 255, 255, 255);
            cTextHeld = Color.argb(alpha(1f), 0, 0, 0);
            cGlow = Color.TRANSPARENT;
        }
    }

    /** The glow under a Sheikah control's edge: the same shape stroked wide and faint, so the edge reads as lit rather than as a line */
    private void glowCircle(Canvas c, float x, float y, float r) {
        if (cGlow == Color.TRANSPARENT) return;
        line.setColor(cGlow);
        line.setStrokeWidth(Math.max(4f, r * 0.34f));
        c.drawCircle(x, y, r, line);
        line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
    }
    private void glowRound(Canvas c, RectF rr, float rad) {
        if (cGlow == Color.TRANSPARENT) return;
        line.setColor(cGlow);
        line.setStrokeWidth(Math.max(4f, rad * 0.5f));
        c.drawRoundRect(rr, rad, rad, line);
        line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
    }

    /**
     * A frosted-glass circle: a vertical gradient (lit at the top, denser at the bottom, which is what makes a pane of glass read as a pane), a hairline rim,
     * and a soft highlight arc along the top inner edge. No glow, no second ring — those are what made the other skins look like stickers rather than glass.
     */
    private void glassCircle(Canvas c, float x, float y, float rad, boolean held) {
        frostPaint.setShader(new LinearGradient(x, y - rad, x, y + rad,
                held ? frostTopHeld : frostTop, held ? frostBotHeld : frostBot, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, frostPaint);
        frostPaint.setShader(null);
        line.setColor(held ? frostRimHeld : frostRim);
        line.setStrokeWidth(Math.max(1f, 1.1f * getResources().getDisplayMetrics().density));
        c.drawCircle(x, y, rad, line);
        // The top highlight: an arc just inside the rim, only over the upper half, so the pane looks lit from above rather than outlined
        line.setColor(Color.argb(Math.round(alpha(held ? 0.85f : 0.55f)), 255, 255, 255));
        line.setStrokeWidth(Math.max(1.4f, rad * 0.055f));
        rect.set(x - rad * 0.82f, y - rad * 0.82f, x + rad * 0.82f, y + rad * 0.82f);
        c.drawArc(rect, 200f, 140f, false, line);
        line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
    }

    /** A frosted-glass rounded rectangle (the shoulders): the same gradient and rim, squared to a rounded pane */
    private void glassRound(Canvas c, RectF rr, float rad, boolean held) {
        frostPaint.setShader(new LinearGradient(rr.left, rr.top, rr.left, rr.bottom,
                held ? frostTopHeld : frostTop, held ? frostBotHeld : frostBot, Shader.TileMode.CLAMP));
        c.drawRoundRect(rr, rad, rad, frostPaint);
        frostPaint.setShader(null);
        line.setColor(held ? frostRimHeld : frostRim);
        line.setStrokeWidth(Math.max(1f, 1.1f * getResources().getDisplayMetrics().density));
        c.drawRoundRect(rr, rad, rad, line);
        line.setColor(Color.argb(Math.round(alpha(held ? 0.8f : 0.42f)), 255, 255, 255));
        line.setStrokeWidth(Math.max(1.2f, rad * 0.12f));
        c.drawLine(rr.left + rad * 0.5f, rr.top + rad * 0.22f, rr.right - rad * 0.5f, rr.top + rad * 0.22f, line);
        line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
    }

    @Override protected void onDraw(Canvas c) {
        if (!available || !visible() && !editing) return;
        float dp = getResources().getDisplayMetrics().density;
        line.setStrokeWidth(Math.max(1.5f, 1.6f * dp));
        if (editing) { drawControls(c); drawEditor(c, dp); return; }
        // The show / hide button (when it is on): a small pad outline, mostly transparent over the game, fainter still while the controls are hidden
        boolean on = active();
        if (button) {
            float ta = on ? 1f : 0.7f;
            fill.setColor(Color.argb(Math.round(255 * 0.15f * ta), 0, 0, 0));
            c.drawCircle(tx, ty, tr, fill);
            line.setColor(Color.argb(Math.round(255 * 0.4f * ta), 255, 255, 255));
            c.drawCircle(tx, ty, tr, line);
            rect.set(tx - tr * 0.6f, ty - tr * 0.3f, tx + tr * 0.6f, ty + tr * 0.35f);
            c.drawRoundRect(rect, tr * 0.3f, tr * 0.3f, line);
            if (!on) c.drawLine(tx - tr * 0.65f, ty + tr * 0.65f, tx + tr * 0.65f, ty - tr * 0.65f, line);
        }
        if (!on) return;
        drawControls(c);
    }

    private void drawControls(Canvas c) {
        palette();
        for (int i = 0; i < n; i++) {
            boolean held = pressed[i] != 0;
            fill.setColor(held ? cFillHeld : cFill);
            line.setColor(held ? cLineHeld : cLine);
            if (kind[i] == STICK_DYNAMIC) { drawDynamicStick(c, i); continue; }
            if (kind[i] == STICK) { drawStick(c, i, held); continue; }
            if (kind[i] == DPAD) { drawDpad(c, i); continue; }
            if (shape[i] == SHAPE_SHOULDER) {
                rect.set(cx[i] - r[i], cy[i] - r[i] * 0.62f, cx[i] + r[i], cy[i] + r[i] * 0.62f);
                if (frost()) glassRound(c, rect, r[i] * 0.5f, held);
                else {
                    glowRound(c, rect, r[i] * 0.5f);
                    c.drawRoundRect(rect, r[i] * 0.5f, r[i] * 0.5f, fill);
                    c.drawRoundRect(rect, r[i] * 0.5f, r[i] * 0.5f, line);
                }
            } else if (frost()) {
                glassCircle(c, cx[i], cy[i], r[i], held);
            } else {
                glowCircle(c, cx[i], cy[i], r[i]);
                c.drawCircle(cx[i], cy[i], r[i], fill);
                c.drawCircle(cx[i], cy[i], r[i], line);
                // Sheikah: a second, thinner ring just inside the edge, the Slate's double outline
                if (sheikah()) {
                    line.setColor(Color.argb(Math.round(alpha(held ? 0.55f : 0.35f)), Color.red(SHEIKAH_HOT), Color.green(SHEIKAH_HOT), Color.blue(SHEIKAH_HOT)));
                    c.drawCircle(cx[i], cy[i], r[i] * 0.86f, line);
                    line.setColor(held ? cLineHeld : cLine);
                }
            }
            text.setColor(held ? cTextHeld : cText);
            text.setTextSize(r[i] * (label[i].length() > 1 ? 0.72f : 0.95f));
            c.drawText(label[i], cx[i], cy[i] - (text.descent() + text.ascent()) / 2, text);
            if (latched[i]) drawLatch(c, i);
        }
    }

    /** A latched guard: a bright ring outside the button and a small lock below it, so a button that is held with no finger on it can never be mistaken for one
     *  that is merely there (the shield is up, and the thumb is free to walk) */
    private void drawLatch(Canvas c, int i) {
        int hot = sheikah() ? SHEIKAH_HOT : Color.WHITE;
        line.setColor(Color.argb(alpha(0.95f), Color.red(hot), Color.green(hot), Color.blue(hot)));
        line.setStrokeWidth(Math.max(2f, r[i] * 0.09f));
        c.drawCircle(cx[i], cy[i], r[i] * 1.16f, line);
        float dp = getResources().getDisplayMetrics().density;
        line.setStrokeWidth(Math.max(1.5f, 1.6f * dp));
        // The lock: a small body with a shackle over it, at the button's lower right where the eye already is
        float sz = r[i] * 0.34f, lx = cx[i] + r[i] * 0.86f, ly = cy[i] + r[i] * 0.86f;
        fill.setColor(Color.argb(alpha(0.95f), Color.red(hot), Color.green(hot), Color.blue(hot)));
        rect.set(lx - sz, ly - sz * 0.35f, lx + sz, ly + sz * 0.95f);
        c.drawRoundRect(rect, sz * 0.25f, sz * 0.25f, fill);
        line.setColor(Color.argb(alpha(0.95f), Color.red(hot), Color.green(hot), Color.blue(hot)));
        c.drawArc(lx - sz * 0.58f, ly - sz * 1.15f, lx + sz * 0.58f, ly + sz * 0.15f, 180, 180, false, line);
    }

    /** The editor: the picture's outline, each group's frame (the one held filled), the buttons along the top and what to do */
    private void drawEditor(Canvas c, float dp) {
        int w = getWidth(), h = getHeight();
        float u = unit();
        line.setColor(Color.argb(200, 255, 210, 60));
        rect.set(picX * w, picY * h, (picX + picW) * w, (picY + picH) * h);
        if (dragG == GROUPS) { fill.setColor(Color.argb(50, 255, 210, 60)); c.drawRect(rect, fill); }
        c.drawRect(rect, line);
        for (int g = 0; g < GROUPS; g++) {
            if (gbox[g] == null) continue;
            line.setColor(g == dragG ? Color.argb(255, 255, 210, 60) : Color.argb(160, 255, 255, 255));
            rect.set(gbox[g]); rect.inset(-4 * u, -4 * u);
            if (g == dragG) { fill.setColor(Color.argb(60, 255, 210, 60)); c.drawRoundRect(rect, 8 * u, 8 * u, fill); }
            c.drawRoundRect(rect, 8 * u, 8 * u, line);
        }
        float bw = 74 * u, bh = 34 * u, gap = 8 * u, x = (w - (TOOL.length * bw + (TOOL.length - 1) * gap)) / 2, y = 14 * u;
        text.setTextSize(15 * u);
        for (int k = 0; k < TOOL.length; k++, x += bw + gap) {
            if (tool[k] == null) tool[k] = new RectF();
            tool[k].set(x, y, x + bw, y + bh);
            boolean cur = k <= 2 && Math.abs(placeY - k * 0.5f) < 0.01f;
            fill.setColor(k == 4 ? Color.argb(230, 255, 210, 60) : cur ? Color.argb(230, 255, 255, 255) : Color.argb(200, 40, 40, 40));
            c.drawRoundRect(tool[k], 8 * u, 8 * u, fill);
            line.setColor(Color.argb(220, 255, 255, 255));
            c.drawRoundRect(tool[k], 8 * u, 8 * u, line);
            text.setColor(k == 4 || cur ? Color.BLACK : Color.WHITE);
            c.drawText(TOOL[k], tool[k].centerX(), tool[k].centerY() - (text.descent() + text.ascent()) / 2, text);
        }
        text.setTextSize(13 * u);
        text.setColor(Color.argb(230, 255, 255, 255));
        String hint = dragG >= 0 && dragG < GROUPS ? GROUP_NAME[dragG] + "：拖动以移动，用第二根手指调整大小（" + Math.round(gsc[dragG] * 100) + " %)"
                : dragG == GROUPS ? "画面：拖入黑边" : "拖动按键或画面；捏合按键可调整大小";
        c.drawText(hint, w / 2f, y + bh + 22 * u, text);
    }

    /**
     * A floating stick — either of them: both sticks work the way a phone game's does (2026-12-05, user's ask), so a thumb that lands anywhere in its corner
     * gets the stick under it, and the stick is drawn where the thumb is, not where the layout put it. Waiting, only a faint ring marks the home spot.
     */
    private void drawDynamicStick(Canvas c, int i) {
        int s = stick[i];
        float sx = sticks[2 * s], sy = sticks[2 * s + 1];
        boolean held = dynHeld[s];
        float ox = held ? dynCx[s] : cx[i], oy = held ? dynCy[s] : cy[i];
        float base = drawn[i] > 0 ? drawn[i] : r[i] * DYNAMIC_DRAWN;   // the stick's own size (its r is the larger grab zone)
        if (!held) {
            // Waiting: a very faint ring at where the layout puts the thumb's home, so it reads as a zone, never as a button to hit. The Slate draws it as a
            // dashed-looking pair of rings, so the zone reads without ever looking like a control that is there to be pressed
            if (sheikah()) {
                line.setColor(Color.argb(Math.round(alpha(0.18f)), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH)));
                c.drawCircle(ox, oy, base, line);
                line.setColor(Color.argb(Math.round(alpha(0.09f)), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH)));
                c.drawCircle(ox, oy, base * 0.62f, line);
            } else if (frost()) {
                line.setColor(Color.argb(Math.round(alpha(0.16f)), 255, 255, 255));
                c.drawCircle(ox, oy, base, line);
            } else {
                line.setColor(Color.argb(Math.round(255 * 0.15f * opacity), 255, 255, 255));
                c.drawCircle(ox, oy, base, line);
            }
            return;
        }
        float rr = base;   // the stick's drawn size: the grab zone is much larger than the stick itself
        boolean run = (pressed[i] & buttons[i]) != 0;
        if (frost()) {
            // The glass plate and its knob, both panes of the same smoked glass; the run shows as a bright rim, not as a coloured fill
            glassCircle(c, ox, oy, rr, false);
            float k = rr * 0.9f, kx = ox + sx * k, ky = oy - sy * k;
            glassCircle(c, kx, ky, rr * 0.46f, run || sx != 0 || sy != 0);
            if (run) {
                line.setColor(Color.argb(alpha(0.95f), 255, 255, 255));
                line.setStrokeWidth(Math.max(2.5f, rr * 0.07f));
                c.drawCircle(ox, oy, rr * 1.10f, line);
                line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
            }
            return;
        }
        fill.setColor(sheikah() ? Color.argb(alpha(0.30f), 0x06, 0x24, 0x2C) : Color.argb(alpha(0.18f), 0, 0, 0));
        c.drawCircle(ox, oy, rr, fill);
        glowCircle(c, ox, oy, rr);
        line.setColor(cLine);
        c.drawCircle(ox, oy, rr, line);
        if (sheikah()) {   // the Slate's inner ring, and a knob that glows once the thumb is over the sprint line
            line.setColor(Color.argb(Math.round(alpha(0.30f)), Color.red(SHEIKAH_HOT), Color.green(SHEIKAH_HOT), Color.blue(SHEIKAH_HOT)));
            c.drawCircle(ox, oy, rr * 0.84f, line);
        }
        float k = rr * 0.9f, kx = ox + sx * k, ky = oy - sy * k;   // the knob travels the whole radius, so the push reads at a glance
        // Running: a bright ring outside the stick, so a thumb that has come in off the rim can still see the run is on (the whole point of the two-stage
        // sprint: the push that starts it and the push that keeps it are not the same)
        if (run) {
            int hot = sheikah() ? SHEIKAH_HOT : Color.WHITE;
            line.setColor(Color.argb(alpha(0.95f), Color.red(hot), Color.green(hot), Color.blue(hot)));
            line.setStrokeWidth(Math.max(2.5f, rr * 0.08f));
            c.drawCircle(ox, oy, rr * 1.10f, line);
            line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
        }
        fill.setColor(run && sheikah() ? Color.argb(alpha(1f), Color.red(SHEIKAH_HOT), Color.green(SHEIKAH_HOT), Color.blue(SHEIKAH_HOT))
                : sheikah() ? Color.argb(alpha(0.55f), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH)) : Color.argb(alpha(0.62f), 255, 255, 255));
        c.drawCircle(kx, ky, rr * 0.46f, fill);
        line.setColor(cLineHeld);
        c.drawCircle(kx, ky, rr * 0.46f, line);
    }

    private void drawStick(Canvas c, int i, boolean held) {
        float sx = sticks[2 * stick[i]], sy = sticks[2 * stick[i] + 1];
        if (sx != 0 || sy != 0) held = true;
        fill.setColor(sheikah() ? Color.argb(alpha(0.26f), 0x06, 0x24, 0x2C) : Color.argb(alpha(0.25f), 0, 0, 0));
        c.drawCircle(cx[i], cy[i], r[i], fill);
        glowCircle(c, cx[i], cy[i], r[i]);
        line.setColor(cLine);
        c.drawCircle(cx[i], cy[i], r[i], line);
        float k = r[i] * 0.55f, kx = cx[i] + sx * k, ky = cy[i] - sy * k;
        fill.setColor(held ? (sheikah() ? cFillHeld : Color.argb(alpha(0.6f), 255, 255, 255)) : (sheikah() ? Color.argb(alpha(0.4f), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH)) : Color.argb(alpha(0.4f), 90, 90, 90)));
        c.drawCircle(kx, ky, r[i] * 0.45f, fill);
        line.setColor(held ? cLineHeld : cLine);
        c.drawCircle(kx, ky, r[i] * 0.45f, line);
    }

    /**
     * The D-pad. It used to be a ring with four small triangles in it — thin, crowded, and reading as decoration rather than as a pad. This is the pad itself:
     * one cross-shaped plate under a disc, with a raised bar for each arm and a small chevron at its tip. The whole plate is glass on the frost skin and a dim
     * disc on the others; the arm being pressed lights up as a whole bar, so the direction a thumb is on is unmistakable at a glance.
     */
    private void drawDpad(Canvas c, int i) {
        float x = cx[i], y = cy[i], rr = r[i];
        float arm = rr * 0.34f, len = rr * 0.92f;   // the bar's half-width and its reach from the centre
        // 1) the plate: the cross under the disc, so the pad reads as one piece rather than four floating shapes
        path.reset();
        path.moveTo(x - arm, y - len); path.lineTo(x + arm, y - len); path.lineTo(x + arm, y - arm); path.lineTo(x + len, y - arm);
        path.lineTo(x + len, y + arm); path.lineTo(x + arm, y + arm); path.lineTo(x + arm, y + len); path.lineTo(x - arm, y + len);
        path.lineTo(x - arm, y + arm); path.lineTo(x - len, y + arm); path.lineTo(x - len, y - arm); path.lineTo(x - arm, y - arm);
        path.close();
        if (frost()) {
            frostPaint.setShader(new LinearGradient(x, y - rr, x, y + rr, frostTop, frostBot, Shader.TileMode.CLAMP));
            c.drawPath(path, frostPaint);
            frostPaint.setShader(null);
        } else {
            fill.setColor(sheikah() ? Color.argb(alpha(0.26f), 0x06, 0x24, 0x2C) : Color.argb(alpha(0.25f), 0, 0, 0));
            c.drawPath(path, fill);
        }
        // 2) the disc over the cross's centre: hides the seams and gives the pad a hub
        if (frost()) glassCircle(c, x, y, rr, false);
        else {
            c.drawCircle(x, y, rr, fill);
            line.setColor(cLine);
            c.drawCircle(x, y, rr, line);
        }
        // 3) one raised bar per arm, lit when that direction is held
        long[] dirs = {UP, RIGHT, DOWN, LEFT};
        float[][] vec = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int k = 0; k < 4; k++) {
            boolean held = (pressed[i] & dirs[k]) != 0;
            float vx = vec[k][0], vy = vec[k][1];
            // the bar runs from just off the hub to the arm's tip; drawn as a thick line with round caps
            float x0 = x + vx * rr * 0.30f, y0 = y + vy * rr * 0.30f;
            float x1 = x + vx * len * 0.92f, y1 = y + vy * len * 0.92f;
            Paint p = held ? fill : line;   // reuse the two paints so no allocation happens in a draw
            if (frost()) {
                line.setColor(Color.argb(Math.round(alpha(held ? 0.92f : 0.30f)), 255, 255, 255));
                line.setStrokeWidth(arm * 1.5f);
                line.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(x0, y0, x1, y1, line);
            } else {
                p.setColor(held ? (sheikah() ? Color.argb(alpha(0.95f), Color.red(SHEIKAH_HOT), Color.green(SHEIKAH_HOT), Color.blue(SHEIKAH_HOT)) : Color.argb(alpha(0.90f), 255, 255, 255))
                        : (sheikah() ? Color.argb(alpha(0.50f), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH)) : Color.argb(alpha(0.32f), 255, 255, 255)));
                p.setStyle(Paint.Style.FILL);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(arm * 1.5f);
                c.drawLine(x0, y0, x1, y1, p);
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setStyle(line == p ? Paint.Style.STROKE : Paint.Style.FILL);
            }
            // the chevron at the tip: a small arrow, so the arm reads as a direction and not just a bar
            path.reset();
            float tx = x + vx * len * 0.72f, ty = y + vy * len * 0.72f, cw = arm * 0.86f, ct = arm * 0.30f;
            path.moveTo(tx + vx * ct, ty + vy * ct);
            path.lineTo(tx - vy * cw - vx * ct, ty + vx * cw - vy * ct);
            path.lineTo(tx + vy * cw - vx * ct, ty - vx * cw - vy * ct);
            path.close();
            if (frost()) {
                fill.setColor(Color.argb(Math.round(alpha(held ? 0.95f : 0.55f)), 12, 16, 20));
                c.drawPath(path, fill);
            } else {
                fill.setColor(held ? (sheikah() ? Color.argb(alpha(0.95f), 0x03, 0x1A, 0x20) : Color.argb(alpha(0.9f), 20, 20, 20))
                        : (sheikah() ? Color.argb(alpha(0.85f), Color.red(SHEIKAH), Color.green(SHEIKAH), Color.blue(SHEIKAH)) : Color.argb(alpha(0.7f), 255, 255, 255)));
                c.drawPath(path, fill);
            }
        }
        line.setStrokeWidth(Math.max(1.5f, 1.6f * getResources().getDisplayMetrics().density));
        line.setStrokeCap(Paint.Cap.BUTT);
        fill.setStyle(Paint.Style.FILL);
    }

    // ---- Settings: opacity, size and the haptic tick, kept in the app's preferences ----
    /** What a long press on the show / hide button opens: GameActivity's in-game panel (SidePanel), which holds these rows (controlRows) */
    Runnable openSettings;
    private void settings() { if (openSettings != null) openSettings.run(); }

    /** The on-screen controls' rows of the in-game panel: Auto / On / Off, opacity, size, the haptic tick, the log over the game, Reset and the layout editor; each applies at once (kept for every game) */
    void controlRows(Context ctx, LinearLayout box) {
        // The layout style first: the console's Pro Controller, or the phone-first one (a floating stick and a look area). Kept per game
        TextView st = new TextView(ctx);
        st.setText("布局：" + (style == STYLE_MOBILE ? "手游式（浮动摇杆＋滑动视角）" : "手柄式（虚拟 Pro 手柄）"));
        box.addView(st);
        RadioGroup sg = new RadioGroup(ctx);
        sg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < STYLE_NAMES.length; i++) { RadioButton b = new RadioButton(ctx); b.setId(4200 + i); b.setText(STYLE_NAMES[i]); sg.addView(b); }
        sg.check(4200 + style);
        sg.setOnCheckedChangeListener((g, id) -> setStyle(id - 4200));
        box.addView(sg);
        RadioGroup mg = new RadioGroup(ctx);
        mg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < MODE_NAMES.length; i++) { RadioButton b = new RadioButton(ctx); b.setId(4000 + i); b.setText(MODE_NAMES[i]); mg.addView(b); }
        mg.check(4000 + mode);
        mg.setOnCheckedChangeListener((g, id) -> { mode(ctx, id - 4000); setMode(id - 4000); });
        box.addView(mg);
        TextView ol = new TextView(ctx), sl = new TextView(ctx);
        SeekBar os = new SeekBar(ctx), ss = new SeekBar(ctx);
        CheckBox hb = new CheckBox(ctx), lb = new CheckBox(ctx), tb = new CheckBox(ctx);
        os.setMax(90); os.setProgress(Math.round(opacity * 100) - 10);   // 10..100 %
        ss.setMax(90); ss.setProgress(Math.round(scale * 100) - 60);     // 60..150 %
        os.setKeyProgressIncrement(5); ss.setKeyProgressIncrement(5);   // the D-pad's left / right: 5 % a press
        hb.setText("按下时震动"); hb.setChecked(haptics);
        lb.setText("在游戏画面上显示日志"); lb.setChecked(showLog(ctx));
        tb.setText("显示/隐藏按钮（顶部居中）"); tb.setChecked(button);
        tb.setOnCheckedChangeListener((b, v) -> setToggleButton(v));
        Runnable labels = () -> { ol.setText("不透明度 " + (os.getProgress() + 10) + " %"); sl.setText("尺寸 " + (ss.getProgress() + 60) + " %"); };
        labels.run();
        SeekBar.OnSeekBarChangeListener live = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
                labels.run();
                opacity = (os.getProgress() + 10) / 100f;
                float ns = (ss.getProgress() + 60) / 100f;
                if (ns != scale) { scale = ns; layout(getWidth(), getHeight()); }
                invalidate();
                save();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        };
        os.setOnSeekBarChangeListener(live);
        ss.setOnSeekBarChangeListener(live);
        hb.setOnCheckedChangeListener((b, v) -> { haptics = v; save(); });
        lb.setOnCheckedChangeListener((b, v) -> prefs().edit().putBoolean("log", v).commit());
        android.widget.Button reset = new android.widget.Button(ctx);
        reset.setText("重置按键");
        reset.setOnClickListener(v -> { os.setProgress(50); ss.setProgress(40); hb.setChecked(true); });   // 60 % opacity, 100 % size, the tick on
        box.addView(ol); box.addView(os); box.addView(sl); box.addView(ss); box.addView(hb); box.addView(lb); box.addView(tb); box.addView(reset);
        // The skin: the plain white rings, or the Sheikah Slate's dark glass with a cyan glow. Kept for every game; applied at once
        TextView sk = new TextView(ctx);
        sk.setText("皮肤");
        RadioGroup skg = new RadioGroup(ctx);
        skg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < SKIN_NAMES.length; i++) { RadioButton b = new RadioButton(ctx); b.setId(4300 + i); b.setText(SKIN_NAMES[i]); skg.addView(b); }
        skg.check(4300 + skinChoice());
        skg.setOnCheckedChangeListener((g, id) -> setSkin(id - 4300));
        box.addView(sk); box.addView(skg);
        // 间距: how far the clusters sit from the thumb's corner. On a tablet the automatic layout is already in screen heights, so this only widens or tightens it
        TextView sp = new TextView(ctx);
        sp.setText("间距");
        RadioGroup spg = new RadioGroup(ctx);
        spg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < SPREAD_NAMES.length; i++) { RadioButton b = new RadioButton(ctx); b.setText(SPREAD_NAMES[i]); b.setId(4400 + i); spg.addView(b); }
        spg.check(4400 + spread);
        spg.setOnCheckedChangeListener((g, id) -> setSpread(id - 4400));
        box.addView(sp); box.addView(spg);
        // The phone-first layout's feel knobs. Each writes to the host at once (Native.touchTune), so the panel can be opened and the stick tried without leaving
        // the game. 奔跑触发 and 保持 together are the two-stage sprint: the push starts it at 奔跑触发 (the frame it is reached), and it stays on down to
        // 保持 × 奔跑触发, so the thumb can come in off the rim to steer a narrow ledge without dropping to a walk
        TextView vl = new TextView(ctx), rl = new TextView(ctx), kl = new TextView(ctx), fl = new TextView(ctx);
        SeekBar vs = new SeekBar(ctx), rs = new SeekBar(ctx), ks = new SeekBar(ctx), fs = new SeekBar(ctx);
        vs.setMax(100); vs.setProgress(lookStep(lookFull));     // 0.5x .. 3x the default speed, the default a third of the way in
        rs.setMax(50); rs.setProgress(runStep(dynRun));         // where the sprint comes on: 0.78 .. 1.0 of full tilt
        ks.setMax(50); ks.setProgress(keepStep(runKeep));       // how far back in it stays on: 0.50 .. 0.95 of the trigger
        fs.setMax(27); fs.setProgress(fullStep(dynFull));       // 0.10 .. 0.35 h from where the thumb lands to full tilt
        Runnable feel = () -> {
            vl.setText("视角速度 " + Math.round(100 * LOOK_FULL / lookFullOf(vs.getProgress())) + " %");
            rl.setText("奔跑触发 " + Math.round(runOf(rs.getProgress()) * 100) + " %（越大越难跑起来）");
            kl.setText("奔跑保持 " + Math.round(keepOf(ks.getProgress()) * 100) + " %（回收到这里仍保持奔跑）");
            fl.setText("摇杆圈 " + Math.round(fullOf(fs.getProgress()) * 100) + " %（越大要推得越远）");
        };
        feel.run();
        SeekBar.OnSeekBarChangeListener fl2 = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
                lookFull = lookFullOf(vs.getProgress());
                dynRun = runOf(rs.getProgress());
                runKeep = keepOf(ks.getProgress());
                dynFull = fullOf(fs.getProgress());
                feel.run();
                if (input) Native.touchTune(dynFull, dynRun, runKeep, lookFull);
                prefs().edit().putFloat("dyn_full", dynFull).putFloat("dyn_run", dynRun).putFloat("run_keep", runKeep).putFloat("look_full", lookFull).commit();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        };
        vs.setOnSeekBarChangeListener(fl2); rs.setOnSeekBarChangeListener(fl2); ks.setOnSeekBarChangeListener(fl2); fs.setOnSeekBarChangeListener(fl2);
        box.addView(vl); box.addView(vs); box.addView(rl); box.addView(rs); box.addView(kl); box.addView(ks); box.addView(fl); box.addView(fs);
        // What the two-stage sprint and the latched guards do, in the player's words: neither is a thing to discover by poking at the screen
        TextView tip = new TextView(ctx);
        tip.setText("冲刺：推到「奔跑触发」当帧即冲刺，回收到「奔跑保持」以上仍是奔跑（可边跑边转向），回中或抬手才停。\n"
                + "举盾 / 举弓：轻点 ZL、ZR 即可锁定（按一下就放手，按键会一直按着），此时摇杆只走不冲；再点一次解除。");
        tip.setTextSize(13f);
        tip.setAlpha(0.85f);
        box.addView(tip);
        android.widget.Button ed = new android.widget.Button(ctx);   // the layout editor (runs onEditStart); the picture's position is in the panel's Picture rows (positionRows)
        ed.setText("编辑按键布局…（拖动移动，双指缩放）");
        ed.setOnClickListener(v -> startEditLayout());
        box.addView(ed);
    }

    // The feel sliders, in the knob's own units. Each mapping is invertible, so a saved value comes back at the same slider position
    private static int lookStep(float f) { return Math.round((float) (Math.log(f / LOOK_FULL) / Math.log(3f) + 0.5f) * 100); }   // 3x at 100, the default at 50
    private static float lookFullOf(int p) { float k = Math.max(0, Math.min(100, p)) / 100f - 0.5f; return LOOK_FULL * (float) Math.pow(3f, k * 2f); }
    private static int runStep(float v) { return Math.round((v - 0.78f) / 0.22f * 50); }
    private static float runOf(int p) { return 0.78f + Math.max(0, Math.min(50, p)) / 50f * 0.22f; }
    private static int keepStep(float v) { return Math.round((v - 0.50f) / 0.45f * 50); }
    private static float keepOf(int p) { return 0.50f + Math.max(0, Math.min(50, p)) / 50f * 0.45f; }
    private static int fullStep(float v) { return Math.round((v - 0.10f) / 0.25f * 27); }
    private static float fullOf(int p) { return 0.10f + Math.max(0, Math.min(27, p)) / 27f * 0.25f; }

    /** The skin, kept for every game: applied to the drawing at once */
    void setSkin(int s) {
        if (s == skin) return;
        skin = s;
        prefs().edit().putInt("skin", s).commit();
        Native.note("on-screen controls: skin " + SKIN_NAMES[s]);
        invalidate();
    }

    /** 间距: the mobile layout is laid out again (the console layout ignores it) */
    void setSpread(int s) {
        if (s == spread) return;
        spread = s;
        prefs().edit().putInt("spread", s).commit();
        Native.note("on-screen controls: 间距 " + SPREAD_NAMES[s]);
        relayout();
    }

    /** Switch the layout while the game runs: the view lays itself out again and the host takes the new controls at once; kept for this game */
    void setStyle(int s) {
        if (s == style) return;
        style = s;
        style(getContext(), title, s);
        Native.note("on-screen controls: " + STYLE_NAMES[s] + " layout for " + title);
        lookId = -1;
        lookLoop(false);
        dynHeld[0] = dynHeld[1] = false; dynId[0] = dynId[1] = -1; dynK[0] = dynK[1] = -1;
        relayout();
    }

    /** Whether GameActivity keeps the newest log lines over the picture once the game draws (off by default; the settings dialog's last box) */
    static boolean showLog(Context c) { return Prefs.open(c, "touch_controls").getBoolean("log", false); }

    private void save() { prefs().edit().putFloat("opacity", opacity).putFloat("scale", scale).putBoolean("haptics", haptics).commit(); }
}
