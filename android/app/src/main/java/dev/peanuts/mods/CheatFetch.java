package dev.peanuts.mods;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.net.ssl.HttpsURLConnection;

import dev.nxnative.android.CheatsBridge;
import dev.peanuts.ui.PUi;

/**
 * 联网下载金手指（用户令「金手指要联网自动下」「金手指库太寒碜」「金手指是按版本来的」）。
 * <p>
 * 金手指只对该游戏<b>某一个版本</b>有效——版本变了，游戏主程序的构建 ID（BID）就变了，同一个金手指写进去就是错的位置。所以这里一律先按
 * 「你的游戏版本」查出构建 ID，再去库里找<b>这一段构建</b>的条目；界面上说的是版本（1.9.0），构建 ID 只作次要细节。
 * <p>
 * 三个来源依次试，命中即停：
 * <ol>
 * <li><b>sthetix/nx-cheats-db</b>：一个游戏一个 JSON（{@code cheats/&lt;TitleID&gt;.json}），里面按构建 ID 分块，块内是「[名称] → 名称 + 代码行」。
 *     覆盖最广，先查它。</li>
 * <li><b>随包索引 cheat-index.tsv</b>：构建好的「标题 ID → 构建 ID → 仓库 + 文件路径」对照表（bad1dea、Lyrx997、Chansey、Arch9SK7 四个仓库），
 *     文件就是 Atmosphère 的 .txt，下载来直接用。设备上连不上 GitHub API，所以这张表在打包时生成、随 APK 走。</li>
 * </ol>
 * 名称保持原文进文件（合并、去重键、还原代码识别和宿主机都靠原文），显示时由 {@link CheatNames} 换成中文。
 * <p>
 * 网络：实测这块平板上只有 jsDelivr 系列域名能通（GitHub 直连、raw、cdn.jsdelivr.net 全部被解析到 198.18.x 后 TLS 失败），
 * 所以地址一律 <b>fastly → testingcf → gcore → jsd.onmicrosoft</b>，用<b>固定提交号</b>取（jsDelivr 对超过 50 MB 的仓库用分支名取部分文件会 403）。
 * 提交号写在 assets/cheats/{db-rev.txt,cheat-revs.tsv} 里，刷新时换文件，不必改 Java。
 */
public final class CheatFetch {
    private CheatFetch() {}

    /** 来源名字：玩家在来源卡片上看到的 */
    static final String SOURCE_FROM = "在线金手指";

    /** sthetix 的库与提交号（db-rev.txt 可覆盖） */
    static final String STHETIX = "sthetix/nx-cheats-db";
    static final String PINNED = "93e6cf40be470b363a8c3fe3d59272c98a1cfe29";
    static final String REV_ASSET = "cheats/db-rev.txt";
    /** 随包索引：TID \t BID \t 仓库 \t urlencoded 路径 */
    static final String INDEX_ASSET = "cheats/cheat-index.tsv";
    /** 索引里各仓库的提交号：仓库 \t 提交号 \t 分支 */
    static final String REVS_ASSET = "cheats/cheat-revs.tsv";

    /** 下载域名，按实测成功率排序（都是 jsDelivr 的镜像，路径一致） */
    static final String[] HOSTS = {
        "https://fastly.jsdelivr.net/gh/",
        "https://testingcf.jsdelivr.net/gh/",
        "https://gcore.jsdelivr.net/gh/",
        "https://jsd.onmicrosoft.cn/gh/",
    };

    private static final int MAX_JSON = 8 << 20;
    private static final int MAX_TXT = 2 << 20;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static String rev;                       // sthetix 的提交号，读过一次
    private static Map<String, String[]> revs;       // 仓库 → {提交号, 分支}
    private static Map<String, List<String[]>> index; // TID → 行 {BID, 仓库, 路径}

    /** 给玩家看的原因，不带堆栈 */
    private static class Failure extends IOException { Failure(String m) { super(m); } }

    /** 一次下载的结果：这一版本的金手指文本（Atmosphère 格式），或没有，或失败的原因 */
    static final class Result {
        final String text;        // 已转成 Atmosphère 的全文；null 表示没有内容
        final String build;       // 命中的构建 ID
        final int count;          // 金手指条数
        final String from;        // 来源（"sthetix 金手指库" / 仓库名），给来源卡片说明用
        final String noEntry;     // 库里没有这个游戏 / 这个版本（给玩家的说明）；null 表示不是这种情况
        final String error;       // 失败原因；null 表示成功
        Result(String text, String build, int count, String from, String noEntry, String error) {
            this.text = text; this.build = build; this.count = count; this.from = from; this.noEntry = noEntry; this.error = error;
        }
    }

