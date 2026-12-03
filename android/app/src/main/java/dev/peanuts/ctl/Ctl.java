package dev.peanuts.ctl;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import dev.peanuts.GameReturn;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.BuildPipeline;
import dev.peanuts.ui.CtlPort;
import dev.peanuts.ui.ScreensOff;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The control interface's commands (peanuts/docs/CONTROL.md). {@link Command}, the activity only adb's shell may start, hands each command to
 * {@link #receive}. A command that needs no screen runs there and then. One that works on the launcher's screen waits in a queue inside this process while
 * the launcher is brought to the front with a plain intent; the launcher takes commands only from that queue ({@link #attach}), never from an intent's
 * extras, so another app that starts the exported launcher cannot make one up. Every command calls what the matching tap calls.
 * <p>
 * Until the first command of a process nothing here does anything: the hooks return at once and no file is written. After it, status.json is written at
 * every command, at each change of the screen, at build progress, and every 2 s while a build, a Prepare job or a game runs. Nothing keeps the process
 * alive or the device awake for it.
 * <p>
 * All of this runs on the main thread except the writing of the file ({@link Status}, on a thread of its own).
 */
public final class Ctl {
    static final String TAG = "peanuts-ctl";
    private static final long QUEUE_MS = 15_000, PREPARE_MS = 30_000, TICK_MS = 2000;

    /** A command waiting for the launcher's screen, or for an answer that comes later (a Prepare check runs off the main thread) */
    private static final class Pending {
        final Request r; final Result res;
        Pending(Request r, Result res) { this.r = r; this.res = res; }
    }

    /** A game Home's Play started from this process */
    static final class Launch {
        final String titleId, game, pack; final long time;
        Launch(String titleId, String game, String pack) { this.titleId = titleId; this.game = game; this.pack = pack; time = System.currentTimeMillis(); }
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<Pending> QUEUE = new ArrayDeque<>();
    private static final List<Map<String, Object>> RESULTS = new ArrayList<>();   // the newest first, eight kept
    private static volatile boolean armed;
    private static Context app;
    private static Handler writer;
    private static WeakReference<Activity> main = new WeakReference<>(null), front = new WeakReference<>(null);
    private static boolean frontKnown, writeQueued, tickQueued;
    private static long graceUntil;   // a game was just started: the 2 s writes go on until its process has made its record
    private static AlertDialog dialog;   // the first dialog made while a command watches for one
    private static boolean watching;
    private static Result buildWait;
    static volatile Launch launched;

    private Ctl() {}

    // ---- The hooks (each returns at once until a command was received in this process) ----

    /** MainActivity's onCreate and onNewIntent: the launcher is there; the commands that waited for its screen run now */
    public static void attach(Activity a) {
        main = new WeakReference<>(a);
        if (!armed || QUEUE.isEmpty()) return;
        UI.post(() -> {
            Pending p;
            while ((p = QUEUE.poll()) != null) {
                if (p.res.ok != null) continue;   // timed out meanwhile
                if (a.isFinishing() || a.isDestroyed()) { done(p.res.fail("needs_ui", "命令运行前，启动器的屏幕已消失。")); continue; }
                onScreen(a, p.r, p.res);
            }
        });
    }

    /** Something the status file tells of the screen changed: a page, a tab, Home's filter, a sheet, Screens off */
    public static void screen() { if (armed) write(false, 100); }

    /** A build's progress (at most one write a second) */
    public static void progress() { if (armed) write(false, 1000); }

    /** The library's rows changed: a scan ended, a build ended */
    public static void libraryChanged() { if (armed) write(true, 100); }

    /** MainActivity.start: Home's Play started this game with this pack */
    public static void started(String titleId, String game, String pack) {
        if (!armed) return;
        launched = new Launch(titleId, game, pack);
        graceUntil = System.currentTimeMillis() + 20_000;
        write(false, 500);
    }

    /** A dialog was made (dev.peanuts.ui.Feel.dialog: every dialog of upstream's builder): a command that watches for one takes the first */
    public static void dialog(AlertDialog d) { if (watching && dialog == null) dialog = d; }

    /** The pipeline refused a build. true: a command asked for it and reports the refusal, so the library shows no dialog */
    public static boolean buildRefused(String message) {
        Result r = buildWait;
        if (r == null) return false;
        buildWait = null;
        done(r.fail("refused", message));
        return true;
    }

    // ---- A command comes in (Command only) ----

    static void receive(Activity from, Map<String, String> extras) {
        arm(from.getApplication());
        Request r = new Request(extras, System.currentTimeMillis());
        Result res = new Result(r);
        Log.i(TAG, "command " + r.logLine());
        try {
            r.check();
            if (r.needsScreen()) {
                if (gamePid() > 0 && !r.on("force")) {
                    // starting the launcher's activity from here can end a game's screen above it: only when the caller says so
                    res.fail("game_running", "有游戏正在运行：启动器屏幕不会出现在它前面。请先停止游戏（game, do=stop），或附加 -e force true。");
                } else {
                    Pending p = new Pending(r, res);
                    QUEUE.add(p);
                    from.startActivity(Up.mainIntent(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));   // no extras: the command itself waits in QUEUE
                    UI.postDelayed(() -> { if (QUEUE.remove(p)) done(res.fail("needs_ui", "启动器屏幕未能转到前台。")); }, QUEUE_MS);
                }
            } else headless(r, res);
        } catch (Request.Bad e) {
            res.fail(e.code, e.getMessage());
        } catch (ReflectiveOperationException | RuntimeException e) {
            res.fail("internal", "上游结构变化或应用拒绝：" + e);
        }
        done(res);
    }

    private static void arm(Application a) {
        if (armed) return;
        app = a;
        HandlerThread t = new HandlerThread("peanuts-ctl");
        t.start();
        writer = new Handler(t.getLooper());
        frontKnown = main.get() == null;   // no launcher in this process (the command started it): nothing of the app is in front. Else the next resume or pause tells
        a.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity x) { front = new WeakReference<>(x); frontKnown = true; if (Up.isMain(x)) main = new WeakReference<>(x); screen(); }
            @Override public void onActivityPaused(Activity x) { if (front.get() == x) { front = new WeakReference<>(null); frontKnown = true; screen(); } }
            @Override public void onActivityCreated(Activity x, Bundle b) {}
            @Override public void onActivityStarted(Activity x) {}
            @Override public void onActivityStopped(Activity x) {}
            @Override public void onActivitySaveInstanceState(Activity x, Bundle b) {}
            @Override public void onActivityDestroyed(Activity x) {}
        });
        armed = true;
    }

    /** The result as it stands into the status file (a pending one too: its command is under way), and one log line when it is final */
    private static void done(Result res) {
        Map<String, Object> m = res.toMap();
        for (int i = RESULTS.size() - 1; i >= 0; i--) {
            Map<String, Object> old = RESULTS.get(i);
            if (old.get("time").equals(res.time) && old.get("cmd").equals(res.cmd) && java.util.Objects.equals(old.get("id"), res.id)) RESULTS.remove(i);
        }
        RESULTS.add(0, m);
        while (RESULTS.size() > 8) RESULTS.remove(RESULTS.size() - 1);
        if (res.ok != null) Log.i(TAG, "result cmd=" + res.cmd + (res.id == null ? "" : " id=" + res.id) + " ok=" + res.ok + (res.error == null ? "" : " error=" + res.error)
                + (res.message == null ? "" : ": " + res.message.replace('\n', ' ')));
        write(res.ok != null && (res.cmd.equals("status") || res.cmd.equals("list")), 0);
    }

    // ---- The status file ----

    private static boolean freshQueued, listQueued;

    /** One write after delay ms; writes asked for meanwhile are that same write */
    private static void write(boolean fresh, long delay) {
        if (!onMain()) { UI.post(() -> write(fresh, delay)); return; }
        freshQueued |= fresh;
        if (writeQueued) return;
        writeQueued = true;
        UI.postDelayed(() -> {
            writeQueued = false;
            boolean f = freshQueued, list = listQueued;
            freshQueued = false; listQueued = false;
            Map<String, Object> screen = screenNow();
            List<Map<String, Object>> results = new ArrayList<>(RESULTS);
            writer.post(() -> {
                Status.write(app, screen, results, f);
                if (list) Status.writeLibrary(app);
                UI.post(Ctl::tick);
            });
        }, delay);
    }

    /** While a build, a Prepare job or a game runs: the file again in 2 s. Stops by itself; the next command or screen change starts it again */
    private static void tick() {
        if (tickQueued || !(Status.busy || System.currentTimeMillis() < graceUntil)) return;
        tickQueued = true;
        UI.postDelayed(() -> { tickQueued = false; write(false, 0); }, TICK_MS);
    }

    private static boolean onMain() { return Looper.myLooper() == Looper.getMainLooper(); }

    /** What shows, as far as this process knows: its own resumed activity, and for the launcher its page, Home's filter and Find text, the open sheet */
    private static Map<String, Object> screenNow() {
        Map<String, Object> m = new LinkedHashMap<>();
        Activity f = front.get(), a = main.get();
        m.put("in_front", frontKnown ? (Object) (f != null) : null);   // null: no screen of the app changed since the first command, so it is not known
        m.put("activity", f == null ? null : f.getClass().getSimpleName());
        if (a != null && !a.isDestroyed()) {
            try {
                String page = Up.pageOf(a);
                m.put("page", page);
                if (page.equals("game")) {
                    Map<String, Object> g = new LinkedHashMap<>();
                    g.put("title_id", new Up.Game(Up.pageGame(a)).titleId);
                    g.put("tab", Up.tab());
                    m.put("game_page", g);
                }
                if (page.equals("settings")) m.put("settings_section", dev.peanuts.ui.SettingsPage.current());   // the section that shows (dev.peanuts.ui.SettingsPage)
            } catch (ReflectiveOperationException | RuntimeException e) {
                m.put("page", null);
            }
            m.put("home", CtlPort.home());
            String sheet = CtlPort.sheetTitle();
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("title_id", sheet);
            m.put("sheet", sheet == null ? null : s);
            m.put("builds", CtlPort.buildsTab());   // the Builds page in Home's place: its tab (now, history), null when it does not show
        }
        m.put("screens_off", CtlPort.screensOff());
        return m;
    }

    // ---- Commands that need no screen ----

    private static void headless(Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        switch (r.cmd) {
            case "status": res.ok(null); break;
            case "list":
                res.ok("The library is in ctl/library.json and in status.json.").put("file", "library.json");
                listQueued = true;   // the write that follows this result also writes library.json
                break;
            case "set": set(r, res); break;
            case "screens_off": ScreensOff.hide(); res.ok("屏幕已恢复显示。"); break;
            case "job": pause(r, res); break;
            case "game": {
                String a = r.action();
                if (a.equals("stop")) stopGame(res); else if (a.equals("ctl")) gameCtl(r, res); else gameLive(r, res);   // gameLive: pending until the game answers
                break;
            }
            case "companion": {   // pending until its thread has the answer; a change is in the library rows of the write that follows
                boolean changes = !r.action().equals("list");
                CompanionCmd.start(app, r, res, () -> UI.post(() -> { done(res); if (changes) libraryChanged(); }));
                break;
            }
            case "share_build_log": {   // the game's build log bundle (Share build log) into files/ctl/build-logs, pending until it is written
                String id = r.titleId(true);
                new Thread(() -> {
                    try {
                        dev.peanuts.build.BuildLogShare.Made m = dev.peanuts.ui.BuildLogUi.forCtl(app, id);
                        if (!m.anything) res.fail("no_build_log", "尚无 " + m.name + " 尚无构建日志，也未找到任务文件夹。");
                        else res.ok("构建日志：" + m.name + " 位于 ctl/build-logs/" + m.zip.getName() + ".").put("file", "build-logs/" + m.zip.getName()).put("path", m.zip.getPath())
                                .put("bytes", m.bytes).put("files", m.files).put("jobs", m.jobs).put("mod_jobs", m.modJobs).put("cut", m.cut);
                    } catch (java.io.IOException | RuntimeException e) {
                        res.fail("failed", e.getMessage() == null ? e.toString() : e.getMessage());
                    }
                    UI.post(() -> done(res));
                }, "peanuts-ctl-build-log").start();
                break;
            }
            case "rooms": {   // Peanuts Local: Rooms nearby without the screen (dev.peanuts.local.RoomBrowser.snapshotForCtl); pending until the browse ends
                String id = r.titleId(true), secs = r.str("secs");
                dev.peanuts.local.RoomBrowser.snapshotForCtl(app, id, secs == null ? 5 : Integer.parseInt(secs), rooms -> {
                    res.ok(rooms.size() + (rooms.size() == 1 ? " room." : " rooms.")).put("rooms", rooms);
                    done(res);
                });
                break;
            }
            default: throw new Request.Bad("unknown_command", r.cmd);
        }
    }

    private static void set(Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(false);
        boolean own = id != null;
        if (own && !Up.hasProfile(id)) throw new Request.Bad("unknown_title", "本应用没有游戏 " + id + ".");
        boolean paced = own && Up.prefsBool("limited", id);
        boolean drivers = "gpu_driver".equalsIgnoreCase(r.need("key"));   // the installed drivers are read only for the key that names one
        // PEANUTS: the caps the game's Frame rate cap row enables (Prefs.offeredCaps: the frame limits this display shows, else the rates the host held last run)
        int[] caps = own ? Up.offeredCaps(app, id) : null;
        Settings.Change ch;
        try {
            ch = Settings.parse(r.need("key"), r.need("value"), own, caps, paced, drivers ? Up.drivers(app) : null);
        } catch (Request.Bad e) {
            String why = own && paced && "fps_cap".equalsIgnoreCase(r.need("key")) ? Up.screenWhy(app, id, r.need("value"), caps) : null;
            if (why != null) throw new Request.Bad(e.code, e.getMessage() + ". " + why);   // the game has the cap, this screen cannot show it
            throw e;
        }
        String missing = own ? Up.rowMissing(app, ch.key, id) : null;
        if (missing != null) throw new Request.Bad("not_for_this_game", "该游戏的设置中没有此项：" + missing + ".");
        boolean fill = ch.key.equals("display") && Integer.valueOf(2).equals(ch.value);
        if (fill && !Up.fillable(app, id)) throw new Request.Bad("not_for_this_game", "该游戏没有「填充」模式。显示设置提供「适应」和「拉伸」。");
        Up.apply(app, ch, id);
        res.ok(null).put("key", ch.key).put("stored", ch.value == null ? "default" : ch.key.equals("display") ? Settings.DISPLAYS.get((Integer) ch.value) : ch.value).put("effective", ch.effective);
        if (own) res.put("title_id", id);
        Object now = Up.resolved(app, ch.key, id);
        if (now != null) res.put("resolved", now);   // what the game (every game, without title_id) starts with, the default worked out
        if (ch.key.equals("display")) {
            res.put("label", Up.displayLabel(app, id));
            if (fill && Up.fillUntested(id)) res.ok("「填充」在此游戏上未经测试，画面可能显示异常或无法启动。将显示模式设回「适应」即可还原。").put("untested", true);
        }
        if (ch.key.equals("bottom_screen_games") && !PeanutsPrefs.bottomScreen(app)) res.ok("已保存，但「设置 › 游戏库」中的下屏开关尚未开启，开启前游戏不会使用下屏。");
    }

    /**
     * job, do=pause (or stop): the button of the card that shows. While the library's build imports or installs the companion that is its own card's Stop (what is
     * written stays, resume builds on); while it prepares, and for a Prepare job of upstream's own, it is the Prepare card's Pause.
     */
    private static void pause(Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(false);
        Map<String, Object> b = BuildPipeline.snapshot();
        boolean builds = b != null && Boolean.TRUE.equals(b.get("running"));
        if (builds && id != null && !id.equalsIgnoreCase(String.valueOf(b.get("title_id")))) throw new Request.Bad("no_job", "正在构建的是 " + b.get("title_id") + "'s.");
        Object job = Up.job(app);
        boolean prepares = job != null && "running".equals(Up.jobText(job, "state")) && (id == null || id.equalsIgnoreCase(Up.jobText(job, "titleId")));
        // the build queue (issue #348): stop stops this game and the queue goes on with the next; pause pauses the queue, and do=resume goes on with this game
        boolean stop = r.stopAsked();
        if (builds && (stop || !(prepares && "prepare".equals(b.get("step"))))) {
            if (stop) BuildPipeline.cancel(app); else BuildPipeline.pause(app);
            res.ok(stop ? "已请求停止构建（构建卡片上的「停止」）：已写入的内容会保留，构建队列将继续处理下一个游戏。"
                    : "已请求暂停构建：构建队列会保留其中的游戏，使用 do=resume 的 job 命令可继续处理这一个。").put("what", "build");
        } else if (prepares) {
            Up.pausePack(app);
            res.ok("已请求暂停准备任务（其卡片上的「暂停」）。" + (builds ? "构建队列随之暂停；使用 do=resume 的 job 命令可继续处理该游戏。" : "")).put("what", "prepare");
        } else throw new Request.Bad("no_job", "当前没有正在运行的构建或准备任务" + (id == null ? "." : " 适用于 " + id + "."));
    }

    /** The pid of the running game as its own record names it, -1 when none runs */
    private static int gamePid() {
        int pid = ExitRecord.pid(Status.record(app));
        return pid > 0 && GameReturn.processAlive(app, ":game", pid) ? pid : -1;
    }

    /**
     * game, do=stop: what the in-game panel's Stop does to the process, from outside it: the run's record gets the player's "stopped" line (so the launcher
     * shows no "stopped unexpectedly" notice), then the process named by that record is ended. Only that process: a game process the record does not name
     * is left alone.
     */
    private static void stopGame(Result res) throws Request.Bad {
        int pid = gamePid();
        if (pid < 0) {
            if (GameReturn.processAlive(app, ":game", -1)) throw new Request.Bad("no_record", "有游戏进程正在运行，但运行记录中没有它的名称，因此无法从这里结束它。请在游戏自身的面板中停止。");
            throw new Request.Bad("not_running", "没有正在运行的游戏。");
        }
        try {
            Files.write(new File(app.getFilesDir(), "last-exit.txt").toPath(), "state=stopped\n".getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new Request.Bad("unwritable", "无法把运行记录标记为已停止，游戏将继续运行：" + e.getMessage());
        }
        android.os.Process.killProcess(pid);
        res.ok("游戏已按其面板「停止」的方式停止：先标记为玩家停止，再结束其进程。未保存的进度会丢失。").put("pid", pid);
    }

    /**
     * game, do=fps_cap | console_mode | second_screen | controls (GameLive): the game runs in its own process, so the request goes there as an ordered broadcast
     * for this package only. GameLink's receiver in the game (registered by GameActivity, not exported: only this app reaches it) does the work on the game's
     * main thread and sets the broadcast's result; the final receiver here takes it. The result stays pending until then, and fails with no_answer when nothing
     * came within GameLive.ANSWER_MS (or the game's screen has no receiver: the broadcast then ends with its first result code).
     */
    private static void gameLive(Request r, Result res) throws Request.Bad {
        if (gamePid() < 0) throw new Request.Bad("not_running", "没有正在运行的游戏。");
        String want = r.titleId(false), have = Status.record(app).get("title");
        if (want != null && have != null && !want.equalsIgnoreCase(have)) throw new Request.Bad("other_game", "当前运行的游戏是 " + have + "，而非 " + want + ".");
        Intent i = new Intent(GameLive.ACTION).setPackage(app.getPackageName()).addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        for (Map.Entry<String, String> e : GameLive.args(r).entrySet()) i.putExtra(e.getKey(), e.getValue());
        boolean[] over = {false};
        Runnable late = () -> {
            if (over[0]) return;
            over[0] = true;
            done(res.fail("no_answer", "游戏未响应，已等待 " + GameLive.ANSWER_MS / 1000 + " s."));
        };
        app.sendOrderedBroadcast(i, null, new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent x) {
                if (over[0]) return;   // answered after the wait ended: the result says no_answer already
                over[0] = true;
                UI.removeCallbacks(late);
                Bundle b = getResultExtras(false);
                GameLive.take(getResultCode() == Activity.RESULT_OK && b != null ? b.getString(GameLive.EXTRA_ANSWER) : null, res);
                done(res);
            }
        }, UI, Activity.RESULT_CANCELED, null, null);
        UI.postDelayed(late, GameLive.ANSWER_MS);
    }

    /** game, do=ctl: one line into the file the running game reads its live control lines from (DM_CTL: the launcher sets it to ctl.txt at every start) */
    private static void gameCtl(Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        if (gamePid() < 0) throw new Request.Bad("not_running", "没有正在运行的游戏。");
        Map<String, String> rec = Status.record(app);
        String id = rec.get("title");
        File ext = app.getExternalFilesDir(null);
        if (ext == null) throw new Request.Bad("unwritable", "应用的共享存储当前不可用。");
        // the game's environment may have turned the file off or moved it: env.txt, the game's own lines, env-<title ID>.txt, the last line wins
        String ctl = new File(ext, "ctl.txt").getPath();
        List<String> lines = new ArrayList<>(envLines(new File(ext, "env.txt")));
        if (id != null) { for (String l : Up.gameEnv(app, id).split("\n")) lines.add(l.trim()); lines.addAll(envLines(new File(ext, "env-" + id + ".txt"))); }
        for (String l : lines) if (l.startsWith("DM_CTL=")) ctl = l.substring(7).trim();
        if (ctl.isEmpty()) throw new Request.Bad("ctl_off", "该游戏启动时关闭了实时控制（其环境变量中含有 DM_CTL= 行）。");
        try (FileWriter w = new FileWriter(ctl, true)) {
            w.write(r.need("line") + "\n");
        } catch (IOException e) {
            throw new Request.Bad("unwritable", "无法写入控制文件（" + e.getMessage() + "）。adb 创建的 ctl.txt 属于 shell：请删除它，或执行 chmod 666。");
        }
        res.ok("该行已写入游戏的控制文件。如有响应，可在运行日志中查看。").put("log", rec.get("log"));
    }

    private static List<String> envLines(File f) {
        List<String> out = new ArrayList<>();
        try { if (f.isFile()) for (String l : new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n")) out.add(l.trim()); }
        catch (IOException e) { /* a file the app cannot read is one the game cannot read either */ }
        return out;
    }

    // ---- Commands on the launcher's screen ----

    private static void onScreen(Activity a, Request r, Result res) {
        try {
            switch (r.cmd) {
                case "nav": nav(a, r, res); break;
                case "scan": scan(a, res); break;
                case "build": build(a, res, r.titleId(true), false); break;
                case "reimport": reimport(a, r, res); break;
                case "import_pack": importPack(a, r, res); break;
                case "prepare": prepare(a, r, res); break;
                case "play": play(a, r, res); break;
                case "job": job(a, r, res); break;
                case "screens_off": screensOff(a, res); break;
                default: throw new Request.Bad("unknown_command", r.cmd);
            }
        } catch (Request.Bad e) {
            res.fail(e.code, e.getMessage());
        } catch (ReflectiveOperationException | RuntimeException e) {
            res.fail("internal", "上游结构变化或应用拒绝：" + e);
        }
        done(res);
    }

    private static void home(Activity a) throws ReflectiveOperationException, Request.Bad {
        CtlPort.closeBuilds(a);   // the Builds page shows in Home's place: Home itself
        if (!Up.pageOf(a).equals("home")) Up.page(a, false);
        if (!CtlPort.hasHome(a)) throw new Request.Bad("no_home", "无法绘制主界面。");
    }

    private static void nav(Activity a, Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String to = r.word("to", java.util.Arrays.asList("home", "settings", "game", "builds"));
        if (to.equals("home")) {
            home(a);
            String filter = r.word("filter", Request.FILTERS), find = r.str("find"), homeView = r.word("view", Request.VIEWS);
            if (r.on("find_clear")) find = "";
            String now = CtlPort.view(a, filter, find, homeView);
            if (filter != null && !filter.equals(now)) throw new Request.Bad("filter_unavailable", "主界面当前没有 " + filter + " 筛选器（仅在有构建进行时才会显示）。当前显示的是 " + now + ".");
            res.ok(null).put("page", "home").put("filter", now).put("view", CtlPort.homeView(a));
        } else if (to.equals("builds")) {
            String tab = r.word("tab", java.util.Arrays.asList("now", "history"));
            CtlPort.openBuilds(a, tab);
            res.ok(null).put("page", "builds").put("tab", CtlPort.buildsTab());
        } else if (to.equals("settings")) {
            Up.page(a, true);
            String section = r.str("section");
            if (section != null && !dev.peanuts.ui.SettingsPage.go(a, section))
                throw new Request.Bad("no_section", "设置页已打开，但没有名为 \"" + section + "\"。可用小节： " + String.join(", ", dev.peanuts.ui.SettingsSections.names()) + ".");
            res.ok(null).put("page", "settings").put("section", dev.peanuts.ui.SettingsPage.current());
        } else {
            String id = r.titleId(true), tab = r.word("tab", Request.TABS);
            Up.Game g = Up.game(a, id);
            if (g == null && dev.peanuts.ui.Library.scannedGame(id) != null) {   // a game without a build: its page at the Build area
                dev.nxnative.android.GamePagePort.openBuild(a, id);
                res.ok(null).put("page", "game").put("title_id", id).put("area", "build");
                return;
            }
            if (g == null) throw new Request.Bad("not_listed", id + " has no page: the library does not list it and the scan did not find it.");
            if (tab != null && !Up.hasProfile(id) && (tab.equals("performance") || tab.equals("game")))
                throw new Request.Bad("no_tab", "本应用此版本未收录的游戏只有「存档」和「存储」两个标签页。");
            Up.openGame(a, g.raw, tab);
            res.ok(null).put("page", "game").put("title_id", g.titleId).put("tab", Up.tab());
        }
    }

    private static void scan(Activity a, Result res) throws Request.Bad, ReflectiveOperationException {
        if (PeanutsPrefs.gameDirs(a).isEmpty()) throw new Request.Bad("no_game_dir", "未设置游戏文件夹（设置 › 游戏库）。");
        home(a);
        CtlPort.rescan(a);
        res.ok("正在重新读取文件夹（设置 › 游戏库 › 重新扫描）。读取结束时会发出 screen.home.scanning，游戏库随后更新。");
    }

    /** The library's build, with the files the sheet would choose. Its answer is the pipeline's: accepted (the build then shows under "build"), or refused */
    private static void build(Activity a, Result res, String id, boolean anyway) throws Request.Bad, ReflectiveOperationException {
        home(a);
        Object job = Up.job(app);
        // upstream's own Prepare: the library's builds go into the build queue (issue #348), whose Prepare waits for the packer
        if (!BuildPipeline.busy() && job != null && "running".equals(Up.jobText(job, "state")) && GameReturn.processAlive(app, ":pack", -1)) throw new Request.Bad("busy", Up.jobText(job, "name") + " 正在准备中。");
        String[] no = CtlPort.build(a, id, anyway);
        if (no != null) throw new Request.Bad(no[0], no[1]);
        if (CtlPort.building(a, id)) { res.ok("构建已开始。其进度可在 \"build\" 下查看，准备阶段则可在 \"job\" 下查看。"); return; }
        if (queuedAnswer(res, id)) return;
        // the pipeline refused: its sentence comes through buildRefused in a moment
        buildWait = res;
        UI.postDelayed(() -> { if (buildWait == res) { buildWait = null; done(res.fail("refused", "构建未能启动。")); } }, 1000);
    }

    /**
     * The sheet's Import again: the game's .nup made anew from its dumps, then the build. It replaces a file, so it wants -e confirm true as the answer to the
     * sheet's question; without it the refusal (needs_confirm) carries that question and data carries what would be used
     */
    private static void reimport(Activity a, Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(true);
        home(a);
        Object job = Up.job(app);
        if (!BuildPipeline.busy() && job != null && "running".equals(Up.jobText(job, "state")) && GameReturn.processAlive(app, ":pack", -1)) throw new Request.Bad("busy", Up.jobText(job, "name") + " 正在准备中。");
        Map<String, Object> data = new LinkedHashMap<>();
        String[] no = CtlPort.reimport(a, id, r.on("confirm"), r.on("delete_first"), data);
        for (Map.Entry<String, Object> e : data.entrySet()) res.put(e.getKey(), e.getValue());
        if (no != null) throw new Request.Bad(no[0], no[1]);
        if (CtlPort.building(a, id)) { res.ok("The import started: the old .nup is replaced when the new one is complete, then the game is built. Its progress is under \"build\"."); return; }
        if (queuedAnswer(res, id)) return;
        buildWait = res;
        UI.postDelayed(() -> { if (buildWait == res) { buildWait = null; done(res.fail("refused", "导入未能启动。")); } }, 1000);
    }

    /**
     * The game sheet's Import pack… without the picker (GitHub issue #44): the pack (a .zip made by Export pack…, or a pack folder) for a game that is not built
     * yet, with the same checks and dialogs. Pending while it is imported; then ok with what the "游戏包已导入" dialog says, or refused with its sentence
     */
    private static void importPack(Activity a, Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(true);
        home(a);
        String[] no = CtlPort.importPack(a, id, r.need("path"), out -> {
            if (out[0] == null) res.ok(out[1]);
            else res.fail(out[0], out[1]);
            done(res);
        });
        if (no != null) throw new Request.Bad(no[0], no[1]);
    }

    /** A build that went into the build queue (issue #348): ok, with its place ("queue": the place and the batch's total); false when it did not */
    private static boolean queuedAnswer(Result res, String id) {
        dev.peanuts.build.BuildQueue.Item qi = BuildPipeline.queued(id);
        dev.peanuts.build.BuildQueue q = BuildPipeline.queueNow();
        if (qi == null || q == null) return false;
        String p = q.placeText(qi);
        res.ok("当前有其他游戏正在构建：本游戏已进入构建队列" + (p.isEmpty() ? "" : ", " + p) + "。其状态可在 \"queue\" 下查看，开始构建后则可在 \"build\" 下查看。")
                .put("queue_place", q.place(qi)).put("queue_total", q.total());
        return true;
    }

    private static void watch() { dialog = null; watching = true; }

    /** Ends the watch. The dialog a command led to is its answer: its text is given back and the dialog closed (as Cancel or Back would); null when none came */
    private static String[] watched() {
        watching = false;
        AlertDialog d = dialog;
        dialog = null;
        if (d == null) return null;
        CharSequence title = d.getWindow() == null ? null : d.getWindow().getAttributes().getTitle();
        StringBuilder text = new StringBuilder();
        if (d.getWindow() != null) texts(d.getWindow().getDecorView(), text);
        try { d.dismiss(); } catch (RuntimeException e) { /* its activity is gone */ }
        String t = title == null ? "" : title.toString();
        if (t.startsWith(app.getPackageName() + "/")) t = "";   // a dialog without a title: Android names its window after the activity
        String body = text.toString().trim();
        if (!t.isEmpty() && body.startsWith(t)) body = body.substring(t.length()).trim();
        return new String[] {t, body.length() > 1500 ? body.substring(0, 1500) + "…" : body};
    }

    /** The dialog's sentences, without its buttons */
    private static void texts(View v, StringBuilder out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof Button) return;
        if (v instanceof TextView) {
            String s = String.valueOf(((TextView) v).getText()).trim();
            if (!s.isEmpty()) out.append(s).append('\n');
        } else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), out);
    }

    private static Request.Bad refusal(String[] d) { return new Request.Bad("refused", (d[0].isEmpty() ? "" : d[0] + ": ") + d[1]); }

    /** Home's Play: the font check of a cover's tap, then MainActivity.launch with its pack choice (mods) and its checks. A dialog it shows is the refusal */
    private static void play(Activity a, Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(true);
        Up.Game g = Up.game(a, id);
        if (g == null) throw new Request.Bad("not_listed", id + " 不是主界面可运行的游戏：请先构建。");
        if (CtlPort.building(a, id)) throw new Request.Bad("busy", g.name + " 正在构建中。");
        String fonts = CtlPort.fonts(a, id, g.name);
        if (fonts != null) throw new Request.Bad("fonts_needed", fonts);
        String local = r.str("local");   // Peanuts Local: arm the start as Play together does (dev.peanuts.local.LocalStart); a plain play clears an armed one
        if (local != null) {
            String why = dev.peanuts.local.LocalStart.startForCtl(a, id, local, r.str("room"));
            if (why != null) throw new Request.Bad("local_refused", why);
        } else {
            dev.peanuts.local.LocalStart.clear(a);
        }
        launched = null;
        watch();
        String[] d;
        try { Up.launch(a, g.raw); } finally { d = watched(); }
        Launch l = launched;
        if (l != null && l.titleId.equalsIgnoreCase(id)) {
            res.ok("游戏已启动。").put("title_id", l.titleId).put("game", l.game).put("pack", l.pack).put("mods_pack", dev.peanuts.build.ModdedBuild.isVariantPack(new File(l.pack)));
            return;
        }
        if (d != null) throw refusal(d);
        throw new Request.Bad("not_started", "「运行」未能启动游戏，也未弹出任何对话框。");
    }

    /** Storage › Prepare again without its question: the card checks the dump off the main thread, then starts the job or says why not in a dialog */
    private static void prepare(Activity a, Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(true);
        Up.Game g = Up.game(a, id);
        if (g == null) throw new Request.Bad("not_listed", id + " 不在主界面列表中：请先构建。");
        if (!Up.hasProfile(id)) throw new Request.Bad("not_in_app", "此应用版本不包含 " + g.name + ".");
        File dump = new File(g.gameDir);
        if (!Up.isDump(dump)) throw new Request.Bad("not_a_dump", "重新准备只能基于转储文件夹或 .nup 进行：" + dump.getName() + " 两者都不是。");
        home(a);
        // while the library builds or its queue waits, Prepare again goes into the build queue (issue #348), as Storage › Prepare again does (Ondevice.prepare)
        if (BuildPipeline.busy()) {
            if (CtlPort.building(a, id)) throw new Request.Bad("busy", g.name + " 正在构建中。");
            if (!dev.peanuts.ui.Library.queuePrepare(a, dump)) throw new Request.Bad("refused", "“再次准备”未能加入构建队列。");
            if (!queuedAnswer(res, id)) throw new Request.Bad("refused", "“再次准备”未能加入构建队列。");
            return;
        }
        Object panel = Up.panel(a);
        if (panel == null) throw new Request.Bad("no_home", "主界面上没有「准备」卡片。");
        watch();
        try { Up.panelPrepareAgain(panel, dump); } catch (ReflectiveOperationException | RuntimeException e) { watched(); throw e; }
        long until = System.currentTimeMillis() + PREPARE_MS;
        UI.postDelayed(new Runnable() {
            @Override public void run() {
                if (dialog != null && dialog.isShowing()) {
                    String[] d = watched();
                    if (d[0].equals("Ready to play") || d[0].equals("已可游玩")) done(res.ok(d[1]));   // the pack fits already: nothing to prepare (PEANUTS: the dialog's title is the player's words)
                    else done(res.fail("refused", (d[0].isEmpty() ? "" : d[0] + ": ") + d[1]));
                    return;
                }
                Object job = Up.job(app);
                try {
                    if (job != null && id.equalsIgnoreCase(Up.jobText(job, "titleId")) && ((Number) Up.call(job, "updated")).longValue() >= r.time - 2000) {
                        String s = Up.jobText(job, "state");
                        if (s.equals("running") || s.equals("pending") || s.equals("paused")) { watched(); done(res.ok("准备已开始。其进度可在 \"job\" 下查看。")); return; }
                    }
                } catch (ReflectiveOperationException | RuntimeException e) { /* the job does not read yet: asked again */ }
                if (System.currentTimeMillis() > until) { watched(); done(res.fail("no_answer", "「准备」卡片 30 秒内没有响应。当前状态见 \"job\"。")); return; }
                UI.postDelayed(this, 500);
            }
        }, 500);
    }

    /** job, do=resume / retry / try_anyway: the buttons of the card that shows, the library's build card first (a build that stopped in Prepare shows only that one) */
    private static void job(Activity a, Request r, Result res) throws Request.Bad, ReflectiveOperationException {
        String id = r.titleId(false), act = r.action();
        home(a);
        // a paused build queue (issue #348): resume goes on with its first game, where it stopped (the Up next card's Resume)
        dev.peanuts.build.BuildQueue q = BuildPipeline.queueNow();
        dev.peanuts.build.BuildQueue.Item first = q == null ? null : q.next();
        if (act.equals("resume") && BuildPipeline.held() && first != null && (id == null || id.equalsIgnoreCase(first.titleId()))) {
            BuildPipeline.release(app);
            res.ok("构建队列将继续处理 " + first.name() + " （来自「接下来」卡片的「继续」按钮）。").put("what", "queue");
            return;
        }
        Map<String, Object> card = CtlPort.buildCard();
        String failed = card != null && Boolean.TRUE.equals(card.get("failed")) ? String.valueOf(card.get("title_id")) : null;
        if (failed != null && id != null && !id.equalsIgnoreCase(failed)) failed = null;
        boolean anyway = act.equals("try_anyway");
        if (failed != null || anyway && id != null && CtlPort.wouldAsk(a, id)) {
            // the build card's Resume, or its Retry and the sheet's Build; try_anyway is the answer to the sheet's "Build anyway?"
            build(a, res, failed != null ? failed : id, anyway);
            return;
        }
        Object panel = Up.panel(a), job = panel == null ? null : Up.panelJob(panel);
        if (job == null || id != null && !id.equalsIgnoreCase(Up.jobText(job, "titleId"))) throw new Request.Bad("no_job", "没有已停止的构建或准备任务" + (id == null ? "." : " / " + id + "."));
        watch();
        boolean need;
        try { need = Up.needAccess(a, (File) Up.call(job, "dump")); } finally { watched(); }
        if (need) throw new Request.Bad("need_access", "本应用需要「所有文件访问」权限才能读取游戏转储。");
        if (anyway) {
            if (!Up.panelOffersAnyway(panel)) throw new Request.Bad("not_offered", "「准备」卡片目前不提供「仍然尝试」（只有当失败原因与未测试版本有关时才会提供）。");
            Up.panelTryAnyway(panel, job);
            res.ok("任务将在放宽检查的情况下继续（即卡片上的「仍然尝试」）：游戏可能无法启动或画面显示异常。");
            return;
        }
        String button = Up.panelButton(panel);
        if (button.equals("暂停")) throw new Request.Bad("running", "任务已在运行中。");
        if (button.isEmpty()) throw new Request.Bad("not_offered", "「准备」卡片当前没有「继续」或「重试」可按：" + Up.jobText(job, "state") + ".");
        watch();
        String[] d;
        try { Up.panelGoOrPause(panel); } finally { d = watched(); }
        if (d != null) throw refusal(d);
        res.ok("卡片上的 " + button + " 按钮已按下。").put("button", button);
    }

    private static void screensOff(Activity a, Result res) throws Request.Bad, ReflectiveOperationException {
        Object job = Up.job(app);
        boolean builds = BuildPipeline.busy() || job != null && "running".equals(Up.jobText(job, "state"));   // busy: a game builds, or the build queue waits to build the next (issue #348), as Home shows the button
        if (!builds) throw new Request.Bad("nothing_builds", "熄屏功能仅用于构建进行时：当前没有正在构建的任务。");
        ScreensOff.show(a);
        if (!ScreensOff.on()) throw new Request.Bad("refused", "无法遮盖屏幕。");
        res.ok("构建期间屏幕将保持黑屏。轻点屏幕、按手柄按键，或使用带 on=false 的 screens_off 命令即可恢复。");
    }
}
