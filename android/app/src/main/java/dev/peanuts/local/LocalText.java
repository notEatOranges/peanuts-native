package dev.peanuts.local;

/**
 * Peanuts Local's texts (CONTRACT C8, DESIGN 6, the canvas boards P1 to P10, T3 and T4), in one place for the Play together sheet, its pages, the rooms list and
 * the in-game Players tab. Where the shown words differ from the reach sentence's, the shown ones are used. Plain Java: LocalTextJvmTest.
 */
public final class LocalText {
    private LocalText() {}

    public static final String PLAY_TOGETHER = "一起游玩";
    /** The game page's tile (GamePage), after the game's areas, and what the bottom screen says about it */
    public static final String TILE = "Peanuts Local", TILE_LINE = "在同一个 Wi-Fi 下一起玩",
            TILE_TEXT = "在同一个 Wi-Fi 下和其他人玩这个游戏：开一个房间，或者加入附近的房间。每台设备各跑自己的副本、各用各的存档。";
    public static final String HOST = "创建房间", HOST_LINE = "同一 Wi-Fi 下的其他人可以加入你";
    public static final String JOIN = "加入房间";
    public static final String START = "开始游戏";
    public static final String IN_GAME = "在游戏里打开它的本地联机。其他人从各自设备上的花生加入。";
    public static final String NO_ROOMS = "此 Wi-Fi 上还没有房间";
    public static final String HOTSPOT = "有些 Wi-Fi 会把设备隔开，常见于访客网络和公共网络。用手机热点可以：一个人打开热点，"
            + "其他人连上去就行。";
    public static final String REACH = "两台设备需要在同一个 Wi-Fi 下。有些 Wi-Fi 会把设备隔开，常见于访客网络。用手机热点可以。";
    public static final String UNREACHABLE = "连不上这个房间。" + REACH;
    public static final String FULL = "房间已满（8 名玩家）。";
    public static final String REMOVED = "已被房主移除。";

    /** A room of the list that cannot be reached: "Couldn't reach Lena's room" (C3) */
    public static String unreachable(String hostName) { return "连不上 " + room(hostName); }

    /** "Lena's room" */
    public static String room(String hostName) { return hostName + " 的房间"; }

    // ---- P1: the sheet ----

    /** Under the sheet's title: "Mario Kart 8 Deluxe, on this Wi-Fi" */
    public static String where(String game) { return game + "，在同一个 Wi-Fi 下"; }

    public static final String READY_NOTE = "每台设备都需要已经准备好这个游戏，并各用各的存档。联互联网游玩以后再做。";
    public static final String LINK_PLAY = "从这里启动的游戏不会开启 Link Play。";
    public static final String CLOSE = "关闭", BACK = "返回", TRY_AGAIN = "重试";

    /** The Join row's line: this title's rooms on the network (RoomBrowser.nearby), null for none */
    public static String nearby(int rooms) { return rooms <= 0 ? null : rooms == 1 ? "1 个附近的房间" : rooms + " 个附近的房间"; }

    // ---- P2 and T4: Host a room ----

    public static final String ROOM_CODE = "房间码";
    public static final String CODE_LINE = "其他人可以在「加入房间」里选你的房间，或者直接输入这个房间码。仅限同一个 Wi-Fi。";
    public static final String CODE_LINE_WIDE = "其他人可以在「加入房间」里选你的房间，或者直接输入这个房间码。";
    public static final String YOUR_NAME = "你的名字", CHANGE = "更改", RENAME = "重命名";
    public static final String GAME_VERSION = "游戏版本", MODS = "Mod", PLAYERS = "玩家", UP_TO = "最多 8 人";
    public static final String SAME_NEEDED = "其他玩家需要相同的游戏版本和相同的 Mod。";
    public static final String READY_TO_HOST = "可以开房了";
    public static final String KEEP_ON = "其他人游玩期间请保持屏幕常亮。这个游戏停止后，房间对所有人都结束。";

    /** "地址 " and the host's LAN address (small, under the code) */
    public static String address(String host) { return "地址 " + host; }

    /** The mods and cheats on for a start: "未启用", "2 on" */
    public static String modsOn(int n) { return n <= 0 ? "未启用" : n + " 个已启用"; }

    /**
     * How a game names its local play, for the steps: {its short name, the mode, where the player's name shows}, e.g. {"Mario Kart", "Wireless Play",
     * "race"} (LdnGames.play); null: the general words
     */
    private static String mode(String[] play) { return play == null ? "它的本地联机模式" : play[1]; }

    /** P2: what the host does after Start game */
    public static String hostSteps(String[] play) {
        return "游戏开始后，打开它的本地联机。" + (play == null ? "" : "在 " + play[0] + " 里选「" + play[1] + "」。") + " 游戏运行期间房间一直开放。这个界面关掉的话，所有人都会离开房间。";
    }

    /** T4: the same beside the code on a wide screen */
    public static String hostNow(String[] play) {
        return "游戏开始后，打开" + mode(play) + "并开一个房间。游戏一跑起来，其他玩家就能在花生里看到它。";
    }

    // ---- P3, P4 and T3: Join a room ----

    public static final String JOIN_SUB = "这个 Wi-Fi 上的房间";
    public static final String OTHER_GAMES = "其他游戏";
    public static final String LOOKING = "正在寻找更多房间";
    public static final String CODE_FIELD = "房间码或地址";
    public static final String CODE_HINT = "房主可以在「创建房间」里和游戏的侧边栏里看到房间码。";
    public static final String JOIN_BUTTON = "加入", CODE_BUTTON = "用房间码或地址加入", CODE_SHORT = "房间码";
    public static final String NOT_OPEN = "房间尚未开放";

