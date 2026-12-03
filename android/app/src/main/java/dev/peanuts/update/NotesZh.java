package dev.peanuts.update;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;

/**
 * 更新内容的中文译文（用户令「更新里面的更新内容能汉化吗？」2026-12-03）。
 * <p>
 * 应用内「更新」页和「更新日志」显示的是 GitHub 发布页的英文 Markdown。这里按发布 tag 找内置译文
 * （assets/update/notes-zh/&lt;tag&gt;.md，如 v0.1.10-1.md）：有译文返回译文，没有就返回原文——
 * 上游发新版本而译文还没跟上的那个窗口期，显示英文原样，绝不显示半截翻译。
 */
public final class NotesZh {
    private NotesZh() {}

    private static final String DIR = "update/notes-zh/";

    /** The notes in Chinese, or the given body when no bundled translation matches this tag/version */
    public static String of(Context c, String tag, String body) {
        String zh = raw(c, tag);
        return zh != null ? zh : (body != null ? body : "");
    }

    /** The bundled Chinese notes for this tag/version; null when there is none */
    public static String raw(Context c, String tag) {
        if (tag == null || tag.isEmpty()) return null;
        String t = tag.trim();
        for (String k : new String[] {t, t.replaceFirst("^v", ""), t.replaceFirst("-\\d+$", ""), t.replaceFirst("^v", "").replaceFirst("-\\d+$", "")}) {
            String s = read(c, DIR + k + ".md");
            if (s != null) return s;
        }
        return null;
    }

    private static String read(Context c, String name) {
        try (InputStream in = c.getAssets().open(name)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            String s = new String(o.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).trim();
            return s.isEmpty() ? null : s;
        } catch (IOException e) {
            return null;
        }
    }
}
