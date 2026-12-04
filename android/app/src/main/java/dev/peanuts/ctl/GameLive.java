package dev.peanuts.ctl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * game, do=fps_cap | console_mode | second_screen | controls | amiibo: the running game's live controls (peanuts/docs/CONTROL.md). The game runs in the ":game" process
 * and the control commands in the launcher's, so {@link Ctl} sends the request as an ordered broadcast to this package only ({@link #ACTION}); GameLink's
 * receiver, registered by GameActivity while its screen is there, runs {@link #run} on the game's main thread against the game's own controls (the calls the
 * second screen's stats page makes, dev.peanuts.ui.GameControls) and hands the answer back as the broadcast's result ({@link #EXTRA_ANSWER}, JSON), which
 * {@link #take} puts into the command's result. No Android class here: the JVM tests drive it with a {@link Live} of their own.
 */
public final class GameLive {
    private GameLive() {}

    /** The broadcast GameLink's receiver takes: sent with the launcher's package set, received only from this app (RECEIVER_NOT_EXPORTED) */
    public static final String ACTION = "dev.peanuts.ctl.GAME_LIVE";
    /** The request's arguments as extras of the broadcast */
    public static final List<String> ARGS = Arrays.asList("do", "value", "title_id");
    /** The broadcast's result extra: the answer, Result.toMap as JSON */
    public static final String EXTRA_ANSWER = "answer";
    /** How long the launcher waits for the game's answer */
    public static final long ANSWER_MS = 4000;
    public static final List<String> ACTIONS = Arrays.asList("fps_cap", "console_mode", "second_screen", "controls", "amiibo");
    static final List<String> MODES = Arrays.asList("docked", "handheld"), SCREEN = Arrays.asList("toggle", "on", "off");

    /** The running game's controls, as the game's process has them */
    public interface Live {
        String titleId();
        /** 0 Docked, 1 Handheld; -1 when the game's Resolution sets the mode */
        int consoleMode();
        /** true: applied now; false: stored, it applies at the next start */
        boolean consoleMode(int m);
        /** The caps in menu order, with their labels ("游戏自带", "30 fps") and whether each is offered for this game */
        int[] caps();
        String capLabel(int v);
        boolean capOffered(int v);
        /** Why a cap of caps() is not offered when the game has it but the display cannot show it ("此屏幕最高支持 60 帧。"), else null */
        default String capWhy(int v) { return null; }
        /** The cap picked, -1 when it is none of caps(); the one the game runs at now (it differs while the picked one waits for a restart) */
        int cap();
        int capRunning();
        void cap(int v);
        /** The game's own cap choice removed (back to the default) */
        void forgetCap();
        /** The cap the game has without its own choice: one of caps(), or null when it is none of them (the game's own target, which only a start sets) */
        Integer defaultCap();
        /** Whether the second screen shows the companion or the game's page; null: no second display, or the game is not in front */
        Boolean screenShown();
        /** Hides or shows it (the four-finger tap); the state after it, null when nothing can be done */
        Boolean toggleScreen();
        /** The amiibo stand as the host has it ("key=value" lines, dev.peanuts.amiibo.AmiiboStand); empty without amiibo in the host */
        default String amiiboStatus() { return ""; }
        /** Places an amiibo: an ID (16 hex digits) of the app's list, or own:&lt;key&gt; of the player's own. 1 found, 2 ready, 0 refused or unknown */
        default int amiiboPlace(String what) { return 0; }
        /** Takes the amiibo off the stand */
        default void amiiboOff() {}
    }

    /** What Request.check refuses of these actions before anything is sent */
    static void check(Request r, String act) throws Request.Bad {
        switch (act) {
            case "fps_cap": {
                String v = r.need("value").toLowerCase(Locale.ROOT);
                if (!v.equals("own") && !v.equals("default") && !v.matches("[0-9]{1,3}"))
                    throw new Request.Bad("bad_args", "取值应为帧率数字（如 30）、own 或 default，而不是 " + v);
                break;
            }
            case "console_mode": r.need("value"); r.word("value", MODES); break;
            case "second_screen": r.need("value"); r.word("value", SCREEN); break;
            case "amiibo": {
                String v = r.need("value").toLowerCase(Locale.ROOT);
                if (!v.equals("status") && !v.equals("off") && !v.matches("[0-9a-f]{16}") && !v.matches("own:[0-9a-f]{16}-[0-9a-f]{14}"))
                    throw new Request.Bad("bad_args", "value is status, off, an amiibo ID of 16 hex digits or own:<key>, not " + v);
                break;
            }
            default: break;   // controls: nothing to give
        }
    }

    /** The request as the broadcast carries it: its arguments by name (ARGS) */
    public static Map<String, String> args(Request r) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String k : ARGS) if (r.str(k) != null) m.put(k, r.str(k));
        return m;
    }

    /** In the game's process, on its main thread: the action against the game's controls (null: the game's screen has none yet); the answer as JSON */
    public static String answer(Map<String, String> args, Live live) {
        Map<String, String> ex = new LinkedHashMap<>(args);
        ex.put("cmd", "game");
        Request r = new Request(ex, 0);
        Result res = new Result(r);
        try {
            r.check();
            run(r, live, res);
        } catch (Request.Bad e) {
            res.fail(e.code, e.getMessage());
        } catch (RuntimeException e) {
            res.fail("internal", "游戏侧拒绝：" + e);
        }
        return Json.write(res.toMap());
    }

    static void run(Request r, Live live, Result res) throws Request.Bad {
        if (live == null) throw new Request.Bad("not_ready", "游戏画面尚未就绪，请稍等片刻再试。");
        String act = r.action(), want = r.titleId(false), id = live.titleId();
        if (want != null && id != null && !want.equalsIgnoreCase(id)) throw new Request.Bad("other_game", "当前运行的游戏是 " + id + "，而非 " + want + ".");
        res.put("title_id", id);
        switch (act) {
            case "fps_cap": fpsCap(r.need("value").toLowerCase(Locale.ROOT), live, res); break;
            case "console_mode": consoleMode(r.word("value", MODES), live, res); break;
            case "second_screen": secondScreen(r.word("value", SCREEN), live, res); break;
            case "controls": controls(live, res); break;
            case "amiibo": amiibo(r.need("value").toLowerCase(Locale.ROOT), live, res); break;
            default: throw new Request.Bad("bad_args", "此处 do 应为 " + String.join("，", ACTIONS) + "，而不是 " + act);
        }
    }

    // ---- the frame rate cap ----

    /** A cap label as the word adb gives: "游戏自带" is own, "30 fps" is 30 */
    static String capWord(String label) {
        if (label == null) return null;
        if (label.equalsIgnoreCase("游戏自带")) return "own";
        // PEANUTS 汉化：单位已译作 " 帧"（2 字符），截取长度必须跟着改，
        // 不能沿用上游 " fps" 的 4——否则会多截掉 2 个数字字符。
        return label.endsWith(" 帧") ? label.substring(0, label.length() - 2) : label;
    }

    /** The offered caps as words, in menu order ("own, 120, 90, 60") */
    static String offeredText(Live live) {
        List<String> out = new ArrayList<>();
        for (int v : live.caps()) if (live.capOffered(v)) out.add(capWord(live.capLabel(v)));
        return String.join("，", out);
    }

    static List<Map<String, Object>> capList(Live live, boolean onlyOffered) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int v : live.caps()) {
            boolean offered = live.capOffered(v);
            if (onlyOffered && !offered) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("value", capWord(live.capLabel(v)));
            m.put("label", live.capLabel(v));
            if (!onlyOffered) m.put("offered", offered);
            out.add(m);
        }
        return out;
    }

    /** The menu value a word names (own or a rate), offered or not; null when the menu has none */
    static Integer capOf(String word, Live live) {
        for (int v : live.caps()) if (word.equals(capWord(live.capLabel(v)))) return v;
        return null;
    }

    private static void fpsCap(String value, Live live, Result res) throws Request.Bad {
        if (value.equals("default")) {
            live.forgetCap();
            Integer d = live.defaultCap();
            boolean apply = d != null && live.capOffered(d);
            if (apply) { live.cap(d); live.forgetCap(); }   // the stats page's call, then the game's own choice removed again: the default stays the default
            capAnswer(live, res, apply, "帧率上限已恢复为默认值");
            res.put("stored", "default");
            return;
        }
        Integer v = capOf(value, live);
        if (v == null || !live.capOffered(v)) {
            res.put("offered", capList(live, true));
            String why = v == null ? null : live.capWhy(v);   // the display's limit: the game has the cap, this screen cannot show it
            String what = value.equals("own") ? "游戏自带" : value + " 帧";
            throw new Request.Bad("not_offered", (why != null ? what + " 在此不可用。" + why : "该游戏不提供 " + what + ".") + "可用选项为 " + offeredText(live) + ".");
        }
        live.cap(v);
        capAnswer(live, res, true, "帧率上限为 " + live.capLabel(v));
    }

    /** The cap as it stands after a change: now when the game runs at the picked cap (the stats page's restart rule), else at the next start */
    private static void capAnswer(Live live, Result res, boolean applied, String what) {
        int picked = live.cap(), run = live.capRunning();
        boolean now = applied && picked == run;
        String pl = picked == -1 ? null : live.capLabel(picked), rl = live.capLabel(run);
        res.ok(now ? what + (what.endsWith("default") ? "，" + pl + "，现在生效。" : " now.")
                   : what + "。将在下次启动时生效。" + (rl == null ? "" : "在此之前，游戏运行帧率为 " + rl + "."));
        res.put("cap", capWord(pl)).put("cap_label", pl).put("running", capWord(rl)).put("running_label", rl).put("effective", now ? "now" : "next_start");
    }

    // ---- the console mode ----

    private static void consoleMode(String value, Live live, Result res) throws Request.Bad {
        if (live.consoleMode() < 0) throw new Request.Bad("not_for_this_game", "该游戏的「分辨率」设置用于切换主机模式。");
        boolean now = live.consoleMode(MODES.indexOf(value));
        res.ok(now ? "主机模式现在是 " + value + " now." : "主机模式已设为 " + value + "。将在下次启动时生效。")
                .put("console_mode", value).put("effective", now ? "now" : "next_start");
    }

    static String modeWord(int m) { return m == 0 ? "docked" : m == 1 ? "handheld" : "fixed"; }

    // ---- the second screen ----

    private static void secondScreen(String value, Live live, Result res) throws Request.Bad {
        Boolean was = live.screenShown();
        if (was == null) throw new Request.Bad("no_second_screen", "现在无法更改副屏：没有第二块显示屏，或游戏不在前台。");
        boolean change = value.equals("toggle") || value.equals("on") != was;
        Boolean is = change ? live.toggleScreen() : was;
        if (is == null) throw new Request.Bad("no_second_screen", "现在无法更改副屏：没有第二块显示屏，或游戏不在前台。");
        res.ok(is ? "第二屏幕显示游戏页面或副屏伴侣。" : "第二屏幕已隐藏。重新显示之前，该处显示的是 Android 自带画面。")
                .put("second_screen", is ? "on" : "off").put("changed", change);
    }

    // ---- everything at once ----

    private static void controls(Live live, Result res) {
        int mode = live.consoleMode(), picked = live.cap(), run = live.capRunning();
        String pl = picked == -1 ? null : live.capLabel(picked), rl = live.capLabel(run);
        Boolean shown = live.screenShown();
        res.ok("主机模式 " + modeWord(mode) + "。帧率上限 " + (pl == null ? "不在菜单选项之列" : pl) + (rl != null && !rl.equals(pl) ? "，实际运行帧率为 " + rl : "")
                + "。第二屏幕 " + (shown == null ? "未接入" : shown ? "shown" : "hidden") + ".");
        res.put("console_mode", modeWord(mode)).put("cap", capWord(pl)).put("cap_label", pl).put("running", capWord(rl)).put("running_label", rl)
                .put("caps", capList(live, false)).put("second_screen", shown == null ? null : shown ? "on" : "off");
    }

    // ---- amiibo ----

    /** status: the stand; off: the amiibo taken off; an ID or own:&lt;key&gt;: placed (data.placed found or ready), then the stand. Refused in a game amiibo is off for */
    static void amiibo(String v, Live live, Result res) throws Request.Bad {
        String before = live.amiiboStatus();
        if (before == null || before.isEmpty()) throw new Request.Bad("not_for_this_game", "此游戏的房主没有 amiibo 台座。");
        if (!("\n" + before).contains("\nenabled=1\n"))
            throw new Request.Bad("not_for_this_game", "这个游戏没有开启 amiibo：请在游戏的「游戏选项」或在「设置 › 用户 › amiibo」里开启，然后重新启动游戏。");
        if (v.equals("off")) { live.amiiboOff(); res.put("placed", "off"); }
        else if (!v.equals("status")) {
            int got = live.amiiboPlace(v);
            if (got == 0) throw new Request.Bad("not_offered", "这里没有 amiibo " + v + "，或者游戏没有 amiibo 台座。");
            res.put("placed", got == 1 ? "found" : "ready");
        }
        String text = live.amiiboStatus();
        if (text == null || text.isEmpty()) throw new Request.Bad("not_for_this_game", "此游戏的房主没有 amiibo 台座。");
        for (String line : text.split("\n")) { int i = line.indexOf('='); if (i > 0) res.put("amiibo_" + line.substring(0, i), line.substring(i + 1)); }
        res.ok(v.equals("status") ? "amiibo 台座的当前状态。" : v.equals("off") ? "已将 amiibo 从台座上拿下。" : "已将 amiibo 放上台座。");
    }

    // ---- back in the launcher ----

    /** The game's answer (null: none came) into the command's result */
    @SuppressWarnings("unchecked")
    static void take(String answer, Result res) {
        if (answer == null) { res.fail("no_answer", "游戏没有响应。其画面可能仍在启动中，或正在停止。"); return; }
        Map<String, Object> m;
        try {
            m = (Map<String, Object>) Json.read(answer);
        } catch (RuntimeException e) {
            res.fail("internal", "游戏返回的内容无法解析：" + e.getMessage());
            return;
        }
        Object data = m.get("data");
        if (data instanceof Map) for (Map.Entry<String, Object> e : ((Map<String, Object>) data).entrySet()) res.put(e.getKey(), e.getValue());
        String msg = m.get("message") == null ? null : String.valueOf(m.get("message"));
        if (Boolean.TRUE.equals(m.get("ok"))) res.ok(msg);
        else res.fail(m.get("error") == null ? "internal" : String.valueOf(m.get("error")), msg);
    }
}
