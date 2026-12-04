package dev.peanuts.mii;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The player's own Miis (Settings › Users › Miis): each one a name, a create ID and the fields of a console CharInfo (nn::mii, 0x58 bytes), kept in files/mii/miis.tsv. Every
 * save also writes files/mii/database.bin for the host ("PNMII1\0\0", a u32 count, the CharInfo records; dm/host/hle_mii.c reads it as DM_MII_DB), where games list
 * these Miis as the console's own. The ranges are the ones CharInfoRaw::Verify checks; a value outside them is clamped, so a game never refuses a Mii.
 * No Android classes: MiiStoreJvmTest runs it on the JVM.
 */
public final class MiiStore {
    public static final int MAX_MIIS = 100, NAME_MAX = 10, CHARINFO = 0x58;

    /** One editable field: its CharInfo offset (after the create ID and the nickname), its label, the console's range and the editor's section */
    public static final class Field {
        public final String key, label, section; public final int offset, min, max;
        Field(String key, int offset, String label, int min, int max, String section) { this.key = key; this.offset = offset; this.label = label; this.min = min; this.max = max; this.section = section; }
    }

    /** In the editor's order. Offsets are the CharInfo's (hle_mii.c mii_charinfo) */
    public static final List<Field> FIELDS = new ArrayList<>();
    private static void f(String key, int off, String label, int min, int max, String section) { FIELDS.add(new Field(key, off, label, min, max, section)); }
    static {
        f("gender", 40, "Gender", 0, 1, "Profile");
        f("favorite_color", 39, "最喜欢的颜色", 0, 11, "Profile");
        f("height", 41, "身高", 0, 127, "Profile");
        f("build", 42, "构建", 0, 127, "Profile");
        f("faceline_type", 45, "脸型", 0, 11, "脸型");
        f("faceline_color", 46, "肤色", 0, 9, "脸型");
        f("faceline_wrinkle", 47, "Wrinkles", 0, 11, "脸型");
        f("faceline_make", 48, "Make-up", 0, 11, "脸型");
        f("hair_type", 49, "发型", 0, 131, "发型");
        f("hair_color", 50, "发色", 0, 99, "发型");
        f("hair_flip", 51, "发缝反转", 0, 1, "发型");
        f("eye_type", 52, "眼睛", 0, 59, "眼睛");
        f("eye_color", 53, "眼睛颜色", 0, 99, "眼睛");
        f("eye_scale", 54, "眼睛大小", 0, 7, "眼睛");
        f("eye_aspect", 55, "眼睛高度", 0, 6, "眼睛");
        f("eye_rotate", 56, "眼睛旋转", 0, 7, "眼睛");
        f("eye_x", 57, "眼睛间距", 0, 12, "眼睛");
        f("eye_y", 58, "眼睛位置", 0, 18, "眼睛");
        f("eyebrow_type", 59, "眉毛", 0, 23, "眉毛");
        f("eyebrow_color", 60, "眉毛颜色", 0, 99, "眉毛");
        f("eyebrow_scale", 61, "眉毛大小", 0, 8, "眉毛");
        f("eyebrow_aspect", 62, "眉毛高度", 0, 6, "眉毛");
        f("eyebrow_rotate", 63, "眉毛旋转", 0, 11, "眉毛");
        f("eyebrow_x", 64, "眉毛间距", 0, 12, "眉毛");
        f("eyebrow_y", 65, "眉毛位置", 3, 18, "眉毛");
        f("nose_type", 66, "鼻子", 0, 17, "鼻子");
        f("nose_scale", 67, "鼻子大小", 0, 8, "鼻子");
        f("nose_y", 68, "鼻子位置", 0, 18, "鼻子");
        f("mouth_type", 69, "嘴巴", 0, 35, "嘴巴");
        f("mouth_color", 70, "嘴巴颜色", 0, 99, "嘴巴");
        f("mouth_scale", 71, "嘴巴大小", 0, 8, "嘴巴");
        f("mouth_aspect", 72, "嘴巴高度", 0, 6, "嘴巴");
        f("mouth_y", 73, "嘴巴位置", 0, 18, "嘴巴");
        f("beard_type", 75, "Beard", 0, 5, "面部毛发");
        f("beard_color", 74, "络腮胡颜色", 0, 99, "面部毛发");
        f("mustache_type", 76, "Mustache", 0, 5, "面部毛发");
        f("mustache_scale", 77, "胡子大小", 0, 8, "面部毛发");
        f("mustache_y", 78, "胡子位置", 0, 16, "面部毛发");
        f("glass_type", 79, "眼镜", 0, 19, "眼镜");
        f("glass_color", 80, "眼镜颜色", 0, 99, "眼镜");
        f("glass_scale", 81, "眼镜大小", 0, 7, "眼镜");
        f("glass_y", 82, "眼镜位置", 0, 20, "眼镜");
        f("mole_type", 83, "痣", 0, 1, "痣");
        f("mole_scale", 84, "痣的大小", 0, 8, "痣");
        f("mole_x", 85, "痣的水平位置", 0, 16, "痣");
        f("mole_y", 86, "痣的垂直位置", 0, 30, "痣");
    }
    public static Field field(String key) { for (Field fd : FIELDS) if (fd.key.equals(key)) return fd; return null; }

