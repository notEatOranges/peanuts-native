package dev.peanuts.smooth;

import java.util.Collections;
import java.util.List;

/**
 * Smooth Experience (Settings › App › Extras): a game that starts and plays as on a console. One switch, off by default, and, while it is on, one switch
 * per thing it takes away right under it on the same page, all on: the start's log lines (a peanut and the game's cover instead) and the notices about
 * graphics work over the game. With the switch off nothing changes. A notice it hides still goes to the log (Native.note), so a bug report keeps its
 * facts. Crashes, failures with Share log, anything about the player's save and the answers to the player's own gestures always show. The overlay has
 * its own switches (Settings › Graphics › Overlay); the testers' toasts and the in-game menu's tool words are Developer view's (DevView).
 * Plain Java, no Android: peanuts/tests/test_smooth_experience.py runs SmoothJvmTest on it.
 */
public final class SmoothItems {
    private SmoothItems() {}

    /** The setting's name, the one place the Smooth classes take it from (SettingsSections, SettingsHelp and LibrarySettings spell it too; the test holds them to it) */
    public static final String NAME = "流畅体验";

    // The items' keys (PeanutsPrefs: "smooth_<key>")
    public static final String START_LOG = "start_log", WARM = "warm", SKIP = "skip";

    /** One switch under Smooth Experience: its key, its row's title (as Settings spells it) and the line under it (what goes, and what shows instead) */
    public static final class Item {
        public final String key, title, line;
        Item(String key, String title, String line) { this.key = key; this.title = title; this.line = line; }
    }

    public static final List<Item> ALL = Collections.unmodifiableList(java.util.Arrays.asList(
            new Item(START_LOG, "启动画面", "在游戏显示画面之前，用游戏封面和小花生代替日志行。"),
            new Item(WARM, "图形准备提示", "游戏在后台生成图形时不显示提示。首次运行时画面可能会短暂缺失部分内容。"),
            new Item(SKIP, "图形驱动提示", "图形驱动缺失部分画面时不显示提示。")));

    public static Item of(String key) {
        for (Item it : ALL) if (it.key.equals(key)) return it;
        return null;
    }

    /** The settings row's line: off, or on with how many of the switches under it are on */
    public static String rowLine(boolean on, int picked) {
        if (!on) return "关。开启后启动和游玩都不显示日志与提示。";
        if (picked == ALL.size()) return "开。安静启动，游戏上无提示。各子项在下方逐个选取。";
        if (picked == 0) return "开，但下方未选任何子项。";
        return "开。下方已选 " + picked + " / " + ALL.size() + " 个子项。";
    }
}