    /**
     * 该游戏哪一版本能找到金手指：按游戏自己的版本列表顺序（新的在前）找第一个命中的，返回 Result。
     * 全都没命中时返回一条说明「库里收录了这个游戏的哪些版本」。
     */
    static Result fetch(android.content.Context c, String titleId, List<String> builds) {
        if (titleId == null || !titleId.matches("(?i)[0-9a-f]{16}")) return new Result(null, null, 0, null, null, "此游戏没有 Title ID，无法在线查询。");
        List<String> want = new ArrayList<>();
        if (builds != null) for (String b : builds) if (b != null && b.matches("(?i)[0-9a-f]{16}")) want.add(b.toUpperCase(Locale.ROOT));
        if (want.isEmpty()) return new Result(null, null, 0, null, null, "尚不知道此游戏的版本：请先把游戏准备好（安装或构建一次），再在线获取金手指。");
        String tid = titleId.toUpperCase(Locale.ROOT);

        // 1) sthetix 的 JSON：一个文件含该游戏所有版本
        String body = null, lastError = null;
        boolean sthetixHasGame = false;
        Set<String> sthetixBuilds = new LinkedHashSet<>();
        for (String host : HOSTS) {
            try { body = get(host + STHETIX + "@" + rev(c) + "/cheats/" + tid + ".json", MAX_JSON); break; }
            catch (NoEntry e) { body = null; sthetixHasGame = false; break; }   // 这个库里没有这个游戏：下一步用索引
            catch (Failure f) { lastError = f.getMessage(); }
            catch (IOException | RuntimeException e) { lastError = why(e); }
        }
        if (body != null) {
            try {
                JSONObject root = new JSONObject(body);
                sthetixHasGame = true;
                for (Iterator<String> it = root.keys(); it.hasNext(); ) {
                    String k = it.next();
                    if (k.matches("(?i)[0-9a-f]{16}")) sthetixBuilds.add(k.toUpperCase(Locale.ROOT));
                }
                for (String b : want) {
                    JSONObject block = root.optJSONObject(b);
                    if (block == null) continue;
                    Result r = fromBlock(block, b, "sthetix 金手指库");
                    if (r != null) return r;
                }
            } catch (org.json.JSONException e) {
                lastError = "金手指库返回的内容无法解析：" + e.getMessage();
            }
        }

        // 2) 随包索引：按构建 ID 精确命中单个文件
        Set<String> indexBuilds = new LinkedHashSet<>();
        for (String b : want) {
            List<String[]> rows = index(c).get(tid);
            if (rows == null) continue;
            for (String[] row : rows) {
                if (!row[0].equalsIgnoreCase(b)) { indexBuilds.add(row[0]); continue; }
                indexBuilds.add(row[0]);
                String text = null;
                for (String host : HOSTS) {
                    try { text = get(host + row[1] + "@" + revOf(c, row[1]) + "/" + row[2], MAX_TXT); break; }
                    catch (NoEntry e) { text = null; break; }
                    catch (Failure f) { lastError = f.getMessage(); }
                    catch (IOException | RuntimeException e) { lastError = why(e); }
                }
                if (text == null) continue;
                int n = CheatFile.parse(text, -1).switchable();
                if (n == 0) continue;
                return new Result(text, b, n, row[1], null, null);
            }
        }

        // 3) 没有：说清楚库里有哪些版本（换成版本号说，构建 ID 只作附注）
        Set<String> have = new LinkedHashSet<>(sthetixBuilds);
        have.addAll(indexBuilds);
        if (have.isEmpty()) {
            if (lastError == null) return new Result(null, null, 0, null, "金手指库里还没有这个游戏的金手指。", null);
            return new Result(null, null, 0, null, null, lastError);
        }
        String yours = words(c, titleId, want);
        String theirs = words(c, titleId, new ArrayList<>(have));
        return new Result(null, null, 0, null,
                "金手指库里此游戏没有适用于你的版本（" + yours + "）的条目。库里收录的版本：" + theirs + "。"
                + "升级或降级游戏到其中一个版本，就会有金手指。", null);
    }

