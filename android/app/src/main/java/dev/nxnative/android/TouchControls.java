package dev.nxnative.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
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
    private static final int BUTTON = 0, STICK = 1, DPAD = 2, MAX = 24;   // input_map.h NXT_*, NXT_MAX
    private static final int SHAPE_ROUND = 0, SHAPE_SHOULDER = 1;

    private boolean input;   // the host takes touches (nxhost_input_touch); not final: a field-initializer lambda (arCancel) may not read a blank final
    private SharedPreferences prefs() { return Prefs.open(getContext(), "touch_controls"); }   // read again when the other process wrote it (Prefs.open)
    private boolean available;     // the host takes a layout (nxhost_touch_controls_set): the controls can be drawn
    private boolean shown = true, gamepad;
    private boolean button = true;   // the show / hide button is there (toggleButton): without it the controls are never hidden by it
    private int mode = MODE_AUTO;   // the "虚拟按键" setting (setMode)
    private float opacity, scale;
    private boolean haptics;

    // PEANUTS(upstream-candidate) begin: the sticks' feel, the auto run and the macro buttons (kept in "touch_controls", live through relayout)
    private float sensL = 1f, sensR = 1.5f;        // the sticks' output multipliers; the camera's is lifted by default (拖到一半就满速)
    private float grabMul = 1.4f;                  // a stick's grab radius in radii (the editor draws it dashed: 感应区 / 视角区)
    private float arThresh = 0.9f, arTime = 6.5f;  // the auto run: the release deflection that latches it; the sprint hold (≈ one full stamina wheel — the touch layer cannot see the wheel)
    private boolean arOn = true, arSprint;         // the auto run: on; sprint mode holds B as well
    private static final String[] MACRO_KEY = {"macroParry", "macroBack", "macroSide"};
    private final boolean[] macro = new boolean[3];   // 一键盾反 ZL→A · 一键后闪 ZL→B · 一键侧闪 ZL→X, off by default
    private boolean autorun;                       // latched now (the host says; the badge over the left stick)
    // PEANUTS(upstream-candidate) end

    // The layout in pixels, as the host has it
    private int n;
    private final int[] kind = new int[MAX], stick = new int[MAX], shape = new int[MAX];
    private final long[] buttons = new long[MAX];
    private final float[] cx = new float[MAX], cy = new float[MAX], r = new float[MAX];
    private final String[] label = new String[MAX];
    private final float[] dx = new float[MAX], dy = new float[MAX], csc = new float[MAX];   // PEANUTS: each control's own nudge (the editor's arrows) and size; units, and a multiplier
    private final boolean[] isMacro = new boolean[MAX];   // PEANUTS: the macro buttons fire from the launcher, no touch of theirs reaches the host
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
    // The layout editor (startEditLayout), PEANUTS: 王者/吃鸡式 — a tap selects a control, dragging moves it (or, with 成组 on, its whole group), the bottom bar's arrows
    // take the fine steps (a unit is about 2.5 px on the Y700, held they repeat), a pinch scales the group; the toolbar sits at the bottom, where an 8.8" thumb reaches
    private boolean editing;
    private int dragG = -1, dragId = -1, pinchId = -1;   // dragG: GROUPS for the picture only
    private int sel = -1;                // the selected control
    private boolean selGroup;            // 成组: the arrows and the drag move the whole group
    private int dragI = -1, heldBtn = -1;   // the control being dragged, the toolbar button held down (the arrows repeat while held)
    private boolean moved;
    private float lastX, lastY, downX, downY, pinchD0, pinchS0;
    // The editor's buttons (id = index, all in the bottom bar): 还原此键 · 尺寸 − ＋ · 成组 ‖ 重置 · 画面 顶部/居中/底部 · 完成 ‖ the eight arrows
    private static final int B_RESET_SEL = 0, B_SIZE_MINUS = 1, B_SIZE_PLUS = 2, B_GROUP = 3,
            B_RESET_ALL = 4, B_TOP = 5, B_CENTRE = 6, B_BOTTOM = 7, B_DONE = 8,
            B_NW = 9, B_N = 10, B_NE = 11, B_W = 12, B_E = 13, B_SW = 14, B_S = 15, B_SE = 16,
            B_UNDO = 17, B_REDO = 18, B_PRESET = 19, B_SNAP = 20, B_BTNS = 21;
    private static final String[] BTN_LABEL = {"还原", "−", "＋", "组", "重置", "顶部", "居中", "底部", "完成", "撤销", "重做", "预设", "吸附"};
    private final RectF[] btnRect = new RectF[B_BTNS];
    private final boolean[] btnShow = new boolean[B_BTNS];
    // 撤销 / 重做: snapshots of every group's and control's transform plus the picture's place, taken before each change (drag start, an arrow, a size step,
    // a preset, a reset); kept in units, so a screen-shape change mid-edit just clears them
    private static final int UNDO_MAX = 40;
    private static final class Snap {
        final float[] gdx, gdy, gsc, dx, dy, csc, place = new float[2];
        Snap(TouchControls v) {
            gdx = v.gdx.clone(); gdy = v.gdy.clone(); gsc = v.gsc.clone();
            dx = v.dx.clone(); dy = v.dy.clone(); csc = v.csc.clone();
            place[0] = v.placeX; place[1] = v.placeY;
        }
        void restore(TouchControls v) {
            System.arraycopy(gdx, 0, v.gdx, 0, gdx.length); System.arraycopy(gdy, 0, v.gdy, 0, gdy.length); System.arraycopy(gsc, 0, v.gsc, 0, gsc.length);
            System.arraycopy(dx, 0, v.dx, 0, dx.length); System.arraycopy(dy, 0, v.dy, 0, dy.length); System.arraycopy(csc, 0, v.csc, 0, csc.length);
            v.placeX = place[0]; v.placeY = place[1];
        }
    }
    private final java.util.ArrayDeque<Snap> undo = new java.util.ArrayDeque<>(), redo = new java.util.ArrayDeque<>();
    private void pushUndo() { undo.push(new Snap(this)); if (undo.size() > UNDO_MAX) undo.removeLast(); redo.clear(); }
    private void doUndo() { if (undo.isEmpty()) return; redo.push(new Snap(this)); undo.pop().restore(this); selGroup = false; relayout(); saveLayout(); invalidate(); }
    private void doRedo() { if (redo.isEmpty()) return; undo.push(new Snap(this)); redo.pop().restore(this); selGroup = false; relayout(); saveLayout(); invalidate(); }
    private final Runnable btnRepeat = new Runnable() {
        @Override public void run() { if (heldBtn >= B_NW) { tapButton(heldBtn); postDelayed(this, 30); } }
    };

    private final long[] pressed = new long[MAX], prev = new long[MAX];
    private final float[] sticks = new float[4];
    private int toggleId = -1;
    private boolean toggleLong;
    private int macroId = -1;   // PEANUTS: the finger on a macro button, if any
    private final Runnable longPress = () -> { toggleLong = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); settings(); };

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), dash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    TouchControls(Context c, boolean input) {
        super(c);
        this.input = input;
        opacity = prefs().getFloat("opacity", 0.6f);
        scale = prefs().getFloat("scale", 1f);
        haptics = prefs().getBoolean("haptics", true);
        shown = prefs().getBoolean("shown", true);
        sensL = prefs().getFloat("sensL", 1f); sensR = prefs().getFloat("sensR", 1.5f);
        grabMul = prefs().getFloat("grab", 1.4f);
        arThresh = prefs().getFloat("arThresh", 0.9f); arTime = prefs().getFloat("arTime", 6.5f);
        arOn = prefs().getBoolean("ar", true); arSprint = prefs().getBoolean("arSprint", false);
        for (int i = 0; i < 3; i++) macro[i] = prefs().getBoolean(MACRO_KEY[i], false);
        line.setStyle(Paint.Style.STROKE);
        dash.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFakeBoldText(true);
        setHapticFeedbackEnabled(true);
    }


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
    private int add(int k, long b, int s, int sh, float x, float y, float rad, String lb) { return add(k, b, s, sh, x, y, rad, lb, false); }

    private int add(int k, long b, int s, int sh, float x, float y, float rad, String lb, boolean mac) {
        if (n >= MAX) return -1;
        kind[n] = k; buttons[n] = b; stick[n] = s; shape[n] = sh; cx[n] = x; cy[n] = y; r[n] = rad; label[n] = lb; isMacro[n] = mac;
        return n++;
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

    private void layout(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float dp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, getResources().getDisplayMetrics()), u = unit();
        String key = Math.round(w / u / 40) + "x" + Math.round(h / u / 40);
        if (!key.equals(prof)) { prof = key; load(); }   // a new screen shape (a fold, an unfold): its own layout
        float[] p = PictureFit.rect(w, h, placeX, placeY, stretch, pictureSize, aspect);
        picX = p[0]; picY = p[1]; picW = p[2]; picH = p[3];
        if (input) { Native.picturePlace(placeX, placeY); Native.touchLayout(w, h, picX, picY, picW, picH); }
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
        // Left: the stick high, the D-pad low, centred in the bar when it is wide enough
        float top = shY + rSh + 10 * d;
        float lx = Math.max(m + rStick, bar / 2), ly = Math.max(y0 + bh * 0.45f, top + rStick);
        int ls = add(STICK, 0, 0, SHAPE_ROUND, lx, ly, rStick, "");
        add(DPAD, UP | DOWN | LEFT | RIGHT, 0, SHAPE_ROUND, Math.max(m + rPad, bar / 2), h - m - rPad, rPad, "");
        float diag = (rStick + rClick + 6 * d) * 0.7071f;
        add(BUTTON, LS, 0, SHAPE_ROUND, lx + diag, ly + diag, rClick, "L3");
        // Right: the face buttons high (A right, B bottom, X top, Y left, as on a Switch), the right stick low
        float fx = Math.min(w - m - rFace - off, w - bar / 2), fy = ly;
        add(BUTTON, A, 0, SHAPE_ROUND, fx + off, fy, rFace, "A");
        add(BUTTON, B, 0, SHAPE_ROUND, fx, fy + off, rFace, "B");
        add(BUTTON, X, 0, SHAPE_ROUND, fx, fy - off, rFace, "X");
        add(BUTTON, Y, 0, SHAPE_ROUND, fx - off, fy, rFace, "Y");
        float rx = Math.min(w - m - rRight, w - bar / 2), ry = h - m - rRight;
        add(STICK, 0, 1, SHAPE_ROUND, rx, ry, rRight, "");
        float diagR = (rRight + rClick + 6 * d) * 0.7071f;
        add(BUTTON, RS, 0, SHAPE_ROUND, rx - diagR, ry - diagR, rClick, "R3");
        // PEANUTS: − 在 D-pad 正上方、+ 在右摇杆正上方 — they used to sit in the shoulders' row with L / R, out of an 8.8" tablet thumb's reach
        float dpx = Math.max(m + rPad, bar / 2), dpy = h - m - rPad;
        add(BUTTON, MINUS, 0, SHAPE_ROUND, dpx, dpy - rPad - rSmall - 6 * d, rSmall, "−");
        add(BUTTON, PLUS, 0, SHAPE_ROUND, rx, ry - rRight - rSmall - 6 * d, rSmall, "+");
        // PEANUTS: the macro buttons (面板里开，默认关), a row above the left stick
        if (macro[0] || macro[1] || macro[2]) {
            float rMac = 22 * d, myM = ly - rStick - rMac - 8 * d;
            if (macro[0]) add(BUTTON, 0, 0, SHAPE_ROUND, lx - 2.4f * rMac, myM, rMac, "盾反", true);
            if (macro[1]) add(BUTTON, 0, 0, SHAPE_ROUND, lx, myM, rMac, "后闪", true);
            if (macro[2]) add(BUTTON, 0, 0, SHAPE_ROUND, lx + 2.4f * rMac, myM, rMac, "侧闪", true);
        }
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
        // PEANUTS: each control's own nudge and size, over the group's transform
        for (int i = 0; i < n; i++) { cx[i] += dx[i] * u; cy[i] += dy[i] * u; r[i] *= csc[i]; }
        tr = 10 * u; tx = w / 2f; ty = m + tr;   // small and faint (onDraw); its touch area is larger (onToggle)
        // The host's units: centres normalized to the view, radii in units of its height; each control also carries its grab radius (sticks: 感应范围, the D-pad 1.3, the rest 1)
        float[] f = new float[n * 7];
        for (int i = 0; i < n; i++) {
            f[7 * i] = kind[i]; f[7 * i + 1] = buttons[i]; f[7 * i + 2] = stick[i];
            f[7 * i + 3] = cx[i] / w; f[7 * i + 4] = cy[i] / h; f[7 * i + 5] = r[i] / h;
            f[7 * i + 6] = kind[i] == STICK ? grabMul : kind[i] == DPAD ? 1.3f : 1f;
        }
        int kept = input ? Native.touchControlsSet(f) : -1;
        if (input) { Native.touchSens(sensL, sensR); Native.touchAutorun(arOn, arSprint, arThresh); }   // PEANUTS: the sticks' feel and the auto run, live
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
        if (isMacro[i]) return -1;   // PEANUTS: the macro buttons follow no group
        long b = buttons[i];
        if (kind[i] == STICK) return stick[i] == 0 ? 0 : 3;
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
                cx[i] = mx + (cx[i] - mx) * sc + gdx[g] * u; cy[i] = my + (cy[i] - my) * sc + gdy[g] * u; r[i] *= sc;
                x0 = Math.min(x0, cx[i] - r[i]); y0 = Math.min(y0, cy[i] - r[i]); x1 = Math.max(x1, cx[i] + r[i]); y1 = Math.max(y1, cy[i] + r[i]);
            }
            float ox = x0 < 0 ? -x0 : x1 > w ? w - x1 : 0, oy = y0 < 0 ? -y0 : y1 > h ? h - y1 : 0;   // off the view: back inside
            if (ox != 0 || oy != 0) for (int i = 0; i < n; i++) if (groupOf(i) == g) { cx[i] += ox; cy[i] += oy; }
            gbox[g] = new RectF(x0 + ox, y0 + oy, x1 + ox, y1 + oy);
        }
    }

    private boolean custom() {
        for (int g = 0; g < GROUPS; g++) if (gdx[g] != 0 || gdy[g] != 0 || gsc[g] != 1) return true;
        for (int i = 0; i < n; i++) if (dx[i] != 0 || dy[i] != 0 || csc[i] != 1) return true;   // PEANUTS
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
        for (int i = 0; i < MAX; i++) {   // PEANUTS: each control's own nudge and size
            String[] t = prefs().getString("ctl" + i + "@" + prof, "0 0 1").split(" ");
            try { dx[i] = Float.parseFloat(t[0]); dy[i] = Float.parseFloat(t[1]); csc[i] = Float.parseFloat(t[2]); }
            catch (RuntimeException e) { dx[i] = 0; dy[i] = 0; csc[i] = 1; }
            if (!(csc[i] > 0)) csc[i] = 1;
        }
    }

    private void saveLayout() {
        SharedPreferences.Editor e = prefs().edit();
        for (int g = 0; g < GROUPS; g++) e.putString("group" + g + "@" + prof, gdx[g] + " " + gdy[g] + " " + gsc[g]);
        e.putString("picture@" + prof, placeX + " " + placeY);   // commit below: the game process may end right after (Stop)
        for (int i = 0; i < n; i++) e.putString("ctl" + i + "@" + prof, dx[i] + " " + dy[i] + " " + csc[i]);   // PEANUTS
        e.commit();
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
        sel = -1; selGroup = false; heldBtn = -1; dragI = -1; dragG = -1; pinchId = -1;   // PEANUTS: nothing selected yet
        undo.clear(); redo.clear();   // snapshots are in units of this screen shape only
        preset = Math.max(0, Math.min(PRESET_NAMES.length - 1, prefs().getInt("preset", 0)));
        snapGrid = prefs().getBoolean("snapGrid", true);
        Native.note("on-screen controls: the layout editor is open (screen " + prof + ")");
        apply();
    }

    private void endEditLayout() {
        editing = false; dragG = -1; dragId = -1; dragI = -1; pinchId = -1; heldBtn = -1;
        removeCallbacks(btnRepeat);
        saveLayout(); relayout();
        if (onEditEnd != null) onEditEnd.run();
    }

    private void resetLayout() {
        Arrays.fill(gdx, 0); Arrays.fill(gdy, 0); Arrays.fill(gsc, 1); placeX = 0.5f; placeY = defY();
        Arrays.fill(dx, 0); Arrays.fill(dy, 0); Arrays.fill(csc, 1);   // PEANUTS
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

    // ---- The editor's touches (PEANUTS): a toolbar button, a control (select it, maybe drag it) or the picture ----
    private boolean editTouch(MotionEvent e) {
        int act = e.getActionMasked(), i = e.getActionIndex(), id = e.getPointerId(i);
        float x = e.getX(i), y = e.getY(i);
        switch (act) {
            case MotionEvent.ACTION_DOWN: {
                removeCallbacks(btnRepeat); heldBtn = -1;
                int b = btnAt(x, y);
                if (b >= 0) { heldBtn = b; if (b >= B_NW) pushUndo(); tapButton(b); if (b >= B_NW) postDelayed(btnRepeat, 350); return true; }   // the arrows repeat while held
                dragI = -1; dragG = -1; moved = false;
                int k = controlAt(x, y);
                if (k >= 0) { if (sel != k) { sel = k; selGroup = false; } dragI = k; pushUndo(); }
                else if (x >= picX * getWidth() && x <= (picX + picW) * getWidth() && y >= picY * getHeight() && y <= (picY + picH) * getHeight()) { dragG = GROUPS; pushUndo(); }
                else { sel = -1; selGroup = false; }   // a tap on nothing: deselect
                dragId = id; downX = lastX = x; downY = lastY = y;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (pinchId < 0) {
                    int g = pinchGroup(), j = e.findPointerIndex(dragId);
                    if (g >= 0 && j >= 0) { pinchId = id; pinchD0 = (float) Math.hypot(x - e.getX(j), y - e.getY(j)); pinchS0 = gsc[g]; }
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (heldBtn >= 0) return true;   // a toolbar button: btnRepeat does the stepping
                int j = e.findPointerIndex(dragId);
                if (j < 0) return true;
                float mx = e.getX(j), my = e.getY(j), u = unit();
                if (pinchId >= 0) {
                    int q = e.findPointerIndex(pinchId), g = pinchGroup();
                    if (q >= 0 && pinchD0 > 0 && g >= 0) gsc[g] = Math.max(0.5f, Math.min(2f, pinchS0 * (float) Math.hypot(mx - e.getX(q), my - e.getY(q)) / pinchD0));
                } else if (dragI >= 0) {
                    if (!moved) { if (Math.hypot(mx - downX, my - downY) > 3 * u) { moved = true; lastX = mx; lastY = my; } }
                    else {
                        int g = groupOf(dragI);
                        if (selGroup && g >= 0) { gdx[g] += (mx - lastX) / u; gdy[g] += (my - lastY) / u; }   // 成组：整组一起走
                        else { dx[dragI] += (mx - lastX) / u; dy[dragI] += (my - lastY) / u; }
                        lastX = mx; lastY = my;
                    }
                } else if (dragG == GROUPS) {
                    float fx = getWidth() * (1 - picW), fy = getHeight() * (1 - picH);
                    if (fx > 1) placeX = snap(placeX + (mx - lastX) / fx);
                    if (fy > 1) placeY = snap(placeY + (my - lastY) / fy);
                    lastX = mx; lastY = my;
                }
                relayout();
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (id == pinchId) pinchId = -1;
                else if (id == dragId) { dragI = -1; dragG = -1; pinchId = -1; }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (heldBtn >= 0) { heldBtn = -1; removeCallbacks(btnRepeat); return true; }
                if (dragG == GROUPS) { placeX = snapEnd(placeX); placeY = snapEnd(placeY); relayout(); }
                if (dragI >= 0 || dragG == GROUPS) settle();   // 网格吸附: the drag's landing spot onto the 8-unit grid
                dragI = -1; dragG = -1; dragId = -1; pinchId = -1;
                saveLayout(); invalidate();
                return true;
            default:
                return true;
        }
    }

    /** The control under a point (the nearest centre within its reach), -1: none */
    private int controlAt(float x, float y) {
        int best = -1; float bd = Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            float ddx = x - cx[i], ddy = y - cy[i], d = (float) Math.hypot(ddx, ddy), reach = Math.max(r[i] * 1.15f, 20 * unit());
            if (d <= reach && d / r[i] < bd) { best = i; bd = d / r[i]; }
        }
        return best;
    }

    /** The group the pinch scales: the dragged control's own (a lone button still scales with its group), -1 when nothing is being dragged or the control is a macro's */
    private int pinchGroup() { return dragI >= 0 ? groupOf(dragI) : -1; }

    private int btnAt(float x, float y) {
        for (int k = 0; k < B_BTNS; k++) if (btnShow[k] && btnRect[k] != null && btnRect[k].contains(x, y)) return k;
        return -1;
    }

    private void tapButton(int b) {
        if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (b >= B_NW) { nudge(b); invalidate(); return; }   // the arrows push undo once, at the press (held repeats then undo as one step)
        switch (b) {
            case B_RESET_SEL:
                if (sel >= 0) {
                    pushUndo();
                    int g = groupOf(sel);
                    if (selGroup && g >= 0) { gdx[g] = 0; gdy[g] = 0; gsc[g] = 1; }
                    else { dx[sel] = 0; dy[sel] = 0; csc[sel] = 1; }
                    relayout();
                }
                break;
            case B_SIZE_MINUS:
            case B_SIZE_PLUS: {
                if (sel >= 0) {
                    pushUndo();
                    float k = b == B_SIZE_PLUS ? 1.05f : 1 / 1.05f;
                    int g = groupOf(sel);
                    if (selGroup && g >= 0) gsc[g] = Math.max(0.5f, Math.min(2f, gsc[g] * k));
                    else csc[sel] = Math.max(0.5f, Math.min(2f, csc[sel] * k));
                    relayout();
                }
                break;
            }
            case B_GROUP: if (sel >= 0) selGroup = !selGroup; break;
            case B_RESET_ALL: pushUndo(); resetLayout(); sel = -1; selGroup = false; break;
            case B_UNDO: doUndo(); break;
            case B_REDO: doRedo(); break;
            case B_PRESET: preset = (preset + 1) % PRESET_NAMES.length; applyPreset(preset); break;
            case B_SNAP: snapGrid = !snapGrid; prefs().edit().putBoolean("snapGrid", snapGrid).commit(); if (snapGrid) settle(); invalidate(); break;
            case B_TOP: case B_CENTRE: case B_BOTTOM:
                pushUndo();
                placeY = (b - B_TOP) * 0.5f; relayout(); saveLayout();
                break;
            case B_DONE:
                endEditLayout();
                Native.note("on-screen controls: layout kept for screen " + prof + (custom() ? "" : " (the automatic one)"));
                break;
        }
        invalidate();
    }

    /** The preset cycling in the toolbar (预设): 0 the automatic layout, 1 紧凑 (smaller, out towards the edges), 2 舒适 (bigger, a little inward) */
    private static final String[] PRESET_NAMES = {"默认", "紧凑", "舒适"};
    private int preset;
    private boolean snapGrid;

    private void applyPreset(int p) {
        pushUndo();
        Arrays.fill(gdx, 0); Arrays.fill(gdy, 0); Arrays.fill(gsc, 1);
        if (p == 1 || p == 2) {
            float sc = p == 1 ? 0.9f : 1.12f, out = p == 1 ? 12 : -7, up = p == 1 ? 8 : -5;   // units: sideways towards the nearer edge, the thumb band up / down a little
            for (int i = 0; i < n; i++) {
                int g = groupOf(i);
                if (g < 0 || g == 4) continue;   // the macro buttons follow no group; the shoulders' row is fine as it is
                float side = cx[i] < getWidth() / 2f ? -1 : 1;
                gdx[g] = side * out; gsc[g] = sc;
                if (g == 0 || g == 1) gdy[g] = -up;   // the left column: a touch up off the very edge
                else if (g == 2 || g == 3) gdy[g] = up;   // the right column: down, away from the shoulders
            }
        }
        preset = p; prefs().edit().putInt("preset", p).commit();
        relayout(); saveLayout();
        Native.note("on-screen controls: preset " + PRESET_NAMES[p]);
    }

    /** 网格吸附 on: pull a control's own nudge (or its group's) onto the 8-unit grid after a drag, so the arrows' 4-unit steps line up with it */
    private void settle() {
        if (!snapGrid) return;
        for (int g = 0; g < GROUPS; g++) { gdx[g] = Math.round(gdx[g] / 8f) * 8f; gdy[g] = Math.round(gdy[g] / 8f) * 8f; }
        for (int i = 0; i < n; i++) { dx[i] = Math.round(dx[i] / 8f) * 8f; dy[i] = Math.round(dy[i] / 8f) * 8f; }
    }

    /** One fine step of the arrows: 4 units (≈ 10 px on the Y700; held, the repeats are 30 ms apart), 单独 moves the control, 成组 moves its whole group */
    private void nudge(int b) {
        if (sel < 0) return;
        float gx = b == B_E || b == B_NE || b == B_SE ? 4 : b == B_W || b == B_NW || b == B_SW ? -4 : 0;
        float gy = b == B_S || b == B_SE || b == B_SW ? 4 : b == B_N || b == B_NE || b == B_NW ? -4 : 0;
        int g = groupOf(sel);
        if (selGroup && g >= 0) { gdx[g] += gx; gdy[g] += gy; }
        else { dx[sel] += gx; dy[sel] += gy; }
        relayout();
    }

    // The picture's position: free while dragged (clamped), pulled to the top, the centre and the bottom near them
    private static float snap(float v) { return Math.max(0, Math.min(1, v)); }
    private static float snapEnd(float v) {
        for (float t : new float[] {0, 0.5f, 1}) if (Math.abs(v - t) < 0.06f) return t;
        return v;
    }

    // ---- Touches: the show / hide button is the launcher's; every other pointer goes to the host ----
    private void send(int action, int id, float x, float y) { if (input) Native.touch(action, id, x / getWidth(), y / getHeight()); }

    private boolean onToggle(float x, float y) { float dx = x - tx, dy = y - ty, g = tr * 2.4f; return button && visible() && dx * dx + dy * dy <= g * g; }   // 24 units: a 48 dp target

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (editing) return editTouch(e);
        int act = e.getActionMasked();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex(), id = e.getPointerId(i);
                if (macroId < 0 && active()) {   // PEANUTS: the macro buttons first (盾反 etc.)
                    int m = macroAt(e.getX(i), e.getY(i));
                    if (m >= 0) { macroId = id; fireMacro(m); return true; }
                }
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
                for (int i = 0; i < e.getPointerCount(); i++) if (e.getPointerId(i) != toggleId && e.getPointerId(i) != macroId) send(act, e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex(), id = e.getPointerId(i);
                if (id == macroId) { macroId = -1; return true; }   // PEANUTS: the macro finishes on its own timers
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
                toggleId = -1; macroId = -1;
                removeCallbacks(longPress);
                send(act, 0, 0, 0);
                break;
            default:
                return true;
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
        // PEANUTS: the auto run's badge; in sprint mode the launcher itself counts the hold time (the touch layer cannot see the stamina wheel, so this is the
        // nearest thing to 解除于气喘: the lock drops when the time — one full wheel's worth of sprint — is up)
        boolean ar = Native.touchAutorunState();
        if (ar != autorun) {
            autorun = ar; changed = true;
            removeCallbacks(arCancel);
            if (ar && arSprint && arTime > 0) postDelayed(arCancel, Math.round(arTime * 1000f));
            if (ar && haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        if (tick && haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (changed) invalidate();
    }

    /** The sprint timer: the latch drops on its own when the time is up */
    private final Runnable arCancel = () -> {
        if (input) Native.touchAutorunCancel();
        if (autorun) { autorun = false; invalidate(); }
    };

    // ---- PEANUTS: the macro buttons (一键盾反 ZL→A, 一键后闪 ZL→B, 一键侧闪 ZL→X): synthesized touches, the timing of a quick shield-then-act ----
    private int macroAt(float x, float y) {
        for (int i = 0; i < n; i++)
            if (isMacro[i]) { float ddx = x - cx[i], ddy = y - cy[i]; if (ddx * ddx + ddy * ddy <= r[i] * r[i]) return i; }
        return -1;
    }

    private int controlOfButton(long b) { for (int i = 0; i < n; i++) if (kind[i] == BUTTON && buttons[i] == b) return i; return -1; }

    private void fireMacro(int m) {
        if (!input || !active()) return;
        int zl = controlOfButton(ZL), sec = controlOfButton(m == 0 ? A : m == 1 ? B : X);
        if (zl < 0 || sec < 0) return;
        if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        int z = 95, s = 96;   // synthesized fingers, ids no real pointer uses
        float zx = cx[zl], zy = cy[zl], sx = cx[sec], sy = cy[sec];
        send(MotionEvent.ACTION_DOWN, z, zx, zy);
        postDelayed(() -> send(MotionEvent.ACTION_DOWN, s, sx, sy), 100);
        postDelayed(() -> { send(MotionEvent.ACTION_UP, z, zx, zy); send(MotionEvent.ACTION_UP, s, sx, sy); poll(); }, 170);
    }

    // ---- Drawing ----
    private int alpha(float a) { return Math.max(0, Math.min(255, Math.round(255 * a * opacity))); }

    @Override protected void onDraw(Canvas c) {
        if (!available || !visible() && !editing) return;
        float dp = getResources().getDisplayMetrics().density;
        line.setStrokeWidth(Math.max(1.5f, 1.6f * dp));
        if (editing) { drawEditor(c, dp); return; }   // drawEditor draws the controls too (PEANUTS)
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
        drawAutorunBadge(c);   // PEANUTS
    }

    private void drawControls(Canvas c) {
        for (int i = 0; i < n; i++) {
            boolean held = pressed[i] != 0;
            fill.setColor(held ? Color.argb(alpha(0.55f), 255, 255, 255) : Color.argb(alpha(0.35f), 0, 0, 0));
            line.setColor(Color.argb(alpha(0.9f), 255, 255, 255));
            if (kind[i] == STICK) drawStick(c, i);
            else if (kind[i] == DPAD) drawDpad(c, i);
            else {
                if (shape[i] == SHAPE_SHOULDER) {
                    rect.set(cx[i] - r[i], cy[i] - r[i] * 0.62f, cx[i] + r[i], cy[i] + r[i] * 0.62f);
                    c.drawRoundRect(rect, r[i] * 0.5f, r[i] * 0.5f, fill);
                    c.drawRoundRect(rect, r[i] * 0.5f, r[i] * 0.5f, line);
                } else {
                    c.drawCircle(cx[i], cy[i], r[i], fill);
                    c.drawCircle(cx[i], cy[i], r[i], line);
                }
                text.setColor(held ? Color.argb(alpha(1f), 0, 0, 0) : Color.argb(alpha(1f), 255, 255, 255));
                text.setTextSize(r[i] * (label[i].length() > 1 ? 0.72f : 0.95f));
                c.drawText(label[i], cx[i], cy[i] - (text.descent() + text.ascent()) / 2, text);
            }
        }
    }

    /** The editor (PEANUTS): dashed grab rings for the sticks (感应区/视角区), the group frames, the selection's highlight and the toolbar — 全在屏幕底部 */
    private void drawEditor(Canvas c, float dp) {
        int w = getWidth(), h = getHeight();
        float u = unit();
        // The sticks' grab rings: what a touch may land in to take the stick (the 感应范围 setting; the native side grabs by the same circle)
        dash.setColor(Color.argb(150, 120, 200, 255));
        dash.setStrokeWidth(Math.max(1.5f, 1.4f * dp));
        dash.setPathEffect(new android.graphics.DashPathEffect(new float[] {7 * u, 6 * u}, 0));
        for (int i = 0; i < n; i++)
            if (kind[i] == STICK) {
                c.drawCircle(cx[i], cy[i], r[i] * grabMul, dash);
                text.setTextSize(11 * u); text.setColor(Color.argb(190, 120, 200, 255));
                c.drawText(stick[i] == 0 ? "感应区" : "视角区", cx[i], cy[i] - r[i] * grabMul - 6 * u, text);
            }
        dash.setPathEffect(null);
        drawControls(c);
        // The picture's outline and the group frames
        line.setColor(Color.argb(200, 255, 210, 60));
        rect.set(picX * w, picY * h, (picX + picW) * w, (picY + picH) * h);
        if (dragG == GROUPS) { fill.setColor(Color.argb(50, 255, 210, 60)); c.drawRect(rect, fill); }
        c.drawRect(rect, line);
        int selG = sel >= 0 ? groupOf(sel) : -1;
        for (int g = 0; g < GROUPS; g++) {
            if (gbox[g] == null) continue;
            boolean on = selGroup && g == selG, drag = dragI >= 0 && groupOf(dragI) == g;
            line.setColor(on || drag ? Color.argb(255, 255, 210, 60) : Color.argb(160, 255, 255, 255));
            if (on) dash.setPathEffect(new android.graphics.DashPathEffect(new float[] {7 * u, 6 * u}, 0));
            rect.set(gbox[g]); rect.inset(-4 * u, -4 * u);
            if (on || drag) { fill.setColor(Color.argb(60, 255, 210, 60)); c.drawRoundRect(rect, 8 * u, 8 * u, fill); }
            c.drawRoundRect(rect, 8 * u, 8 * u, line);
            if (on) dash.setPathEffect(null);
        }
        if (sel >= 0) {   // the selection's ring
            line.setColor(Color.argb(255, 255, 210, 60));
            line.setStrokeWidth(Math.max(2.5f, 2.4f * dp));
            c.drawCircle(cx[sel], cy[sel], r[sel] + 5 * u, line);
            line.setStrokeWidth(Math.max(1.5f, 1.6f * dp));
        }
        // ---- The toolbar, at the bottom (the old one sat at the top, out of an 8.8" thumb's reach) ----
        float bs = 34 * u, az = 29 * u, gap = 8 * u, m = 12 * u;
        float y2 = h - m - bs, y1 = y2 - gap - bs;
        int[] row2 = {B_UNDO, B_REDO, B_PRESET, B_SNAP, B_RESET_ALL, B_TOP, B_CENTRE, B_BOTTOM, B_DONE};
        float w2 = row2.length * bs + (row2.length - 1) * gap;
        fill.setColor(Color.argb(150, 15, 15, 15));
        rect.set(w / 2f - w2 / 2 - 10 * u, y2 - 8 * u, w / 2f + w2 / 2 + 10 * u, y2 + bs + 8 * u);
        c.drawRoundRect(rect, 10 * u, 10 * u, fill);
        float x = w / 2f - w2 / 2;
        for (int k : row2) { setBtn(k, x, y2, bs); x += bs + gap; }
        for (int k = B_RESET_SEL; k < B_BTNS; k++) btnShow[k] = false;
        float topY = y2 - 8 * u;
        if (sel >= 0) {
            int[] row1 = {B_RESET_SEL, B_SIZE_MINUS, B_SIZE_PLUS, B_GROUP};
            int[] arr = {B_NW, B_N, B_NE, B_W, B_E, B_SW, B_S, B_SE};
            float w1 = row1.length * bs + 3 * gap + 26 * u + arr.length * az + 7 * 5 * u;
            fill.setColor(Color.argb(150, 15, 15, 15));
            rect.set(w / 2f - w1 / 2 - 10 * u, y1 - 8 * u, w / 2f + w1 / 2 + 10 * u, y1 + bs + 8 * u);
            c.drawRoundRect(rect, 10 * u, 10 * u, fill);
            x = w / 2f - w1 / 2;
            for (int k : row1) { setBtn(k, x, y1, bs); x += bs + gap; }
            x += 26 * u;
            for (int k : arr) { setBtn(k, x, y1 + (bs - az) / 2f, az); x += az + 5 * u; }
            topY = y1 - 8 * u;
        }
        for (int k = 0; k < B_BTNS; k++) {
            if (!btnShow[k]) continue;
            RectF r0 = btnRect[k];
            boolean yellow = k == B_DONE || (k == B_GROUP && selGroup) || (k == B_SNAP && snapGrid)
                    || (k >= B_TOP && k <= B_BOTTOM && Math.abs(placeY - (k - B_TOP) * 0.5f) < 0.01f);
            boolean dim = (k == B_UNDO && undo.isEmpty()) || (k == B_REDO && redo.isEmpty());
            fill.setColor(yellow ? Color.argb(230, 255, 210, 60) : Color.argb(200, 40, 40, 40));
            c.drawRoundRect(r0, 8 * u, 8 * u, fill);
            line.setColor(dim ? Color.argb(90, 255, 255, 255) : Color.argb(220, 255, 255, 255));
            c.drawRoundRect(r0, 8 * u, 8 * u, line);
            if (k >= B_NW) {   // the arrows: a triangle, no font glyph needed
                fill.setColor(dim ? Color.argb(110, 255, 255, 255) : Color.WHITE);
                drawArrow(c, r0.centerX(), r0.centerY(), r0.width() * 0.28f, ARROW_ANGLE[k - B_NW]);
            } else {
                text.setTextSize(14 * u);
                text.setColor(yellow ? Color.BLACK : dim ? Color.argb(110, 255, 255, 255) : Color.WHITE);
                c.drawText(BTN_LABEL[k], r0.centerX(), r0.centerY() - (text.descent() + text.ascent()) / 2, text);
            }
        }
        // Overlapping controls (the automatic push-apart is off while a nudge moved one back over another): a red ring, not a block on saving
        if (sel >= 0 || dragI >= 0) {
            int g = dragI >= 0 ? groupOf(dragI) : selG;
            for (int i = 0; i < n && g >= 0; i++) {
                if (i == sel || i == dragI || groupOf(i) != g) continue;
                int j = dragI >= 0 ? dragI : sel;
                float ddx = cx[i] - cx[j], ddy = cy[i] - cy[j];
                if (ddx * ddx + ddy * ddy < (r[i] + r[j]) * (r[i] + r[j])) {
                    line.setColor(Color.argb(255, 255, 60, 60));
                    line.setStrokeWidth(Math.max(2.5f, 2.4f * dp));
                    c.drawCircle(cx[i], cy[i], r[i] + 5 * u, line);
                    line.setStrokeWidth(Math.max(1.5f, 1.6f * dp));
                }
            }
        }
        // What is selected and what to do, above the panel
        text.setTextSize(13 * u);
        text.setColor(Color.argb(230, 255, 255, 255));
        String hint;
        if (sel < 0) hint = "预设：" + PRESET_NAMES[preset] + " · 点按选择按键 · 拖动移动 · 双指缩放组";
        else {
            String nm = label[sel] != null && !label[sel].isEmpty() ? label[sel] : selG >= 0 ? GROUP_NAME[selG] : "?";
            hint = selGroup ? "成组：" + (selG >= 0 ? GROUP_NAME[selG] : nm) + "（箭头/拖动＝整组）"
                    : "已选：" + nm + "（点「组」＝整组移动）";
        }
        c.drawText(hint, w / 2f, topY - 6 * u, text);
    }

    private void setBtn(int k, float x, float y, float s) {
        if (btnRect[k] == null) btnRect[k] = new RectF();
        btnRect[k].set(x, y, x + s, y + s);
        btnShow[k] = true;
    }

    // The arrows' triangles, degrees clockwise from up (no font glyph needed); the order matches B_NW..B_SE
    private static final float[] ARROW_ANGLE = {315f, 0f, 45f, 270f, 90f, 225f, 180f, 135f};

    private void drawArrow(Canvas c, float x, float y, float s, float deg) {
        double a = Math.toRadians(deg), cos = Math.cos(a), sin = Math.sin(a);
        float[] px = {0, s * 0.8f, -s * 0.8f}, py = {-s, s * 0.55f, s * 0.55f};
        path.reset();
        for (int j = 0; j < 3; j++) {
            float rx = (float) (px[j] * cos - py[j] * sin), ry = (float) (px[j] * sin + py[j] * cos);
            if (j == 0) path.moveTo(x + rx, y + ry); else path.lineTo(x + rx, y + ry);
        }
        path.close();
        c.drawPath(path, fill);
    }

    /** The badge over the left stick while the auto run is latched (PEANUTS) */
    private void drawAutorunBadge(Canvas c) {
        if (!autorun) return;
        int li = -1; for (int i = 0; i < n; i++) if (kind[i] == STICK && stick[i] == 0) { li = i; break; }
        if (li < 0) return;
        float u = unit(), bw = 62 * u, bh = 20 * u, bx = cx[li], by = cy[li] - r[li] - 8 * u - bh;
        fill.setColor(Color.argb(190, 20, 20, 20));
        rect.set(bx - bw, by, bx + bw, by + bh);
        c.drawRoundRect(rect, bh / 2, bh / 2, fill);
        line.setColor(Color.argb(230, 255, 210, 60));
        c.drawRoundRect(rect, bh / 2, bh / 2, line);
        path.reset(); float tx0 = bx - bw + 14 * u, ty0 = by + bh / 2, ts = 5 * u;
        path.moveTo(tx0 - ts * 0.7f, ty0 - ts); path.lineTo(tx0 - ts * 0.7f, ty0 + ts); path.lineTo(tx0 + ts, ty0); path.close();
        fill.setColor(Color.argb(255, 255, 210, 60)); c.drawPath(path, fill);
        text.setTextSize(12 * u); text.setColor(Color.WHITE);
        c.drawText(arSprint ? "自动奔跑·冲刺" : "自动奔跑", bx + 8 * u, by + bh / 2 - (text.descent() + text.ascent()) / 2, text);
    }

    private void drawStick(Canvas c, int i) {
        float sx = sticks[2 * stick[i]], sy = sticks[2 * stick[i] + 1];
        if (autorun && stick[i] == 0) { sx = 0; sy = 1; }   // PEANUTS: the auto run — the knob sits pinned at full tilt up
        boolean held = sx != 0 || sy != 0;
        fill.setColor(Color.argb(alpha(0.25f), 0, 0, 0));
        c.drawCircle(cx[i], cy[i], r[i], fill);
        c.drawCircle(cx[i], cy[i], r[i], line);
        float k = r[i] * 0.55f, kx = cx[i] + sx * k, ky = cy[i] - sy * k;
        fill.setColor(held ? Color.argb(alpha(0.6f), 255, 255, 255) : Color.argb(alpha(0.4f), 90, 90, 90));
        c.drawCircle(kx, ky, r[i] * 0.45f, fill);
        c.drawCircle(kx, ky, r[i] * 0.45f, line);
    }

    private void drawDpad(Canvas c, int i) {
        float x = cx[i], y = cy[i], rr = r[i], w = rr * 0.36f;
        fill.setColor(Color.argb(alpha(0.25f), 0, 0, 0));
        c.drawCircle(x, y, rr, fill);
        c.drawCircle(x, y, rr, line);
        long[] dirs = {UP, RIGHT, DOWN, LEFT};
        for (int k = 0; k < 4; k++) {
            boolean held = (pressed[i] & dirs[k]) != 0;
            path.reset();
            // a triangle pointing away from the centre, rotated a quarter turn per direction
            float[] pts = {0, -rr * 0.82f, w, -rr * 0.38f, -w, -rr * 0.38f};
            for (int j = 0; j < 6; j += 2) {
                float px = pts[j], py = pts[j + 1];
                for (int t = 0; t < k; t++) { float q = px; px = -py; py = q; }
                if (j == 0) path.moveTo(x + px, y + py); else path.lineTo(x + px, y + py);
            }
            path.close();
            fill.setColor(held ? Color.argb(alpha(0.9f), 255, 255, 255) : Color.argb(alpha(0.35f), 255, 255, 255));
            c.drawPath(path, fill);
        }
    }

    // ---- Settings: opacity, size and the haptic tick, kept in the app's preferences ----
    /** What a long press on the show / hide button opens: GameActivity's in-game panel (SidePanel), which holds these rows (controlRows) */
    Runnable openSettings;
    private void settings() { if (openSettings != null) openSettings.run(); }

    /** The on-screen controls' rows of the in-game panel: Auto / On / Off, opacity, size, the haptic tick, the log over the game, Reset and the layout editor; each applies at once (kept for every game) */
    void controlRows(Context ctx, LinearLayout box) {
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
        android.widget.Button ed = new android.widget.Button(ctx);   // the layout editor (runs onEditStart); the picture's position is in the panel's Picture rows (positionRows)
        ed.setText("编辑按键布局…");
        ed.setOnClickListener(v -> startEditLayout());
        box.addView(ed);
        // PEANUTS(upstream-candidate) begin: 自动奔跑 / 灵敏度 / 感应范围 / 一键宏（kept for every game, each applies at once through relayout）
        android.widget.CheckBox ab = new android.widget.CheckBox(ctx);
        ab.setText("自动奔跑（左摇杆上推过线后松手＝锁定）"); ab.setChecked(arOn);
        ab.setOnCheckedChangeListener((b, v) -> { arOn = v; prefs().edit().putBoolean("ar", v).commit(); relayout(); });
        RadioGroup ag = new RadioGroup(ctx);
        ag.setOrientation(RadioGroup.HORIZONTAL);
        String[] am = {"普通跑", "冲刺·耗精力"};
        for (int i = 0; i < 2; i++) { RadioButton b = new RadioButton(ctx); b.setId(4200 + i); b.setText(am[i]); ag.addView(b); }
        ag.check(4200 + (arSprint ? 1 : 0));
        ag.setOnCheckedChangeListener((g, id) -> { arSprint = id == 4201; prefs().edit().putBoolean("arSprint", arSprint).commit(); relayout(); });
        TextView tl = new TextView(ctx); SeekBar ts = new SeekBar(ctx);
        ts.setMax(70); ts.setProgress(Math.round(arThresh * 100) - 30);   // 30..100 %
        TextView ml = new TextView(ctx); SeekBar ms = new SeekBar(ctx);
        ms.setMax(130); ms.setProgress(Math.round((arTime - 2) * 10));    // 2..15 s
        TextView rl = new TextView(ctx); SeekBar rs = new SeekBar(ctx);
        rs.setMax(200); rs.setProgress(Math.round(sensR * 100) - 100);    // 100..300 %
        TextView ll = new TextView(ctx); SeekBar ls = new SeekBar(ctx);
        ls.setMax(100); ls.setProgress(Math.round(sensL * 100) - 100);    // 100..200 %
        TextView gl = new TextView(ctx); SeekBar gs = new SeekBar(ctx);
        gs.setMax(100); gs.setProgress(Math.round(grabMul * 100) - 100);  // 100..200 %
        Runnable arLabels = () -> {
            tl.setText("触发位置 " + (ts.getProgress() + 30) + " %");
            ml.setText(String.format(java.util.Locale.ROOT, "冲刺限时 %.1f 秒（≈满精力的冲刺时长，到时自动解锁）", 2 + ms.getProgress() / 10f));
            rl.setText("视角灵敏度 " + (rs.getProgress() + 100) + " %");
            ll.setText("移动灵敏度 " + (ls.getProgress() + 100) + " %");
            gl.setText("摇杆感应范围 " + (gs.getProgress() + 100) + " %");
        };
        arLabels.run();
        SeekBar.OnSeekBarChangeListener arLive = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
                arLabels.run();
                arThresh = (ts.getProgress() + 30) / 100f;
                arTime = 2 + ms.getProgress() / 10f;
                sensR = (rs.getProgress() + 100) / 100f;
                sensL = (ls.getProgress() + 100) / 100f;
                grabMul = (gs.getProgress() + 100) / 100f;
                prefs().edit().putFloat("arThresh", arThresh).putFloat("arTime", arTime)
                        .putFloat("sensR", sensR).putFloat("sensL", sensL).putFloat("grab", grabMul).commit();
                relayout();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        };
        ts.setOnSeekBarChangeListener(arLive); ms.setOnSeekBarChangeListener(arLive); rs.setOnSeekBarChangeListener(arLive);
        ls.setOnSeekBarChangeListener(arLive); gs.setOnSeekBarChangeListener(arLive);
        android.widget.CheckBox m1 = new android.widget.CheckBox(ctx), m2 = new android.widget.CheckBox(ctx), m3 = new android.widget.CheckBox(ctx);
        m1.setText("一键盾反（合成 ZL→A）"); m1.setChecked(macro[0]);
        m2.setText("一键后闪（合成 ZL→B）"); m2.setChecked(macro[1]);
        m3.setText("一键侧闪（合成 ZL→X）"); m3.setChecked(macro[2]);
        android.widget.CheckBox[] mbs = {m1, m2, m3};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            mbs[i].setOnCheckedChangeListener((b, v) -> { macro[k] = v; prefs().edit().putBoolean(MACRO_KEY[k], v).commit(); relayout(); });
        }
        box.addView(ab); box.addView(ag);
        box.addView(tl); box.addView(ts); box.addView(ml); box.addView(ms);
        box.addView(rl); box.addView(rs); box.addView(ll); box.addView(ls); box.addView(gl); box.addView(gs);
        box.addView(m1); box.addView(m2); box.addView(m3);
        // PEANUTS(upstream-candidate) end
    }

    /** Whether GameActivity keeps the newest log lines over the picture once the game draws (off by default; the settings dialog's last box) */
    static boolean showLog(Context c) { return Prefs.open(c, "touch_controls").getBoolean("log", false); }

    private void save() { prefs().edit().putFloat("opacity", opacity).putFloat("scale", scale).putBoolean("haptics", haptics).commit(); }
}