    /**
     * The console's six default Miis (three men, three women) as CharInfo values, the editor's starting points; the same table as the host's (hle_mii.c mii_defs,
     * from Ryujinx's DefaultMii, MIT), in FIELDS' keys
     */
    static final int[][] DEFAULTS = {
        //  gen fav  h   b  fT fC fW fM  hT hC hF  eT eC eS eA eR eX eY  bT bC bS bA bR bX bY  nT nS nY  mT mC mS mA mY  BT BC MT MS MY  gT gC gS gY  oT oS oX oY
        {0, 4, 64, 64, 0, 4, 0, 0, 68, 8, 0, 2, 8, 4, 3, 4, 2, 12, 6, 8, 4, 3, 6, 2, 10, 1, 4, 9, 23, 19, 4, 3, 13, 0, 8, 0, 4, 10, 0, 8, 4, 10, 0, 4, 2, 20},
        {0, 5, 64, 64, 0, 0, 0, 0, 55, 6, 0, 2, 12, 4, 3, 4, 2, 12, 6, 6, 4, 3, 6, 2, 10, 1, 4, 9, 23, 19, 4, 3, 13, 0, 8, 0, 4, 10, 0, 8, 4, 10, 0, 4, 2, 20},
        {0, 0, 64, 64, 0, 1, 0, 0, 33, 1, 0, 2, 8, 4, 3, 4, 2, 12, 6, 1, 4, 3, 6, 2, 10, 1, 4, 9, 23, 19, 4, 3, 13, 0, 8, 0, 4, 10, 0, 8, 4, 10, 0, 4, 2, 20},
        {1, 2, 64, 64, 0, 2, 0, 0, 24, 8, 0, 4, 8, 4, 3, 3, 2, 12, 0, 8, 4, 3, 6, 2, 10, 1, 4, 9, 23, 19, 4, 3, 13, 0, 8, 0, 4, 10, 0, 8, 4, 10, 0, 4, 2, 20},
        {1, 6, 64, 64, 0, 0, 0, 0, 14, 7, 0, 4, 13, 4, 3, 3, 2, 12, 0, 7, 4, 3, 6, 2, 10, 1, 4, 9, 23, 19, 4, 3, 13, 0, 8, 0, 4, 10, 0, 8, 4, 10, 0, 4, 2, 20},
        {1, 7, 64, 64, 0, 0, 0, 0, 12, 1, 0, 4, 8, 4, 3, 3, 2, 12, 0, 1, 4, 3, 6, 2, 10, 1, 4, 9, 23, 19, 4, 3, 13, 0, 8, 0, 4, 10, 0, 8, 4, 10, 0, 4, 2, 20},
    };

    public static final class Mii {
        public String name;
        public final byte[] createId;
        public final Map<String, Integer> v = new LinkedHashMap<>();
        Mii(String name, byte[] createId) { this.name = name; this.createId = createId; }
        public int get(String key) { Integer i = v.get(key); return i == null ? 0 : i; }
        /** Sets a field, clamped to the console's range */
        public void set(String key, int value) { Field fd = field(key); if (fd != null) v.put(key, Math.max(fd.min, Math.min(fd.max, value))); }
        public Mii copy(String newName) { Mii m = new Mii(newName, newCreateId()); m.v.putAll(v); return m; }
    }

    /** A new Mii from default Mii <index> (0 to 5), with a fresh create ID */
    public static Mii fromDefault(int index, String name) {
        Mii m = new Mii(cleanName(name), newCreateId());
        int[] d = DEFAULTS[Math.max(0, Math.min(5, index))];
        for (int i = 0; i < FIELDS.size(); i++) m.set(FIELDS.get(i).key, d[i]);
        return m;
    }

    /** Every field random within its range, the sizes and positions near a default's so the face stays a face */
    public static Mii random(String name, Random r) {
        Mii m = fromDefault(r.nextInt(6), name);
        for (String k : new String[]{"gender", "favorite_color", "faceline_type", "faceline_color", "hair_type", "hair_flip", "eye_type", "eyebrow_type", "nose_type", "mouth_type"}) {
            Field fd = field(k); m.set(k, fd.min + r.nextInt(fd.max - fd.min + 1));
        }
        m.set("hair_color", r.nextInt(8));                                                      // the classic hair colours (common colours 0 to 7)
        m.set("eyebrow_color", m.get("hair_color"));
        m.set("eye_color", 8 + r.nextInt(6));                                                   // the classic eye colours (8 to 13)
        m.set("height", 32 + r.nextInt(64)); m.set("build", 32 + r.nextInt(64));
        return m;
    }

    /** At most 10 characters, not empty (CharInfo's nickname: UTF-16, NUL-terminated, the first character not NUL) */
    public static String cleanName(String s) {
        String t = s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        if (t.isEmpty()) t = "Mii";
        if (t.length() > NAME_MAX) {
            t = t.substring(0, NAME_MAX);
            if (Character.isHighSurrogate(t.charAt(t.length() - 1))) t = t.substring(0, t.length() - 1);   // never half a surrogate pair
        }
        return t;
    }

