package dev.peanuts.mods;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;

/**
 * 联网下载 Mod（用户令「Mod 我也需要在线下载」）。
 * <p>
 * 库是别人整理好的 Mod 合集（ADEMOLA200/Switch-Emulator-Mod-Database 为主，tomvita 补几个），一个 Mod 一个 zip。设备上连不上 GitHub API
 * （这块平板的 DNS 把 github.com / api.github.com 解析成假地址），所以打包时把清单做成 {@code assets/cheats/mod-index.tsv} 随 APK 走：
 * {@code 标题ID \t 名字 \t 仓库 \t 字节数 \t URL编码路径}，文件本身仍从 jsDelivr 下。
 * <p>
 * 只收 {@code .zip}（否则得自带 rar/7z 解压器），单个包有大小上限。下载地址与金手指同一套：fastly → testingcf → gcore → jsd.onmicrosoft，
 * 提交号固定（{@code assets/cheats/mod-revs.tsv}）——jsDelivr 对超过 50 MB 的仓库用分支名取文件会 403。
 */
public final class ModFetch {
    private ModFetch() {}

    static final String INDEX_ASSET = "cheats/mod-index.tsv";
    static final String REVS_ASSET = "cheats/mod-revs.tsv";

    /** 下载域名，按实测成功率排序（jsDelivr 的镜像，路径一致） */
    static final String[] HOSTS = {
        "https://fastly.jsdelivr.net/gh/",
        "https://testingcf.jsdelivr.net/gh/",
        "https://gcore.jsdelivr.net/gh/",
        "https://jsd.onmicrosoft.cn/gh/",
    };

    /** 单个包的上限：清单里最大的 TotK 整包约 12.9 MB，留足余量 */
    private static final long MAX_ZIP = 32L << 20;

    private static Map<String, String> revs;                // 仓库 → 提交号（读一次）
    private static Map<String, List<Entry>> index;          // 标题 ID → 属于它的 Mod（读一次）

    /** 一条 Mod：清单里的一行 */
    public static final class Entry {
        public final String titleId, name, repo, path;
        public final long size;
        Entry(String titleId, String name, String repo, long size, String path) {
            this.titleId = titleId; this.name = name; this.repo = repo; this.size = size; this.path = path;
        }
        /** 列表里的一行：名字（大小） */
        public String label() { return name + "（" + mb(size) + "）"; }
    }

    /** 下载进度回调，在下载线程上调用 */
    public interface Progress { void at(long bytesDone, long total); }

    private static String mb(long n) {
        if (n >= (1L << 20)) return String.format(Locale.ROOT, "%.1f MB", n / 1048576.0);
        return Math.max(1, n / 1024) + " KB";
    }

    /** 该游戏的在线 Mod（读一次缓存）；没有就是空表 */
    static synchronized List<Entry> list(Context c, String titleId) {
        if (index == null) {
            Map<String, List<Entry>> m = new HashMap<>();
            try {
                for (String line : readAsset(c, INDEX_ASSET).split("\n")) {
                    String[] col = line.split("\t");
                    if (col.length < 5) continue;
                    String tid = col[0].trim().toUpperCase(Locale.ROOT);
                    if (!tid.matches("[0-9A-F]{16}")) continue;
                    long size;
                    try { size = Long.parseLong(col[3].trim()); } catch (NumberFormatException e) { continue; }
                    if (size <= 0 || size > MAX_ZIP) continue;
                    m.computeIfAbsent(tid, k -> new ArrayList<>()).add(new Entry(tid, col[1].trim(), col[2].trim(), size, col[4].trim()));
                }
            } catch (IOException e) {
                android.util.Log.w("peanuts", "mods: reading " + INDEX_ASSET + ": " + e);
            }
            index = m;
        }
        List<Entry> got = index.get(titleId == null ? "" : titleId.toUpperCase(Locale.ROOT));
        return got == null ? new ArrayList<>() : got;
    }

    /** 选中一个时调（主线程） */
    public interface Chosen { void onChosen(Entry e); }

