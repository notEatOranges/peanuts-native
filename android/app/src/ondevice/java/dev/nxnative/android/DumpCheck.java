package dev.nxnative.android;

import android.os.StatFs;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Whether a picked folder is a dump this APK can prepare: a Switch 2 dump folder (scripts/pack_dump.py's layout: base/, updates/&lt;version&gt;/, dlc/) or a .nup
 * (NUP.md), with the base alone, an update alone or both (DumpLayout.find), of one of the APK's games (Profile) with one of its profile's builds (game.tsv build
 * rows, Profile.buildMap), checked by the NSO build IDs of the version's modules; then the free space beside it. Reads a few headers only; a refusal says why in
 * a sentence the user can act on.
 */
final class DumpCheck {
    /** Free space the job needs beyond the dump (ONDEVICE.md "Storage": a peak of about 1.5 GB, with the library briefly twice) */
    static final long NEED_BYTES = 2048L << 20;

    static final class Result {
        File dump, work;
        String titleId, error;
        long version;               // the update's version (updates/<version>)
        long build = -1;            // the profile's build (its build row's version) the version's code is: another number when the dump keeps that build under another version
        Map<String, String> buildIds = new LinkedHashMap<>();   // module → its NSO build ID (32 hex digits)
        int dlc;
        long free;
        boolean otherBuild;   // refused only for its build (DumpLayout.Found.otherBuild): Try anyway can prepare it
        boolean untested;     // checked with Try anyway: a build the profile does not list
        String detail = "";   // the technical part of error, for Details

        boolean ok() { return error == null; }
    }

    private DumpCheck() {}

    static Result check(File dump, boolean needFree) { return check(dump, needFree, false); }

    /**
     * A path inside one version of a dump, as the tools take it: a folder's &lt;dump&gt;/updates/&lt;version&gt;/&lt;sub&gt; (base/ for 0), a .nup's
     * &lt;dump&gt;.nup:update/&lt;version&gt;/&lt;sub&gt; (base for 0; NUP.md "Naming a package"); the base's when the version has no such part of its own (DumpLayout)
     */
    static String versionPath(File dump, long version, String sub) { return DumpLayout.path(dump, version, sub); }

    /** The work folder a dump's job uses: <dump>/../<title ID>-work (the Mac's layout; the pack goes to its android-pack) */
    static File workOf(File dump, String titleId) {
        File parent = dump.getAbsoluteFile().getParentFile();
        return new File(parent != null ? parent : dump, titleId + "-work");
    }

    /** needFree: check the free space too (a fresh job; a resumed one has written most of what it needs already); anyBuild: Try anyway (DumpLayout.find) */
    static Result check(File dump, boolean needFree, boolean anyBuild) {
        Result r = new Result();
        r.dump = dump;
        r.error = check(r, needFree, anyBuild);
        return r;
    }

    /** The dump's layout and builds (DumpLayout.find: the base, an update, or both; the version whose modules are a profile build), then the free space */
    private static String check(Result r, boolean needFree, boolean anyBuild) {
        DumpLayout.Found f = DumpLayout.find(r.dump, anyBuild);
        r.titleId = f.titleId;
        r.otherBuild = f.otherBuild;
        r.untested = f.untested;
        r.detail = f.detail;
        if (f.error != null) return f.error;
        r.version = f.version;
        r.build = f.build;
        for (Map.Entry<String, String> e : f.buildIds.entrySet()) r.buildIds.put(e.getKey(), e.getValue());
        r.dlc = f.dlc;
        return space(r, needFree);
    }

    /** The work folder beside the dump, its free space and its ondevice/ folder (a folder dump and a .nup alike) */
    private static String space(Result r, boolean needFree) {
        File dump = r.dump;
        r.work = workOf(dump, r.titleId);
        File probe = r.work.isDirectory() ? r.work : r.work.getParentFile();
        try {
            r.free = new StatFs(probe.getPath()).getAvailableBytes();
        } catch (IllegalArgumentException e) {
            r.detail = "无法读取 " + probe + " 的剩余空间。";   // PEANUTS: build text in the player's words (0.1.8)
            return "应用无法检查游戏文件旁的剩余空间。请确认已授予应用「所有文件访问」权限。";
        }
        if (needFree && r.free < NEED_BYTES) {
            r.detail = String.format(Locale.ROOT, "%s 剩余 %.2f GB；构建需要 %.1f GB。", probe, r.free / 1073741824.0, NEED_BYTES / 1073741824.0);
            return String.format(Locale.ROOT, "构建需要游戏文件旁有 %.1f GB 剩余空间，当前只有 %.2f GB。请先释放一些空间，再重试。",
                    NEED_BYTES / 1073741824.0, r.free / 1073741824.0);
        }
        File od = new File(r.work, "ondevice");
        if (!od.isDirectory() && !od.mkdirs()) {
            r.detail = "无法创建 " + od + "。";
            return "应用无法写入游戏文件旁的文件夹。请确认已授予应用「所有文件访问」权限，或将游戏文件移到应用可写的文件夹。";
        }
        return null;
    }

    /** An NSO's module (build) ID, 32 bytes at 0x40, as 64 lower-case hex digits */
    static String nsoBuildId(File nso) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(nso, "r")) {
            byte[] h = new byte[0x60];
            f.readFully(h);
            return nsoBuildId(h, nso.getName());
        }
    }

    /** The same, of an NSO's first 0x60 bytes (a .nup's file: Nup.read) */
    static String nsoBuildId(byte[] h, String name) throws IOException { return BuildCheck.nsoBuildId(h, name); }
}
