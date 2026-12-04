package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.nxnative.android.R;

/**
 * Settings › About: a Segmented at its top right, Overview, Games, Credits and Licenses.
 * <ul>
 * <li>Overview: the app's badge, its name and version (the build tag below, to copy), what it is, Check for updates and two links; beside it Peanuts
 * cracked, the app's own peanut cracked open (CrackedPeanut) over the count.</li>
 * <li>Games: the games this version includes (the game catalog, peanuts/games.json, copied into the app as a raw resource), All, the ones new in this
 * version and the ones with a companion, each a card with its letter, name, version and tag; a 查找 chip's query (PEANUTS) narrows every group at once:
 * a game matches when every word of it is in its name, its original (English) name or its title ID.</li>
 * <li>Credits: the makers of the three projects, and up to ten contributors, the rest behind Everyone on GitHub (AboutData).</li>
 * <li>Licenses: what Peanuts Native is built on and what it carries, each opening its page or notice.</li>
 * </ul>
 * The tab and the Games filter are kept while the app runs. Upstream's own About card (its build tag, "Bananas Popped" and list of games) is left out:
 * its three things are here.
 */
final class AboutPage {
    private AboutPage() {}

    static final String[] TABS = {"概览", "游戏", "制作人员", "许可证"};
    private static int tab, filter;
    private static String find = "";   // the Games tab's 查找 query: kept like tab and filter, until 清空 or a new Find

    /** The About section's page below its top: the tabs and the one picked. update and faq press the App and Help rows' own actions */
    static void fill(Activity a, LinearLayout col, boolean wide, CharSequence buildTag, Runnable update, Runnable faq) {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        PUi.Segmented seg = new PUi.Segmented(a, TABS, tab, i -> {
            tab = i;
            Haptics.play(col, Haptics.Word.CLICK);
            render(a, body, wide, buildTag, update, faq);
            Motion.enterPage(body, 0);
        });
        LinearLayout.LayoutParams sp = wide ? new LinearLayout.LayoutParams(PUi.dp(a, 380), ViewGroup.LayoutParams.WRAP_CONTENT) : PUi.fill();
        if (wide) sp.gravity = Gravity.END;
        PUi.add(col, seg, wide ? 4 : 12, sp);
        PUi.add(col, body, 14);
        render(a, body, wide, buildTag, update, faq);
    }

    private static void render(Activity a, LinearLayout body, boolean wide, CharSequence buildTag, Runnable update, Runnable faq) {
        body.removeAllViews();
        switch (tab) {
            case 1: games(a, body, wide); break;
            case 2: credits(a, body, wide); break;
            case 3: licenses(a, body, wide); break;
            default: overview(a, body, wide, buildTag, update, faq);
        }
        View first = SettingsPage.firstClickable(body);   // a controller: right from the sidebar, or down from the tabs, lands here (Overview: Check for updates)
        if (first == null) return;
        first.setFocusedByDefault(true);
        if (first.getId() == View.NO_ID) first.setId(View.generateViewId());
        ViewGroup col = body.getParent() instanceof ViewGroup ? (ViewGroup) body.getParent() : null;   // the tabs: down goes here (the page's ScrollView
        if (col != null) for (int i = 0; i < col.getChildCount(); i++) {                             // moves the focus by its own search, nearest first)
            if (!(col.getChildAt(i) instanceof PUi.Segmented)) continue;
            ViewGroup seg = (ViewGroup) col.getChildAt(i);
            for (int k = 0; k < seg.getChildCount(); k++) seg.getChildAt(k).setNextFocusDownId(first.getId());
        }
    }

    // ---- Overview ----

