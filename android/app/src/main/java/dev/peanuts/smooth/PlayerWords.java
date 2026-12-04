package dev.peanuts.smooth;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Developer view off (DevView, Settings › Developer): the in-game menu's plain words, and which of the start's notes only testers need. Each function hands
 * back the menu's own line when it does not know it, so an upstream change of a line shows the old words, never a broken sentence. Plain Java, no Android
 * (SmoothJvmTest).
 */
public final class PlayerWords {
    private PlayerWords() {}

    // ---- The start's notes ----

    /** A note of the game's start only a tester needs: a switch nothing reads (Readiness.unknownLine), DM_TEST_CRASH outside the test app */
    public static boolean forTesters(String note) {
        return note != null && (note.contains(" is not a switch of this build: nothing reads it") || note.contains("DM_TEST_CRASH not taken"));
    }

    // ---- The in-game menu's words (Developer view off) ----

    private static final Map<String, String> PANEL = new HashMap<>();
    static {
        // PEANUTS: plain words for the player with Developer view off (was English; the app is Chinese)
        PANEL.put("下次启动时生效（本次运行不支持实时更改：DM_CTL 已关闭）。", "下次启动时生效。");   // SidePanel
        PANEL.put("此构建没有帧率上限。", "此构建没有帧率上限。");                         // SidePanel.refresh
        PANEL.put("此构建不含该功能（构建时使用了 -PnxLsfg=false）。", "此版本的应用不含该功能。");                           // Lsfg.rows
        PANEL.put("模式：性能（Eden 的 LSFG 只使用这一套着色器）", "模式：性能。");                              // Lsfg.rows
    }

    /** A line of the in-game menu in player words; the line itself when there is none for it */
    public static String panel(String s) {
        String p = s == null ? null : PANEL.get(s);
        return p != null ? p : s;
    }

    private static final Pattern HZ = Pattern.compile("^on, the display runs at (\\d+) Hz");

    /**
     * Frame generation's "当前：" line from the host's status (Native.frameGenStatus: "<state> <reason>", vka_framegen.c), in player words. null when the reason
     * is not one of the host's known ones (the caller keeps its own line)
     */
    public static String frameGen(String status) {
        if (status == null) return null;
        int sp = status.indexOf(' ');
        String code = sp > 0 ? status.substring(0, sp) : status, why = sp > 0 ? status.substring(sp + 1).trim() : "";
        if (why.equals("generating")) return "当前：正在补帧。";
        if (why.equals("on, waiting for a steady frame rate")) return "当前：正在等待稳定的帧率。";
        Matcher hz = HZ.matcher(why);
        if (hz.find()) return "当前：已暂停。" + hz.group(1) + " Hz 下屏幕没有空间容纳更多帧。";
        if (why.equals("off")) return "当前：已关闭。";
        if (why.startsWith("no Lossless.dll")) return "当前：需要你的 Lossless.dll。请在设置 › 画面 › 帧生成中选取。";
        if (why.startsWith("the GPU lacks")) return "当前：此手机的 GPU 无法运行。";
        if (why.startsWith("the frame generation chain could not be made")) return "当前：无法启动。详情见分享日志。";
        if (code.equals("-2") || why.startsWith("not in this build") || why.startsWith("not in this host")) return "当前：此版本的应用不含该功能。";
        if (code.equals("-1") && why.contains("Lossless.dll")) return "当前：无法读取你的 Lossless.dll。请在设置中重新选取。";
        if (code.equals("0") && why.isEmpty()) return "当前：尚未运行。";
        return null;
    }
}
