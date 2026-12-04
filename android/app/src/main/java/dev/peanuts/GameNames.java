package dev.peanuts;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Official Simplified Chinese release titles, keyed by the game's 16-digit title ID
 * (a few games that are not in the supported list are keyed by their English NACP
 * name instead). The table is the one prepared for the earlier NX2Android /
 * BananaNative localisation, extended with the titles Peanuts Native 0.1.9 ships.
 *
 * <p>Only names with a real official Chinese release are listed; a game without one
 * keeps the name scanned from its own metadata. This class is display-only: it is
 * never used for folder names, build keys, saved preferences or any protocol value.
 */
public final class GameNames {
    private static final Map<String, String> BY_ID = new HashMap<>();
    private static final Map<String, String> BY_NAME = new HashMap<>();

    static {
        // --- from the earlier official-name table (title ID -> official zh-Hans) ---
        id("01003FC01670C000", "十三机兵防卫圈");
        id("0100300012F2A000", "高级战争1+2 重制版");
        id("01006F8002326000", "集合啦！动物森友会");
        id("01009BF0072D4000", "蘑菇队长：宝藏追踪者");
        id("01009D901BC56000", "咚奇刚 归来 HD");
        id("0100606026F12000", "最终幻想 共鸣");
        id("0100A6301214E000", "火焰纹章 结合");
        id("010055D009F78000", "火焰纹章 风花雪月");
        id("0100A00019DE0000", "哈迪斯2");
        id("01004D300C5AE000", "星之卡比 探索发现");
        id("01006B601380E000", "星之卡比 Wii 豪华版");
        id("010093801237C000", "密特罗德 生存恐惧");
        id("01005270232F2000", "歧路旅人0");
        id("0100000011D90000", "宝可梦 晶灿钻石");
        id("01001F5010DFA000", "宝可梦传说 阿尔宙斯");
        id("0100F43008C44000", "宝可梦传说 Z-A");
        id("01003D200BAA2000", "宝可梦不可思议的迷宫 救助队DX");
        id("0100A3D008C5C000", "宝可梦 朱");
        id("01008DB008C2C000", "宝可梦 盾");
        id("0100ABF008968000", "宝可梦 剑");
        id("010028600EBDA000", "超级马力欧 3D世界 + 狂怒世界");
        id("010015100B514000", "超级马力欧兄弟 惊奇");
        id("0100000000010000", "超级马力欧 奥德赛");
        id("01007EF00011E000", "塞尔达传说 旷野之息");
        id("01008CF01BAAC000", "塞尔达传说 智慧的再现");
        id("01006BB00C6F0000", "塞尔达传说 织梦岛");
        id("0100F2C0115B6000", "塞尔达传说 王国之泪");
        id("010069401ADB8000", "圣兽之王");
        id("010074F013262000", "异度神剑3");
        id("0100FF500E34A000", "异度神剑 决定版");

        // --- the rest of Peanuts Native 0.1.9's official Chinese game list ---
        id("0100152000022000", "马力欧卡丁车8 豪华版");
        id("010018E011D92000", "宝可梦 明亮珍珠");
        id("01002DA013484000", "塞尔达传说 天空之剑 HD");
        id("010099A00BC1E000", "生化危机4");
        id("01003E601E324000", "勇者斗恶龙3 HD-2D 重制版");
        id("0100BA4026E94000", "恶魔城 贝尔蒙特的诅咒");
        id("010097F018538000", "潜水员戴夫");
        id("0100AD80208A8000", "鬼灭之刃 火之神血风谭2");
        id("0100453019AA8000", "异度神剑X 终极版");
        id("0100B63016916000", "沙石镇时光");
        id("01007300020FA000", "异界锁链");
        id("01001B300B9BE000", "暗黑破坏神3 永恒收藏版");
        id("0100DCA0064A6000", "路易吉洋馆3");
        id("01006AE02236C000", "双截龙 复苏");
        id("01007A2027548000", "空之轨迹 the 2nd");
        id("010035F022078000", "龙珠 电光炸裂! ZERO");
        id("01008F6008C5E000", "宝可梦 紫");
        id("010051C0134F8000", "龙珠Z 卡卡罗特");
        id("01008BC024FDE000", "命运石之门 RE:BOOT");
        id("0100B8E016F76000", "尼尔：机械纪元");
        id("01002B00111A2000", "塞尔达无双 灾厄启示录");
        id("01002C9022770000", "空之轨迹 FC");
        id("01006000040C2000", "耀西的手工世界");
        id("0100DE501433A000", "俄罗斯方块效应 连接");
        id("0100F4300BF2C000", "新宝可梦随乐拍");
        id("010062E01FE0C000", "数码宝贝物语 时空异客");
        id("0100F7E00C70E000", "霍格沃茨之遗");
        id("010065301A2E0000", "星之海洋 第二个故事R");
        id("0100BC0018138000", "超级马力欧 RPG");
        id("0100563010E0C000", "瓦力欧制造 一起来");
        id("01003D100E9C6000", "巫师3 狂猎 完全版");
        id("01008FE00E2F6000", "海贼王 海贼无双4");
        id("0100EB100AB42000", "最终幻想12 黄道年代");
        id("01000EA014150000", "最终幻想 像素复刻版");
        id("010093C0215B4000", "百日战纪 最终防卫学园");
        id("0100A9D01C446000", "勇者斗恶龙7 重制版");
        id("01008C0016544000", "星之海");
        id("01004BC0166CC000", "最终幻想7 核心危机 重聚");
        id("0100ACD0163D0000", "蝙蝠侠 阿卡姆骑士");
        id("010003F003A34000", "宝可梦 Let's Go! 皮卡丘");
        id("0100187003A36000", "宝可梦 Let's Go! 伊布");

        // --- community-agreed Chinese names for the remaining supported games ---
        id("0100C5000F294000", "战场兄弟");
        id("01009720213B0000", "足球小将2 世界前锋");
        id("0100C510166F0000", "连锁回响");
        id("0100F9F00C696000", "古惑狼赛车 氮气风暴");
        id("0100C49025D3E000", "EA Sports FC 27");
        id("01001BB01E8E2000", "Fantasian 新次元");
        id("0100755017EE0000", "奇幻生活i 偷走时间的少女");
        id("0100739018020000", "乐高 2K 赛车");
        id("010085500130A000", "乐高都市卧底");
        id("01006F600FFC8000", "乐高漫威超级英雄");
        id("0100A7C01B792000", "我的世界 地下城2");
        id("0100A0F00DA68000", "怪物圣所");
        id("010057D006492000", "歧路旅人");
        id("01005CA01580E000", "女神异闻录5 皇家版");
        id("010089B01AB44000", "SPY×ANYA 间谍过家家 记忆行动");
        id("0100DAE01E4C8000", "牧场物语 大风集市");
        id("010075101EF84000", "迷途猫");
        id("010051F0207B2000", "朋友收藏集 梦中生活");
        id("0100F9D023176000", "视角调节器");
        id("0100C2901153C000", "夜之光");

        // --- the games Peanuts Native 0.1.10 added to the supported list ---
        id("0100713016CCC000", "AI：梦境档案 涅槃肇始");
        id("0100F8D01A06E000", "神之天平 修订版");
        id("010076F0049A2000", "猎天使魔女");
        id("01007960049A0000", "猎天使魔女2");
        id("01004A4010FEA000", "猎天使魔女3");
        id("01008C2019598000", "布鲁伊：电子游戏");
        id("010060A00B53C000", "兄贵力量");
        id("0100EAE010560000", "足球小将 新秀崛起");
        id("0100D1B006744000", "古惑狼 疯狂三部曲");
        id("01002E7016C46000", "咩咩启示录");
        id("0100646009FBE000", "死亡细胞");
        id("01009CC00C97C000", "死或生 沙滩排球3 绯红");
        id("01008BA02525A000", "派遣");
        id("0100A250097F0000", "龙珠 斗士Z");
        id("01006C300E9F0000", "勇者斗恶龙XI S 寻觅逝去的时光");
        id("0100C8E01DD16000", "欧罗巴");
        id("0100B8A026F14000", "最终幻想 共鸣（亚洲版）");
        id("0100189018E56000", "格林魔书 OnceMore");
        id("0100535012974000", "哈迪斯");
        id("0100633007D48000", "空洞骑士");
        id("010013C00E930000", "空洞骑士 丝之歌");
        id("01007E3006DDA000", "星之卡比 新星同盟");
        id("01006D0017F7A000", "马力欧与路易吉 RPG 兄弟齐航");
        id("0100149019460000", "超侦探事件簿 雾雨谜宫");
        id("0100B0C0086B0000", "洛克人11");
        id("0100C99024EDE000", "洛克人EXE 流星 遗产合集");
        id("010012101468C000", "密特罗德 究极 复刻版");
        id("0100CAC01C2E4000", "恐龙战队 丽塔的倒带");
        id("0100DCD01F306000", "米娜与地洞");
        id("01006C7021024000", "MotoGP 25");
        id("01005A20190A6000", "火影忍者 疾风传 终极风暴 羁绊");
        id("0100D2D0190A4000", "火影忍者 疾风传 终极风暴 羁绊（美版）");
        id("01007C600EB42000", "英雄不再3");
        id("0100A3501946E000", "歧路旅人II");
        id("0100D9601A994000", "海贼王 时光旅诗 豪华版");
        id("01008DD013200000", "奥日与精灵意志");
        id("0100ECD018EBE000", "纸片马力欧RPG 千年之门");
        id("0100B98019068000", "胡椒研磨机");
        id("0100BA0003EEA000", "绘图方块S");
        id("010089701567A000", "绘图方块S GENESIS & Master System 版");
        id("0100C9600A88E000", "绘图方块S2");
        id("010079200D330000", "绘图方块S3");
        id("0100C250115DC000", "绘图方块S4");
        id("0100AC30133EC000", "绘图方块S5");
        id("010025901432A000", "绘图方块S6");
        id("01009B2016104000", "绘图方块S7");
        id("01002CE017D26000", "绘图方块S8");
        id("010021A0197BA000", "绘图方块S9");
        id("01002A000CD48000", "生化危机6");
        id("010069C01AB82000", "真·女神转生V 复仇");
        id("01006A800016E000", "任天堂明星大乱斗 特别版");
        id("010021C000B6A000", "以撒的结合 胎衣+");
        id("01007A3024D10000", "死亡之屋2 重制版");
        id("010088401495E000", "死亡之屋 重制版");
        id("0100F6701FED4000", "英雄传说 黎之轨迹II -CRIMSON SiN-");
        id("010008301AA96000", "决胜分 ATP/WTA 官方游戏");
        id("0100CC80140F8000", "三角战略");
        id("010082400BCC6000", "捣蛋鹅");
        id("0100E95004038000", "异度神剑2");
        id("0100276009872000", "大神 绝景版");

        // --- amiibo-compatible games outside the supported list (AmiiboAPI's game list, the amiibo page's "also used by"): the names the Chinese releases carry ---
        id("01000A10041EA000", "上古卷轴V：天际");
        id("0100192003FA4000", "苍蓝雷霆 钢佛特 强袭合集");
        id("01002D4007AE0000", "洛克人 遗产合集");
        id("01002FC00412C000", "小小梦魇 完全版");
        id("010036B0034E4000", "超级马力欧派对");
        id("01003BC0000A0000", "斯普拉遁2");
        id("01003C101454A000", "游戏王 Rush Duel 最强混战");
        id("01003DA010E8A000", "迷托邦");
        id("01003FB00C5A8000", "超级卡比猎人队");
        id("01004AB00A260000", "黑暗之魂 重制版");
        id("010057D0021E8000", "铲子骑士");
        id("0100643002136000", "生化危机 启示录");
        id("010067300059A000", "马力欧+疯狂兔子 王国之战");
        id("010069301B1D4000", "怪物猎人物语");
        id("01006B00126EC000", "铲子骑士 口袋地牢");
        id("010071F0143EA000", "火焰纹章无双 风花雪月");
        id("0100842008EC4000", "洛克人 遗产合集2");
        id("010095300212A000", "生化危机 启示录2");
        id("010099C022B96000", "超级马力欧 银河");
        id("0100AE00096EA000", "塞尔达无双 海拉鲁全明星");
        id("0100B04011742000", "怪物猎人 崛起");
        id("0100B380022AE000", "铲子骑士 对决");
        id("0100B62017E68000", "铲子骑士 挖掘");
        id("0100C2500FC20000", "斯普拉遁3");
        id("0100E21011446000", "怪物猎人物语2 破灭之翼");
        id("0100F15003E64000", "火焰纹章无双");
        id("0100FD8022DAA000", "超级马力欧 银河2");   // Conga Master Party!, Just Shapes & Beats, Cyber Shadow and Jikkyou Powerful Pro Baseball have no Chinese release name: they stay as AmiiboAPI writes them

        // --- games outside the supported list, matched by their scanned NACP name ---
        name("Phoenix Wright: Ace Attorney Trilogy", "逆转裁判123 成步堂精选集");
        name("Phoenix Wright: Ace Attorney Trilogy (Asia)", "逆转裁判123 成步堂精选集");
        name("Hades II", "哈迪斯2");   // BALL x PIT has no Chinese title in any release: it keeps the name it scans
    }

    private static void id(String id, String zh) { BY_ID.put(id.toUpperCase(Locale.ROOT), zh); }
    private static void name(String en, String zh) { BY_NAME.put(en.trim().toLowerCase(Locale.ROOT), zh); }

    /** The official Chinese title when known, otherwise the name as scanned. */
    public static String of(String titleId, String scanned) {
        if (titleId != null && !titleId.isEmpty()) {
            String zh = BY_ID.get(titleId.toUpperCase(Locale.ROOT));
            if (zh != null) return zh;
        }
        if (scanned != null && !scanned.isEmpty()) {
            String zh = BY_NAME.get(scanned.trim().toLowerCase(Locale.ROOT));
            if (zh != null) return zh;
        }
        return scanned;
    }

    private GameNames() {}
}
