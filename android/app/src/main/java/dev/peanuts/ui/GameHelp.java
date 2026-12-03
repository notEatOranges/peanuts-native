package dev.peanuts.ui;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * What each row of a game's page does, for the bottom screen's explanation of the row the focus is on (GamePage; the game's page in areas). Keyed by the
 * row's title as upstream builds it (GameAreas has the same titles). For this game only: a value set on the page wins over Settings for this game.
 * Plain Java, no Android: peanuts/tests/test_game_page.py runs GameHelpJvmTest on it.
 */
public final class GameHelp {
    private GameHelp() {}

    private static final Map<String, String> ALL;

    static {
        Map<String, String> m = new HashMap<>();
        // Graphics
        m.put("GPU 驱动", "这个游戏运行所用的 Vulkan 驱动。在这里选定的驱动只对这个游戏生效；「默认」跟随「设置」。");
        m.put("分辨率", "游戏渲染的分辨率。越高越清晰，但更吃 GPU。下次启动开始生效。");
        m.put("窗口", "游戏窗口的大小，与它的 3D 场景分开设置。供测试用。");
        m.put("3D 场景", "窗口内 3D 场景的大小。菜单和文字保持清晰。下次启动开始生效。");
        m.put("放大画质", "游戏在放大前实际渲染的画质。越高越清晰，但更慢。");
        m.put("图形质量", "游戏自身对特效和细节的画质设置。");
        m.put("主机模式", "主机模式按电视输出来渲染，最高 1080p；掌机模式按 Switch 自带屏幕来渲染，负载更轻，并启用触摸屏。");
        m.put("分辨率缩放", "按游戏请求分辨率的倍数来渲染画面。高于 1 倍更清晰也更重，低于 1 倍更轻。下次启动开始生效。");
        m.put("超分辨率", "画面放大到屏幕的方式。FSR 和 SGSR 还会顺便锐化。游戏运行中会立即生效。");
        m.put("动态清晰度", "放大前保留多少帧的信息。「稳健」抑制闪烁，「清晰」减少拖影。");
        m.put("锐度", "放大锐化画面的强度。越高越锐利，但可能出现硬边。");
        m.put("时域锐度", "放大锐化画面的强度。越高越锐利，但可能出现硬边。");
        m.put("FSR 锐度", "FSR 锐化画面的强度。越高越锐利，但可能出现硬边。");
        m.put("显示", "适应：保持游戏画面比例，两侧留黑边；拉伸：铺满屏幕；填充：让能为这个屏幕比例绘制的游戏铺满。");
        m.put("画面比例", "在游戏支持的情况下提供更宽的画面。下次启动开始生效。");
        m.put("帧率上限", "这个游戏的最高帧率。上限越低越省电、机身越凉。游戏运行中会立即生效。");
        m.put("保持 60 帧", "有一帧迟到时仍保持 60 帧，而不是掉到 30。");
        m.put("全速运行", "帧率下降时游戏仍按正常速度运行。关闭后游戏会随帧率变慢，和主机上一样。");
        m.put("动态分辨率", "场景负载高时让游戏降分辨率渲染，以保住帧率。");
        // Game options
        m.put("Switch 2 版", "「游玩」启动哪一个：Switch 版还是 Switch 2 版。两者共用一份存档。");
        m.put("完整植被", "完整渲染所有草木植被，或者减少一些以减轻 GPU 负载。");
        m.put("关闭隐藏图层", "跳过反正会被遮住的图层。更快；如果画面有缺失就关掉。");
        m.put("联机游玩", "与托管游戏的电脑联机游玩。");
        m.put("游戏语言", "游戏启动时使用的语言。「默认」会跟随手机语言（游戏支持的前提下）。");
        m.put("游戏内时间", "游戏内看到的时间，决定昼夜。下次启动开始生效。");
        // Controls
        m.put("震动", "让这个游戏震动手柄；没接手柄时震动手机。");
        m.put("按键映射", "这个游戏里手柄按键各自对应哪个 Switch 按键。「默认」跟随「设置」。");
        m.put("体感灵敏度", "手机陀螺仪转动瞄准的灵敏度。下次启动开始生效。");
        m.put("amiibo", "让这个游戏在花生自带的支架上找到你的 amiibo。关闭后和以前一样找不到任何 amiibo。「默认」跟随「设置 › 用户 › amiibo」。下次启动开始生效。");
        // Companion
        m.put("双屏伴侣", "为这个游戏制作的第二屏页面：安装、更新或移除。");
        m.put("从文件安装", "从本机上的 .dsmod.zip 为这个游戏安装双屏伴侣。");
        m.put("副屏", "游戏运行时双屏伴侣是否显示在第二屏上。");
        // Saves
        m.put("备份存档", "把存档复制成一份可随时恢复的备份。游戏和当前存档保持原样。");
        m.put("恢复存档", "恢复一份备份。当前存档会先被备份。");
        m.put("导入存档", "从 .zip 或文件夹导入存档。当前存档会先被备份。");
        m.put("复制给其他用户", "把这份存档交给本机的另一个用户。对方现有存档会先被备份。");
        m.put("删除存档数据", "先备份存档再删除，让游戏从头开始。");
        // Build: the area's rows of upstream's Prepare
        m.put("重新准备", "用游戏转储重新生成游戏包，用于修复不再匹配的内容。");
        m.put("正在准备", "当前正在进行的这个游戏的准备工作：忘记它，或删除它的文件。");
        m.put("导出游戏包…", "把游戏包保存为一个 .zip，放在你选择的文件夹里。");
        m.put("导入游戏包…", "从 .zip 或文件夹导入游戏包。替换任何东西前都会先校验。");
        m.put("文件夹", "游戏的游戏文件、游戏包和存档所在的位置。");
        m.put("添加到主屏幕", "在手机主屏上创建一个启动这个游戏的快捷方式。");
        // Help
        m.put("游玩时长", "你在这个应用里玩这个游戏的总时长，只统计游戏运行期间。");
        m.put("分享日志…", "发送这个游戏最近一次运行或构建的日志，用于反馈问题。");
        m.put("分享日志", "发送这个游戏最近一次运行的日志，用于反馈问题。");
        m.put("分享构建日志", "把这个游戏的构建日志打包成一个 .zip 发送，用于反馈问题。");
        // Advanced
        m.put("GPU 计时", "游戏的 GPU 时间戳按什么粒度统计。按分段可让动态分辨率看到真实的 GPU 耗时。");
        m.put("实例化绘制", "把重复的网格一次画出：减轻 GPU 负载。供测试用。");
        m.put("经典渲染通道", "按动态渲染之前的方式做渲染通道：在高通驱动下减轻 CPU 负载。供测试用。 For testing.");
        m.put("后台管线", "在后台预先创建游戏的管线：只会短暂弹出，而不是卡顿。");
        m.put("省内存模式", "把纹理数据放在文件里而不是压缩进内存。需要数 GB 空闲空间。");
        m.put("使用大核", "让游戏里最忙的线程不跑小核。更快，也会稍微热一些。");
        m.put("返回时暂停", "从别的应用切回游戏时，游戏会保持暂停，等点一下再继续。");
        m.put("高级开关", "应用宿主为这个游戏提供的所有开关，按区域分组并支持搜索。每个初始都是「自动」。");
        m.put("额外环境", "游戏运行环境变量，每行一条。供测试用。");
        ALL = Collections.unmodifiableMap(m);
    }

    /** Rows that do something (a backup, a build, a share), whose value line says what they do rather than how they are set: the second screen shows no "当前" for them */
    private static final java.util.Set<String> ACTIONS = new java.util.HashSet<>(java.util.Arrays.asList(
            "备份存档", "恢复存档", "导入存档", "复制给其他用户", "删除存档数据", "重新准备", "正在准备",
            "导出游戏包…", "导入游戏包…", "从文件安装", "文件夹", "添加到主屏幕", "分享日志…", "分享日志", "分享构建日志"));

    /** Whether the row does something rather than hold a setting */
    public static boolean action(String title) { return title != null && ACTIONS.contains(title.trim()); }

    /** What the row does, null for a row this table does not know */
    public static String of(String title) { return title == null ? null : ALL.get(title.trim()); }

    /** Every title with help, for the test */
    static java.util.Set<String> titles() { return ALL.keySet(); }
}