    /** 一块构建的 JSON → 结果；条数为 0 时 null（当作没命中，去试下一个来源） */
    private static Result fromBlock(JSONObject block, String build, String from) {
        String text = toAtmosphere(block, build);
        if (text == null) return null;
        int n = CheatFile.parse(text, -1).switchable();
        return n == 0 ? null : new Result(text, build, n, from, null, null);
    }

    /** 一串构建 ID 说成版本号（"1.9.0"，查不到就写构建 ID 前 8 位），最多 6 个 */
    private static String words(android.content.Context c, String titleId, List<String> builds) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < builds.size() && i < 6; i++) {
            String b = builds.get(i);
            String v = CheatsBridge.version(titleId, b);
            out.add(v != null ? v : b.substring(0, 8));
        }
        return String.join("、", out) + (builds.size() > 6 ? " 等" : "");
    }

    /** assets/cheats/db-rev.txt 里的提交号（一行）；没有时用内置的 */
    static synchronized String rev(android.content.Context c) {
        if (rev != null) return rev;
        String r = PINNED;
        try {
            String s = readAsset(c, REV_ASSET).trim();
            if (s.matches("(?i)[0-9a-f]{40}")) r = s;
        } catch (IOException e) {
            android.util.Log.w("peanuts", "cheats: reading " + REV_ASSET + " 里选「" + e);
        }
        rev = r;
        return r;
    }

    /** 索引里某仓库的提交号（cheat-revs.tsv），没有就退回 sthetix 的提交号 */
    static synchronized String revOf(android.content.Context c, String repo) {
        if (revs == null) {
            Map<String, String[]> m = new HashMap<>();
            try {
                for (String line : readAsset(c, REVS_ASSET).split("\n")) {
                    String[] c2 = line.split("\t");
                    if (c2.length >= 2 && c2[1].matches("(?i)[0-9a-f]{40}")) m.put(c2[0].trim(), new String[] {c2[1].trim(), c2.length > 2 ? c2[2].trim() : "main"});
                }
            } catch (IOException e) {
                android.util.Log.w("peanuts", "cheats: reading " + REVS_ASSET + " 里选「" + e);
            }
            revs = m;
        }
        String[] r = revs.get(repo);
        return r != null ? r[0] : rev(c);
    }

    /** 随包索引，读一次：TID → {{BID, 仓库, 路径}, …} */
    static synchronized Map<String, List<String[]>> index(android.content.Context c) {
        if (index != null) return index;
        Map<String, List<String[]>> m = new HashMap<>();
        try {
            for (String line : readAsset(c, INDEX_ASSET).split("\n")) {
                String[] col = line.split("\t");
                if (col.length < 4) continue;
                String tid = col[0].trim().toUpperCase(Locale.ROOT), bid = col[1].trim().toUpperCase(Locale.ROOT);
                if (!tid.matches("[0-9A-F]{16}") || !bid.matches("[0-9A-F]{16}")) continue;
                m.computeIfAbsent(tid, k -> new ArrayList<>()).add(new String[] {bid, col[2].trim(), col[3].trim()});
            }
        } catch (IOException e) {
            android.util.Log.w("peanuts", "cheats: reading " + INDEX_ASSET + " 里选「" + e);
        }
        index = m;
        return m;
    }

    private static String readAsset(android.content.Context c, String name) throws IOException {
        try (InputStream in = c.getAssets().open(name)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[1 << 14];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** 一块构建转成 Atmosphère 文本：第一行 "build <BID>"，然后是每一条 [名称] + 代码行。名称保持原文 */
    static String toAtmosphere(JSONObject block, String build) {
        StringBuilder sb = new StringBuilder("构建 ").append(build).append('\n');
        boolean any = false;
        for (Iterator<String> it = block.keys(); it.hasNext(); ) {
            String key = it.next();
            String entry = block.optString(key, "");
            if (entry.isEmpty()) continue;
            String t = entry.replace("\r\n", "\n").trim();
            if (!t.startsWith("[") && !t.startsWith("{")) {   // 有的条目省了头部，用键当名称补齐
                t = "[" + key.replaceAll("^\\[|\\]$", "") + "]\n" + t;
            }
            sb.append('\n').append(t).append('\n');
            any = true;
        }
        return any ? sb.toString() : null;
    }

    private static String get(String url, int max) throws IOException {
        URL u = new URL(url);
        if (!"https".equals(u.getProtocol())) throw new Failure("不是 https 链接。");
        HttpsURLConnection c = (HttpsURLConnection) u.openConnection();
        c.setRequestProperty("User-Agent", "PeanutsNative-cheats");
        c.setRequestProperty("Accept", "*/*");
        c.setConnectTimeout(12000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        try {
            int code = c.getResponseCode();
            if (code == 404) throw new NoEntry();
            if (code == 429) throw new Failure("请求过于频繁，请稍后再试。");
            if (code == 403) throw new Failure("服务器拒绝下载（HTTP 403）。");
            if (code != 200) throw new Failure("服务器返回 HTTP " + code + "。");
            try (InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[1 << 14];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (o.size() + n > max) throw new Failure("内容过大：不是金手指数据。");
                    o.write(b, 0, n);
                }
                return new String(o.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally { c.disconnect(); }
    }

    private static final class NoEntry extends Failure {
        NoEntry() { super("数据库中无此游戏"); }
    }

    private static String why(Throwable e) {
        if (e instanceof NoEntry) return e.getMessage();
        if (e instanceof UnknownHostException || e instanceof ConnectException) return "网络不可用（连不上金手指库）。";
        if (e instanceof SocketTimeoutException) return "网络超时（金手指库没有回应）。";
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }

    // ---- UI ----

    private static boolean gone(Activity a) { return a.isFinishing() || a.isDestroyed(); }

    /** 「在线获取」：后台下载，成功则登记成来源并刷新页面；没有条目或失败给一句中文说明 */
    static void download(Activity a, CheatsPage.Game g) {
        List<String> builds = new ArrayList<>(CheatsBridge.builds(g.titleId, g.packDir));
        AlertDialog wait = new AlertDialog.Builder(a).setMessage("正在按你的游戏版本查找金手指…").setCancelable(false).create();
        dev.peanuts.ui.Feel.dialog(wait);
        wait.show();
        new Thread(() -> {
            Result r;
            try { r = fetch(a, g.titleId, builds); }
            catch (Throwable e) { r = new Result(null, null, 0, null, null, why(e)); }
            final Result got = r;
            UI.post(() -> {
                if (gone(a)) return;
                wait.dismiss();
                CheatsPage.Game now = CheatsPage.shown();
                if (now == null) return;
                if (got.error != null) { dev.peanuts.ui.Feel.refused(a); message(a, "未获取", got.error); return; }
                if (got.text == null) { message(a, "没有可用的金手指", got.noEntry == null ? "库里没有适用于此游戏的金手指。" : got.noEntry); return; }
                File folder = CheatsBridge.folder(a, now.titleId);
                String ver = CheatsBridge.version(now.titleId, got.build);
                try {
                    Map<String, String> files = new LinkedHashMap<>();
                    files.put(got.build, got.text);
                    CheatSources.Source same = CheatSources.sameAs(folder, got.build, got.text);
                    if (same != null) { message(a, "已经获取过", same.name + " 含有相同的金手指，未重复添加。"); return; }
                    String what = ver != null ? ver : CheatsPage.shortBuild(got.build);
                    CheatSources.Source s = CheatSources.add(folder, SOURCE_FROM + " " + what, SOURCE_FROM, files, System.currentTimeMillis());
                    dev.peanuts.ui.Feel.accepted(a);
                    Toast.makeText(a, "已获取 " + CheatsPage.count(got.count, "金手指") + "（版本 " + what + "）。请开启你想要的项目。", Toast.LENGTH_LONG).show();
                    CheatsPage.rebuild();
                } catch (IOException | RuntimeException e) {
                    dev.peanuts.ui.Feel.refused(a);
                    android.util.Log.w("peanuts", "cheats: saving an online source: " + e);
                    message(a, "未获取", "金手指未能存入应用的存储空间。请释放一些空间后重试。");
                    CheatsPage.rebuild();
                }
            });
        }, "cheat-fetch").start();
    }

    private static void message(Activity a, String title, String text) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setMessage(text).setPositiveButton("确定", null).create();
        dev.peanuts.ui.Feel.dialog(d);
        d.show();
    }
}
