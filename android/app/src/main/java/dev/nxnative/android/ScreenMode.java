package dev.nxnative.android;
// PEANUTS: new file. Console mode (docked / handheld) for the games whose Resolution does not already set the operation mode: every Switch 1 game.
// The host has both modes (hle_oe.c dm_opmode: DM_OPMODE, else the profile's op_mode), but the Android launcher had no row for it outside the
// graphics_scale games, so a game started as its profile says: docked, a 1080p picture, for nearly all of them. It lives in this package because
// Ui.Setting, Prefs.of and Profile are package-private; the hooks are one line each (Prefs.GAME_SETTINGS, GameActivity.settingsEnv, GameSettings' Picture,
// MainActivity's Settings, the card Performance and picture: "游戏默认设置" before Banana Native v0.3.22).

import android.content.Context;
import android.view.InputDevice;   // PEANUTS: builtInPad (the Handheld default skips handhelds)

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ScreenMode {
    private ScreenMode() {}

    static final String KEY = "console_mode";   // int: 0 docked, 1 handheld; absent: the default (the game's own key: Prefs.gameKey)
    static final String[] NAMES = {"主机模式：电视画面，最高 1080p", "掌机模式：最高 720p，GPU 负担更小"};
    static final String[] SHORT = {"主机模式", "掌机模式"};
    /** Title IDs whose profile says op_mode handheld (build.gradle handheldGames) */
    private static final Set<String> HANDHELD = new HashSet<>(Arrays.asList(BuildConfig.NX_PEANUTS_HANDHELD.split(" ")));
    /** Handheld in the profile for speed only, not because the game needs it: the player may choose (Fire Emblem: Three Houses, 1080p took 17.4 ms of GPU on the Thor) */
    private static final Set<String> FREE = Set.of("010055D009F78000");
    /** What a mode costs in a game, said under its row */
    private static final Map<String, String> NOTES = Map.of(
            "0100000000010000", "掌机模式会关闭此游戏的体感操作。",
            "010055D009F78000", "主机模式为 1080p，在部分设备上低于 60 fps。",
            "01006BB00C6F0000", "主机模式为 1080p，在部分设备上会跌破 60 fps。");

    /** Handheld by default here although the profile says docked: Link's Awakening's 1920x1080 frame took the Thor's GPU 15 ms at the 90th percentile and play dipped to 50 fps; handheld holds 60 */
    private static final Set<String> PREFER_HANDHELD = Set.of("01006BB00C6F0000");

    /** PEANUTS: Handheld by default on a phone (no built-in gamepad) of 12 GB or less (Prefs.lowRam): Hogwarts Legacy docked on a Galaxy S24 Ultra (11 GB) froze for 1.2-3 s
     *  four times in a minute through Hogsmeade, each with a burst of the low-memory killer, at GPU 22-24 ms a frame; handheld held 30 fps in two minutes of the same walk with
     *  no frame over 135 ms and GPU 20 ms at a lower clock (2026-11-24). Devices with more RAM keep docked, and so do handhelds: a 12 GB AYN Thor reports about the same total
     *  memory as the 12 GB S24 Ultra, so no RAM cutoff tells them apart, and the Thor held 30 docked at GPU 13-17 ms. A handheld is a device with a built-in gamepad */
    private static final Set<String> PREFER_HANDHELD_LOW_RAM = Set.of("0100F7E00C70E000");
    private static int ownMode(Context c, String id) { return own(id) == 1 || PREFER_HANDHELD_LOW_RAM.contains(id) && Prefs.lowRam(c) && !builtInPad() ? 1 : 0; }
    /** A gamepad that is part of the device (InputDevice.isExternal false): a handheld such as the AYN Thor; a phone has none */
    static boolean builtInPad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isExternal() && (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) return true;
        }
        return false;
    }

    /** The mode the host starts the game in without a line (its profile's op_mode) */
    static int profile(String id) { return HANDHELD.contains(id) ? 1 : 0; }

    /** The mode a game has when nothing is chosen for it */
    static int own(String id) { return HANDHELD.contains(id) || PREFER_HANDHELD.contains(id) ? 1 : 0; }

    /** null: the player chooses; "": no row (the game's Resolution sets the mode); else the text of a row that cannot be changed */
    static String fixed(String id) {
        Profile p = Profile.of(id);
        if (p != null && (p.resolution.startsWith("scale:") || p.renderCfg())) return "";
        if (HANDHELD.contains(id) && !FREE.contains(id)) return "掌机模式：此游戏需要它（触屏或指针）";
        return null;
    }

    /** The default for every game: 0 docked, 1 handheld, -1 each game's own */
    static int global(Context c) { int v = Prefs.of(c).getInt(KEY, -1); return v == 0 || v == 1 ? v : -1; }

    static void global(Context c, int v) {
        if (v < 0) Prefs.of(c).edit().remove(KEY).commit();
        else Prefs.of(c).edit().putInt(KEY, v).commit();
    }

    static boolean own(Context c, String id) { return Prefs.of(c).contains(Prefs.gameKey(KEY, id)); }

    static int mode(Context c, String id) {
        int g = global(c);
        return Prefs.of(c).getInt(Prefs.gameKey(KEY, id), g < 0 ? ownMode(c, id) : g) == 1 ? 1 : 0;   // PEANUTS: ownMode (12 GB or less)
    }

    static void set(Context c, String id, Integer v) {
        if (v == null) Prefs.of(c).edit().remove(Prefs.gameKey(KEY, id)).commit();
        else Prefs.of(c).edit().putInt(Prefs.gameKey(KEY, id), v).commit();
    }

    /** The host's line (DM_OPMODE: 1 console, 0 handheld): none for a fixed game, nor when the choice is the profile's own mode */
    static void env(Context c, String id, List<String> env) {
        if (fixed(id) != null) return;
        int m = mode(c, id);
        if (m != profile(id)) env.add("DM_OPMODE=" + (1 - m));
    }

    static String globalLabel(Context c) { int g = global(c); return g < 0 ? "各游戏自带（多数为主机模式）" : SHORT[g]; }

    /** The game's row in Picture, or null for a game without one */
    static Ui.Setting row(MainActivity a, Game g, Runnable done) {
        String id = g.titleId, fx = fixed(id);
        if (fx != null && fx.isEmpty()) return null;
        if (fx != null) return new Ui.Setting(a, "📺", "主机模式", null).value(fx);
        Ui.Setting s = new Ui.Setting(a, "📺", "主机模式", v -> {
            String[] labels = {"默认（" + (global(a) < 0 ? "本游戏：" + SHORT[ownMode(a, id)] /* PEANUTS: ownMode */ : "设置：" + SHORT[global(a)]) + ")", NAMES[0], NAMES[1]};
            new PadFocus.Builder(a).setTitle("主机模式 · " + g.name).setSingleChoiceItems(labels, own(a, id) ? mode(a, id) + 1 : 0, (x, w) -> {
                set(a, id, w == 0 ? null : w - 1);
                x.dismiss();
                done.run();
            }).setNegativeButton("取消", null).show();
        }).value(SHORT[mode(a, id)] + (own(a, id) ? "" : "（默认）")).chevron(a);
        String n = NOTES.get(id);
        return s.note((n != null ? n + " " : "游戏绘制画面的尺寸，与 Switch 上一致。掌机模式还会开启游戏的触屏。 ") + "下次启动生效；游戏运行中时，其游戏内面板可立即更改。");
    }

    /** Settings › Performance and picture */
    static Ui.Setting defaultRow(MainActivity a) {
        Ui.Setting[] s = new Ui.Setting[1];
        s[0] = new Ui.Setting(a, "📺", "主机模式", v -> new PadFocus.Builder(a).setTitle("主机模式")
                .setSingleChoiceItems(new String[] {"各游戏单独设置", NAMES[0], NAMES[1]}, global(a) + 1, (d, w) -> {
                    global(a, w - 1);
                    s[0].value(globalLabel(a));
                    d.dismiss();
                }).setNegativeButton("取消", null).show()).chevron(a);
        return s[0].value(globalLabel(a));
    }
}