    /** The name of a duplicate: the name and " 2", the name cut short so the 2 still fits and the copy reads differently */
    public static String copyName(String name) {
        String base = cleanName(name);
        if (base.length() > NAME_MAX - 2) {
            base = base.substring(0, NAME_MAX - 2);
            if (Character.isHighSurrogate(base.charAt(base.length() - 1))) base = base.substring(0, base.length() - 1);   // never half a surrogate pair
        }
        return cleanName(base + " 2");
    }

    /** A create ID as 32 lower-case hex digits (miis.tsv's first column; a profile picture names its Mii by it) */
    public static String hex(byte[] id) {
        StringBuilder b = new StringBuilder();
        for (byte x : id) b.append(String.format(Locale.ROOT, "%02x", x & 0xff));
        return b.toString();
    }

    private static final SecureRandom RNG = new SecureRandom();
    static byte[] newCreateId() {   // a UUID version 4, as the mii service makes create IDs
        byte[] b = new byte[16]; RNG.nextBytes(b);
        b[6] = (byte) ((b[6] & 0x0f) | 0x40); b[8] = (byte) ((b[8] & 0x3f) | 0x80);
        return b;
    }

    /** The console's CharInfo for this Mii (0x58 bytes, little-endian): create ID, nickname, then the fields; font region, type and region move 0 */
    public static byte[] charInfo(Mii m) {
        ByteBuffer b = ByteBuffer.allocate(CHARINFO).order(ByteOrder.LITTLE_ENDIAN);
        b.put(m.createId);
        String n = cleanName(m.name);
        for (int i = 0; i < 11; i++) b.putShort(16 + 2 * i, i < n.length() ? (short) n.charAt(i) : 0);
        for (Field fd : FIELDS) b.put(fd.offset, (byte) Math.max(fd.min, Math.min(fd.max, m.get(fd.key))));
        return b.array();
    }

    // ---- files/mii ----
    public static File dir(File filesDir) { return new File(filesDir, "mii"); }
    public static File database(File filesDir) { return new File(dir(filesDir), "database.bin"); }

    /** miis.tsv: one Mii a line, "<create ID hex>\t<name>\t<key>=<value>,..." */
    public static List<Mii> load(File filesDir) {
        List<Mii> out = new ArrayList<>();
        File f = new File(dir(filesDir), "miis.tsv");
        if (!f.isFile()) return out;
        try {
            // decoded leniently: one byte that is not UTF-8 garbles a name, where readAllLines threw and the next save wrote the list without every Mii
            for (String line : new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\r\n|\r|\n")) {
                String[] c = line.split("\t", -1);
                if (c.length < 3 || c[0].length() != 32) continue;
                try {
                    byte[] id = new byte[16];
                    for (int i = 0; i < 16; i++) id[i] = (byte) Integer.parseInt(c[0].substring(2 * i, 2 * i + 2), 16);
                    Mii m = new Mii(cleanName(c[1]), id);
                    int[] d = DEFAULTS[0];
                    for (int i = 0; i < FIELDS.size(); i++) m.set(FIELDS.get(i).key, d[i]);   // a field the file lacks keeps the default's value
                    for (String kv : c[2].split(",")) { int e = kv.indexOf('='); if (e > 0) try { m.set(kv.substring(0, e), Integer.parseInt(kv.substring(e + 1))); } catch (NumberFormatException ignored) { } }
                    out.add(m);
                } catch (NumberFormatException e) { continue; }   // one bad create ID skips only its line
                if (out.size() == MAX_MIIS) break;
            }
        } catch (IOException | RuntimeException e) { /* an unreadable file is an empty list */ }
        return out;
    }

    /** Writes miis.tsv and database.bin, each through a temporary file */
    public static void save(File filesDir, List<Mii> miis) throws IOException {
        File d = dir(filesDir);
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("无法创建 " + d);
        StringBuilder sb = new StringBuilder();
        ByteArrayOutputStream db = new ByteArrayOutputStream();
        db.write("PNMII1\0\0".getBytes(StandardCharsets.US_ASCII));
        int n = Math.min(miis.size(), MAX_MIIS);
        db.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array());
        for (int i = 0; i < n; i++) {
            Mii m = miis.get(i);
            sb.append(hex(m.createId)).append('\t').append(cleanName(m.name)).append('\t');
            boolean first = true;
            for (Field fd : FIELDS) { if (!first) sb.append(','); first = false; sb.append(fd.key).append('=').append(m.get(fd.key)); }
            sb.append('\n');
            db.write(charInfo(m));
        }
        write(new File(d, "miis.tsv"), sb.toString().getBytes(StandardCharsets.UTF_8));
        write(database(filesDir), db.toByteArray());
    }

    private static void write(File f, byte[] data) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        Files.write(tmp.toPath(), data);
        Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private MiiStore() {}
}
