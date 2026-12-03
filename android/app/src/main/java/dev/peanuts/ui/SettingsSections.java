package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The ten sections of Settings (in place of one long page), as data: each section's label, icon,
 * line under its title and groups, and in each group the rows by their title as Settings builds them (upstream's MainActivity.buildSettings and
 * LibrarySettings.add), each with the Peanuts icon of its tile. SettingsPage puts the rows Settings built into these places. A row this table does not
 * know (upstream added one) goes to the section of the heading it was built under, in a group "更多", so nothing is lost after an update.
 * Plain Java, no Android: peanuts/tests/test_settings_sections.py runs SettingsSectionsJvmTest on it.
 */
public final class SettingsSections {
    private SettingsSections() {}

    /** A row: its title as Settings builds it, and its tile's icon (a pi_* drawable's name) */
    public static final class Row {
        public final String title, icon;
        Row(String title, String icon) { this.title = title; this.icon = icon; }
    }

    /** A group of rows under its label, in one card */
    public static final class Group {
        public final String label;
        public final List<Row> rows;
        Group(String label, Row... rows) { this.label = label; this.rows = Collections.unmodifiableList(java.util.Arrays.asList(rows)); }
    }

    /** A section: a page of its own, an entry of the sidebar or the drawer */
    public static final class Section {
        public final String key, label, icon, line;
        public final List<Group> groups;
        Section(String key, String label, String icon, String line, Group... groups) {
            this.key = key; this.label = label; this.icon = icon; this.line = line;
            this.groups = Collections.unmodifiableList(java.util.Arrays.asList(groups));
        }
    }

    /** Where a row goes: its section and its group's label ("更多" for a row the table does not know) */
    public static final class Place {
        public final Section section;
        public final String group;
        public final String icon;   // the tile's icon, null when the table does not know the row
        Place(Section s, String group, String icon) { section = s; this.group = group; this.icon = icon; }
        @Override public String toString() { return section.key + "/" + group; }
    }

    public static final String MORE = "更多";
    private static final String DEFAULTS = "对所有游戏生效。游戏自己的设置优先。";

    private static Row r(String title, String icon) { return new Row(title, icon); }

