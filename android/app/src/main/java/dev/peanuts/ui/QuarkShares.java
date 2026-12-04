package dev.peanuts.ui;

import android.content.Context;
import android.content.res.Resources;

import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * PEANUTS: the games' 夸克 (Quark) share links — one per game, the titles this build has collected. They are the maintainer's own share pages, so they
 * live outside the catalog (peanuts_games.json, which is upstream's) in a file of their own, assets/quark.json, keyed by title ID (upper case, 16 hex
 * digits). A game with no entry simply shows no share row: an absent link is normal (most titles have none), not an error.
 * <p>
 * The file is read once per process and cached; a missing or unreadable file yields an empty map, so every caller may ask without a check.
 */
final class QuarkShares {
    private QuarkShares() {}

    private static Map<String, String> links;

    /** The share link of the game with this title ID, or null when it has none (or the file could not be read) */
    static String of(Context c, String titleId) {
        if (titleId == null || titleId.isEmpty()) return null;
        Map<String, String> m = all(c);
        String s = m.get(titleId.toUpperCase(java.util.Locale.ROOT));
        return s == null || s.isEmpty() ? null : s;
    }

    /** How many games have a link (Settings can say so); 0 when none does */
    static int count(Context c) { return all(c).size(); }

    private static Map<String, String> all(Context c) {
        if (links != null) return links;
        Map<String, String> m = new HashMap<>();
        try {
            int id = c.getResources().getIdentifier("quark", "raw", c.getPackageName());
            InputStream in = id != 0 ? c.getResources().openRawResource(id) : c.getAssets().open("quark.json");
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) buf.write(b, 0, n);
            in.close();
            JSONObject j = new JSONObject(new String(buf.toByteArray(), StandardCharsets.UTF_8));
            // Either {"games": {"<title id>": "<url>", ...}} or the bare map, so the file stays easy to edit by hand
            JSONObject games = j.optJSONObject("games");
            if (games == null) games = j;
            for (Iterator<String> it = games.keys(); it.hasNext(); ) {
                String k = it.next();
                String v = games.optString(k, "");
                if (!k.isEmpty() && v.startsWith("http")) m.put(k.toUpperCase(java.util.Locale.ROOT), v);
            }
        } catch (Resources.NotFoundException | java.io.IOException | org.json.JSONException | RuntimeException e) {
            android.util.Log.w("peanuts", "quark: the share links are not readable: " + e);   // no links at all: every game simply shows none
            m.clear();
        }
        links = Collections.unmodifiableMap(m);
        return links;
    }
}
