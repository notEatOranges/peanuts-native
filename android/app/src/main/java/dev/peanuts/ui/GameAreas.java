package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The areas of a game's page (GamePage), as data: each area's label, icon
 * and line, and for every row upstream's GameSettings and MainActivity.gameTab build, the area, the group and the Peanuts icon it gets. Keyed by the
 * row's title as upstream builds it. A row this table does not know (upstream added one) goes to the area of the heading it was built under, in a
 * group "更多", with its own emoji, so nothing is lost after an update. Plain Java, no Android: peanuts/tests/test_game_page.py runs GameAreasJvmTest on it.
 */
public final class GameAreas {
    private GameAreas() {}

    public static final String GRAPHICS = "graphics", MODS = "mods", SAVES = "saves", OPTIONS = "options", CONTROLS = "controls", COMPANION = "companion",
            BUILD = "build", FILES = "files", HELP = "help", ADVANCED = "advanced", AMIIBO = "amiibo";
    public static final String MORE = "More";

    /** One area: its key, its label on its tile and over its page, its Peanuts icon, and the line the bottom screen and a phone's page show under its name */
    public static final class Area {
        public final String key, label, icon, line;
        Area(String key, String label, String icon, String line) { this.key = key; this.label = label; this.icon = icon; this.line = line; }
    }

    /** The areas in the order of their tiles; Advanced last, as a quieter tile across the width */
    public static final List<Area> ALL = Collections.unmodifiableList(Arrays.asList(
            new Area(GRAPHICS, "画面", "picture", "游戏的画面怎么绘制、跑得多快。这里没设的项会跟随「设置」。"),
            new Area(MODS, "Mod 与金手指", "mods", "你从本机添加的金手指和 Mod。金手指在游戏里立即生效，Mod 从游戏下次启动起生效。"),
            new Area(SAVES, "存档", "saves", "游戏的存档：备份、还原，或者转给另一个用户。"),
            new Area(OPTIONS, "游戏选项", "game", "游戏自身的开关和语言。大多在游戏下次启动时生效。"),
            new Area(CONTROLS, "控制", "controller", "这个游戏的震动、按键和体感。这里没设的项会跟随「设置」。"),
            new Area(AMIIBO, "amiibo", "amiibo", "你的 amiibo 以及这个游戏用到的全部 amiibo：每个在这里的作用、游戏写在上面的数据，还有导入。"),
            new Area(COMPANION, "双屏伴侣", "companion", "为这个游戏准备的第二屏幕页面，以及游戏运行时第二屏幕显示什么。"),
            new Area(BUILD, "构建", "build", "用你的文件生成游戏：本体、更新和 DLC，输出到哪里，以及要花多久。"),
            new Area(FILES, "文件", "storage", "游戏的文件、构建包、所在文件夹和快捷方式。"),
            new Area(HELP, "帮助", "info", "你的游玩时长、用于反馈问题的最新日志，以及游戏的详细信息。"),
            new Area(ADVANCED, "高级", "settings", "用于测试和排查问题。每个开关默认都是「自动」。")));

    public static Area area(String key) {
        for (Area a : ALL) if (a.key.equals(key)) return a;
        return null;
    }

    /** The area before (-1) or after (+1) this one, round, among those the page has */
    public static String step(List<String> shown, String key, int delta) {
        if (shown.isEmpty()) return key;
        int i = shown.indexOf(key);
        if (i < 0) return shown.get(0);
        return shown.get(Math.floorMod(i + delta, shown.size()));
    }

    /** Where a row goes: its area, its group, its icon (null: keep its emoji) and its place in the group */
    public static final class Place {
        public final String area, group, icon;
        public final int order;
        Place(String area, String group, String icon, int order) { this.area = area; this.group = group; this.icon = icon; this.order = order; }
        @Override public String toString() { return area + "/" + group + "/" + icon; }
    }

    private static final Map<String, Place> ROWS = new HashMap<>();
    private static final List<String> GROUP_ORDER = new ArrayList<>();

    private static void group(String area, String group, String... titlesAndIcons) {
        GROUP_ORDER.add(area + "/" + group);
        for (int i = 0; i < titlesAndIcons.length; i += 2) ROWS.put(titlesAndIcons[i], new Place(area, group, titlesAndIcons[i + 1], i / 2));
    }

    static {
        group(GRAPHICS, "驱动", "GPU 驱动", "driver");
        group(GRAPHICS, "图片", "分辨率", "resolution", "窗口", "window", "3D 场景", "scene", "放大画质", "pie", "图形质量", "quality",
                "主机模式", "docked", "分辨率缩放", "scale", "超分辨率", "upscale", "动态清晰度", "clarity", "锐度", "contrast",
                "时域锐度", "contrast", "FSR 锐度", "contrast", "显示", "display", "画面比例", "aspect");
        group(GRAPHICS, "速度", "帧率上限", "gauge", "保持 60 帧", "lock", "全速运行", "fast-forward", "动态分辨率", "dynamic");
        group(OPTIONS, "游戏选项", "Switch 2 版", "cartridge", "完整植被", "leaf", "关闭隐藏图层", "layers", "金手指", "mods",
                "金手指文件", "folder", "联机游玩", "link", "游戏语言", "language", "游戏内时间", "sun", "amiibo", "amiibo");
        group(CONTROLS, "控制", "震动", "rumble", "按键映射", "buttons", "体感灵敏度", "aim");
        group(COMPANION, "双屏伴侣", "双屏伴侣", "companion", "从文件安装", "pack-in", "副屏", "screens-cover");
        group(SAVES, "存档", "备份存档", "save-up", "恢复存档", "history", "导入存档", "save-down", "复制给其他用户", "users",
                "删除存档数据", "trash");
        group(BUILD, "准备", "重新准备", "prism", "正在准备", "hourglass");
        group(FILES, "包", "导出游戏包…", "pack-out", "导入游戏包…", "pack-in");
        group(FILES, "本机", "文件夹", "folder", "添加到主屏幕", "shortcut");
        group(HELP, "帮助", "游玩时长", "clock", "分享日志…", "share", "分享日志", "share", "分享构建日志", "log-build");
        group(ADVANCED, "高级", "GPU 计时", "timing", "实例化绘制", "copies", "经典渲染通道", "passes", "后台管线", "pipeline",
                "省内存模式", "memory", "使用大核", "cores", "返回时暂停", "pause", "高级开关", "search", "额外环境", "terminal");
    }