    public static final List<Section> ALL = Collections.unmodifiableList(java.util.Arrays.asList(
            new Section("library", "游戏库", "library", "应用从哪里找到游戏、它们占用的空间以及你的游玩时长。",
                    new Group("文件夹", r("游戏文件夹", "folder-games"), r("更新与 DLC 文件夹", "addons"), r("构建文件夹", "folder-build"), r("前端图片", "picture"), r("前端文件夹", "external"), r("添加文件夹", "添加"),
                            r("文件夹", "文件夹"), r("重新扫描", "search")),
                    new Group("构建", r("仅充电时", "battery"), r("夜间构建", "sleep")),
                    new Group("空间", r("直接加载 NSP / XCI", "storage"), r("释放空间", "trash"), r("存储", "storage")),
                    new Group("游玩时长", r("游玩时长", "clock"))),
            new Section("console", "主机", "console", "游戏在专属主机上能用到的：密钥、固件和时钟。",
                    new Group("密钥与固件", r("密钥", "key"), r("固件", "firmware")),
                    new Group("时钟", r("游戏内时间", "clock"))),
            new Section("graphics", "画面", "driver", DEFAULTS,
                    new Group("驱动", r("GPU 驱动", "driver")),
                    new Group("Picture", r("主机模式", "docked"), r("分辨率", "resolution"), r("分辨率缩放", "scale"), r("超分辨率", "upscale"),
                            r("FSR 锐度", "contrast"), r("CRT 滤镜", "crt"), r("CRT filter on the bottom screen", "crt"), r("动态分辨率", "dynamic")),
                    new Group("速度", r("帧率上限", "gauge"), r("帧生成", "frame-gen"), r("使用大核", "cores"), r("叠加层", "list"))),
            new Section("controls", "控制", "controller", DEFAULTS,
                    new Group("按钮", r("按键映射", "buttons")),
                    new Group("触摸", r("虚拟按键", "touch-controls"), r("显示/隐藏按钮", "eye")),
                    new Group("手柄", r("手柄：游戏内面板", "controller"), r("快捷菜单按钮", "menu"), r("震动", "rumble"))),
            // Screens: a device without a second screen builds no row of Second screen (LibrarySettings), so the group is not there (ScreensCard names its rows)
            new Section("screens", "屏幕", "companion", "每块屏幕显示什么、伴侣去哪儿，以及屏幕何时保持常亮。",
                    new Group("副屏", r("下屏", "companion"), r("无副屏伴侣的游戏", "screens-cover"), r("互换屏幕", "swap-off")),
                    new Group("Companion", r("游戏旁的双屏伴侣", "beside"), r("电视上的双屏伴侣", "tv-companion"), r("双屏伴侣", "companion")),
                    new Group("电视", r("电视与显示器", "tv")),
                    new Group("显示", r("屏幕旋转", "screen-landscape"), r("准备期间保持屏幕常亮", "awake"))),
            new Section("users", "用户", "user", "谁在游玩，以及游戏能用的 Mii 和 amiibo。",
                    new Group("用户", r("用户", "user")),
                    new Group("Miis", r("Miis", "mii")),
                    new Group("amiibo", r("amiibo", "amiibo"), r("amiibo 图片", "amiibo"))),
            new Section("app", "应用", "settings", "应用的外观与手感、弹窗、游戏内面板，以及它的更新。",
                    new Group("外观", r("主界面布局", "library"), r("主题", "contrast")),
                    new Group("手感", r("触感反馈", "haptics"), r("动效", "motion"), r("音效", "sound")),
                    new Group("弹窗", r("弹窗", "info"), r("弹窗位置", "aim"), r("弹窗时长", "clock"), r("弹窗大小", "scale"),
                            r("同时弹窗数", "layers"), r("弹窗音效", "sound")),
                    new Group("游戏内面板", r("Mod 标签页", "mods")),
                    new Group("更新", r("应用更新", "download"), r("检查更新", "update"), r("更新日志", "log"), r("测试版更新", "update"), r("构建套件", "kit"), r("Mod 套件", "kit")),
                    new Group("附加", r("Smooth Experience", "peanut"), r("启动画面", "play"), r("图形准备提示", "hourglass"),
                            r("图形驱动提示", "driver"), r("与其他应用声音同播", "audio"))),
            new Section("help", "帮助", "info", "设备检查、日志与常见问题解答。",
                    new Group("检查", r("就绪检查", "check"), r("图形自检", "self-test")),
                    new Group("问题与日志", r("常见问答", "question"), r("分享日志", "share"))),
            new Section("developer", "开发者", "developer", "供测试和 adb 使用。除非被要求修改，否则请保持原样。",
                    new Group("测试", r("高级", "settings"), r("测试者设置", "flask"), r("ADB 控制（调试）", "usb"), r("开发者视图", "terminal"))),
            new Section("about", "关于", "peanut", "应用本身、其中的游戏与制作人员。")));

    /** What each section holds, in a few words: a tablet's tile of it (SettingsPage's hub) */
    private static final String[][] SUMMARY = {
            {"library", "游戏、更新与 DLC 文件夹，构建、空间与游玩时长"}, {"console", "密钥、固件与时钟"},
            {"graphics", "GPU 驱动、画面与速度"}, {"controls", "按键、触摸控件与手柄"},
            {"screens", "两块屏幕、伴侣、电视、旋转、屏幕常亮"}, {"users", "用户、Mii 与 amiibo"},
            {"app", "主界面布局、主题、触感、动效、音效、弹窗、游戏内面板、更新、顺畅体验与其他应用的声音"},
            {"help", "就绪检查、自检、日志与解答"}, {"developer", "高级、测试者设置、adb 与开发者视图"},
            {"about", "应用、其游戏、制作人员、许可证与 Peanuts cracked"}};

    /** A section's few words of what it holds; its line when there are none. Screens' on a device without a second screen speaks of one screen */
    public static String summary(Section s, DeviceScreens.Kind kind) {
        if (s.key.equals("screens") && kind != DeviceScreens.Kind.TWO_SCREENS) return "游戏旁的伴侣、电视、旋转、屏幕常亮";
        for (String[] x : SUMMARY) if (x[0].equals(s.key)) return x[1];
        return s.line;
    }

    /** A section's icon on this device: Screens shows this kind of device (two screens, a phone, a tablet, a foldable, a handheld) */
    public static String icon(Section s, DeviceScreens.Kind kind) {
        return s.key.equals("screens") ? kind.icon : s.icon;
    }