    /** 「在线获取」：列出这个游戏的 Mod 让玩家选一个；一个都没有时弹一句说明 */
    public static void choose(Activity a, String titleId, Chosen onChosen) {
        List<Entry> all = list(a, titleId);
        if (all.isEmpty()) {
            AlertDialog d = new AlertDialog.Builder(a)
                    .setTitle("没有在线 Mod")
                    .setMessage("在线 Mod 库里还没有这个游戏的 Mod。\n\n"
                            + "这个库目前覆盖一百多个游戏，大多是塞尔达、宝可梦、马力欧这类热门作；"
                            + "其余游戏可以用「文件夹」或「Zip 文件」导入本机已有的 Mod。")
                    .setPositiveButton("确定", null)
                    .create();
            dev.peanuts.ui.Feel.dialog(d);
            d.show();
            return;
        }
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) labels[i] = ModNames.zh(a, all.get(i).titleId, all.get(i).name) + "（" + mb(all.get(i).size) + "）";
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("在线 Mod（" + all.size() + " 个）")
                .setItems(labels, (DialogInterface di, int i) -> onChosen.onChosen(all.get(i)))
                .setNegativeButton("取消", null)
                .create();
        dev.peanuts.ui.Feel.dialog(d);
        d.show();
    }

    /**
     * 下载一个 Mod 到 {@code out}（调用方的线程上跑，别在主线程调）。jsDelivr 的四个镜像依次试，任一成功即返回；
     * <b>四个都失败时退回 GitHub 自己的 raw 地址</b>——仓库超过 50 MB 时 jsDelivr 一律 403（"Package size exceeded the configured limit of 50 MB"），
     * 而库里正是有几个大仓库（马力欧卡丁车 8、宝可梦传说 阿尔宙斯、超级马力欧 3D 世界），此前它们在线必失败。raw 在本机的 DNS 下解析不到，
     * 所以它排在最后，只当镜像全都不行时才用。都失败时抛最后一条原因（{@link #why} 把它说成一句中文）。
     */
    public static void downloadTo(Context c, Entry e, File out, Progress progress) throws IOException {
        String repo = e.repo + "@" + rev(c, e.repo);
        String last = null;
        for (String host : HOSTS) {
            try {
                get(host + repo + "/" + e.path, out, progress);
                return;
            } catch (IOException | RuntimeException ex) {
                last = why(ex);
                out.delete();
            }
        }
        // jsDelivr 不肯给的大文件：走 GitHub raw（同一个提交号，路径要逐段 URL 编码，空格和方括号最多）
        try {
            get("https://raw.githubusercontent.com/" + e.repo + "/" + rev(c, e.repo) + "/" + encodePath(e.path), out, progress);
            return;
        } catch (IOException | RuntimeException ex) {
            if (last == null) last = why(ex);
            out.delete();
        }
        throw new IOException(last == null ? "连不上 Mod 库。" : last);
    }

    /** 一个仓库内的相对路径逐段编码：空格、方括号、百分号都不能原样进 URL（清单里的路径就是这样写的） */
    private static String encodePath(String path) {
        StringBuilder b = new StringBuilder(path.length() + 24);
        for (String seg : path.split("/", -1)) {
            if (b.length() > 0) b.append('/');
            try {
                b.append(java.net.URLEncoder.encode(seg, StandardCharsets.UTF_8.name()).replace("+", "%20"));
            } catch (java.io.UnsupportedEncodingException impossible) {
                b.append(seg);   // UTF-8 is always there
            }
        }
        return b.toString();
    }

    private static void get(String url, File out, Progress progress) throws IOException {
        URL u = new URL(url);
        if (!"https".equals(u.getProtocol())) throw new IOException("不是 https 链接。");
        HttpsURLConnection c = (HttpsURLConnection) u.openConnection();
        c.setRequestProperty("User-Agent", "PeanutsNative-mods");
        c.setRequestProperty("Accept", "*/*");
        c.setConnectTimeout(12000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        try {
            int code = c.getResponseCode();
            if (code == 404) throw new IOException("库里已经找不到这个文件。");
            if (code == 429) throw new IOException("请求过于频繁，请稍后再试。");
            if (code == 403) throw new IOException("服务器拒绝下载（HTTP 403）。");
            if (code != 200) throw new IOException("服务器返回 HTTP " + code + "。");
            long total = c.getContentLengthLong() > 0 ? c.getContentLengthLong() : 0;
            try (InputStream in = c.getInputStream(); FileOutputStream o = new FileOutputStream(out)) {
                byte[] b = new byte[1 << 15];
                long got = 0;
                for (int n; (n = in.read(b)) > 0; ) {
                    got += n;
                    if (got > MAX_ZIP) throw new IOException("这个包比预期大得多，已中止。");
                    o.write(b, 0, n);
                    if (progress != null) progress.at(got, total);
                }
            }
        } finally {
            c.disconnect();
        }
    }

    /** mod-revs.tsv：仓库 \t 提交号（\t 分支）；没有这个仓库的提交号就报错，不退回分支名（会 403） */
    private static synchronized String rev(Context c, String repo) throws IOException {
        if (revs == null) {
            Map<String, String> m = new HashMap<>();
            for (String line : readAsset(c, REVS_ASSET).split("\n")) {
                String[] col = line.split("\t");
                if (col.length >= 2 && col[1].trim().matches("(?i)[0-9a-f]{40}")) m.put(col[0].trim(), col[1].trim());
            }
            revs = m;
        }
        String r = revs.get(repo);
        if (r == null) throw new IOException("清单里没有 " + repo + " 的提交号。");
        return r;
    }

    private static String readAsset(Context c, String name) throws IOException {
        try (InputStream in = c.getAssets().open(name)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[1 << 14];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** 一句中文的失败原因（不带堆栈、不带类名） */
    public static String why(Throwable e) {
        if (e instanceof UnknownHostException || e instanceof ConnectException) return "网络不可用（连不上 Mod 库）。";
        if (e instanceof SocketTimeoutException) return "网络超时（Mod 库没有回应）。";
        String m = e.getMessage();
        return m != null && !m.isEmpty() ? m : e.getClass().getSimpleName();
    }
}
