package dev.peanuts.mods;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 金手指名字的中文显示（用户令「金手指要翻译成中文」；2026-12-03 重写：不再逐词拼接）。
 * <p>
 * 三层：① 先「净化」——去掉零宽/双向控制符、BOM、装饰符号（► ◥ ◤ ★）和开头的编号（#01. / № 12.），
 * 在线库里这类字符不少，直接显示就是「乱码」；② 整名查 assets/cheats/zh-names.tsv；③ 表里没有时走
 * 「全词覆盖」引擎：名字里每一个英文词都能翻成中文（或属于保留词：数字、x2、FPS、分辨率、手柄按键、
 * TP/EP 这类缩写）才输出中文；有任何一个词不认识，整条返回干净的英文原文——绝不再输出
 * 「快速 Return Town 与 Book Kane Identification」这种中英夹杂的拼接（2026-12-03 用户反馈「乱码」的根因）。
 * <p>
 * 名字本身仍按原文落盘（合并文件、开关键、Restore Code 判定都吃原文），只有显示走这里。
 */
public final class CheatNames {
    private CheatNames() {}

    static final String ASSET = "cheats/zh-names.tsv";

    private static Map<String, String> table;   // loaded once; null until the first call
    private static boolean tried;

    /** The name in Chinese; a clean form of the name itself when nothing is known of it */
    public static String zh(Context c, String name) {
        if (name == null || name.isEmpty()) return name;
        String s = clean(name);
        if (hasCjk(s)) return s;
        String hit = dict(c).get(s);
        if (hit == null) hit = dict(c).get(s.trim());
        if (hit != null) return hit;
        String t = engine(s);
        return t != null ? t : s;
    }

