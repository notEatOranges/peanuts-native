package dev.peanuts.ui;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collection;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.BuildLogBundle;
import dev.peanuts.build.KitNotes;
import dev.peanuts.build.Kits;
import dev.peanuts.build.KitsAhead;
import dev.peanuts.build.ModKits;

/**
 * Settings › App › Updates › Build kits (peanuts/docs/BUILD-KITS.md): which kits the phone keeps ready ahead (KitsAhead), whether that may use mobile data,
 * a check now, and Use a kit file… for a phone without internet. Only an APK that downloads kits (Kits.remote) has the row.
 */
final class KitsUi {
    private KitsUi() {}

    private static final String[] MODES = {"mine", "all", "构建"};
    private static final String[] LABELS = {"仅我的游戏", "所有游戏", "仅在我构建时"};

    static View row(Activity a) {
        PUi.Setting r = new PUi.Setting(a, "", "构建套件", null).chevron(a);
        r.value(line(a));
        r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> sheet(a, () -> r.value(line(a)))));
        return r.view;
    }

    /** The row's value: the choice, and where it downloads */
    private static String line(Activity a) {
        if (!Kits.allowed(a)) return "关，不下载任何内容";
        String m = PeanutsPrefs.kitsAhead(a);
        if (m.equals("构建")) return "构建每个游戏时下载它的套件";
        return LABELS[m.equals("all") ? 1 : 0] + (PeanutsPrefs.kitsMobile(a) ? "，Wi-Fi 或移动数据" : "，仅 Wi-Fi");
    }

    /**
     * The game sheet's row (GameSheet): which build kit the game builds with and, when its pack was built with an older one, that a newer one is there;
     * a tap shows What's new. null in a bundled APK and for a game with no kit
     */
    static View sheetRow(Activity a, String titleId, String name, java.io.File pack) {
        if (!Kits.remote()) return null;
        String now = Kits.version(a, titleId);
        if (now.isEmpty()) return null;
        String built = Kits.keptVersion(pack);
        java.util.List<KitNotes.Version> h = Kits.history(a, titleId);
        String date = h.isEmpty() || !h.get(0).version.equals(now) ? null : day(h.get(0).date);
        String value = !built.isEmpty() && KitNotes.compare(built, now) < 0 ? "构建版本:" + built + "。版本 " + now + " 已就绪，重新构建即可用上。"
                : Kits.isUnchecked(a, titleId) ? "未检查，使用你自己的文件" : now + (date == null ? "" : "，本步骤已完成 " + date) + (h.isEmpty() ? "" : "。有更新说明");
        PUi.Setting r = new PUi.Setting(a, "", "构建套件", null).value(value);
        if (!h.isEmpty()) { r.chevron(a); r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> history(a, titleId, name, built))); }
        Icons.tile((TextView) r.view.getChildAt(0), "kit");
        return r.view;
    }

    /** What's new in the build kit: the game's versions, newest first, the one its pack was built with marked in use. Three show, the older ones on a tap */
    static void history(Activity a, String titleId, String name, String inUse) {
        java.util.List<KitNotes.Version> h = Kits.history(a, titleId);
        String now = Kits.version(a, titleId);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        PUi.add(wrap, PUi.body(a, name), 0);
        LinearLayout older = new LinearLayout(a);
        older.setOrientation(LinearLayout.VERTICAL);
        int n = 0;
        for (KitNotes.Version v : h) {
            String d = day(v.date);
            View e = version(a, v.version + (v.version.equals(inUse) ? "，使用中" : v.version.equals(now) && !inUse.isEmpty() && KitNotes.compare(inUse, now) < 0 ? ", ready" : ""),
                    (d == null ? "" : d + "，本步骤已完成 ") + "since " + v.app, v.notes, false);
            PUi.add(n++ < SHOWN ? wrap : older, e, 10);
        }
        if (n > SHOWN) {
            android.widget.Button more = PUi.button(a, n == SHOWN + 1 ? "显示更早的版本" : "显示更早的 " + (n - SHOWN) + " 个版本", PUi.Kind.QUIET, null);
            more.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> {
                more.setVisibility(View.GONE);
                older.setVisibility(View.VISIBLE);
                older.requestFocus();   // a controller goes on reading where the button was
            }));
            PUi.add(wrap, more, 4, PUi.wrap());
            older.setVisibility(View.GONE);
            older.setFocusable(true);
            wrap.addView(older, PUi.fill());
        }
        if (h.isEmpty()) PUi.add(wrap, PUi.body(a, "这个游戏的构建套件还没有历史记录。"), 10);
        PUi.sheet(a, "构建套件的新内容", wrap).setPositiveButton("关闭", null).show();
    }

    private static final int SHOWN = 3;

    /**
     * A version as What's new shows it, of a build kit or a mod kit: its number and the line below it (null: without), where it comes from, then each kind's heading
     * with its sentences, and who made it, once below the sentences of the same people
     */
    static LinearLayout version(Activity a, String title, String below, java.util.List<KitNotes.Note> notes, boolean mod) {
        LinearLayout e = new LinearLayout(a);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setBackground(PUi.round(PUi.col(a, dev.nxnative.android.R.color.bn_tint), PUi.dp(a, 16), 0, 0));
        e.setPadding(PUi.dp(a, 16), PUi.dp(a, 12), PUi.dp(a, 16), PUi.dp(a, 12));
        if (title != null) e.addView(PUi.text(a, title, 15, dev.nxnative.android.R.color.bn_text, 700), PUi.wrap());
        if (below != null) e.addView(PUi.small(a, below), PUi.wrap());
        java.util.List<KitNotes.Note> told = new java.util.ArrayList<>();
        for (KitNotes.Note n : notes) if (n.kind.equals(KitNotes.ABOUT)) PUi.add(e, PUi.text(a, n.text, 15, dev.nxnative.android.R.color.bn_text_2, 400), 3); else told.add(n);
        String kind = "";
        for (int i = 0; i < told.size(); i++) {
            KitNotes.Note n = told.get(i);
            String head = heading(n.kind, mod);
            if (!n.kind.equals(kind) && !head.isEmpty()) PUi.add(e, PUi.text(a, head, 13, dev.nxnative.android.R.color.bn_accent, 700), 8);
            kind = n.kind;
            PUi.add(e, PUi.body(a, n.text), head.isEmpty() ? 8 : 3);
            String by = KitNotes.by(n.authors);
            if (!by.isEmpty() && (i + 1 == told.size() || !told.get(i + 1).authors.equals(n.authors))) PUi.add(e, PUi.small(a, by), 3);
        }
        return e;
    }

    /** A kind's heading; "" for a kind this app does not know: its sentences stand without one */
    private static String heading(String kind, boolean mod) {
        switch (kind) {
            case KitNotes.NEW: return "新";
            case KitNotes.GAME: return "游戏版本";
            case KitNotes.FIXED: return "修复";
            case KitNotes.CHANGED: return "改变";
            case KitNotes.SHADERS: return "着色器";
            case KitNotes.NOT: return mod ? "未含" : "不再含有";
            default: return "";
        }
    }

    /** "2026-11-30" as "30 November" (this year) or "30 November 2025" */
    static String day(String iso) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(iso);
            String f = d.getYear() == java.time.LocalDate.now().getYear() ? "d MMMM" : "yyyy 年 M 月 d 日";
            return d.format(java.time.format.DateTimeFormatter.ofPattern(f, java.util.Locale.ENGLISH));
        } catch (RuntimeException e) { return null; }
    }

    /** Settings › App › Updates › Mod kits, in an APK that brings its build kits: downloads of newer mod kits, a check now, and Use a kit file… */
    static View modRow(Activity a) {
        PUi.Setting r = new PUi.Setting(a, "", "Mod 套件", null).chevron(a);
        Runnable line = () -> r.value(Kits.allowed(a) ? "更新的版本会在 Wi-Fi 下自动下载" : "关，不下载任何内容");
        line.run();
        r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> modSheet(a, line)));
        return r.view;
    }

    private static void modSheet(Activity a, Runnable changed) {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        PUi.add(wrap, PUi.body(a, "Mod 套件能把整个 Mod（比如 CTGP Deluxe）转换成你这个版本的游戏可用。应用自带一些 Mod 套件，更新的版本会下载 "
                + "只有在允许时才会下载；已安装的 Mod 只会在游戏的「Mod 与金手指」里更新它时才变化。"), 0);
        android.widget.Switch allow = new android.widget.Switch(a);
        allow.setText(PUi.joined("下载 Mod 套件", "来自 Peanuts Native 在 GitHub 上的发布。关掉就什么都不下载"));
        allow.setChecked(Kits.allowed(a));
        allow.setMinHeight(PUi.dp(a, 48));
        PUi.add(wrap, allow, 8);
        TextView state = PUi.body(a, "");
        state.setVisibility(View.GONE);
        PUi.add(wrap, state, 8);
        PUi.Setting check = new PUi.Setting(a, "", "立即检查", null).chevron(a);
        Runnable show = () -> { boolean on = Kits.allowed(a); check.view.setEnabled(on); check.view.setAlpha(on ? 1f : 0.4f); };
        Runnable look = () -> {
            state.setText("正在检查…");
            state.setVisibility(View.VISIBLE);
            android.content.Context app = a.getApplicationContext();
            new Thread(() -> {
                int before = ModKits.count(app);
                boolean ok = ModKits.refresh(app, s -> android.util.Log.i("peanuts", s));
                boolean more = ModKits.count(app) > before;
                a.runOnUiThread(() -> state.setText(!ok ? "无法下载 Mod 套件列表。本机已有的 Mod 套件保持不变。"
                        : more ? "已检查。有更新的 Mod 套件，游戏的「Mod 与金手指」里会显示。" : "已检查。没有更新的 Mod 套件。"));
            }, "mod-kits").start();
        };
        check.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> look.run()));
        show.run();
        allow.setOnCheckedChangeListener((x, on) -> {
            Haptics.play(x, Haptics.Word.CLICK);
            boolean now = Kits.allow(a, on);
            KitsAhead.schedule(a);   // off: cancels the checks
            if (now) look.run(); else state.setVisibility(View.GONE);
            show.run(); changed.run();
        });
        Icons.tile((TextView) check.view.getChildAt(0), "update");
        PUi.add(wrap, check.view, 8);
        PUi.Setting file = new PUi.Setting(a, "", "使用套件文件…", Haptics.on(Haptics.Word.TICK, v -> KitImportUi.pick(a, null)))
                .value("在另一台设备上下载的 Mod 套件").chevron(a);
        Icons.tile((TextView) file.view.getChildAt(0), "文件夹");
        PUi.add(wrap, file.view, 4);
        PUi.sheet(a, "Mod 套件", wrap).setPositiveButton("完成", null).show();
    }

    private static void sheet(Activity a, Runnable changed) {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        PUi.add(wrap, PUi.body(a, "游戏的构建套件包含它的着色器清单和修正。存在手机上时，构建可以立即开始，而且不需要联网。"
                + "Mod 套件（能把 CTGP Deluxe 这类整个 Mod 转换过来）也会一起检查。"), 0);
        android.widget.Switch allow = new android.widget.Switch(a);
        allow.setText(PUi.joined("下载构建套件", "来自 Peanuts Native 在 GitHub 上的发布。关掉就什么都不下载，游戏只能用已有的套件或套件文件来构建"));
        allow.setChecked(Kits.allowed(a));
        allow.setMinHeight(PUi.dp(a, 48));
        PUi.add(wrap, allow, 8);
        long[] every = Kits.status(a, Kits.all(a));
        String[] hints = {"游戏库里的游戏，保持最新", "全部 " + every[1] + " 个游戏，一次性 " + BuildLogBundle.size(every[3]), "构建某个游戏时才下载它的套件"};
        android.widget.RadioGroup g = new android.widget.RadioGroup(a);
        String cur = PeanutsPrefs.kitsAhead(a);
        for (int i = 0; i < MODES.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(a);
            rb.setId(View.generateViewId());
            rb.setText(PUi.joined(LABELS[i], hints[i]));
            rb.setMinHeight(PUi.dp(a, 48));
            rb.setTag(MODES[i]);
            g.addView(rb);
            if (MODES[i].equals(cur)) rb.setChecked(true);
        }
        PUi.add(wrap, g, 8);
        android.widget.Switch mobile = new android.widget.Switch(a);
        mobile.setText("使用移动数据");
        mobile.setChecked(PeanutsPrefs.kitsMobile(a));
        mobile.setMinHeight(PUi.dp(a, 48));
        PUi.add(wrap, mobile, 8);
        TextView state = PUi.body(a, "");
        PUi.add(wrap, state, 8);
        Runnable[] after = new Runnable[1];   // the dialog's end: this sheet's line and the row's
        PUi.Setting check = new PUi.Setting(a, "", "立即检查", Haptics.on(Haptics.Word.TICK, v -> { KitsAhead.now(a); download(a, after[0]); })).chevron(a);
        Runnable show = () -> {
            boolean on = Kits.allowed(a);
            Collection<String> want = KitsAhead.wanted(a);
            long[] s = Kits.status(a, want);
            state.setText(!on ? "在打开「下载构建套件」之前不会下载任何东西。" : PeanutsPrefs.kitsAhead(a).equals("构建") || s[1] == 0 ? ""
                    : s[0] == 0 ? "这 " + s[1] + " 个构建套件手机上一个都还没有。" : "手机上已有 " + s[1] + " 个构建套件中的 " + s[0] + " 个，" + BuildLogBundle.size(s[2]) + "。");
            state.setVisibility(state.length() == 0 ? View.GONE : View.VISIBLE);
            for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setEnabled(on);
            boolean ahead = on && !PeanutsPrefs.kitsAhead(a).equals("构建");   // Only when I build: nothing to download now
            mobile.setEnabled(ahead);
            check.view.setEnabled(ahead);
            check.view.setAlpha(ahead ? 1f : 0.4f);
        };
        after[0] = () -> { show.run(); changed.run(); };
        show.run();
        allow.setOnCheckedChangeListener((x, on) -> {
            Haptics.play(x, Haptics.Word.CLICK);
            if (Kits.allow(a, on)) { KitsAhead.schedule(a); KitsAhead.now(a); if (!PeanutsPrefs.kitsAhead(a).equals("构建")) download(a, after[0]); }
            else KitsAhead.schedule(a);   // off: schedule cancels the checks, and a run stops before its next kit (Kits.ahead)
            show.run(); changed.run();
        });
        g.setOnCheckedChangeListener((x, id) -> {
            View v = g.findViewById(id);
            if (v == null) return;
            Haptics.play(v, Haptics.Word.CLICK);
            PeanutsPrefs.kitsAhead(a, (String) v.getTag());
            KitsAhead.schedule(a);
            KitsAhead.now(a);
            if (v.getTag().equals("构建")) KitsAhead.stop(a); else download(a, after[0]);
            show.run(); changed.run();
        });
        mobile.setOnCheckedChangeListener((x, on) -> {
            Haptics.play(x, Haptics.Word.CLICK);
            PeanutsPrefs.kitsMobile(a, on);
            KitsAhead.schedule(a);
            KitsAhead.now(a);
            if (on) download(a, after[0]);   // off: a run goes on only on Wi-Fi from its next kit (KitsAhead's network)
            show.run(); changed.run();
        });
        Icons.tile((TextView) check.view.getChildAt(0), "update");
        PUi.add(wrap, check.view, 8);
        PUi.Setting file = new PUi.Setting(a, "", "使用套件文件…", Haptics.on(Haptics.Word.TICK, v -> KitImportUi.pick(a, show)))
                .value("在另一台设备上下载的套件，用于不联网时构建").chevron(a);
        Icons.tile((TextView) file.view.getChildAt(0), "文件夹");
        PUi.add(wrap, file.view, 4);
        if (Kits.uncheckedCount(a) > 0) {
            PUi.Setting stop = new PUi.Setting(a, "", "停止使用未校验的套件文件", null).chevron(a)
                    .value(Kits.uncheckedCount(a) == 1 ? "有 1 个游戏用它构建" : "有 " + Kits.uncheckedCount(a) + " 个游戏用它构建");
            Icons.tile((TextView) stop.view.getChildAt(0), "close");
            stop.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> { Kits.removeUnchecked(a); stop.view.setVisibility(View.GONE); show.run(); }));
            PUi.add(wrap, stop.view, 4);
        }
        PUi.sheet(a, "构建套件", wrap).setPositiveButton("完成", null).show();
        if (KitsAhead.running()) progress(a, after[0]);   // a download goes on: its dialog again, as it is now
    }

    /** The player's download (KitsAhead.start; the run going on when there is one), in its dialog; after (or null): when the dialog closes. Every tap that starts
     * kit downloads comes here (this sheet, SmallerApp's yes); the daily check and a library scan stay in the background */
    static void download(Activity a, Runnable after) {
        KitsAhead.start(a, false);
        progress(a, after);
    }

    private static android.app.AlertDialog shown;   // the download's dialog while it shows: one at a time

    /**
     * The download as it is: the kits on the phone of the kits wanted, their megabytes, the game whose kit downloads now. Hide leaves it running (Build kits
     * shows it again while it runs), Cancel stops it. At its end what came, or what stopped it and the way on. after: when it closes
     */
    private static void progress(Activity a, Runnable after) {
        if (shown != null && shown.isShowing() && shown.getWindow().getDecorView().isAttachedToWindow()) return;   // (not one of an activity Android made again)
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView head = PUi.body(a, "");
        head.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        PUi.add(box, head, 0);
        android.widget.ProgressBar bar = PUi.progress(a);
        bar.setMax(1000);
        PUi.add(box, bar, 14, PUi.fill());
        TextView amount = PUi.small(a, ""), game = PUi.small(a, "");
        PUi.add(box, amount, 8);
        PUi.add(box, game, 2);
        android.app.AlertDialog d = PUi.sheet(a, "Downloading build kits", box).setPositiveButton("收起", null).setNegativeButton("取消", null).show();
        shown = d;
        android.widget.Button yes = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE), no = d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            Kits.Tally t = KitsAhead.run();
            if (a.isDestroyed() || t == null) { KitsAhead.unlisten(fill[0]); return; }
            boolean on = t.end == null;
            d.setTitle(on ? "正在下载构建套件" : "构建套件");
            amount.setVisibility(on && t.of > 0 ? View.VISIBLE : View.GONE);
            game.setVisibility(on && t.now != null ? View.VISIBLE : View.GONE);
            bar.setIndeterminate(on && t.of == 0);
            bar.setProgress(t.permille());
            bar.setVisibility(on || t.end != Kits.Tally.End.OFF && t.of > 0 ? View.VISIBLE : View.GONE);
            if (on) {
                head.setText(t.stop ? "正在停止。" : t.of == 0 ? "正在检查缺少哪些构建套件。" : t.have + " / 共 " + t.of + " 个构建套件已在本机");
                amount.setText(BuildLogBundle.size(t.bytes()) + " / 共 " + BuildLogBundle.size(t.ofBytes));
                if (t.now != null) game.setText("正在下载 " + Upstream.profiles().getOrDefault(t.now, t.now));
                button(yes, "收起", d::dismiss);
                button(no, "取消", t.stop ? null : () -> { KitsAhead.stop(a); fill[0].run(); });
            } else {
                long[] s = t.of > 0 ? new long[] {t.have, t.of, t.haveBytes, t.ofBytes} : Kits.status(a, KitsAhead.wanted(a));
                String here = s[0] + " / 共 " + s[1] + " 个构建套件已在本机。";
                Runnable again = () -> { KitsAhead.start(a, false); fill[0].run(); };
                switch (t.end) {
                    case ALL:
                        head.setText(s[1] == 0 ? "你的游戏目前都没有需要下载的构建套件。" : "全部 " + s[1] + " 个构建套件都已在本机（" + BuildLogBundle.size(s[2]) + "）。");
                        button(yes, "完成", d::dismiss); button(no, null, null);
                        break;
                    case METERED:
                        head.setText("没有 Wi-Fi，且「使用移动数据」已关闭，因此构建套件在等 Wi-Fi。 " + here);
                        button(yes, "这次使用移动数据", () -> { KitsAhead.start(a, true); fill[0].run(); });
                        button(no, "等 Wi-Fi", () -> { KitsAhead.now(a); d.dismiss(); });
                        break;
                    case OFFLINE:
                        head.setText("无法连接 GitHub，因此没有继续下载。请检查网络后重试。 " + here);
                        button(yes, "重试", again); button(no, "关闭", d::dismiss);
                        break;
                    case STOPPED:
                        head.setText("Stopped. " + here + " The one that was downloading was not kept.");
                        button(yes, "继续", again); button(no, "关闭", d::dismiss);
                        break;
                    case OFF:
                        head.setText("Download build kits is off, so nothing is downloaded.");
                        button(yes, "关闭", d::dismiss); button(no, null, null);
                        break;
                    default:
                        head.setText((t.failed == 1 ? "1 build kit" : t.failed + " build kits") + " could not be downloaded. " + here);
                        button(yes, "重试", again); button(no, "关闭", d::dismiss);
                        break;
                }
            }
            View f = d.getCurrentFocus();
            if (f == null || !f.isShown() || !f.isEnabled()) yes.requestFocus();   // a controller keeps a button to press
        };
        KitsAhead.listen(fill[0]);
        d.setOnDismissListener(x -> { KitsAhead.unlisten(fill[0]); if (shown == d) shown = null; if (after != null) after.run(); });
        fill[0].run();
    }

    /** One of the dialog's buttons as the state wants it: its word and what it does; label null: hidden, r null: shown, not pressable */
    private static void button(android.widget.Button b, String label, Runnable r) {
        b.setVisibility(label == null ? View.GONE : View.VISIBLE);
        if (label != null) b.setText(label);
        b.setEnabled(r != null);
        b.setOnClickListener(r == null ? null : Haptics.on(Haptics.Word.TICK, v -> r.run()));
    }
}
