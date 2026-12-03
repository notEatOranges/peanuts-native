package dev.peanuts.ui;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * What each row of Settings does and its app default, for the bottom screen's explanation of the row the focus is on (SettingsPage, BottomPanel's
 * explanation page). Keyed by the row's title as Settings builds it (SettingsSections has the same titles). The default is the words the row's value
 * shows on a fresh install; null for a row that opens a page or does something (Rescan, Share log), and for a default that depends on the device.
 * Plain Java, no Android: peanuts/tests/test_settings_explain.py runs SettingsHelpJvmTest on it.
 */
public final class SettingsHelp {
    private SettingsHelp() {}

    /** A row's explanation and its default (null: none to name) */
    public static final class Help {
        public final String text, deflt;
        Help(String text, String deflt) { this.text = text; this.deflt = deflt; }
    }

    private static final Map<String, Help> ALL;

    private static void put(Map<String, Help> m, String title, String text, String deflt) { m.put(title, new Help(text, deflt)); }

    static {
        Map<String, Help> m = new HashMap<>();
        // Library
        put(m, "游戏文件夹", "应用查找游戏的文件夹：NSP、NSZ、XCI 和 XCZ 文件、.nup 文件以及转储文件夹。里面的所有内容都会显示在主屏。打开可将其从列表中移除，文件本身留在原处。", null);
        put(m, "更新与 DLC 文件夹", "存放游戏更新和 DLC（NSP 或 NSZ 文件）的文件夹，按标题 ID 对应到各游戏。打开可将其从列表中移除，文件本身留在原处。", null);
        put(m, "构建文件夹", "新构建写入的位置，可以在手机或 SD 卡上。第一个文件夹是默认位置，游戏页面也可以另选。", null);
        put(m, "前端图片", "前端（例如 ES-DE 或 Cocoon）存放抓取到的封面和图片的文件夹。每个游戏从这里取封面和横幅，也可以在「游戏选项 › 图片」里另选。应用只读取这个文件夹。", null);
        put(m, "前端文件夹", "给 Cocoon 这类前端用的文件夹。每个已能游玩的游戏在这里会有一个以游戏名命名的小文件，用来启动它。应用会保持这些文件最新，且只改自己的文件。打开可将其关闭。", null);
        put(m, "添加文件夹", "添加一个文件夹：放游戏、放更新和 DLC、放构建、放前端的图片，或给前端用——会先问里面是什么，再打开文件夹选择器。可以连续添加多个，手机和 SD 卡都行。", null);
        put(m, "文件夹", "单个游戏的文件夹：存放其游戏文件、游戏包和存档。有多个游戏时会先询问是哪个游戏。", null);
        put(m, "重新扫描", "重新读取文件夹，用于发现应用打开期间新增或移除的游戏。", null);
        put(m, "直接加载 NSP / XCI", "直接构建并游玩未压缩的 NSP 和 XCI 文件，不生成 .nup 副本。可省下数 GB 空间，但原始文件必须留在原处，且每次启动时密钥都必须还在应用里。NSZ 和 XCZ 文件仍会导入为 .nup。", "关");
        put(m, "释放空间", "删除已构建游戏的原始游戏转储。游戏仍可继续用构建结果游玩。若之后可能有更新，请保留原始文件：更新需要用到它。", null);
        put(m, "存储", "查找应用不再需要的残留文件和旧文件，并删除你勾选的项目。存档绝不会列出。", null);
        put(m, "游玩时长", "你在此应用中玩各游戏的总时长，仅统计游戏运行期间。每个游戏的时长可在其页面和副屏卡片上查看。", null);
        put(m, "仅充电时", "只有手机充电时才开始新的构建。正在进行的构建拔掉电源也会继续，下一次则等充电。", "关");
        put(m, "夜间构建", "新的构建只在 23:00 到 7:00 之间开始。7:00 正在进行的构建会继续，下一次则等到夜里。Android 14 及以上会请求一次「闹钟和提醒」权限，以保证构建准时开始。", "关");
        // Console
        put(m, "密钥", "你主机的 prod.keys。应用需要它们来读取 NSP 和 XCI 文件内部并构建游戏。它们只保留在应用内。", null);
        put(m, "固件", "您主机的固件，可从文件夹或 .zip 添加。应用会从中提取字体和 Mii 部件。请使用与密钥相同的版本。", null);
        put(m, "游戏内时间", "游戏从下次启动起看到的时钟。", "手机时钟");
        // Graphics
        put(m, "GPU 驱动", "游戏所运行的 Vulkan 驱动：手机自带的，或你安装的驱动。单个游戏可使用自己的驱动。", "系统");
        put(m, "主机模式", "主机模式按电视方式绘制，最高 1080p；掌机模式按 Switch 自身屏幕绘制，最高 720p，负载更低。未设置时每个游戏使用自己的模式。", "各游戏单独设置");
        put(m, "分辨率", "提供分辨率选项的游戏所用的绘制尺寸。", "手机 1080p");
        put(m, "分辨率缩放", "以游戏所请求尺寸的倍数来绘制画面。高于 1x 更清晰、GPU 占用更高；低于 1x 更省资源。下次启动时生效。", "1x");
        put(m, "超分辨率", "游戏画面放大到屏幕的方式。FSR 和 SGSR 还会锐化画面，普通滤镜只做缩放。", "SGSR 1");
        put(m, "FSR 锐度", "FSR 锐化画面的强度。越高越锐利，但可能出现硬边。", "默认");
        put(m, "CRT 滤镜", "像 CRT 显示器那样绘制画面：扫描线，以及荫罩和暗角等复古效果，画面还可弯曲。每个游戏可单独设置，快捷菜单中可实时切换。", "关");
        put(m, "CRT filter on the bottom screen", "Draws the same CRT filter look on a game's companion screen on the bottom screen too, live. Android 13 and later; not on the companion beside the game.", "关");
        put(m, "动态分辨率", "场景负载高时让游戏以更小的尺寸绘制，从而保持帧率。", "40%");
        put(m, "帧率上限", "游戏运行的最高帧率。更低的帧率上限更省电，设备也更凉快。", "60 帧");
        put(m, "帧生成", "在游戏自身帧之间插入帧，画面更流畅，输入延迟略增。需要 Lossless.dll。", "关");
        put(m, "使用大核", "让游戏最繁忙的线程避开处理器小核。速度更快，发热略增。", "关");
        put(m, "叠加层", "在游戏画面上方显示帧率等数值。点按该行可选择显示内容。", "开");
        // Controls
        put(m, "按键映射", "手柄的哪个按键对应 Switch 的哪个按键。单个游戏可单独设置。", null);
        put(m, "虚拟按键", "触摸控件何时显示在游戏画面上。", "自动");
        put(m, "显示/隐藏按钮", "游戏顶部中央用于隐藏屏幕控件的小按钮。", "开");
        put(m, "手柄：游戏内面板", "手柄打开游戏内菜单的方式：单击打开游戏菜单，长按打开快捷菜单。触屏时从左边缘滑入打开游戏菜单，从右边缘滑入打开快捷菜单。", "Home 键或长按 − 和 +（半秒）");
        put(m, "快捷菜单按钮", "自定义一个按键，在游戏中一键打开快捷菜单。Home 键（AYN Thor 上为 Back 键）单击仍是游戏菜单，长按是快捷菜单。", "未设置");
        put(m, "震动", "让游戏震动手柄；未连接手柄时则震动手机。", "开");
        // Screens
        put(m, "下屏", "在带第二块屏幕的设备上：停留于本应用时显示当前游戏，含“开始”按钮及其页面。关闭则将该屏交给 Android。", "开");
        put(m, "无副屏伴侣的游戏", "游玩没有副屏伴侣的游戏时，第二块屏幕显示的内容：Android 自身界面、游戏实时数据或游戏封面。数据页的齿轮可选择显示内容与 OLED 防护选项。", "统计");
        put(m, "互换屏幕", "为外接上屏设计：游戏在另一块屏幕启动，副屏伴侣在这一块。下次启动游戏时生效。", "关");
        put(m, "双屏伴侣", "双屏伴侣是为单个游戏制作的页面，在游玩时显示，例如地图、道具或数据：可显示在第二块屏幕、游戏旁边，或从游戏内菜单打开。在这里安装、更新或移除，也可以离线从 .dsmod.zip 文件安装。", null);
        put(m, "游戏旁的双屏伴侣", "在只有一块屏幕的设备上，连接手柄时游戏和它的伴侣共用屏幕：游戏在左侧或上方，伴侣在它旁边。游戏内菜单的「排列屏幕」可以移动和调整它们。没接手柄时触摸控件需要整块屏幕，游戏就独占。", "开");
        put(m, "电视上的双屏伴侣", "在本机游玩时，用线或无线连接的电视或显示器会显示游戏的伴侣。开启「在电视上游玩」后游戏到电视上，伴侣留在这台设备上。", "关");
        put(m, "电视与显示器", "已连接的电视或显示器显示什么。“系统”像普通应用一样交给 Android 和设备处理。“在电视上游玩”会让游戏全屏显示在那台设备上，原屏幕熄灭。", "系统");
        put(m, "屏幕旋转", "游戏保持横屏，还是随手机一起旋转。", "横屏");
        put(m, "准备期间保持屏幕常亮", "主屏显示游戏准备过程时保持屏幕常亮。部分手机熄屏后会中断任务。", "开");
        // Users
        put(m, "用户", "主机的各位用户，各自拥有自己的存档，并可指定游戏默认使用的用户。", "玩家");
        put(m, "Mii", "创建你自己的 Mii。需要 Mii 的游戏会将其列为主机的 Mii。", null);
        put(m, "amiibo", "让游戏在花生自带的支架上找到你的 amiibo，不需要实体手办或密钥。关闭后和以前一样找不到任何 amiibo。游戏自己在「游戏选项」里的 amiibo 开关优先。下次启动开始生效。", "关");
        put(m, "amiibo 图片", "打开后，在 amiibo 功能开启且页面显示某个 amiibo 时，会从 GitHub 上的 AmiiboAPI（raw.githubusercontent.com）下载它的图片，并保存在本机。关闭则应用不会为 amiibo 下载任何东西，只显示自带的卡片。", "关");
        // App
        put(m, "主界面布局", "主界面如何展示游戏：网格、行、紧凑、轮播或封面。主界面的「视图」按钮也能切换，长按可选择。", "网格");
        put(m, "触感反馈", "应用的触摸反馈。“系统”跟随 Android 设置，“关”则关闭应用自身的反馈。", "系统");
        put(m, "主题", "应用的外观：背景和配色，两块屏幕都适用。游戏本身不会改变。", "经典");
        put(m, "动效", "应用的动画和动态背景。「系统」跟随 Android 设置，「减弱」只保留淡入淡出和进度动画。", "系统");
        put(m, "音效", "应用和游戏内菜单里每一步、每次选择的和「游玩」的轻柔音效。Android 触摸音效关闭或手机静音时不出声。", "关");
        put(m, "弹窗", "在游戏画面上方显示的短提示，例如第二屏隐藏或恢复时。关闭则不显示。", "开");
        put(m, "弹窗位置", "弹窗显示的位置。在顶部时从顶边下来，在底部左/右时从对应侧滑入。多个弹窗会背离边缘堆叠，最新的离边缘最近。", "顶部居中");
        put(m, "弹窗时长", "弹窗停留多久后消失。开启 TalkBack 时按 Android 的无障碍超时设置。", "3 秒");
        put(m, "弹窗大小", "弹窗文字的大小，弹窗本身也随之变化。", "普通");
        put(m, "同时弹窗数", "同时显示多少个弹窗。其余排队等待。", "最多四条");
        put(m, "弹窗音效", "弹窗出现时菜单的轻柔开启音。仅在音效开启时有效。", "开");
        put(m, "Mod 标签页", "快捷菜单里的「金手指」和「Mod」标签页：游戏运行时查看它的金手指和 Mod，有内容时才出现对应标签。游戏自己的「Mod 与金手指」页面可以为该游戏隐藏它们。", "开");
        put(m, "应用更新", "应用的新版本：更新内容、下载和安装。游戏、构建、存档、Mod 和设置都会保留。", null);
        put(m, "检查更新", "在 GitHub 上查找应用的新版本。", null);
        put(m, "测试版更新", "新版本在 GitHub 上会先作为预发布版存在大约一天，之后才成为正式版。开启时，应用在那时就提供它，并标记为测试版。关闭时只提供正式版，正在提供的测试版也会立即消失。已安装的测试版会保留到下次更新。", null);
        put(m, "更新日志", "你当前版本带来的改动。它会从 GitHub 上的应用发布中获取一次并保存，之后没有网络也能查看。", null);
        put(m, "构建套件", "游戏的构建套件包含它的着色器清单和修正。应用会从 GitHub 上的发布中下载它来构建游戏并保存。提前准备好后，构建可以立即开始，也不需要联网。", "仅我的游戏");
        put(m, "Mod 套件", "Mod 套件把整个 Mod（例如 CTGP Deluxe）转换到你这一版游戏。应用会自带 Mod 套件。开启下载后，它会在 GitHub 的发布中查找更新的版本；已安装的 Mod 只有你在游戏的「Mod 与金手指」里更新时才会变化。", "关");
        put(m, "Smooth Experience", "游戏启动和游玩时不再显示技术细节：用花生和游戏封面代替日志行，也不再在游戏画面上提示图形相关的工作。开启时这些内容显示在它下面。日志里仍保留全部细节。", "关");
        put(m, "启动画面", "「顺畅体验」的一部分：游戏显示出来之前，用游戏封面和花生代替日志行。", "开");
        put(m, "图形准备提示", "「顺畅体验」的一部分：游戏在后台准备图形时不显示提示。首次运行时画面可能有一瞬间不完整。", "开");
        put(m, "图形驱动提示", "「顺畅体验」的一部分：图形驱动漏画了部分画面时不显示提示。", "开");
        put(m, "与其他应用声音同播", "关闭时，启动游戏会像大多数游戏那样暂停音乐或视频。打开后它们会和游戏一起继续播放，画中画的视频也一样；通话仍会暂停游戏声音。下次启动游戏开始生效。", "关");
        // Help
        put(m, "就绪检查", "检查这台设备能否运行你的游戏：Android、内存、文件访问、GPU 及其驱动，以及各游戏的需求。", null);
        put(m, "图形自检", "在没有游戏的情况下绘制几秒钟测试画面，并告知 GPU 及其驱动是否通过。", null);
        put(m, "常见问答", "常见问题的解答，以及失败时可以尝试的办法。会打开浏览器。", null);
        put(m, "分享日志", "发送最近一次游戏运行或构建的日志，用于提交缺陷报告。", null);
        // Developer
        put(m, "高级", "应用宿主提供的全部开关，按区域分类并支持搜索。每项初始为“自动”，即不写入任何内容。", "自动");
        put(m, "测试者设置", "在游戏设置中显示为测试准备的行：高级分辨率、画面放大与动态分辨率。", "关");
        put(m, "ADB 控制（调试）", "允许 adb 命令添加游戏、启动“准备”并安装 GPU 驱动。仅在使用 adb 时开启。", "关");
        put(m, "开发者视图", "显示仅测试者需要的消息，例如未知开关或被忽略的 adb 命令，以及游戏内菜单的工具用语。关闭时这些消息只进日志，游戏内菜单用通俗语言表达。从此版本之前升级安装的应用默认开启，全新安装默认关闭。", null);
        ALL = Collections.unmodifiableMap(m);
    }

    /** The row's help, null for a row this table does not know */
    public static Help of(String title) { return title == null ? null : ALL.get(title); }

    /** Every title with help, for the test */
    static java.util.Set<String> titles() { return ALL.keySet(); }

    /** The line under a row's title on the explanation: its section, and for the game defaults whose a game can override, that they are for every game */
    public static String place(SettingsSections.Section s) {
        if (s == null) return "";
        return s.key.equals("graphics") || s.key.equals("controls") ? s.label + "，对所有游戏生效" : s.label;
    }
}