    private static synchronized Map<String, String> dict(Context c) {
        if (table != null || tried) return table == null ? EMPTY : table;
        tried = true;
        Map<String, String> m = new LinkedHashMap<>();
        try (InputStream in = c.getAssets().open(ASSET)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            for (String line : new String(o.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                int t = line.indexOf('\t');
                if (t <= 0) continue;
                String k = clean(line.substring(0, t).trim());
                if (!k.isEmpty() && !m.containsKey(k)) m.put(k, line.substring(t + 1).trim());
            }
        } catch (IOException e) {
            android.util.Log.w("peanuts", "cheats: reading " + ASSET + ": " + e);
        }
        table = m;
        return m;
    }

    private static final Map<String, String> EMPTY = new LinkedHashMap<>();

    private static boolean hasCjk(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 0x4E00 && ch <= 0x9FFF) return true;
        }
        return false;
    }

    // ---- 清洗：控制符、装饰符、编号 ----

    /** 隐形字符（词连接符、双向控制、软连字符、BOM）——在线库里实锤有 U+2066/U+2067/U+2061 */
    private static String invisible(String s) {
        StringBuilder o = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 0x200B && ch <= 0x200F) continue;   // zero width & marks
            if (ch >= 0x202A && ch <= 0x202E) continue;   // bidi
            if (ch >= 0x2060 && ch <= 0x206F) continue;   // word joiner & functional suffixes
            if (ch == 0xFEFF || ch == 0x00AD) continue;   // BOM, soft hyphen
            o.append(ch);
        }
        return o.toString();
    }

    /** 显示用的净化版：去掉装饰与编号前缀，压平空白；查表键也用它 */
    static String clean(String name) {
        String s = icons(invisible(name).replace('№', '#').replace('♯', '#').replace('♪', '#'));   // ♯ 也是编号前缀
        s = s.replace((char) 0x2605, ' ').replace((char) 0x2606, ' ');   // ★☆
        s = s.replaceAll("[►◥◤▲▼◆■□●○•·*]+", " ");
        s = s.replaceFirst("^\\s*--+", "").replaceAll("--+\\s*$", "");
        java.util.regex.Matcher n = java.util.regex.Pattern.compile("^\\s*#\\s*([0-9]+[a-z]?)\\s*[.、)]?\\s*").matcher(s);   // #01. / № 12 / ♯18c →「12. 」统一编号
        if (n.find()) s = n.group(1) + ". " + s.substring(n.end());
        s = s.replaceAll("\\s{2,}", " ").trim();
        return s;
    }

    /**
     * 按键图标：金手指名字里的 U+E0A0…（任天堂共享字体的私用区图标，MiSans 没有这些字形，直接显示就是「□」）
     * 换成按键的文字名。只影响显示，落盘名和开关键仍是原文。
     */
    static String icons(String s) {
        StringBuilder o = null;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            String w = icon(ch);
            if (w == null) { if (o != null) o.append(ch); continue; }
            if (o == null) o = new StringBuilder(s.substring(0, i));
            o.append(w);
        }
        return o == null ? s : o.toString();
    }

    /** The button an icon code point draws; null for anything else */
    private static String icon(char ch) {
        if (ch >= 0xE0A0 && ch <= 0xE0A9) return BUTTONS[ch - 0xE0A0];
        if (ch >= 0xE0E0 && ch <= 0xE0E9) return BUTTONS[ch - 0xE0E0];
        switch (ch) {
            case 0xE0B5: case 0xE0EF: return "+";
            case 0xE0B6: case 0xE0F0: return "-";
            case 0xE0EA: return "十字键";
            case 0xE0AB: case 0xE0EB: return "十字键右";
            case 0xE0AC: case 0xE0EC: return "十字键下";
            case 0xE0AD: case 0xE0ED: return "十字键上";
            case 0xE0AE: case 0xE0EE: return "十字键左";
            case 0xE090: return "摇杆右";
            case 0xE091: return "摇杆左";
            case 0xE092: return "摇杆上";
            case 0xE093: return "摇杆下";
            case 0xE094: return "摇杆右上";
            case 0xE095: return "摇杆右下";
            case 0xE096: return "摇杆左下";
            case 0xE097: return "摇杆左上";
            case 0xE100: return "摇杆";
            case 0xE101: case 0xE0C1: return "左摇杆";
            case 0xE102: case 0xE0C2: return "右摇杆";
            case 0xE104: return "L3";          // 左摇杆按下（字体里没有这个字形）
            case 0xE105: return "R3";          // 右摇杆按下
            default: return null;
        }
    }

    /** A/B/X/Y/L/R/ZL/ZR/SL/SR，和 dm/tools/make_ext_font.py 的字符一致 */
    private static final String[] BUTTONS = {"A", "B", "X", "Y", "L", "R", "ZL", "ZR", "SL", "SR"};

    // ---- 全词覆盖引擎 ----

    /** Ways to say a word; longest phrase wins so "no cooldown" beats "no"+"cooldown" */
    private static final String[][] WORDS = {
        // 通用资源
        {"inf health", "无限生命"}, {"infinite health", "无限生命"}, {"health", "生命"}, {"inf hp", "无限生命"},
        {"inf mp", "无限魔力"}, {"hearts", "红心"}, {"heart", "红心"}, {"stamina", "体力"}, {"energy", "能量"},
        {"adrenaline", "肾上腺素"}, {"air", "氧气"}, {"toxicity", "毒素"}, {"mana", "魔力"},
        {"rupees", "卢比"}, {"rupee", "卢比"}, {"rupies", "卢比"}, {"money", "金钱"}, {"coins", "金币"}, {"coin", "金币"},
        {"arrows", "箭"}, {"arrow", "箭"}, {"ammo", "弹药"}, {"battery", "电池"}, {"durability", "耐久"},
        {"items", "物品"}, {"item", "物品"}, {"materials", "材料"}, {"material", "材料"}, {"food", "食物"},
        {"collectibles", "收集品"}, {"ammo", "弹药"},
        {"ingredients", "食材"}, {"inggredients", "食材"}, {"ingredient", "食材"},
        {"weapons", "武器"}, {"weapon", "武器"}, {"bow", "弓"}, {"sword", "剑"}, {"shields", "盾"}, {"shield", "盾"},
        {"spear", "长枪"}, {"club", "棍棒"}, {"axe", "斧"}, {"armors", "护甲"}, {"armor", "护甲"},
        {"pouch", "袋子"}, {"slots", "槽位"}, {"slot", "槽位"}, {"grid", "格"}, {"points", "点数"}, {"point", "点数"},
        {"gems", "宝石"}, {"gem", "宝石"}, {"devices", "装置"}, {"双屏设备", "装置"},
        {"koroks", "呀哈哈"}, {"korok", "呀哈哈"},
        // 动词
        {"adds", "添加"}, {"添加", "添加"}, {"remove", "移除"}, {"refill", "回满"}, {"recharge", "充能"},
        {"unlock", "解锁"}, {"unlocking", "解锁"}, {"unlocker", "解锁"}, {"locked", "锁定"}, {"lock", "锁定"},
        {"gain", "获取"}, {"collect", "收集"}, {"collected", "已收集"}, {"pickup", "拾取"},
        {"appraise", "鉴定"}, {"appraisal", "鉴定"}, {"identification", "鉴定"}, {"identify", "鉴定"},
        {"enchant", "附魔"}, {"enchanting", "附魔"}, {"make", "制作"}, {"craft", "制作"}, {"shopping", "购物"},
        {"free", "免费"}, {"usage", "使用"}, {"eat", "进食"}, {"keep", "保持"}, {"show", "显示"}, {"view", "查看"},
        {"enlarge", "扩大"}, {"expanded", "扩大"}, {"storage", "储藏"}, {"limit", "上限"}, {"capacity", "上限"},
        {"multiplier", "倍率"}, {"increase", "提升"}, {"increased", "提升"}, {"decrease", "减少"}, {"decreases", "减少"},
        {"reduce", "减少"}, {"deplete", "消耗"}, {"consume", "消耗"}, {"deconsuming", "不消耗"}, {"dec", "减少"},
        // 属性
        {"damage", "伤害"}, {"dmg", "伤害"}, {"chance", "几率"}, {"probability", "几率"}, {"rate", "比率"},
        {"defense", "防御"}, {"defence", "防御"}, {"attack", "攻击"}, {"resist", "抗性"}, {"resistance", "抗性"},
        {"proof", "防护"}, {"guard", "防护"}, {"beam", "光束"}, {"mobility", "移动"},
        {"climb", "攀爬"}, {"climbing", "攀爬"}, {"swim", "游泳"}, {"swimming", "游泳"}, {"skydive", "俯冲"},
        {"fall", "坠落"}, {"falling", "坠落"}, {"moonjump", "月跳"}, {"moon jump", "月跳"}, {"jump", "跳跃"},
        {"hover", "悬停"}, {"walk", "行走"}, {"run", "奔跑"}, {"running", "奔跑"}, {"movement", "移动"},
        {"speed", "速度"}, {"slow", "慢速"}, {"slower", "更慢"}, {"motion", "动态"}, {"hack", "骇入"}, {"hacking", "骇入"},
        {"stealth", "潜行"}, {"slip", "打滑"}, {"shock", "电击"}, {"lightning", "雷电"}, {"flame", "火焰"},
        {"impact", "冲击"}, {"gloom", "瘴气"}, {"recovery", "恢复"}, {"charge", "蓄力"}, {"instant", "瞬间"},
        {"levels", "等级"}, {"level", "等级"}, {"rings", "圆环"}, {"dynamic", "动态"}, {"resolution", "分辨率"},
        {"contrast", "对比度"}, {"saturation", "饱和度"}, {"brightness", "亮度"}, {"default", "默认"},
        {"disable", "关闭"}, {"disabled", "关闭"}, {"enable", "开启"}, {"tweak", "调整"}, {"fix", "修复"}, {"fixed", "修复"},
        {"special", "特殊"}, {"partner", "伙伴"}, {"quick", "快速"}, {"quickly", "快速"}, {"cooldown", "冷却"},
        {"timer", "计时器"}, {"delay", "延迟"}, {"always", "始终"}, {"standby", "待机"}, {"spare", "备用"},
        {"takes", "受到"}, {"auto", "自动"}, {"automatic", "自动"}, {"fast", "快速"}, {"current", "当前"},
        {"max", "最大"}, {"maximum", "最大"}, {"raise", "提升"}, {"radian", "弧度"}, {"deg", "度"},
        {"cutscenes", "过场"}, {"map", "地图"}, {"mark", "标记"}, {"phase", "阶段"}, {"inventory", "背包"},
        {"equipped", "装备后"}, {"reset", "重置"},
        // 塞尔达
        {"ancient", "古代"}, {"zonai", "左纳乌"},
        // 勇者斗恶龙创世小玩家2 / 异度之刃X / 暗黑破坏神3 通用词
        {"party", "队伍"}, {"skills", "技能"}, {"skill", "技能"}, {"battle", "战斗"}, {"upgrades", "升级"}, {"upgrade", "升级"},
        {"fly", "飞行"}, {"flight", "飞行"}, {"module", "模块"}, {"robot", "机甲"}, {"appendage", "部位"},
        {"appendages", "部位"}, {"break", "破坏"}, {"enemy", "敌人"}, {"enemies", "敌人"}, {"foe", "敌人"},
        {"debuff", "减益"}, {"buff", "增益"}, {"hit", "击中"}, {"critical", "暴击"}, {"crit", "暴击"},
        {"drops", "掉落"}, {"drop", "掉落"}, {"droping", "掉落"}, {"chest", "宝箱"}, {"silver", "银"},
        {"gold", "黄金"}, {"watch", "手表"}, {"funds", "资金"}, {"ticket", "票据"}, {"tickets", "票据"},
        {"miranium", "米拉尼姆"}, {"skell", "机甲"}, {"fuel", "燃料"}, {"insurance", "保险"}, {"affinity", "牵绊"},
        {"rank", "阶级"}, {"class", "职业"}, {"arts", "战技"}, {"overdrive", "超驱动"}, {"human", "人形"},
        {"fashion", "时装"}, {"gear", "装备"}, {"augments", "强化插件"}, {"augment", "强化插件"},
        {"develop", "开发"}, {"custom", "自定义"}, {"weather", "天气"}, {"control", "控制"},
        {"achievements", "成就"}, {"mission", "任务"}, {"missions", "任务"}, {"everybody", "所有人"},
        {"episode", "章节"}, {"season", "赛季"}, {"props", "道具"}, {"prop", "道具"}, {"decorative", "装饰"},
        {"withdraw", "取出"}, {"instance", "副本"}, {"cursor", "光标"}, {"hold", "按住"},
        {"staff", "法杖"}, {"herding", "牧"}, {"bulls", "牛"}, {"book", "书"}, {"kane", "凯恩"},
        {"gems", "宝石"}, {"legendary", "传奇"}, {"kanai", "卡奈"}, {"kana", "卡奈"}, {"cube", "魔盒"},
        {"box", "箱"}, {"transmog", "幻化"}, {"transmogrifications", "幻化"}, {"wings", "翅膀"},
        {"powers", "威能"}, {"secret", "秘境"}, {"mystery", "秘境"}, {"realm", "秘境"}, {"grand", "大"},
        {"shards", "碎片"}, {"gift", "礼物"}, {"ramalandi", "拉玛兰迪"}, {"primal", "太古"},
        {"guage", "槽"}, {"gauge", "槽"}, {"guides", "指南"},
        // glue and small words
        {"inf", "无限"}, {"infinite", "无限"}, {"unlimited", "无限"}, {"off", "关闭"}, {"开", "开启"},
        {"no", "无"}, {"none", "无"}, {"all", "全部"}, {"any", "任意"}, {"other", "其他"},
        {"the", ""}, {"a", ""}, {"an", ""}, {"of", ""}, {"to", ""}, {"is", ""}, {"for", ""}, {"by", ""},
        {"and", "与"}, {"with", "带"}, {"in", "在"}, {"after", "后"}, {"while", "时"}, {"at", "于"},
        {"before", "前"}, {"during", "期间"},
        // 常见短语（最长优先，整句出自然的中文）
        {"no cooldown on skills", "技能无冷却"}, {"skills no cooldown", "技能无冷却"}, {"no cool down", "无冷却"},
        {"one hit kill", "一击必杀"}, {"kill all", "全部击杀"}, {"instant kill", "一击必杀"},
        {"appraise items fast", "快速鉴定物品"}, {"make items fast", "快速制作物品"}, {"enchant items fast", "快速附魔物品"},
        {"critical hit chance", "暴击几率"}, {"critical hit damage", "暴击伤害"},
        {"att speed", "攻击速度"}, {"mov speed", "移动速度"}, {"attack speed", "攻击速度"}, {"movement speed", "移动速度"},
        {"class exp", "职业经验"}, {"skill points", "技能点数"}, {"skill pts", "技能点数"},
        {"hp inf", "生命无限"}, {"hp no dec", "生命不减少"}, {"hp tp full", "生命TP全满"},
        {"doesnt decrease", "不减少"}, {"no dec", "不减少"},
        {"item not decrease on sale inventory", "出售时背包物品不减少"},
        {"item not decrease sale in shop", "商店出售物品不减少"},
        {"item not decrease in battle/upgrade", "战斗/升级时物品不减少"},
        {"durability doesnt decrease", "耐久不减少"},
        {"faster bow charge", "弓蓄力加快"}, {"faster weapon charge", "武器蓄力加快"}, {"quickfire bow", "速射弓"},
        {"dive boost", "俯冲加速"}, {"speed boost", "速度提升"}, {"jump higher", "跳得更高"},
        {"time ff", "时间快进"}, {"time rw", "时间快退"}, {"time resume", "时间恢复"}, {"time stop", "时间停止"},
        {"bloodmoon", "血月"}, {"instant bloodmoon", "血月立即出现"},
        {"stealth mode", "潜伏模式"}, {"ignore gloom effects", "无视瘴气效果"},
        {"instant companion skills", "伙伴技能立即就绪"},
        {"glider speed", "滑翔速度"}, {"zonai device", "左纳乌装置"}, {"device dispenser", "装置补给机"},
        {"dispenser", "补给机"}, {"number", "数量"}, {"horse", "马"}, {"player", "玩家"}, {"kill", "击杀"},
        {"times", "次"}, {"lvl", "等级"}, {"cd", "冷却"}, {"spin", "回旋"}, {"broken", "损坏"},
        {"note1a", "注1a"}, {"note1b", "注1b"}, {"note1c", "注1c"},
        {"spawn limit", "生成上限"}, {"skyview towers", "天空塔"}, {"shrine", "神庙"}, {"shrines", "神庙"},
        {"cave", "洞窟"}, {"caves", "洞窟"}, {"locations", "位置"}, {"location", "位置"}, {"roots", "树根"},
        {"devil statue", "魔神像"}, {"great fairy", "大妖精"}, {"fairy", "妖精"}, {"miskos treasure", "米斯科的宝藏"},
        {"misko", "米斯科"}, {"treasure", "宝藏"}, {"tears of the dragon", "龙之泪"}, {"dragon", "龙"}, {"tears", "泪"},
        {"wells", "水井"}, {"chasm", "地底"}, {"old map", "古地图"}, {"village", "村庄"}, {"stable", "马厩"},
        {"restaurant", "餐厅"}, {"game field", "场地"}, {"venue", "场所"}, {"visited", "去过"},
        {"five great temples", "五大神殿"}, {"temple", "神殿"}, {"temples", "神殿"},
        {"korok seed", "呀哈哈种子"}, {"must zoom in", "需放大地图"}, {"hold a", "按住A"},
        {"has been increased", "已提升"}, {"no cds", "无冷却"}, {"never", "永不"},
        {"common code", "通用代码"}, {"entertainment code", "娱乐代码"}, {"mastercode", "主代码"},
        {"experience and level related codes", "经验与等级相关代码"},
        {"ancient equipment", "远古装备"}, {"gemstone punch", "宝石打孔"},
        {"grand mystery", "大秘境"}, {"great secret realm", "大秘境"}, {"secret progress", "秘境进度"},
        {"legendary gems", "传奇宝石"}, {"legendary gem", "传奇宝石"}, {"legendary powers", "传奇威能"},
        {"legendary gemstone", "传奇宝石"}, {"kanai magic box", "卡奈魔盒"}, {"kana box", "卡奈魔盒"},
        {"magic acquisition rate", "魔法获取率"}, {"storage box", "储藏箱"}, {"full level", "满级"},
        {"currency doubling", "货币翻倍"}, {"currency not droping", "货币不掉落"}, {"currency", "货币"},
        {"automatic picking", "自动拾取"}, {"pickup range", "拾取范围"}, {"material locking", "材料锁定"},
        {"ground weapon", "地面武器"}, {"ground armor", "地面护甲"}, {"skell fuel", "机甲燃料"},
        {"skell model", "机甲模型"}, {"skell frame", "机甲骨架"}, {"excavator", "挖掘机"},
        {"extra materials", "额外材料"}, {"extra weap/armor", "额外武器/护甲"},
        {"weapons no delay after use", "武器使用后无延迟"}, {"after use", "使用后"},
        {"moon jump", "月跳"}, {"overdrive time stop", "超驱动时间停止"},
        {"mission timer", "任务计时"}, {"seconds", "秒"}, {"add 60 seconds to", "增加60秒到"},
        {"assault rifles", "突击步枪"}, {"sniper rifles", "狙击步枪"}, {"dual guns", "双枪"},
        {"gatling guns", "加特林"}, {"rayguns", "光线枪"}, {"psycho launchers", "精神发射器"},
        {"longswords", "长剑"}, {"javelins", "标枪"}, {"dual swords", "双刃剑"}, {"knives", "小刀"},
        {"photon sabers", "光子军刀"}, {"force type", "强制类型"}, {"weapon force type", "武器强制类型"},
        {"zora skills", "卓拉技能"}, {"mipha", "米法"}, {"sword spin", "剑刃回旋"},
        {"stasis", "静止"}, {"lasts forever", "永久持续"}, {"cancel", "取消"}, {"dpad down", "十字键下"},
        {"bombs", "炸弹"}, {"bomb", "炸弹"}, {"very quick", "极短"}, {"fury", "怒气"}, {"gale", "疾风"},
        {"gravity", "重力"}, {"protect", "防护"}, {"adventure", "冒险"}, {"advanture", "冒险"},
        {"combat", "战斗"}, {"environment", "环境"}, {"misc", "杂项"}, {"notes", "说明"}, {"note", "注"},
        {"inf skill points", "技能点无限"}, {"legendary gem upgrade 10 times", "传奇宝石升级10次"},
        {"all mat x 999999999", "全部材料×999999999"}, {"auto pick", "自动拾取"}, {"fund max", "资金最大"},
        {"must be on", "必须开启"}, {"modify item", "修改物品"}, {"link", "林克"}, {"ohk", "一击必杀"},
        {"one-click kill all", "一键全杀"}, {"ritical hit damage increase off", "暴击伤害提升关闭"},
        {"critical hit damage increase off", "暴击伤害提升关闭"}, {"no broken weapon", "武器不损坏"},
        {"stasis has no cooldown", "静止无冷却"}, {"stasis lasts forever(use dpad down to cancel)", "静止永久持续（十字键下取消）"},
        {"bombs have very quick cd", "炸弹冷却极短"}, {"sword spin lvl 3", "剑刃回旋 3级"},
        {"weap/armor 3 skills 1 slot", "武器/护甲 3技能1槽"},
        {"xp 4x", "经验×4"}, {"xp 8x", "经验×8"}, {"xp 16x", "经验×16"}, {"xp 32", "经验×32"},
        {"exp x0", "经验×0"}, {"exp x5", "经验×5"}, {"exp x10", "经验×10"}, {"exp x40", "经验×40"},
        {"exp", "经验"}, {"xp", "经验"},
        {"speed x2", "速度×2"}, {"speed x3", "速度×3"}, {"speed x4", "速度×4"}, {"skill points 9999", "技能点数9999"},
        {"tomswitch", ""}, {"nic87", ""}, {"tom", ""}, {"widuragoez", ""},
        {"venue not visited", "未去过的场所"},
        {"time ff (zl+r3right)", "时间快进（ZL+R3右）"}, {"time rw (zl+r3left)", "时间快退（ZL+R3左）"},
        {"max inf miranium", "米拉尼姆最大（无限）"}, {"max ticket material", "票据材料最大"},
        {"arts skills max", "战技等级最大"},
        {"zl mj human&skell", "ZL 月跳（人形/机甲）"}, {"zl mj human", "ZL 月跳（人形）"},
        {"zl hover human mj b up x down", "ZL 悬停月跳 B上X下（人形/机甲）"},
        {"zl l3 x skell model excavator lv60", "ZL+L3+X 机甲模型：挖掘机 60级"},
        {"gem hole punch and other materials locked 9999 on", "宝石打孔等材料锁定9999 开启"},
        {"gem hole punch and other materials locked 9999 off", "宝石打孔等材料锁定9999 关闭"},
        {"gemstone punch and other special materials after splitting maximum", "拆分后宝石打孔等特殊材料最大化"},
        {"maximum number of levels unlocked after clearing the grand mystery once", "大秘境通关一次解锁全部层数"},
        {"quick return to town and book of kane identification", "快速回城与凯恩之书鉴定"},
        {"perfect qte if no button pressed ignore text", "不按键自动完美QTE（无视文字提示）"},
        {"cursor on the item hold zl.zr and the following", "光标移到物品上按住ZL.ZR后按以下键"},
        {"experimental health \"blocker\"?", "实验性生命「格挡」？"},
        {"1a right stick up +1, down -1/ to delete y.r3", "注1a 右摇杆上+1 下-1 删除按Y.R3"},
        {"1c l.r for custom arguments", "注1c L/R 选择自定义强化插件"},
        {"1.rain 2.heavy rain 3.thunderstorms 4.aurora", "1.雨 2.大雨 3.雷雨 4.极光"},
        {"5.meteor showers 6.rainbow 7.dense fog 15.cloudy", "5.流星雨 6.彩虹 7.浓雾 15.多云"},
        {"8.energy mist 9.heat wave 10.sandstorms", "8.能量雾 9.热浪 10.沙尘暴"},
        {"11.electromagnetic storms 12.rising energy mist", "11.电磁风暴 12.升腾能量雾"},
        {"13.spores 14.crimson aurora 16.brimstone rain", "13.孢子 14.绯红极光 16.硫磺雨"},
        {"rain", "雨"}, {"heavy rain", "大雨"}, {"thunderstorms", "雷雨"}, {"aurora", "极光"},
        {"mj", "月跳"}, {"up", "上"}, {"down", "下"}, {"掌机", "掌机"}, {"docked", "主机"},
        {"meteor showers", "流星雨"}, {"rainbow", "彩虹"}, {"dense fog", "浓雾"}, {"cloudy", "多云"},
        {"energy mist", "能量雾"}, {"heat wave", "热浪"}, {"sandstorms", "沙尘暴"},
        {"electromagnetic storms", "电磁风暴"}, {"rising energy mist", "升腾能量雾"},
        {"spores", "孢子"}, {"crimson aurora", "绯红极光"}, {"brimstone rain", "硫磺雨"},
        {"note1a/1b/1c", "注1a/1b/1c"}, {"note3", "注3"}, {"first letter", "首字母"}, {"each region", "各地区"},
        {"then follow", "后依序输入"}, {"右摇杆", "右摇杆"}, {"to delete", "删除按"},
        {"inventory add qty", "背包数量增加"}, {"mission qty display", "任务数量显示"},
        {"funds 1m, tickets 9k, miranium 6k", "资金100万 票据9000 米拉尼姆6000"},
        {"have 255 after viewing qty", "查看数量后变为255"}, {"have zora skills set", "卓拉技能套装"},
        {"be iceproof", "冰免疫"}, {"be thunderproof", "雷免疫"}, {"be fireproof", "火免疫"},
        {"iceproof", "冰免疫"}, {"thunderproof", "雷免疫"}, {"fireproof", "火免疫"},
        {"disable fog", "关闭雾效"}, {"reenable fog", "恢复雾效"}, {"fog", "雾"},
        {"longer days", "白昼加长"}, {"perfect thermometer", "完美温度计"},
        {"no fire, heat, cold", "免疫火/高温/严寒"}, {"desert heat and cold regions", "沙漠高温与严寒区域"},
        {"default docked", "主机模式默认"}, {"default handheld", "掌机模式默认"},
        {"default movement is walking", "默认移动为步行"}, {"inf.", "无限"}, {"arrows", "箭"}, {"arrow(s)", "箭"},
        {"equipment durability", "装备耐久"}, {"duration", "持续时间"}, {"no blink", "不闪烁"}, {"despawn", "不消失"},
        {"restore code", "还原码"}, {"use after unchecking any cheats below", "取消下方金手指后使用"},
        {"swire 100% probability", "太古几率100%"}, {"100% probability of closing taikoo", "太古几率100%（关闭）"},
        {"taikoo", "太古"}, {"swire", "太古"}, {"probability of closing", "几率（关闭）"},
        {"get all decorations", "获得全部装饰品"}, {"get all legendary powers", "获得全部传奇威能"},
        {"get all transmogrifications", "获得全部幻化"}, {"turn off all", "关闭全部"},
        {"maximum damage 100 million times", "最大伤害1亿倍"}, {"one upgrade", "一次升级"},
        {"after one upgrade", "一次升满"}, {"10 times", "10次"}, {"no reduction in the number of", "次数不减少："},
        {"unlock 150 levels after passing", "通关一次解锁150层："}, {"once.", "一次"}, {"1 次", "一次"},
        {"big mirror complete once unlock 150 lvls", "大秘境通关一次解锁150层"},
        {"after upgrading, the character will reach", "升级后角色直接到达"}, {"directly", ""},
        {"limit of storage box capacity", "储藏箱容量上限"}, {"maximum 910", "最大910"},
        {"lock", "锁定"}, {"clearing", "通关"}, {"unlock", "解锁"}, {"passing", "通过"},
        {"crit dmg chance 100 percent", "暴击几率100%"}, {"crit dmg x mil up", "暴击伤害×百万"},
        {"percent", "%"}, {"ancient 100 percent", "远古100%"},
        {"mag items gain percent plus100000000percent", "魔法物品获取率+100000000%"},
        {"l.gem", "传奇宝石"}, {"l.gem x2000 reward", "传奇宝石×2000 奖励"}, {"reward", "奖励"},
        {"blood shards", "血岩碎片"}, {"blood fragment", "血之碎片"}, {"gr 150 lvl unlock", "大秘境150层解锁"},
        {"quick kanai magic box", "卡奈魔盒加速"}, {"quick production", "快速制作"}, {"rapid enchanting", "快速附魔"},
        {"rapid appraisal", "快速鉴定"}, {"dropping any item", "可掉落任意物品"},
        {"staff of herding bulls", "牧牛杖"}, {"etc", "等"}, {"change skills and equipment at any time", "随时更换技能与装备"},
        {"decorative props for inventory display testing", "背包展示测试用装饰道具"},
        {"unlock season prop drop rights", "解锁赛季道具掉落权"},
        {"am develop force craft and unlock", "机甲开发：强制打造并解锁"}, {"am develop", "机甲开发"},
        {"unlock fashion gear", "解锁时装装备"}, {"view all achievements", "查看全部成就"},
        {"flight module", "飞行模块"}, {"robot appendage", "机甲部位"},

        // ---- 2026-12-04 补：金手指库里实际出现但缺失的词（此前整条退回英文） ----
        // 注意：ON/OFF 状态后缀不在这里，由 engine() 用「末尾」正则单独处理（"No cooldown on skills" 里的 on 是介词，不是开关）
        {"dont decrease", "不减少"}, {"dont", "不"}, {"will still break", "仍会损坏"},
        {"have zora skill set", "拥有卓拉技能套装"}, {"zora", "卓拉"},
        {"data trace", "数据追踪"}, {"right stick", "右摇杆"}, {"stick", "摇杆"},
        {"through gate", "穿过大门"}, {"gate zl+a", "大门 ZL+A"},
        {"health blocker", "生命格挡"}, {"blocker", "格挡"}, {"meter", "槽"},
        {"desert heat and cold", "沙漠高温与严寒"}, {"desert", "沙漠"},
        {"ice/fire/thunder-proof", "冰/火/雷免疫"}, {"ice", "冰"}, {"fire", "火"}, {"thunder", "雷"},
        {"fast travel all", "快速传送全部"}, {"fast travel", "快速传送"}, {"travel", "传送"},
        {"inf zero cycle fuel", "无限零循环燃料"}, {"zero cycle", "零循环"}, {"zero", "零"},
        {"great secret realm once", "大秘境一次"}, {"secret realm", "秘境"}, {"realm", "秘境"}, {"once", "一次"},
        {"use only for master sword quest", "仅用于大师之剑任务"}, {"master sword", "大师之剑"}, {"quest", "任务"}, 
        {"set to minimum", "设为最小"}, {"minimum qty", "最小数量"}, {"qty", "数量"},
        {"show all", "显示全部"}, {"all village and stable", "全部村庄与驿站"}, {"village", "村庄"}, {"stable", "驿站"},
        {"venue not visited", "未访问的场所"}, {"venue", "场所"}, {"visited", "已访问"},
        {"skyview tower", "瞭望塔"}, {"tower", "塔"}, {"tears of the dragon", "龙之泪"},
        {"devil statue", "恶魔雕像"}, {"statue", "雕像"}, {"great fairy", "大妖精"}, {"fairy", "妖精"},
        {"caves", "洞穴"}, {"cave", "洞穴"}, {"wells", "水井"}, {"well", "水井"}, {"chasm", "深穴"},
        {"zonai device dispenser", "左纳乌扭蛋机"}, {"dispenser", "扭蛋机"},
        {"misko's treasure", "米斯科的宝藏"}, {"treasure", "宝藏"},
        {"game field and restaurant", "原野与餐厅"}, {"restaurant", "餐厅"},
        {"inf daruk's protection usage", "无限达尔克尔守护使用"}, {"daruk", "达尔克尔"},
        {"inf revail's gale usage", "无限力巴尔疾风使用"}, {"revail", "力巴尔"}, {"gale", "疾风"},
        {"inf urbosa's fury usage", "无限乌尔波扎怒火使用"}, {"urbosa", "乌尔波扎"}, {"fury", "怒火"},
        {"glider speed", "滑翔伞速度"}, {"glider", "滑翔伞"}, {"damage multiplier", "伤害倍率"},
        {"time stop", "时间停止"}, {"walk", "行走"},
        // 2026-12-04 二次补：剩余几条
        {"bombs have quick cd", "炸弹快速冷却"}, {"bomb", "炸弹"}, {"bombs", "炸弹"},
        {"have quick", "快速"}, {"shrine", "神庙"}, {"shrines", "神庙"}, {"root", "树根"}, {"roots", "树根"},
        {"gem hole punch", "宝石打孔"}, {"hole punch", "打孔"}, {"punch", "打孔"},
        {"materials locked", "材料锁定"}, {"locked", "锁定"}, {"stabble", "驿站"},
        {"equipment durability", "装备耐久"}, {"experimental health", "实验性生命"},
        {"hit damage increase", "击伤害提升"}, {"magic acquisition rate", "魔法获取率"},
        {"acquisition", "获取"}, {"currency", "货币"}, {"doubling", "翻倍"},
        {"pickup", "拾取"}, {"picking", "拾取"}, {"identify", "鉴定"},
        {"unlock fashion gear", "解锁时装装备"}, {"fashion", "时装"}, {"gear", "装备"},
        {"craft items quickly", "快速制作物品"}, {"craft", "制作"}, {"items", "物品"},
        {"critical hit", "暴击"}, {"critical", "暴击"}, {"hit", "击中"},
        {"damage increased", "伤害提升"}, {"consume materials", "消耗材料"},
        {"kana cube", "卡奈魔盒"}, {"kanai magic box", "卡奈魔盒"}, {"magic box", "魔盒"},
        {"inf", "无限"}, {"rapid", "快速"}, {"production", "制作"}, {"appraisal", "鉴定"},
        {"legendary gems", "传奇宝石"}, {"secret progress", "秘境进度"}, {"auto pickup", "自动拾取"},
        {"all transmog", "全部幻化"}, {"transmog", "幻化"}, {"all wings", "全部翅膀"},
        {"inf energy", "无限能量"}, {"no cool down", "无冷却"}, {"attack speed", "攻击速度"},
        {"movement speed", "移动速度"}, {"instant kill", "一击必杀"}, {"one hit kill", "一击必杀"},
        // 2026-12-04 三次补：功能词 / 标点残留 / 作者名
        {"it", "它"}, {"they", "它们"}, {"them", "它们"}, {"must", "必须"}, {"should", "应该"},
        {"be", "为"}, {"is", "为"}, {"are", "为"}, {"was", "为"}, {"will", "将"},
        {"fire will still break it", "火焰仍会损坏它"}, {"still break", "仍会损坏"},
        {"and other", "及其他"}, {"other", "其他"}, {"others", "其他"},
        {"ument durability", "装备耐久"}, {"durability", "耐久"},
        {"+down", "下"}, {"down", "下"}, {"up", "上"}, {"right", "右"}, {"left", "左"},
        {"patjenova", "Patjenova"},
        // 按键+方向连写（R3Down / ZLUp），前面是按键字母数字时也要认得
        {"r3down", "R3 下"}, {"r3up", "R3 上"}, {"l3down", "L3 下"}, {"l3up", "L3 上"},
        // 在线库里的错字（原文就少个字母），照样翻
        {"ritical", "暴击"},
    };
    private static final String[][] PHRASES;   // WORDS sorted by phrase length, longest first

    static {
        java.util.List<String[]> l = new java.util.ArrayList<>();
        for (String[] w : WORDS) l.add(w);
        l.sort((x, y) -> y[0].length() - x[0].length());
        PHRASES = l.toArray(new String[0][]);
    }

    /** 可以保留英文的词：数字、倍率、帧率、按键、缩写统计——输出里出现它们不算「没翻干净」 */
    private static final java.util.regex.Pattern KEEP = java.util.regex.Pattern.compile(
        "(?i)([0-9]+([.,][0-9]+)*|\\d+x|x\\d+|fps|rrs|amiibo|qte|tp|ep|hp|mp|exp|xp|ncd|wip|hud|fov|nfc"
        + "|zl|zr|[abxyrl]|l3|r3|\\d+p|\\d+k|4k|8k|1m|9k|6k|p|k)");

    private static final java.util.regex.Pattern RES = java.util.regex.Pattern.compile("^(Handheld|Docked)\\s+RRS\\s+(\\d+)%\\s+\\((\\d+p)\\)");
    private static final java.util.regex.Pattern MODE_RES = java.util.regex.Pattern.compile("^(Handheld|Docked)\\s+(\\d+p)$");
    private static final java.util.regex.Pattern FPS = java.util.regex.Pattern.compile("^(\\d+)\\s*FPS\\s*(default)?$", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern PCT = java.util.regex.Pattern.compile("^(Contrast|Saturation)\\s+(\\d+)%$", java.util.regex.Pattern.CASE_INSENSITIVE);
    /** "does not deplete ingredients" → 「不消耗食材」；动词不限四个，任何情况都吃掉 does/do not */
    private static final java.util.regex.Pattern DOES_NOT = java.util.regex.Pattern.compile(
        "(?i)\\b(?:does|do)\\s+n[o']?t?\\s+(decrease|reduce|deplete|consume|dec|drop|break|run out|use up)\\b");

    /** 末尾的开关状态（"Craft items quickly ON" / "Inf HP OFF"）——只在名字最后，介词 on 不受影响 */
    private static final java.util.regex.Pattern TAIL_ON = java.util.regex.Pattern.compile("(?i)\\s+(on|off)$");

    /**
     * The name read by rules; null when some word of it is not known — the caller keeps the clean
     * English original instead, so a half-translated line can never be shown.
     */
    static String engine(String name) {
        String s = name;
        String no = "";   // leading menu numbering ("62. "), kept in the output
        java.util.regex.Matcher n = java.util.regex.Pattern.compile("^(\\d+[a-z]?\\.\\s+)(.*)$", java.util.regex.Pattern.DOTALL).matcher(s);
        if (n.matches()) { no = n.group(1); s = n.group(2); }
        java.util.regex.Matcher m;
        if ((m = RES.matcher(s)).matches()) return no + mode(m.group(1)) + "分辨率缩放 " + m.group(2) + "%（" + m.group(3) + "）";
        if ((m = MODE_RES.matcher(s)).matches()) return no + mode(m.group(1)) + " " + m.group(2);
        if ((m = FPS.matcher(s)).matches()) return no + m.group(1) + " 帧" + (m.group(2) != null ? "（默认）" : "");
        if ((m = PCT.matcher(s)).matches()) return no + ("Contrast".equalsIgnoreCase(m.group(1)) ? "对比度" : "饱和度") + " " + m.group(2) + "%";
        String tail = "";
        java.util.regex.Matcher t = TAIL_ON.matcher(s);
        if (t.find()) {   // 末尾 ON/OFF 先摘掉，主体翻完后拼回去，避免把介词 on 当开关
            tail = "ON".equalsIgnoreCase(t.group(1)) ? "（开启）" : "（关闭）";
            s = s.substring(0, t.start());
        }
        java.util.regex.Matcher d = DOES_NOT.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (d.find()) {
            String w = d.group(1).toLowerCase(java.util.Locale.ROOT);
            String zh = w.equals("deplete") || w.equals("consume") ? "不消耗" : "不减少";
            d.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(zh));
        }
        d.appendTail(sb);
        s = sb.toString();
        String r = words(s);
        return r == null ? null : no + r + tail;
    }

    private static String mode(String m) { return "Handheld".equals(m) ? "掌机" : "主机"; }

    /** Word by word; every letter run must be known (or KEEP), else null — no partial output */
    private static String words(String s) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char ch = s.charAt(i);
            if (ch >= 0x4E00 && ch <= 0x9FFF) {   // already-Chinese pieces (from the DOES_NOT rewrite) pass through
                out.append(ch);
                i++;
                continue;
            }
            if (Character.isLetter(ch)) {
                String[] hit = null;
                for (String[] p : PHRASES) {
                    if (s.regionMatches(true, i, p[0], 0, p[0].length())) {
                        boolean beforeOk = i == 0 || !Character.isLetterOrDigit(s.charAt(i - 1));
                        int end = i + p[0].length();
                        boolean afterOk = end >= s.length() || !Character.isLetterOrDigit(s.charAt(end));
                        if (beforeOk && afterOk) { hit = p; break; }
                    }
                }
                if (hit == null) {
                    int j = i;
                    while (j < s.length() && Character.isLetter(s.charAt(j))) j++;
                    String run = s.substring(i, j);
                    if (!KEEP.matcher(run).matches()) return null;   // an unknown word: the whole name stays English
                    append(out, run);
                    i = j;
                    continue;
                }
                if (!hit[1].isEmpty()) append(out, hit[1]);
                i += hit[0].length();
                continue;
            }
            if (Character.isDigit(ch) || ch == '%' || ch == '+' || ch == '-' || ch == '/' || ch == ':') {
                int j = i;
                while (j < s.length() && (Character.isDigit(s.charAt(j)) || "+-/%.:x×".indexOf(s.charAt(j)) >= 0)) j++;
                // "ZL+A" 里的 + 后面跟按键字母，不能把 + 吞掉、也不能让它和后面的字母黏一起
                if (j > i && "+-".indexOf(s.charAt(j - 1)) >= 0 && j < s.length() && Character.isLetter(s.charAt(j))) j--;
                append(out, s.substring(i, j));
                i = j;
                continue;
            }
            out.append(ch);
            i++;
        }
        String r = out.toString()
                .replaceAll("(?<=[\\u4e00-\\u9fff）】]) (?=[\\u4e00-\\u9fff【（])", "")   // 中文词之间不留空格
                .replaceAll("\\s{2,}", " ").trim();
        return r.isEmpty() || !hasCjk(r) ? null : r;
    }

    /** Appends one piece; a space only where a CJK word meets Latin or digits */
    private static void append(StringBuilder out, String piece) {
        if (piece.isEmpty()) return;
        boolean cjk = hasCjk(piece), prevCjk = out.length() > 0 && hasCjk(out.substring(Math.max(0, out.length() - 2)));
        boolean prevSpace = out.length() > 0 && Character.isWhitespace(out.charAt(out.length() - 1));
        if (out.length() > 0 && !prevSpace && cjk != prevCjk) out.append(' ');
        out.append(piece);
    }
}
