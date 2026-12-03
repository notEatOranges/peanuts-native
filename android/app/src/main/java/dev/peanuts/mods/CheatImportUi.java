package dev.peanuts.mods;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.nxnative.android.CheatsBridge;
import dev.nxnative.android.R;
import dev.peanuts.ui.Feel;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;

/**
 * Mods &amp; Cheats › Add (SPEC-mod-menu.md, Package B 2): a file (.zip or .txt) or a folder from this device, read off the UI thread
 * (CheatImport), then one dialog in the app's AlertDialog look: the cheats for the game's version ("添加金手指"), or why not (another version, another game, no
 * build named, nothing found). A pick with romfs or exefs folders is a mod: it goes to the mod import (ModsSection) on the page's Mods tab. Nothing is downloaded.
 * The pickers' results come back through MainActivity.onActivityResult → dev.peanuts.ui.LibrarySettings.result → {@link #result}.
 */
public final class CheatImportUi {
    private CheatImportUi() {}

    public static final int REQ_FILE = CheatsBridge.REQ_FILE, REQ_FOLDER = CheatsBridge.REQ_FOLDER;   // the cheat rows' codes: this page replaces those rows
    private static final int REQ_SAVE = 93;
    private static boolean waiting;   // a pick of this page is open (the rows' sheet uses the same codes)
    private static String saving;     // the source whose zip the open picker is for

