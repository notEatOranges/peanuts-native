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

    private static Typeface load(Context c, String path) {
        try { return Typeface.createFromAsset(c.getApplicationContext().getAssets(), path); }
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
