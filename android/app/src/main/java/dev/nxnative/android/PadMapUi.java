package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

/**
 * The Button mapping editor (PadMap): a row per Switch button with the controller button that presses it; a tap waits for a press on the controller ("press a
 * button") and puts that button there, swapping with the one it replaces. Save stores the map (DM_PAD_MAP for the next start), Reset to default drops it.
 * Settings has the default for every game; a game's own (Game settings) wins. The on-screen controls are not changed.
 */
final class PadMapUi {
    private PadMapUi() {}

    /** Settings › Button mapping: the default of every game */
    static void forDefault(Activity a, Runnable done) {
        edit(a, "按键映射", "对所有没有自己映射的游戏生效，从下次启动开始。", Prefs.padMap(a), 0,   // PEANUTS: 0, Xbox button label swap removed
                spec -> { Prefs.padMapDefault(a, spec); done.run(); }, "恢复默认", () -> { Prefs.padMapReset(a); done.run(); });   // PEANUTS: padMapReset (was padMapDefault(a, ""))
    }

    /** Game settings › Button mapping: this game's own; Reset follows Settings again */
    static void forGame(Activity a, Game g, Runnable done) {
        String id = g.titleId;
        edit(a, "按键映射 · " + g.name, "" + g.name + " 专用，从下次启动开始。重置：恢复为设置里的映射。", Prefs.padMap(a, id),
                0 /* PEANUTS: Xbox button label swap removed */, spec -> { Prefs.padMap(a, id, spec); done.run(); }, "恢复默认", () -> { Prefs.padMap(a, id, null); done.run(); });
    }

    /** The value a settings row shows */
    static String label(Activity a, String titleId) {
        if (titleId == null) return PadMap.summary(Prefs.padMap(a));
        return PadMap.gameLabel(Prefs.ownPadMap(a, titleId), Prefs.padMap(a, titleId));
    }

    private static void edit(Activity a, String title, String note, String spec, int labelled, Consumer<String> save, String resetName, Runnable reset) {
        PadMap m = PadMap.parse(spec, labelled);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(Ui.small(a, note + " 点按一个 Switch 按键，再按下手柄上对应的按键。"));
        Ui.Setting[] rows = new Ui.Setting[PadMap.SWITCH.length];
        Runnable refresh = () -> { for (int sw : PadMap.EDIT_ORDER) rows[sw].value("手柄：" + m.pressedBy(sw)); };
        for (int sw : PadMap.EDIT_ORDER) {
            rows[sw] = new Ui.Setting(a, "🎮", "切换 " + PadMap.SWITCH_NAMES[sw], v -> capture(a, sw, src -> { m.assign(src, sw); refresh.run(); })).chevron(a);
            Ui.add(box, rows[sw].view, 0);
        }
        refresh.run();
        Ui.sheet(a, title, box).setPositiveButton("保存", (x, w) -> save.accept(m.edited() ? m.spec() : ""))
                .setNeutralButton(resetName, (x, w) -> reset.run()).setNegativeButton("取消", null).show();
    }

    /** Waits for one controller button (a key, an analog trigger past half way, or the hat) and hands its source on; Back or Cancel ends it */
    private static void capture(Activity a, int sw, java.util.function.IntConsumer picked) {
        FrameLayout f = new FrameLayout(a);
        TextView t = Ui.small(a, "请按下手柄上对应 Switch " + PadMap.SWITCH_NAMES[sw] + ".");
        t.setTextSize(16);
        f.addView(t);
        f.setFocusable(true);
        f.setFocusableInTouchMode(true);
        AlertDialog d = Ui.sheet(a, "切换 " + PadMap.SWITCH_NAMES[sw], f).setNegativeButton("取消", null).create();
        boolean[] done = {false};
        java.util.function.IntConsumer take = src -> {
            if (done[0] || src < 0) return;
            done[0] = true;
            picked.accept(src);
            d.dismiss();
        };
        d.setOnKeyListener((x, code, e) -> {   // before the dialog's views: the D-pad would move the focus, B would close it
            int src = PadMap.sourceOfKey(code);
            if (src < 0) return false;   // Back, a keyboard key: the dialog's own
            if (e.getAction() == KeyEvent.ACTION_UP) take.accept(src);
            return true;
        });
        f.setOnGenericMotionListener((v, e) -> {
            if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK || e.getAction() != MotionEvent.ACTION_MOVE) return false;
            if (Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.5f) take.accept(PadMap.source("BUTTON_L2"));
            else if (Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)) > 0.5f) take.accept(PadMap.source("BUTTON_R2"));
            else if (e.getAxisValue(MotionEvent.AXIS_HAT_X) < -0.5f) take.accept(PadMap.source("DPAD_LEFT"));
            else if (e.getAxisValue(MotionEvent.AXIS_HAT_X) > 0.5f) take.accept(PadMap.source("DPAD_RIGHT"));
            else if (e.getAxisValue(MotionEvent.AXIS_HAT_Y) < -0.5f) take.accept(PadMap.source("DPAD_UP"));
            else if (e.getAxisValue(MotionEvent.AXIS_HAT_Y) > 0.5f) take.accept(PadMap.source("DPAD_DOWN"));
            return true;
        });
        d.setOnShowListener(x -> f.requestFocus());
        d.show();
    }
}
