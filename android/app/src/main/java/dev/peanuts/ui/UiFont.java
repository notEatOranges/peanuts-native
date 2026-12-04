package dev.peanuts.ui;

import android.content.Context;
import android.graphics.Typeface;

/**
 * The launcher's bundled UI font: MiSans (Regular, Demibold and Bold, in assets/fonts/). MiSans is Xiaomi's
 * typeface, free to use and redistribute including commercial use and embedding (no attribution required).
 * Falls back to the system sans-serif when the files cannot be loaded, so a missing font never breaks a screen.
 */
public final class UiFont {
    private static Typeface regular, semibold, bold;
    /** 0.1.10 的 PUi.face(int) 不再带 Context：进程起来时由 NxApp 存一份，face(int) 用它装载 MiSans */
    private static Context app;

    private UiFont() {}

    /** NxApp.onCreate 存应用上下文（每个进程都会跑；没存到时 face(int) 回退系统字体，永不崩） */
    public static void app(Context c) { app = c.getApplicationContext(); }

    /** Loads all three faces once; later calls reuse them (never throws) */
    public static void ensure(Context c) {
        if (app == null) app = c.getApplicationContext();
        if (regular != null) return;
        regular = load(c, "fonts/ui-regular.ttf");
        semibold = load(c, "fonts/ui-semibold.ttf");
        bold = load(c, "fonts/ui-bold.ttf");
    }

    /**
     * 装载一个 MiSans 字形，并**挂上系统字体作为回退**。
     *
     * 2026-12-04 修复图标空白事故：Typeface.createFromAsset 得到的字体**只有 MiSans 自己**，没有系统回退链。
     * MiSans 是纯中文/拉丁字库，cmap 里 emoji 码点（U+1F000 以上）个数为 0，⚠ ⬆ ⚡ ☰ ℹ ♻ 等符号也没有，
     * 于是设置页每一行行首的 emoji 图标（Ui.Setting 的 36dp tile）全部渲染成空白块。
     * 改用 CustomFallbackBuilder 把 sans-serif 设为系统回退，缺字形时由系统 emoji 字体补上。
     */
    private static Typeface load(Context c, String path) {
        android.content.res.AssetManager am = c.getApplicationContext().getAssets();
        try {
            android.graphics.fonts.Font font = new android.graphics.fonts.Font.Builder(am, path).build();
            return new Typeface.CustomFallbackBuilder(new android.graphics.fonts.FontFamily.Builder(font).build())
                    .setSystemFallback("sans-serif")   // 缺字形（emoji、箭头、符号）交给系统补
                    .build();
        } catch (Throwable ignored) { /* 走下面的老路 */ }
        try { return Typeface.createFromAsset(am, path); }
        catch (Throwable e) { return null; }
    }

    /** The bundled face for a text weight (600 and up take the heavier files), the system sans-serif when the fonts are missing */
    public static Typeface face(Context c, int weight) {
        ensure(c);
        Typeface t = weight >= 700 ? bold : weight >= 500 ? semibold : regular;
        return t != null ? t : Typeface.create(Typeface.SANS_SERIF, weight, false);
    }

    /** 0.1.10 上游的字重入口（无 Context）：用它挂 MiSans；进程早期还没拿到上下文时回退系统字体 */
    public static Typeface face(int weight) {
        if (app == null) return Typeface.create(Typeface.SANS_SERIF, weight, false);
        return face(app, weight);
    }

    /** The bold face (titles, emphasis), the system bold when the fonts are missing */
    public static Typeface bold(Context c) { return face(c, 700); }
}