    /** Under "此 Wi-Fi 上还没有房间" */
    public static String empty(String game) { return "当有人在这个 Wi-Fi 下开 " + game + " 的房间时，会显示在这里。"; }

    /** A room's players: "2 of 8 players"; "房间尚未开放" while the host's game has not opened it */
    public static String players(int count, int max) { return max <= 0 ? NOT_OPEN : count + " / " + max + " 名玩家"; }

    /** The list's state for another version: "Other version: 4.0.0. Yours: 4.0.1" when both are known and differ, else "版本不同" */
    public static String otherVersion(String theirs, String ours) {
        return theirs != null && ours != null && !theirs.equals(ours) ? "对方的版本：" + theirs + "。你的版本：" + ours : "版本不同";
    }

    /** Why a room of the list cannot be joined, for its tap (P6): what stands in the way, and what to do */
    public static final class Why {
        public final String title, text;
        public final boolean again;   // a failed reach: Try again
        Why(String title, String text, boolean again) { this.title = title; this.text = text; this.again = again; }
    }

    /**
     * The explanation of a room's state. compat: RoomCompat's; host: the host's name; game: the room's game by name (null when not known); inLibrary and
     * built: that game here; theirs and ours: the display versions (null when not known); count and max: its players; newer: the room speaks a newer
     * protocol. Null when nothing stands in the way
     */
    public static Why why(RoomCompat compat, String host, String game, boolean inLibrary, boolean built, String theirs, String ours, int count, int max,
                          boolean newer) {
        String room = room(host), what = game != null ? game : "此游戏";
        switch (compat) {
            case OTHER_PROTOCOL:
                return newer ? new Why(room + " 需要更新版本的花生", "先在这台设备上更新花生，再加入。", false)
                        : new Why(room + " 的花生版本太旧", "房主需要先更新花生。", false);
            case OTHER_GAME:
                if (!inLibrary) return new Why(game != null ? game + " 不在你的游戏库里" : room + " 玩的是你没有的游戏",
                        "房间里的所有人都需要这个游戏。把它加入游戏库并构建，然后加入。", false);
                if (!built) return notBuilt(room, what);
                return new Why(room + " 正在玩 " + what, "打开 " + what + " 的「一起玩」来加入这个房间。", false);
            case NOT_BUILT:
                return notBuilt(room, what);
            case OTHER_VERSION: {
                boolean both = theirs != null && ours != null && !theirs.equals(ours);
                return new Why(both ? room + " 玩的是版本 " + theirs : room + " 玩的是另一个版本",
                        (both ? "你的是 " + ours + "。" : "") + "房间里的所有人都需要相同的游戏版本。在两台设备上导入同一个更新，"
                                + "然后重新构建。", false);
            }
            case OTHER_MODS:
                return new Why(room + " 开了别的 Mod",
                        "房间里的所有人都需要相同的 Mod 和金手指。请开启与房主相同的那几个，或者两边都关掉。", false);
            default:
                return max > 0 && count >= max ? new Why(room + " 已满", count + " / " + max + " 名玩家。有人离开后，房间会重新显示为可加入。",
                        false) : null;
        }
    }

    private static Why notBuilt(String room, String game) {
        return new Why("先构建 " + game, room + " 正在玩 " + game + "。先到它的游戏页构建一次，再加入。", false);
    }

    /** A room the probe could not reach (P6's join failed): Try again */
    public static Why unreached(String host) { return new Why(host == null ? "无法连接房间" : unreachable(host), REACH, true); }

    // ---- P7 and T3: a room ----

    public static final String SAME_GAME = "同一游戏", READY = "已就绪", SAME_VERSION = "同一版本", SAME_MODS = "同一 Mod";
    public static final String REACHED = "已连接房间", JUST_NOW = "刚刚";
    public static final String START_AND_JOIN = "启动游戏并加入";
    public static final String CHECKED_AT_JOIN = "加入时游戏会检查版本和 Mod。";
    public static final String HERE = "在这里启动游戏。";

    /** A room joined by its code, before the list knows it: "Room C1CH2" */
    public static String codeRoom(String code) { return "房间 " + code; }

    /** P7's second and third steps; host: the host's name (null: a room joined by its code); me: the player's name */
    public static String[] joinSteps(String[] play, String host, String me) {
        String where = play == null ? "game" : play[2];
        return new String[] {
            HERE,
            (play == null ? "在游戏里打开它的本地联机" : "在 " + play[0] + " 里打开 " + play[1]) + "，然后找房间。",
            "选择 " + (host == null ? "房主" : host) + " 的房间。你在" + where + "里的名字是 " + me + "。"};
    }

    /** T3: the same in one sentence beside the list */
    public static String joinNow(String[] play, String host) {
        return "游戏开始后，打开 " + mode(play) + "，选中 " + (host == null ? "房主" : host) + " 的房间。";
    }

    // ---- P10: Play without Wi-Fi ----

    public static final String NO_WIFI_TITLE = "无需 Wi-Fi 游玩";
    public static final String NO_WIFI_INTRO = "在火车上或朋友家：一台手机开热点，其他人连上来即可。不使用互联网。";
    public static final String[][] NO_WIFI_STEPS = {
        {"一名玩家打开热点", "Android 设置 → 网络 → 热点。移动数据可以保持关闭。"},
        {"其他人连上这个热点", "和连普通 Wi-Fi 一样，输入名称和密码。"},
        {"任何人开房间", "热点手机或其他人都行。如果看不到房间，手动输入房间号。"}};
    public static final String NO_WIFI_NOTE = "开热点更费电。如果房主手机同时是热点，长时间游玩请插上充电。";
}
