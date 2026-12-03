package dev.peanuts.mods;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 在线 Mod 名字的中文显示（用户令「在线 mod 能汉化下不？那些名字看不太懂」）。
 * <p>
 * 清单里的名字两类：「游戏名 [TID][mods]」的整包（104 个）和单个 Mod 的英文缩写
 * （21.9Ultrawide、DS_STB_v1.13_60fps、CD6E42AEE7934F4D.v1 这类，光看名字完全不知道是什么）。
 * 整包用 {@link dev.peanuts.GameNames} 的中文游戏名拼「Mod 整包」；其余查 assets/cheats/zh-mods.tsv
 * （名字 → 中文，94 条按每个 zip 的实际内容定名，2026-12-03）；都没有的保留原名，绝不硬猜。
 */
public final class ModNames {
    private ModNames() {}

    static final String ASSET = "cheats/zh-mods.tsv";

    private static Map<String, String> table;   // loaded once; null until the first call
    private static boolean tried;

    /** The entry label in Chinese; the name itself when nothing is known of it */
    public static String zh(Context c, String titleId, String name) {
        if (name == null || name.isEmpty()) return name;
        String s = name.trim();
        String tid = packTid(s);   // the whole-game pack: "游戏名 [TID]", "… [TID][mods]", "… [TID][USA][mods]"
        if (tid != null) {
            String g = dev.peanuts.GameNames.of(tid, null);
            String base = g != null && !g.isEmpty() ? g : s.substring(0, s.indexOf('[')).trim();
            return base + " Mod 整包";
        }
        Map<String, String> dict = dict(c);
        String hit = dict.get(s);
        if (hit == null) hit = dict.get(s.toLowerCase(java.util.Locale.ROOT));
        if (hit != null) return hit;
        return name;
    }

    /** The title ID when this name is a game's whole Mod pack; null when it is a single Mod */
    private static String packTid(String s) {
        java.util.regex.Matcher whole = java.util.regex.Pattern
                .compile("\\[([0-9A-Fa-f]{16})\\](\\s*\\[[^\\]]*\\])*\\s*$").matcher(s);
        if (whole.find()) return whole.group(1).toUpperCase(java.util.Locale.ROOT);
        if (!s.endsWith("[mods]")) return null;
        java.util.regex.Matcher any = java.util.regex.Pattern
                .compile("\\[([0-9A-Fa-f]{16})\\]").matcher(s);
        return any.find() ? any.group(1).toUpperCase(java.util.Locale.ROOT) : null;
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
                String k = line.substring(0, t).trim();
                if (!k.isEmpty()) m.put(k.toLowerCase(java.util.Locale.ROOT), line.substring(t + 1).trim());
            }
        } catch (IOException e) {
            android.util.Log.w("peanuts", "mods: reading " + ASSET + " 里选「" + e);
        }
        table = m;
        return m;
    }

    private static final Map<String, String> EMPTY = new LinkedHashMap<>();
}
