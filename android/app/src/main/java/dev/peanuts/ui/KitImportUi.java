package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;

import dev.peanuts.build.Kits;

/**
 * Use a kit file… (peanuts/docs/BUILD-KITS.md): the system's file picker for a build kit's or a mod kit's .zip, for a phone without internet. The file is taken only when a
 * manifest the app trusts names its SHA-256 (Kits.importFile), off the UI thread. The pick comes back through MainActivity.onActivityResult →
 * LibrarySettings.result → {@link #result}.
 */
public final class KitImportUi {
    private KitImportUi() {}

    static final int REQ_KIT = 91;
    private static Runnable after;   // what a kit that was taken goes on with (the build card's: build the game)
    private static Runnable ended;   // the end of the pick, taken or not (an install that waits for it: ModKitGet)

    public static void pick(Activity a, Runnable afterTaken) { pick(a, afterTaken, null); }

    static void pick(Activity a, Runnable afterTaken, Runnable atEnd) {
        ended = atEnd;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try { after = afterTaken; a.startActivityForResult(i, REQ_KIT); }
        catch (android.content.ActivityNotFoundException e) { after = null; Toast.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); end(); }
    }

    private static void end() { Runnable r = ended; ended = null; if (r != null) r.run(); }

    /** LibrarySettings.result: true when the request was this picker's */
    static boolean result(Activity a, int request, int result, Intent data) {
        if (request != REQ_KIT) return false;
        Runnable then = after;
        after = null;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) { end(); return true; }
        Uri u = data.getData();
        new Thread(() -> {
            String error = null;
            Kits.Taken taken = null;
            try (InputStream in = a.getContentResolver().openInputStream(u)) {
                if (in == null) throw new IOException("无法打开该文件。");
                taken = Kits.importFile(a, in);
            } catch (IOException | SecurityException e) {
                error = e.getMessage() == null ? "无法读取该文件。" : e.getMessage();
            } catch (RuntimeException e) {   // a provider's or a broken file's own failure: said, never the end of the app
                error = "无法读取该文件。";
            }
            String why = error;
            boolean checked = taken != null && taken.checked;
            dev.peanuts.build.ModKits.Kit mod = taken == null ? null : taken.mod;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                if (why != null) { Feel.refused(a); new AlertDialog.Builder(a).setTitle("未使用套件文件").setMessage(why).setPositiveButton("确定", null).setOnDismissListener(d -> end()).show(); return; }
                if (mod != null) Toast.makeText(a, "Mod 套件 " + mod.version + " 已校验。游戏的「Mod 与金手指」页可为该 Mod 启用它。", Toast.LENGTH_LONG).show();
                else if (checked) Toast.makeText(a, "构建套件已校验，此游戏的构建将使用它。", Toast.LENGTH_LONG).show();
                else new AlertDialog.Builder(a).setTitle("未校验")
                        .setMessage("没有发布说明指认这个构建套件，所以应用无法核对它的来源。它不含代码，只改变游戏的 "
                                + "表数据，所以游戏的构建会使用它，其卡片和日志也会注明。「设置 › 应用 › 构建套件」可停止使用它。")
                        .setPositiveButton("确定", null).show();
                if (then != null) then.run();
                end();
            });
        }, "kit-import").start();
        return true;
    }
}