    private static void overview(Activity a, LinearLayout body, boolean wide, CharSequence buildTag, Runnable update, Runnable faq) {
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = PUi.row(a);
        top.addView(Themes.badge(a, 68));
        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(PUi.dp(a, 14), 0, 0, 0);
        names.addView(PUi.text(a, "Peanuts Native", 24, R.color.bn_text, 800));
        String id = dev.nxnative.android.BuildConfig.NX_PEANUTS_ID;
        if (!id.isEmpty()) PUi.add(names, PUi.text(a, id, 15, R.color.bn_text_2, 600), 2);
        top.addView(names, PUi.weight());
        info.addView(top);
        if (buildTag != null && buildTag.length() > 0 && !buildTag.toString().equals(id)) {   // which build this is, to copy into a report (every log starts with it)
            TextView tag = PUi.chip(a, buildTag);
            tag.setTextIsSelectable(true);
            PUi.add(info, tag, 10, PUi.wrap());
        }
        TextView what = PUi.body(a, "在这台设备上原生游玩你自己的 Switch 游戏。");
        what.setLineSpacing(0, 1.3f);
        PUi.add(info, what, 12);
        Flow buttons = new Flow(a, PUi.dp(a, 8));
        buttons.addView(PUi.button(a, "检查更新", PUi.Kind.PRIMARY, v -> update.run()));
        buttons.addView(PUi.button(a, "GitHub", PUi.Kind.TONAL, v -> open(a, AboutData.REPO)));
        buttons.addView(PUi.button(a, "常见问答", PUi.Kind.TONAL, v -> faq.run()));
        PUi.add(info, buttons, 14);
        View cracked = crackedCard(a, wide);
        if (wide) {
            LinearLayout row = PUi.row(a);
            row.setGravity(Gravity.TOP);
            row.addView(info, PUi.weight());
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(PUi.dp(a, 200), ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.setMarginStart(PUi.dp(a, 14));
            row.addView(cracked, cp);
            body.addView(row, PUi.fill());
        } else {
            body.addView(info, PUi.fill());
            PUi.add(body, cracked, 16);
        }
    }

    /** Peanuts cracked: the peanut, open, in a round tile; the count under it, kept up to date while it shows */
    private static View crackedCard(Activity a, boolean wide) {
        LinearLayout card = PUi.card(a);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = PUi.dp(a, 16);
        card.setPadding(p, p, p, p);
        FrameLayout disc = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(PUi.col(a, R.color.bn_tint));
        disc.setBackground(g);
        disc.addView(new CrackedPeanut(a), new FrameLayout.LayoutParams(PUi.dp(a, 112), PUi.dp(a, 112), Gravity.CENTER));
        card.addView(disc, new LinearLayout.LayoutParams(PUi.dp(a, 120), PUi.dp(a, 120)));
        TextView count = PUi.text(a, number(Cracked.total(a)), 30, R.color.bn_text, 800);
        count.setFontFeatureSettings("tnum");
        count.setGravity(Gravity.CENTER);
        PUi.add(card, count, 6, PUi.wrap());
        TextView label = PUi.text(a, "敲碎的花生", 15, R.color.bn_text, 700);
        label.setGravity(Gravity.CENTER);
        PUi.add(card, label, 0, PUi.wrap());
        card.setContentDescription(number(Cracked.total(a)) + " 颗花生已敲碎");
        Runnable update = () -> { long n = Cracked.total(a); count.setText(number(n)); card.setContentDescription(number(n) + " 颗花生已敲碎"); };
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { Cracked.listen(a, update); update.run(); Cracked.settle(a); }
            @Override public void onViewDetachedFromWindow(View v) { Cracked.unlisten(update); }
        });
        return card;
    }

    static String number(long n) { return java.text.NumberFormat.getIntegerInstance().format(n); }

    // ---- Games ----

    /** A game of the catalog: its name, the newest version this app builds, whether it came in this version, whether it has a companion */
    private static final class Game {
        String name = "", en = "", titleId = "", version = "";
        boolean isNew, companion;
    }

    private static String appVersion = "";

    /** PEANUTS: the bundled posters (assets/covers/&lt;title ID&gt;.webp, 200 px), decoded once each and kept while the app runs: 153 of them are about 24 MB, the cache lets go of the oldest past 24 MB */
    private static final LruCache<String, Bitmap> COVER_CACHE = new LruCache<String, Bitmap>(24 << 20) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount(); }
    };

    /**
     * PEANUTS: a catalog card's picture. A game on this device shows the cover Home shows (files/icons, or the player's own picture: Library's icons);
     * any other game shows the poster bundled with the APK (tinfoil.media's icons of the supported titles, assets/covers); without either, the letter tile stays.
     */
    private static Bitmap coverOf(Context c, String titleId) {
        if (titleId == null || titleId.isEmpty()) return null;
        Bitmap own = Library.iconNow(titleId);
        if (own != null) return own;
        String key = titleId.toUpperCase(Locale.ROOT);
        Bitmap b = COVER_CACHE.get(key);
        if (b != null) return b;
        try (InputStream in = c.getAssets().open("covers/" + key + ".webp")) {
            b = BitmapFactory.decodeStream(in);
        } catch (IOException | RuntimeException e) {
            b = null;   // no bundled poster of this title: the card keeps its letter
        }
        if (b != null) COVER_CACHE.put(key, b);
        return b;
    }

    private static List<Game> catalog(Context c) {
        List<Game> out = new ArrayList<>();
        int id = c.getResources().getIdentifier("peanuts_games", "raw", c.getPackageName());
        if (id == 0) return out;
        try (InputStream in = c.getResources().openRawResource(id)) {
            JSONObject j = new JSONObject(new String(dev.nxnative.android.Streams.readAll(in), StandardCharsets.UTF_8));
            appVersion = j.optString("app_version", "");
            JSONArray games = j.getJSONArray("games");
            for (int i = 0; i < games.length(); i++) {
                JSONObject g = games.getJSONObject(i);
                Game x = new Game();
                x.name = dev.peanuts.GameNames.of(g.optString("title_id", ""), g.optString("name", g.optString("title_id")));
                x.en = g.optString("name", "");   // the catalog's original name: 查找 finds a game by it too, whether or not GameNames maps it
                x.titleId = g.optString("title_id", "");
                JSONArray b = g.optJSONArray("builds");
                if (b != null && b.length() > 0) x.version = b.getJSONObject(0).optString("display", b.getJSONObject(0).optString("version", ""));
                x.isNew = !appVersion.isEmpty() && appVersion.equals(g.optString("since", ""));
                x.companion = g.optBoolean("companion", false);
                out.add(x);
            }
        } catch (Exception e) {
            android.util.Log.w("peanuts", "about: the game catalog is not readable: " + e);
        }
        return out;
    }

    /** The Games tab: the filter chips at the left, a search box pinned at the bar's right end (PEANUTS); typing narrows every group at once */
    private static void games(Activity a, LinearLayout body, boolean wide) {
        List<Game> base = catalog(a);
        if (base.isEmpty()) { body.addView(PUi.small(a, "此版本不含游戏列表。")); return; }
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        String[] labels = {"全部", "新增于 " + appVersion, "含副屏伴侣"};
        List<TextView> chipViews = new ArrayList<>();
        Runnable refill = () -> {   // the one place the query turns into lists: chips' texts and counts, their on/off style, and the grid
            List<Game> all = searched(base);
            List<Game> fresh = new ArrayList<>(), comp = new ArrayList<>();
            for (Game g : all) { if (g.isNew) fresh.add(g); if (g.companion) comp.add(g); }
            int[] counts = {all.size(), fresh.size(), comp.size()};
            for (TextView t : chipViews) {
                int k = (Integer) t.getTag();
                t.setText(labels[k] + "  " + counts[k]);
                t.setVisibility(k > 0 && counts[k] == 0 ? View.GONE : View.VISIBLE);   // an empty group stands down until the query lets it in again
            }
            if (filter > 0 && counts[filter] == 0) filter = 0;
            for (TextView t : chipViews) styleChip(a, t, ((Integer) t.getTag()) == filter);
            grid.removeAllViews();
            if (all.isEmpty()) grid.addView(PUi.small(a, "没有名字或标题 ID 含「" + find + "」的游戏。"));
            else grid(a, grid, wide, filter == 1 ? fresh : filter == 2 ? comp : all);
        };
        LinearLayout bar = new LinearLayout(a);   // the chips at the left, the search box at its right end
        bar.setOrientation(LinearLayout.HORIZONTAL);
        Flow chips = new Flow(a, PUi.dp(a, 8));
        bar.addView(chips, PUi.weight());
        for (int i = 0; i < labels.length; i++) {
            int k = i;
            TextView chip = filterChip(a, labels[i], 0);
            chip.setOnClickListener(v -> {
                if (filter == k) return;
                filter = k;
                Haptics.play(v, Haptics.Word.CLICK);
                refill.run();
                Motion.enterPage(grid, 0);
            });
            chip.setTag(k);
            chipViews.add(chip);
            chips.addView(chip);
        }
        LinearLayout box = searchBox(a, refill);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(PUi.dp(a, 220), PUi.dp(a, 40));
        bp.leftMargin = PUi.dp(a, 8);
        bar.addView(box, bp);
        body.addView(bar, PUi.fill());
        PUi.add(body, grid, 12);
        refill.run();
    }

    /** The 查找 query's matches: every word of it (a blank query has none) in a game's name, its original name or its title ID, case-insensitive (SettingsSearch's rule) */
    private static List<Game> searched(List<Game> in) {
        String[] w = SettingsSearch.words(find);
        if (w.length == 0) return in;
        List<Game> out = new ArrayList<>();
        for (Game g : in) if (SettingsSearch.matches(g.name + " " + g.en + " " + g.titleId, w)) out.add(g);
        return out;
    }

    /** The search box: a magnifying glass, the one-line query, a ✕ once there is one; every keystroke refills the tab (refill) */
    private static LinearLayout searchBox(Activity a, Runnable refill) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, 20), PUi.col(a, R.color.bn_card_stroke), PUi.dp(a, 1)));
        box.setPadding(PUi.dp(a, 12), 0, PUi.dp(a, 6), 0);
        ImageView glass = new ImageView(a);
        glass.setImageResource(R.drawable.ic_search);
        glass.setColorFilter(PUi.col(a, R.color.bn_text_2));
        glass.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(glass, new LinearLayout.LayoutParams(PUi.dp(a, 18), PUi.dp(a, 18)));
        EditText e = new EditText(a);
        e.setHint("查找游戏");
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT);   // without one a programmatic EditText shows no keyboard and takes no letters (the pad's keys were all the page let through)
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.setBackground(null);   // the box is the field's frame: none of EditText's underline
        e.setTextColor(PUi.col(a, R.color.bn_text));
        e.setHintTextColor(PUi.col(a, R.color.bn_text_2));
        e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14);
        e.setText(find);
        e.setSelection(find.length());
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        ep.leftMargin = PUi.dp(a, 6);
        ep.rightMargin = PUi.dp(a, 2);
        box.addView(e, ep);
        ImageView clear = new ImageView(a);
        clear.setImageResource(R.drawable.ic_close);
        clear.setColorFilter(PUi.col(a, R.color.bn_text_2));
        clear.setPadding(PUi.dp(a, 7), PUi.dp(a, 7), PUi.dp(a, 7), PUi.dp(a, 7));
        clear.setVisibility(find.isEmpty() ? View.GONE : View.VISIBLE);
        clear.setContentDescription("清空查找");
        clear.setOnClickListener(v -> e.setText(""));
        box.addView(clear, new LinearLayout.LayoutParams(PUi.dp(a, 30), PUi.dp(a, 30)));
        e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int b, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int b, int c, int d) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                String q = s.toString().trim();
                if (q.equals(find)) return;
                find = q;
                clear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                refill.run();
            }
        });
        return box;
    }

    private static TextView filterChip(Activity a, String label, int count) {
        TextView t = PUi.text(a, count < 0 ? label : label + "  " + count, 14, R.color.bn_text, 700);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(PUi.dp(a, 40));
        t.setPadding(PUi.dp(a, 14), 0, PUi.dp(a, 14), 0);
        t.setClickable(true);
        t.setFocusable(true);
        t.setContentDescription(label + "，" + count + " 款游戏");
        return t;
    }

    private static void styleChip(Activity a, TextView t, boolean on) {
        t.setBackground(on ? PUi.round(PUi.col(a, R.color.bn_banana), PUi.dp(a, 14), 0, 0) : PUi.ripple(a, PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, 14), 0, 0)));
        t.setTextColor(PUi.col(a, on ? R.color.bn_on_banana : R.color.bn_text));
        t.setSelected(on);
    }

    /** The cards, as many side by side as fit at about 220 dp each */
    private static void grid(Activity a, LinearLayout grid, boolean wide, List<Game> games) {
        grid.removeAllViews();
        int avail = SettingsPage.paneDp(a);
        int cols = Math.max(1, Math.min(3, avail / 220));
        LinearLayout row = null;
        for (int i = 0; i < games.size(); i++) {
            if (i % cols == 0) { row = PUi.row(a); row.setGravity(Gravity.TOP); PUi.add(grid, row, i == 0 ? 0 : 8); }
            LinearLayout.LayoutParams lp = PUi.weight();
            if (i % cols > 0) lp.setMarginStart(PUi.dp(a, 8));
            row.addView(gameCard(a, games.get(i)), lp);
        }
        if (row != null) for (int k = games.size() % cols; k > 0 && k < cols; k++) {   // the last row's empty places keep the cards' width
            LinearLayout.LayoutParams lp = PUi.weight();
            lp.setMarginStart(PUi.dp(a, 8));
            row.addView(new View(a), lp);
        }
    }

    private static View gameCard(Activity a, Game g) {
        LinearLayout card = PUi.card(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int p = PUi.dp(a, 8);
        card.setPadding(p, p, p, p);
        TextView tile = PUi.tile(a, g.name, 64);
        Bitmap cover = coverOf(a, g.titleId);   // PEANUTS: the device's own cover, else the bundled poster, else the letter
        if (cover != null) PUi.tileIcon(tile, cover);
        card.addView(tile);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(PUi.dp(a, 10), 0, 0, 0);
        TextView name = PUi.text(a, g.name, 14, R.color.bn_text, 600);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        LinearLayout line = PUi.row(a);
        if (!g.version.isEmpty()) {
            TextView v = PUi.text(a, g.version, 12, R.color.bn_text_2, 400);
            v.setFontFeatureSettings("tnum");
            v.setSingleLine(true);
            v.setEllipsize(TextUtils.TruncateAt.MIDDLE);   // a long version never pushes the rest out of the card
            line.addView(v, PUi.weight());
        }
        String tag = g.isNew ? "新增于 " + appVersion : g.companion ? "副屏伴侣" : null;
        if (tag != null) {
            TextView t = PUi.text(a, tag, 11, R.color.bn_text_2, 600);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setBackground(PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, 999), 0, 0));
            t.setPadding(PUi.dp(a, 8), PUi.dp(a, 2), PUi.dp(a, 8), PUi.dp(a, 2));
            LinearLayout.LayoutParams tp = PUi.wrap();
            if (line.getChildCount() > 0) tp.setMarginStart(PUi.dp(a, 6));
            line.addView(t, tp);
        }
        if (line.getChildCount() > 0) PUi.add(col, line, 3);
        if (!g.titleId.isEmpty()) {   // the title ID, to check the downloaded game is the version this app supports: its own line, never cut off
            TextView t = PUi.text(a, g.titleId, 11, R.color.bn_text_2, 400);
            t.setFontFeatureSettings("tnum");
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            PUi.add(col, t, line.getChildCount() > 0 ? 2 : 3);
        }
        card.addView(col, PUi.weight());
        card.setOnClickListener(v -> detail(a, g));   // PEANUTS: the card opens the game's detail sheet
        return card;
    }

    /** PEANUTS: the bundled game write-up (assets/covers/info.json): genre, the intro paragraph and the feature bullets */
    private static Map<String, JSONObject> INTROS;

    private static JSONObject intro(Context c, String titleId) {
        if (INTROS == null) {
            Map<String, JSONObject> m = new HashMap<>();
            try (InputStream in = c.getAssets().open("covers/info.json")) {
                java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) buf.write(b, 0, n);
                JSONObject o = new JSONObject(buf.toString("UTF-8"));
                for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                    String k = it.next();
                    m.put(k, o.getJSONObject(k));
                }
            } catch (Exception e) {
                // no write-ups bundled or unparsable: the detail sheet just omits them
            }
            INTROS = m;
        }
        return INTROS.get(titleId == null ? "" : titleId.toUpperCase(Locale.ROOT));
    }

    /** PEANUTS: the big poster of the detail sheet (assets/coversbig, 512 px), falling back to the small one; null when this title has none */
    private static Bitmap bigPoster(Context c, String titleId) {
        if (titleId == null || titleId.isEmpty()) return null;
        String key = titleId.toUpperCase(Locale.ROOT);
        for (String dir : new String[]{"coversbig", "covers"}) {
            try (InputStream in = c.getAssets().open(dir + "/" + key + ".webp")) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null) return b;
            } catch (IOException | RuntimeException e) {
                // try the next size, then give up
            }
        }
        return null;
    }

    /** PEANUTS: a cheap blur (downscale then upscale with filtering): the hero's backdrop, so a 256 px poster can fill the width without reading as a stretched icon */
    private static Bitmap soft(Bitmap src) {
        int w = Math.max(1, src.getWidth() / 12), h = Math.max(1, src.getHeight() / 12);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        Bitmap out = Bitmap.createScaledBitmap(small, src.getWidth(), src.getHeight(), true);
        if (small != out) small.recycle();
        return out;
    }

    /**
     * PEANUTS: the game's page, laid out like a store page: a blurred key art with the sharp poster over it,
     * the title at the art's foot, then the genre chip, the intro paragraph, the feature bullets and the title ID.
     */
    private static void detail(Activity a, Game g) {
        JSONObject info = intro(a, g.titleId);
        Bitmap big = bigPoster(a, g.titleId);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(PUi.col(a, R.color.bn_card));

        // ---- key art: the blurred copy fills the band, the sharp poster sits on it ----
        FrameLayout hero = new FrameLayout(a);
        hero.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, PUi.dp(a, 296)));
        if (big != null) {
            ImageView bg = new ImageView(a);
            bg.setImageBitmap(soft(big));
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            hero.addView(bg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View scrim = new View(a);   // darker towards the bottom, so the sharp poster and the white title stand out
            scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                    new int[]{0xF0000000, 0xB3000000, 0x4D000000}));
            hero.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            ImageView art = new ImageView(a);
            art.setImageBitmap(big);
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            art.setClipToOutline(true);
            art.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), PUi.dp(a, 14)); }
            });
            art.setElevation(PUi.dp(a, 8));
            int side = PUi.dp(a, 150);
            FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(side, side);
            ap.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
            ap.topMargin = PUi.dp(a, 20);
            hero.addView(art, ap);
        } else {   // no art: the letter block a little higher, on the tint
            View tint = new View(a);
            tint.setBackgroundColor(PUi.col(a, R.color.bn_tint));
            hero.addView(tint, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            TextView tile = PUi.tile(a, g.name, 112);
            FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(PUi.dp(a, 112), PUi.dp(a, 112));
            tp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
            tp.topMargin = PUi.dp(a, 30);
            hero.addView(tile, tp);
        }

        LinearLayout cap = new LinearLayout(a);
        cap.setOrientation(LinearLayout.VERTICAL);
        cap.setPadding(PUi.dp(a, 18), 0, PUi.dp(a, 18), PUi.dp(a, 14));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.gravity = Gravity.BOTTOM;
        hero.addView(cap, cp);

        boolean onArt = big != null;   // white on the darkened art, the normal ink on the plain tint
        int ink = onArt ? 0xFFFFFFFF : PUi.col(a, R.color.bn_text);
        int ink2 = onArt ? 0xD9FFFFFF : PUi.col(a, R.color.bn_text_2);
        String genre = info != null ? info.optString("g") : "";
        if (!genre.isEmpty()) {
            TextView gc = PUi.text(a, genre, 11, R.color.bn_text, 600);
            gc.setLetterSpacing(0.04f);
            gc.setBackground(PUi.round(onArt ? 0xCCFFFFFF : PUi.col(a, R.color.bn_tint), PUi.dp(a, 999), 0, 0));
            gc.setPadding(PUi.dp(a, 9), PUi.dp(a, 3), PUi.dp(a, 9), PUi.dp(a, 3));
            LinearLayout.LayoutParams gp = PUi.wrap();
            cap.addView(gc, gp);
        }
        TextView name = PUi.text(a, g.name, 22, R.color.bn_text, 700);
        name.setTextColor(ink);
        if (onArt) name.setShadowLayer(PUi.dp(a, 8), 0, PUi.dp(a, 1), 0x99000000);
        PUi.add(cap, name, genre.isEmpty() ? 0 : 6);

        StringBuilder meta = new StringBuilder();
        if (!g.version.isEmpty()) meta.append("版本 ").append(g.version);
        // PEANUTS: the title ID belongs here, beside the version, not at the foot of the page under the share row — it reads as part of what this game is
        // (its identity and its version), and the owner asked for exactly that. A long tap copies it, as the foot line did.
        boolean hasId = !g.titleId.isEmpty();
        if (hasId) meta.append(meta.length() > 0 ? "  ·  " : "").append("ID ").append(g.titleId);
        if (g.isNew) meta.append(meta.length() > 0 ? "  ·  " : "").append("新增于 ").append(appVersion);
        if (g.companion) meta.append(meta.length() > 0 ? "  ·  " : "").append("副屏伴侣");
        if (meta.length() > 0) {
            TextView m = PUi.text(a, meta.toString(), 12, R.color.bn_text, 600);
            m.setTextColor(ink2);
            if (onArt) m.setShadowLayer(PUi.dp(a, 6), 0, PUi.dp(a, 1), 0x99000000);
            m.setFontFeatureSettings("tnum");
            if (hasId) {
                m.setTextIsSelectable(true);
                m.setOnLongClickListener(v -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("title ID", g.titleId));
                    Toast.makeText(a, "已复制 " + g.titleId, Toast.LENGTH_SHORT).show();
                    return true;
                });
            }
            PUi.add(cap, m, 4);
        }
        col.addView(hero);

        // ---- the write-up ----
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = PUi.dp(a, 20);
        body.setPadding(p, PUi.dp(a, 18), p, PUi.dp(a, 20));

        String d = info != null ? info.optString("d") : "";
        if (!d.isEmpty()) {
            PUi.add(body, PUi.section(a, "游戏介绍"), 0);
            TextView t = PUi.text(a, d, 15, R.color.bn_text, 400);
            t.setLineSpacing(PUi.dp(a, 6), 1.02f);
            PUi.add(body, t, 8);
        }
        JSONArray feats = info != null ? info.optJSONArray("f") : null;
        if (feats != null && feats.length() > 0) {
            PUi.add(body, PUi.section(a, "玩法特色"), d.isEmpty() ? 0 : 20);
            for (int i = 0; i < feats.length(); i++) {
                LinearLayout row = PUi.row(a);
                row.setGravity(Gravity.TOP);
                TextView dot = PUi.text(a, "•", 15, R.color.bn_text_2, 700);
                row.addView(dot, PUi.wrap());
                TextView ft = PUi.text(a, feats.optString(i), 14, R.color.bn_text, 400);
                ft.setLineSpacing(PUi.dp(a, 3), 1f);
                LinearLayout.LayoutParams fp = PUi.weight();
                fp.setMarginStart(PUi.dp(a, 9));
                row.addView(ft, fp);
                PUi.add(body, row, i == 0 ? 9 : 7);
            }
        }
        if (hasId) {
            PUi.add(body, PUi.divider(a), 18);
            // PEANUTS: the game's own 夸克 share page (QuarkShares, assets/quark.json), one per title: a row that opens the browser, and Copy for the
            // players who want the address in a chat. A game without one shows no row at all, rather than an empty "没有地址" line on most cards.
            // The title ID itself no longer has a line down here: it reads beside the version, at the foot of the key art (above).
            String share = QuarkShares.of(a, g.titleId);
            if (share != null) {
                PUi.add(body, PUi.section(a, "夸克网盘分享"), 0);
                LinearLayout shareRow = PUi.row(a);
                TextView addr = PUi.text(a, share, 13, R.color.bn_accent, 500);
                addr.setSingleLine(true);
                addr.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                shareRow.addView(addr, PUi.weight());
                Button copy = PUi.button(a, "复制", PUi.Kind.QUIET, v -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("夸克分享", share));
                    Toast.makeText(a, "已复制分享地址", Toast.LENGTH_SHORT).show();
                });
                LinearLayout.LayoutParams cl = PUi.wrap();
                cl.setMarginStart(PUi.dp(a, 8));
                shareRow.addView(copy, cl);
                Button openIt = PUi.button(a, "打开", PUi.Kind.TONAL, v -> open(a, share));
                LinearLayout.LayoutParams ol2 = PUi.wrap();
                ol2.setMarginStart(PUi.dp(a, 8));
                shareRow.addView(openIt, ol2);
                shareRow.setPadding(PUi.dp(a, 10), PUi.dp(a, 6), PUi.dp(a, 10), PUi.dp(a, 6));
                shareRow.setBackground(PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, 12), 0, 0));
                PUi.add(body, shareRow, 10);
            }
        }
        col.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sc = new ScrollView(a);
        sc.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(a).setView(sc).setPositiveButton("关闭", null).show();
    }

    // ---- Credits ----

    private static void credits(Activity a, LinearLayout body, boolean wide) {
        LinearLayout made = section(a, "制作人员");
        for (String[] m : AboutData.MADE_BY) made.addView(linkRow(a, m[0], m[1], null, m[2], initial(a, m[0], 36, 11)));
        LinearLayout people = section(a, "贡献者");
        Flow names = new Flow(a, PUi.dp(a, 8));
        for (String c : AboutData.CONTRIBUTED) names.addView(person(a, c));
        LinearLayout pad = new LinearLayout(a);
        pad.setOrientation(LinearLayout.VERTICAL);
        int p = PUi.dp(a, 8);
        pad.setPadding(p, PUi.dp(a, 4), p, p);
        pad.addView(names, PUi.fill());
        TextView everyone = PUi.button(a, "GitHub 上的所有贡献者", PUi.Kind.QUIET, v -> open(a, AboutData.CONTRIBUTORS));
        everyone.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, Icons.get(a, "external", Icons.Ink.NORMAL), null);
        everyone.setCompoundDrawablePadding(PUi.dp(a, 6));
        PUi.add(pad, everyone, 8, PUi.wrap());
        TextView thanks = PUi.small(a, "感谢所有在自己的设备上测试游戏并反馈所见的人。");
        PUi.add(pad, thanks, 6);
        people.addView(pad);
        pair(a, body, wide, made, people);
    }

    /** A contributor: the round initial and the name, on the tint; opens their GitHub page */
    private static View person(Activity a, String name) {
        LinearLayout v = PUi.row(a);
        v.setPadding(PUi.dp(a, 4), PUi.dp(a, 4), PUi.dp(a, 12), PUi.dp(a, 4));
        v.setBackground(PUi.ripple(a, PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, 999), 0, 0)));
        TextView i = initial(a, name, 28, 999);
        i.setBackground(PUi.round(PUi.col(a, R.color.bn_card), PUi.dp(a, 999), 0, 0));
        v.addView(i);
        TextView n = PUi.text(a, name, 13, R.color.bn_text, 600);
        LinearLayout.LayoutParams lp = PUi.wrap();
        lp.setMarginStart(PUi.dp(a, 8));
        v.addView(n, lp);
        v.setClickable(true);
        v.setFocusable(true);
        v.setContentDescription(name + "，GitHub");
        v.setOnClickListener(x -> { Haptics.play(x, Haptics.Word.TICK); open(a, "https://github.com/" + name); });
        return v;
    }

    private static TextView initial(Activity a, String name, int sizeDp, int radiusDp) {
        TextView t = PUi.text(a, name.substring(0, 1).toUpperCase(java.util.Locale.ROOT), sizeDp * 0.44f, R.color.bn_accent, 800);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setBackground(PUi.round(PUi.col(a, R.color.bn_tint), PUi.dp(a, radiusDp), 0, 0));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        t.setLayoutParams(new LinearLayout.LayoutParams(PUi.dp(a, sizeDp), PUi.dp(a, sizeDp)));
        return t;
    }

    // ---- Licenses ----

    private static void licenses(Activity a, LinearLayout body, boolean wide) {
        LinearLayout built = section(a, "构建基础");
        for (String[] l : AboutData.BUILT_ON) built.addView(linkRow(a, l[0], l[1], l[2], l[3], null));
        LinearLayout third = section(a, "内置组件");
        for (String[] l : AboutData.THIRD_PARTY) third.addView(linkRow(a, l[0], l[1], l[2], l[3], null));
        pair(a, body, wide, built, third);
    }

    // ---- Pieces ----

    /** A card with its label inside at the top (Made by, Contributors, Built on, In this app) */
    private static LinearLayout section(Activity a, String label) {
        LinearLayout card = PUi.listCard(a);
        TextView l = PUi.section(a, label);
        l.setPadding(PUi.dp(a, 10), PUi.dp(a, 6), 0, PUi.dp(a, 4));
        card.addView(l);
        return card;
    }

    /** Two cards side by side on a wide window, one under the other on a phone */
    private static void pair(Activity a, LinearLayout body, boolean wide, View first, View second) {
        if (!wide) { body.addView(first, PUi.fill()); PUi.add(body, second, 12); return; }
        LinearLayout row = PUi.row(a);
        row.setGravity(Gravity.TOP);
        row.addView(first, PUi.weight());
        LinearLayout.LayoutParams lp = PUi.weight();
        lp.setMarginStart(PUi.dp(a, 10));
        row.addView(second, lp);
        body.addView(row, PUi.fill());
    }

    /** A row that opens a page: optional leading tile, the title over its line, an optional license pill, the "opens outside" mark */
    private static View linkRow(Activity a, String title, String line, String pill, String url, View lead) {
        LinearLayout r = PUi.row(a);
        r.setMinimumHeight(PUi.dp(a, 48));
        r.setPadding(PUi.dp(a, 10), PUi.dp(a, 6), PUi.dp(a, 10), PUi.dp(a, 6));
        r.setBackground(PUi.ripple(a, PUi.round(Color.TRANSPARENT, PUi.dp(a, 12), 0, 0)));
        if (lead != null) r.addView(lead);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(PUi.dp(a, lead != null ? 12 : 4), 0, PUi.dp(a, 8), 0);
        col.addView(PUi.text(a, title, 15, R.color.bn_text, 600));
        if (line != null && !line.isEmpty()) col.addView(PUi.small(a, line));
        r.addView(col, PUi.weight());
        if (pill != null) {
            TextView t = PUi.text(a, pill, 11, R.color.bn_accent, 600);
            t.setSingleLine(true);
            t.setBackground(PUi.round(Color.TRANSPARENT, PUi.dp(a, 999), PUi.col(a, R.color.bn_card_stroke), PUi.dp(a, 1)));
            t.setPadding(PUi.dp(a, 8), PUi.dp(a, 3), PUi.dp(a, 8), PUi.dp(a, 3));
            LinearLayout.LayoutParams pp = PUi.wrap();
            pp.setMarginEnd(PUi.dp(a, 8));
            r.addView(t, pp);
        }
        ImageView out = new ImageView(a);
        out.setImageDrawable(Icons.get(a, "external", Icons.Ink.QUIET));
        out.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(out, new LinearLayout.LayoutParams(PUi.dp(a, 18), PUi.dp(a, 18)));
        r.setClickable(true);
        r.setFocusable(true);
        r.setContentDescription(title + (line == null ? "" : "，" + line) + "，将在浏览器中打开");
        r.setOnClickListener(v -> { Haptics.play(v, Haptics.Word.TICK); open(a, url); });
        return r;
    }

    /** A page in the browser */
    static void open(Activity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(a, "没有浏览器可打开 " + url, Toast.LENGTH_LONG).show(); }
    }

    /** Views side by side, wrapping to the next line when one does not fit (AdvancedPage's chips do the same) */
    static final class Flow extends ViewGroup {
        private final int gap;
        Flow(Context c, int gap) { super(c); this.gap = gap; }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int maxW = MeasureSpec.getSize(wSpec), x = 0, y = 0, rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                c.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
                if (x > 0 && x + c.getMeasuredWidth() > maxW) { x = 0; y += rowH + gap; rowH = 0; }
                x += c.getMeasuredWidth() + gap;
                rowH = Math.max(rowH, c.getMeasuredHeight());
            }
            setMeasuredDimension(maxW, y + rowH);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int maxW = r - l, x = 0, y = 0, rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) continue;
                if (x > 0 && x + c.getMeasuredWidth() > maxW) { x = 0; y += rowH + gap; rowH = 0; }
                c.layout(x, y, x + c.getMeasuredWidth(), y + c.getMeasuredHeight());
                x += c.getMeasuredWidth() + gap;
                rowH = Math.max(rowH, c.getMeasuredHeight());
            }
        }
    }
}