    /**
     * The rows whose icon shows what they are set to now: the row's title, then pairs of how its value line starts (a whole word or more) and the icon
     * for it. A row with a switch has the pairs "开" and "off" instead. A value that starts otherwise (upstream changed its text) keeps the table's icon
     */
    static final String[][] BY_VALUE = {
            {"下屏", "开", "companion", "关", "screens-android"},
            {"无副屏伴侣的游戏", "游戏封面", "screens-cover", "统计", "gauge", "Android 自身界面", "screens-android", "需要", "screens-android"},
            {"互换屏幕", "开", "swap-on", "关", "swap-off"},
            {"游戏旁的双屏伴侣", "开", "beside", "off", "screen-landscape"},
            {"电视上的双屏伴侣", "开", "tv-companion", "off", "tv"},
            {"屏幕旋转", "自动", "screen-rotate", "横屏", "screen-landscape"},
            {"准备期间保持屏幕常亮", "开", "awake", "off", "sleep"},
            {"主机模式", "主机模式", "docked", "掌机模式", "console"},
            {"显示/隐藏按钮", "开", "eye", "off", "eye-off"}};

    /** Whether the row's icon follows its value (BY_VALUE) */
    public static boolean followsValue(String title) {
        for (String[] r : BY_VALUE) if (r[0].equals(title)) return true;
        return false;
    }

    /**
     * The icon of a row's tile as it is set now: from its value line, or from its switch (on: null when it has none); otherwise the table's icon (the
     * place's), null for a row the table does not know
     */
    public static String icon(Place p, String title, CharSequence value, Boolean on) {
        for (String[] r : BY_VALUE) {
            if (!r[0].equals(title)) continue;
            String now = on != null ? (on ? "开" : "off") : value == null ? "" : value.toString();
            for (int i = 1; i + 1 < r.length; i += 2) if (startsWord(now, r[i])) return r[i + 1];
        }
        return p == null ? null : p.icon;
    }

    private static boolean startsWord(String s, String start) {
        return s.startsWith(start) && (s.length() == start.length() || !Character.isLetter(s.charAt(start.length())));
    }

    /** Upstream's headings of the one long page, and the section their rows belong to now (for a row the table does not know, and for Ctl's old names) */
    private static final String[][] HEADINGS = {
            {"游戏库", "library"}, {"更新", "app"}, {"显示", "screens"}, {"控制", "controls"}, {"性能与画面", "graphics"},
            {"游戏默认设置", "graphics"}, {"系统", "console"}, {"帮助", "help"}, {"关于", "about"}};

    public static Section section(String key) {
        for (Section s : ALL) if (s.key.equals(key)) return s;
        return null;
    }

    /** Where a row of this title goes; heading is the label it was built under on the long page (null: none, the first card) */
    public static Place place(String title, String heading) {
        for (Section s : ALL) for (Group g : s.groups) for (Row r : g.rows) if (r.title.equals(title)) return new Place(s, g.label, r.icon);
        return new Place(ofHeading(heading), MORE, null);
    }

    /** The section of one of upstream's headings; App for one this table does not know */
    static Section ofHeading(String heading) {
        if (heading != null) for (String[] h : HEADINGS) if (h[0].equalsIgnoreCase(heading.trim())) return section(h[1]);
        return section("app");
    }

    /** The place a name points at, for the control interface (`nav to=settings section=...`): a section's label or key, a group's label, or one of the
     *  long page's old headings (its section). Null when it is none of these */
    public static Place find(String name) {
        if (name == null) return null;
        String n = name.trim();
        for (Section s : ALL) if (s.label.equalsIgnoreCase(n) || s.key.equalsIgnoreCase(n)) return new Place(s, null, s.icon);
        for (Section s : ALL) for (Group g : s.groups) if (g.label.equalsIgnoreCase(n)) return new Place(s, g.label, s.icon);
        for (String[] h : HEADINGS) if (h[0].equalsIgnoreCase(n)) return new Place(section(h[1]), null, null);
        return null;
    }

    /** Every name find() takes, for the control interface's error line */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        for (Section s : ALL) out.add(s.label);
        return out;
    }

    /** The group order of a section, with "更多" last for rows the table does not know */
    public static List<String> groupOrder(Section s) {
        List<String> out = new ArrayList<>();
        for (Group g : s.groups) out.add(g.label);
        out.add(MORE);
        return out;
    }

    /** The position of a row in its group (the table's order; a row it does not know after the others, in the order it was built) */
    public static int order(Section s, String group, String title) {
        for (Group g : s.groups) if (g.label.equals(group)) for (int i = 0; i < g.rows.size(); i++) if (g.rows.get(i).title.equals(title)) return i;
        return Integer.MAX_VALUE;
    }
}