    /** The headings upstream builds its rows under (its sections and the Saves and Storage tabs' labels), to the area a row it adds later goes to */
    private static final Map<String, String> HEADINGS = new HashMap<>();
    static {
        for (String h : new String[] {"picture", "speed"}) HEADINGS.put(h, GRAPHICS);
        for (String h : new String[] {"game options", "mods & cheats", "Mod"}) HEADINGS.put(h, OPTIONS);
        HEADINGS.put("controls", CONTROLS);
        HEADINGS.put("companion", COMPANION);
        HEADINGS.put("advanced", ADVANCED);
        HEADINGS.put("whose save", SAVES);
        HEADINGS.put("saves", SAVES);
        for (String h : new String[] {"game files", "pack"}) HEADINGS.put(h, FILES);
        HEADINGS.put("more", HELP);
    }

    /** A profile option's switch (GameSettings.optionIcon: an emoji by what its name touches) to its Peanuts icon */
    private static final Map<String, String> OPTION_EMOJI = new HashMap<>();
    static {
        OPTION_EMOJI.put("🔭", "resolution");
        OPTION_EMOJI.put("🧠", "memory");
        OPTION_EMOJI.put("⏩", "fast-forward");
        OPTION_EMOJI.put("🎚️", "settings");
    }

    /** The place of a row by its title; heading is the label it was built under (null: none), emoji its tile's emoji (a profile option's icon) */
    public static Place place(String title, String heading, String emoji) {
        Place p = title == null ? null : ROWS.get(title.trim());
        if (p != null) return p;
        String area = heading == null ? null : HEADINGS.get(heading.trim().toLowerCase(Locale.ROOT));
        if (area == null) area = OPTIONS;
        String icon = emoji == null ? null : OPTION_EMOJI.get(emoji.trim());
        if (area.equals(OPTIONS) && icon != null) return new Place(OPTIONS, "游戏选项", icon, 2);   // a profile's own switch: after Full vegetation and Hidden layers off, as upstream has it
        return new Place(area, MORE, null, 1000);
    }

    /** The groups of an area in the order its page shows them (More last) */
    public static List<String> groups(String area) {
        List<String> out = new ArrayList<>();
        for (String g : GROUP_ORDER) if (g.startsWith(area + "/")) out.add(g.substring(area.length() + 1));
        out.add(MORE);
        return out;
    }

    /**
     * A row whose icon follows its value (as in Settings: SettingsSections.BY_VALUE): its title, then pairs of the value's first word and the icon; a row
     * with a switch has "开" and "off". The table's icon stays when the value says something else
     */
    static final String[][] BY_VALUE = {
            {"主机模式", "主机模式", "docked", "掌机模式", "console"},
            {"副屏", "开", "screens-cover", "关", "screens-android"}};

    /** The icon of a row as it is set now: by its value or its switch where the row's icon follows them, else the table's (null: keep the emoji) */
    public static String icon(Place p, String title, CharSequence value, Boolean on) {
        if (p == null) return null;
        for (String[] r : BY_VALUE) {
            if (!r[0].equals(title)) continue;
            String v = on != null ? (on ? "开" : "off") : value == null ? "" : value.toString().trim();
            for (int i = 1; i + 1 < r.length; i += 2) if (v.regionMatches(true, 0, r[i], 0, r[i].length())) return r[i + 1];
        }
        return p.icon;
    }

    /** A value shortened for a tile's line: the words before a bracket or a colon (Fit (keep aspect) to Fit), at most 28 characters */
    public static String shortValue(CharSequence v) {
        if (v == null) return null;
        String s = v.toString().trim();
        int cut = s.length();
        for (String c : new String[] {" (", ": ", "; ", ". ", " " + (char) 0xB7 + " "}) { int i = s.indexOf(c); if (i > 0 && i < cut) cut = i; }   // and upstream's middle dot (spelled as a char: no dot in a string here)
        s = s.substring(0, cut).trim();
        if (s.length() > 28) s = s.substring(0, 27).trim() + "…";
        return s.isEmpty() ? null : s;
    }

    /** A tile's line from the values it names, in order, the empty ones left out, joined with commas */
    public static String line(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) if (v != null && !v.trim().isEmpty() && !out.contains(v.trim())) out.add(v.trim());
        return String.join(", ", out);
    }

    /** Every title the table knows, for the test */
    static java.util.Set<String> titles() { return ROWS.keySet(); }
}