    /** Add: 在线获取, a file or a folder */
    public static void add(Activity a, String titleId) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        AlertDialog[] d = new AlertDialog[1];
        boolean modsTab = CheatsPage.MODS.equals(CheatsPage.currentTab());   // PEANUTS: Mod 页签的「添加」在线获取走 Mod 库（用户令「Mod 也要在线下载」）
        PUi.add(box, PUi.body(a, modsTab ? "联网获取适用于此游戏的 Mod，或从本设备添加 Mod 文件。"
                : "联网获取适用于此游戏的金手指（自动译成中文），或从本设备添加金手指、Mod 文件。"), 0);
        PUi.Setting online = new PUi.Setting(a, "", "在线获取", Feel.row(v -> {
            d[0].dismiss();
            CheatsPage.Game g = CheatsPage.shown();
            if (g == null) return;
            if (modsTab) dev.peanuts.settings.ModsSection.onlineInstall(a, g.titleId, g.name, g.gameDir, g.packDir);
            else CheatFetch.download(a, g);
        })).value(modsTab ? "从公开的 Mod 库下载，导完后按需构建" : "从公开的金手指数据库下载，名称显示为中文").chevron(a);
        Icons.tile((TextView) online.view.getChildAt(0), "download");
        PUi.add(box, online.view, 12);
        PUi.Setting file = new PUi.Setting(a, "", "文件", Feel.row(v -> { d[0].dismiss(); pick(a, false); })).value("一个 .zip 或 .txt 文件").chevron(a);
        Icons.tile((TextView) file.view.getChildAt(0), "list");
        PUi.add(box, file.view, 12);
        PUi.Setting folder = new PUi.Setting(a, "", "文件夹", Feel.row(v -> { d[0].dismiss(); pick(a, true); })).value("含 Atmosphère、Eden 或 Ryujinx 目录，或 Mod 自身的目录").chevron(a);
        Icons.tile((TextView) folder.view.getChildAt(0), "folder");
        PUi.add(box, folder.view, 4);
        d[0] = PUi.sheet(a, "添加金手指或 Mod", box).setNegativeButton("取消", null).create();
        Feel.dialog(d[0]);
        d[0].show();
    }

    private static void pick(Activity a, boolean folder) {
        Intent i = folder ? new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE) : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "text/plain", "application/octet-stream"});
        i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
        try { waiting = true; a.startActivityForResult(i, folder ? REQ_FOLDER : REQ_FILE); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); }
    }

    /** A source's sheet › Save as a ZIP: the system's file picker makes the file, named as the source so an import names it the same ({@link #save}) */
    static void saveZip(Activity a, CheatSources.Source s) {
        saving = s.id;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE, s.name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-") + ".zip");
        try { a.startActivityForResult(i, REQ_SAVE); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); }
    }

    /** The zip is made whole before the picked file is opened, so a source that cannot be read leaves no half zip */
    private static void save(Activity a, Uri to) {
        CheatsPage.Game g = CheatsPage.shown();
        CheatSources.Source s = g == null || saving == null ? null : CheatSources.find(CheatsBridge.folder(a, g.titleId), saving);
        saving = null;
        if (s == null) { Toast.makeText(a, "未保存。重新打开游戏的「Mod 与金手指」再保存一次。", Toast.LENGTH_LONG).show(); return; }
        android.content.Context app = a.getApplicationContext();
        new Thread(() -> {
            String msg;
            ByteArrayOutputStream zip = new ByteArrayOutputStream();
            try {
                int n = CheatSources.exportSource(zip, g.titleId, s);
                try (OutputStream os = app.getContentResolver().openOutputStream(to, "wt")) {
                    if (os == null) throw new IOException("the folder took no file");
                    zip.writeTo(os);
                }
                msg = "已保存 " + CheatsPage.count(n, "file") + " of " + s.name + ".";
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("peanuts", "cheats: save a source: " + e);
                msg = "Not saved: the file could not be written. " + s.name + " 保持原样。";
            }
            String fm = msg;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Toast.makeText(app, fm, Toast.LENGTH_LONG).show());
        }, "peanuts-cheats-save").start();
    }

    /** LibrarySettings.result (PEANUTS: Mods & Cheats' pickers, asked before CheatsBridge's): true when the request was Add's or Save's, the ones this page started */
    public static boolean result(Activity a, int request, int result, Intent data) {
        if (request == REQ_SAVE) {
            if (result == Activity.RESULT_OK && data != null && data.getData() != null) save(a, data.getData());
            return true;
        }
        if (request != REQ_FILE && request != REQ_FOLDER || !waiting) return false;
        waiting = false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        CheatsPage.Game g = CheatsPage.shown();
        if (g == null) { Toast.makeText(a, "请重新打开该游戏的「Mod 与金手指」页面来添加。", Toast.LENGTH_LONG).show(); return true; }
        Uri u = data.getData();
        boolean folder = request == REQ_FOLDER;
        CheatPick.read(a, u, folder, g.titleId, CheatsBridge.builds(g.titleId, g.packDir), "添加金手指或 Mod", r -> {
            if (r.error != null) { Feel.refused(a); message(a, "未添加", r.error); return; }
            decide(a, g, r.found, r.name == null ? "it" : r.name, r.from, u, r.display, folder);
        });
        return true;
    }

    /** One dialog for what the pick holds */
    static void decide(Activity a, CheatsPage.Game g, CheatImport.Found f, String what, String from, Uri u, String display, boolean folder) {
        String build = CheatsBridge.builds(g.titleId, g.packDir).stream().findFirst().orElse(null);
        String version = build == null ? null : CheatsBridge.version(g.titleId, build);
        String yours = version != null ? version : "你的版本";
        String kind = folder ? "文件夹" : CheatSources.FROM_ZIP.equals(from) ? " zip 文件" : "文件";
        if (f.mod) {   // romfs or exefs: the mod import, which takes a mod's cheats along
            if (!CheatsPage.showMods() || !dev.peanuts.settings.ModsSection.installPicked(a, u, display, folder)) Toast.makeText(a, "请重新打开该游戏的「Mod 与金手指」页面来安装此 Mod。", Toast.LENGTH_LONG).show();
            return;
        }
        if (build == null) { message(a, "还不知道游戏版本", "金手指是按游戏版本制作的，而此游戏的版本还不可知。请先把游戏安装并构建一次，再添加金手指。"); return; }
        File folderOf = CheatsBridge.folder(a, g.titleId);
        if (!f.forGame.isEmpty()) {
            for (CheatImport.Hit h : f.forGame) {
                CheatSources.Source same = CheatSources.sameAs(folderOf, h.bid, h.text);
                if (same != null && f.forGame.size() == 1) { message(a, "已经添加过", same.name + " 含有相同的金手指，未添加任何内容。"); return; }
            }
            int n = f.cheats();
            List<String[]> lines = new ArrayList<>();
            lines.add(new String[] {"check", CheatsPage.count(n, "金手指") + "，适用于你的版本",
                    "游戏版本：" + yours + "。" + (f.groups() > 0 ? "，分 " + CheatsPage.count(f.groups(), "组") + "。" : "")});
            if (f.unsupported() > 0) lines.add(new String[] {"info", "另有 " + f.unsupported() + " 项不受支持",
                    "它们用到了 Peanuts 不支持的金手指格式部分。会列出但保持关闭。"});
            if (f.restores()) lines.add(new String[] {"info", "已略过 Restore Code", "关闭金手指时，Peanuts 会自动恢复原始代码。"});
            if (!f.otherVersion.isEmpty()) lines.add(new String[] {"info", CheatsPage.count(f.otherVersion.size(), "个文件") + "，属于其他版本",
                    "会随之一并保留：游戏为那个版本时即可生效。"});
            if (!folder && CheatSources.FROM_ZIP.equals(from)) lines.add(new String[] {"info", "此压缩包中没有 Mod", "Mod 的添加方式相同：包含 romfs 或 exefs 文件夹的压缩包。"});
            dialog(a, "添加金手指", "来自 " + what + " 适用于 " + g.name + (version != null ? " " + version : "") + "。", lines,
                    "取消", null, "添加 " + CheatsPage.count(n, "金手指"), () -> take(a, f, from, n));
            return;
        }
        if (!f.otherVersion.isEmpty()) {
            List<String> theirs = new ArrayList<>();
            int n = 0;
            for (CheatImport.Hit h : f.otherVersion) { if (!theirs.contains(CheatsPage.shortBuild(h.bid))) theirs.add(CheatsPage.shortBuild(h.bid)); n += h.cheats(); }
            List<String[]> lines = new ArrayList<>();
            lines.add(new String[] {"warning", "此 " + kind + " 中的金手指适用于：版本 " + String.join("、", theirs),
                    "你的游戏是版本 " + yours + "，这些金手指对不上位置，" + CheatsPage.count(n, "金手指") + " 都不会生效。"});
            lines.add(new String[] {"info", "请为以下版本寻找金手指：" + yours, "文件必须命名为 " + build + ".txt，或以这个版本号开头。"});
            dialog(a, "这些金手指属于其他版本", "金手指只对制作时所针对的游戏版本有效。", lines,
                    "仍然保留", () -> take(a, f, from, 0), "确定", null);
            return;
        }
        if (!f.otherGame.isEmpty()) {
            message(a, "这些金手指属于其他游戏", "此" + kind + "所含金手指的 Title ID 为 " + f.otherGame.get(0).tid + "，而非本游戏的。未添加任何内容。");
            return;
        }
        if (!f.noBuild.isEmpty()) {
            List<String[]> lines = new ArrayList<>();
            lines.add(new String[] {"info", "请将它命名为 " + build + ".txt", "或在文件开头写一行 build " + build + "，前提是它针对的游戏为 " + yours + "."});
            dialog(a, "这些金手指未标明适用的版本", "金手指文件必须写明它针对的游戏版本。未添加任何内容。", lines, null, null, "确定", null);
            return;
        }
        message(a, "其中没有金手指", "此 " + kind + " 中没有任何金手指文件。金手指是 Atmosphère、Eden 或 Ryujinx 目录中的文本文件；Mod 则是包含 romfs 或 exefs 文件夹的 zip 压缩包或目录。");
    }

    /** The pick's sources added (one per Eden or Ryujinx set, else one), on; n: the game's cheats, for the line after */
    private static void take(Activity a, CheatImport.Found f, String from, int n) {
        CheatsPage.Game g = CheatsPage.shown();
        if (g == null) return;
        File folder = CheatsBridge.folder(a, g.titleId);
        List<String> added = new ArrayList<>();
        try {
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Map<String, String>> e : f.sources().entrySet()) added.add(CheatSources.add(folder, e.getKey(), from, e.getValue(), now++).name);
        } catch (IOException | RuntimeException e) {
            Feel.refused(a);
            android.util.Log.w("peanuts", "cheats: adding a source: " + e);
            message(a, "未添加", "金手指未能存入应用的存储空间" + (added.isEmpty() ? "" : " (" + String.join(", ", added) + "）") + "。请释放一些空间后重新添加。");
            CheatsPage.rebuild();
            return;
        }
        Feel.accepted(a);
        Toast.makeText(a, n > 0 ? "已添加 " + CheatsPage.count(n, "金手指") + "。请开启你想要的项目。" : "已为其他版本保留。", Toast.LENGTH_LONG).show();
        CheatsPage.rebuild();
    }

    // ---- The dialogs, in the app's AlertDialog look ----

    private static void message(Activity a, String title, String text) {
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setMessage(text).setPositiveButton("确定", null).create();
        Feel.dialog(d);
        d.show();
    }

    /** A dialog with a lead and lines of an icon, a heading and a line under it (icon: check, info, warning) */
    private static void dialog(Activity a, String title, String lead, List<String[]> lines, String negative, Runnable onNegative, String positive, Runnable onPositive) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView l = PUi.body(a, lead);
        l.setLineSpacing(0, 1.15f);
        box.addView(l);
        for (String[] line : lines) {
            LinearLayout r = PUi.row(a);
            r.setGravity(android.view.Gravity.TOP);
            TextView tile = PUi.text(a, "", 12, R.color.bn_text, 400);
            tile.setBackground(PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, 10), 0, 0));
            r.addView(tile, new LinearLayout.LayoutParams(PUi.dp(a, 32), PUi.dp(a, 32)));
            Icons.tile(tile, line[0]);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(PUi.dp(a, 12), PUi.dp(a, 1), 0, 0);
            col.addView(PUi.text(a, line[1], 15, R.color.bn_text, 600));
            TextView sub = PUi.small(a, line[2]);
            sub.setLineSpacing(0, 1.1f);
            col.addView(sub);
            r.addView(col, PUi.weight());
            PUi.add(box, r, 14);
        }
        AlertDialog.Builder b = PUi.sheet(a, title, box);
        if (positive != null) b.setPositiveButton(positive, onPositive == null ? null : Feel.confirm((x, w) -> onPositive.run()));
        if (negative != null) b.setNegativeButton(negative, onNegative == null ? null : (x, w) -> onNegative.run());
        AlertDialog d = b.create();
        Feel.dialog(d);
        d.show();
    }

}
