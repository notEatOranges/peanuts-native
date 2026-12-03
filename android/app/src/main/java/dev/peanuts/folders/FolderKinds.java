package dev.peanuts.folders;

import android.app.Activity;
import android.content.Context;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.launch.FrontendFolder;
import dev.peanuts.ui.PUi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Every kind of folder, in the order Settings › Library lists them (issue #546: several of each). The picker's request codes are the ones these folders had
 * before (LibrarySettings: 61 the game folder, 62 the update folder, 68 a build folder), so a picker still open across an app update lands where it did.
 */
public final class FolderKinds {
    private FolderKinds() {}

    public static final FolderKind GAMES = new FolderKind("games", "游戏文件夹", "游戏", "folder-games",
            "NSP、NSZ、XCI、XCZ、.nup 文件以及转储文件夹",
            "里面的每个游戏都会显示在主屏。",
            "选择放游戏的文件夹", 61, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.gameDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.gameDirs(c, dirs); }
            }, null);

    public static final FolderKind ADDONS = new FolderKind("addons", "更新与 DLC 文件夹", "更新与 DLC", "addons",
            "按标题 ID 对应到各游戏",
            "里面的更新和 DLC 会按标题 ID 对应到各游戏。",
            "选择放更新或 DLC 的文件夹", 62, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.addonDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.addonDirs(c, dirs); }
            }, null);

    public static final FolderKind BUILDS = new FolderKind("builds", "构建文件夹", "构建", "folder-build",
            "新构建的存放位置，每个游戏一个文件夹",
            "新构建会放进默认文件夹，游戏页面也可以另选一个。",
            "选择构建文件夹", 68, 0, true,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.buildDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.buildDirs(c, dirs); }
            }, null);

    /** A frontend's pictures (ES-DE, Cocoon: FrontendMedia): each game's cover and banner come from here, Game options › Pictures can still choose others */
    public static final FolderKind MEDIA = new FolderKind("media", "前端图片", "前端图片", "picture",
            "来自 ES-DE、Cocoon 等前端的封面和横幅",
            "每个游戏会从你前端抓取到这个文件夹的图片里取封面和横幅。应用只复制它们，不会改动这里的任何东西。",
            "选择前端存放 downloaded_media 的文件夹", 75, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.mediaDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.mediaDirs(c, dirs); }
            },
            new FolderKind.Hooks() {
                @Override public CharSequence state(android.content.Context c, String path) {
                    String l = FrontendMedia.layout(FrontendMedia.systemDir(new java.io.File(path)));
                    if (l != null) return l;
                    return android.os.Environment.isExternalStorageManager() ? "里面没有 Switch 的 ES-DE 或 Cocoon 图片" : "需要「所有文件访问」权限才能读取";
                }
            });

    /**
     * The Frontend folder (issue #475, FrontendFolder): one folder where the app keeps a small entry file per game that is ready to play, which frontends
     * such as Cocoon list and start. Its store is FrontendFolder.set, so the entries move with Pick another and leave with Turn off (later, when that cannot
     * be done now); the row's line is what the last run did, and it follows each run.
     */
    public static final FolderKind FRONTEND = new FolderKind("frontend", "前端文件夹", "Frontend", "external",
            "每个已能游玩的游戏在这里会有一个小文件，Cocoon 等前端会列出并启动它。",
            "每个已能游玩的游戏在这里有一个以游戏名命名的小文件。Cocoon 等前端会把这些文件当作游戏列出，并在本应用里启动它们。应用会保持这些文件最新，且只改自己写的那几个。",
            "选择你前端列出游戏所用的文件夹", 74, 1, false,
            new FolderKind.Store() {
                @Override public List<String> read(Context c) {
                    String d = PeanutsPrefs.frontendDir(c);
                    List<String> dirs = new ArrayList<>();
                    if (d != null) dirs.add(d);
                    return dirs;
                }
                @Override public void write(Context c, List<String> dirs) { FrontendFolder.set(c, dirs.isEmpty() ? null : dirs.get(0), null); }
            },
            new FolderKind.Hooks() {
                @Override public void removing(Activity a, String path, Runnable remove) {
                    PUi.confirmDanger(a, "关闭前端文件夹？", "应用会删除它在 " + path + " 里写入的文件，前端下次重新扫描后就不再列出这些游戏。你的游戏、构建和存档都会保留。",
                            "关闭", remove);
                }
                @Override public CharSequence state(Context c, String path) { return FrontendFolder.state(c); }
                @Override public String removeLabel() { return "关闭"; }
                @Override public CharSequence removeNote() { return "关闭会把应用写进这个文件夹的文件移除。你的游戏、构建和存档都会保留。"; }
                @Override public CharSequence sheetLine(Context c, String path) { return FRONTEND.about; }   // not what the library found in it
                @Override public void rows(Activity a, Runnable refresh) { FrontendFolder.onRun(refresh); }
                @Override public void resumed(Activity a) { FrontendFolder.resumed(a); }
                @Override public CharSequence accessNeed(String path) { return "应用需要「所有文件访问」权限，才能把游戏文件写进 " + path + "。请允许后返回。"; }
            });

    public static final List<FolderKind> ALL = Collections.unmodifiableList(Arrays.asList(GAMES, ADDONS, BUILDS, MEDIA, FRONTEND));

    /** The kind of this key, else null */
    public static FolderKind of(String key) {
        for (FolderKind k : ALL) if (k.key.equals(key)) return k;
        return null;
    }

    /** The kind whose picker this request code is, else null */
    public static FolderKind ofRequest(int request) {
        for (FolderKind k : ALL) if (k.request == request) return k;
        return null;
    }
}
