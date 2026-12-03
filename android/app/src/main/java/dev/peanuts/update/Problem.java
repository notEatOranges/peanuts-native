package dev.peanuts.update;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;

import javax.net.ssl.SSLException;

/**
 * Why an app update did not go on, in the player's words: what did not finish, what is left as it was, and what to do next. The raw reason is for the log
 * ({@link #detail}). Whatever it is, the installed app stays as it is. No Android classes (UpdateJvmTest).
 */
public final class Problem extends IOException {
    private static final long serialVersionUID = 1L;

    /** What the player can do about it: the page's main button */
    public enum Next {
        /** Try the same step again */ RETRY,
        /** Start the download from its beginning */ AGAIN,
        /** Get the APK from the release page in the browser */ PAGE,
        /** Android's storage settings */ STORAGE,
        /** Download although the network is metered */ ANYWAY
    }

    public enum Why {
        OFFLINE("无网络", "重新联网后，下载会从中断的地方继续。", Next.RETRY),
        CHECK_OFFLINE("无网络", "应用无法向 GitHub 查询新版本。联网后再检查一次。", Next.RETRY),
        SLOW("GitHub 没有响应", "连接太慢，或者 GitHub 太忙。下载会从中断的地方继续。", Next.RETRY),
        SECURE("无法建立安全连接", "请先用浏览器打开一个网页：这个 Wi-Fi 可能需要登录。也请检查本机的日期和时间。", Next.RETRY),
        HOST("这个网络把下载导向了别处", "没有从那边的地址取走任何内容。这个 Wi-Fi 可能需要登录：先用浏览器打开一个网页，再试一次。", Next.RETRY),
        BUSY("GitHub 限制了这个网络的下载次数", "请稍后再试，或换一个网络。", Next.RETRY),
        SERVER("GitHub 出了问题", "已下载的部分会保留。请过几分钟再试。", Next.RETRY),
        GONE("这个版本已经不存在了", "请重新检查更新，或打开发布页面。", Next.PAGE),
        LIST("无法读取返回的内容", "这个网络可能代替 GitHub 做了应答，例如 Wi-Fi 登录页。先用浏览器打开一个网页，再检查一次。", Next.RETRY),
        METERED("这个网络可能产生流量费用", "已下载的内容不会丢失。连上 Wi-Fi 后继续，或者现在就下载。", Next.ANYWAY),
        NO_SPACE("空间不足", "请先腾出空间，然后继续。", Next.STORAGE),
        NOT_WRITTEN("下载无法保存", "如果再次出现，请重启设备。", Next.RETRY),
        MISMATCH("下载的文件已损坏", "它不是发布页列出的那个文件，因此已被删除，没有安装。", Next.AGAIN),
        NO_CHECKSUM("这个发布无法校验", "它没有列出校验值，所以应用不会安装它。请从发布页面获取。", Next.PAGE),
        TOO_BIG("这个发布太大了", "应用最多下载 1 GB。请从发布页面获取。", Next.PAGE),
        CANCELLED("下载已停止", "已下载的部分会保留。", Next.RETRY),

        OTHER_APP("这不是花生", "这个文件是别的应用，所以没有安装。", Next.PAGE),
        OTHER_SIGNER("签名来自其他人", "这个文件的签名密钥和应用的不一致，所以没有安装。你的应用、游戏和存档都保持原样。", Next.PAGE),
        OLDER("这不是更新的版本", "Android 不允许用旧版本覆盖新版本。你的应用保持原样。", Next.PAGE),
        ANDROID("这个版本无法在这台设备上运行", "它需要更新的 Android 版本或另一台设备。你的应用保持原样。", Next.PAGE),
        GAME_RUNS("有游戏正在运行", "安装会关闭应用。请先在游戏里存档并退出，然后再安装。", Next.RETRY),
        BUILD_RUNS("有构建正在进行", "安装会关闭应用。请等构建完成，或在「构建」里暂停它，然后再安装。", Next.RETRY),
        NOT_ALLOWED("还没有安装权限", "Android 会询问一次：请允许花生安装应用。下载的文件会保留。", Next.RETRY),
        ABORTED("未安装", "你或 Android 关闭了询问。下载的文件会保留，随时可以安装。", Next.RETRY),
        BLOCKED("Android 阻止了安装", "Play 保护机制、其他安全应用或本设备的管理者阻止了它。下载的文件会保留。", Next.PAGE),
        CONFLICT("与已安装的应用不兼容", "你的应用、游戏和存档都保持原样。不要为了绕过它而卸载应用：那会删掉这些内容。请到发布页面反馈。", Next.PAGE),
        INVALID("Android 无法读取这个文件", "没有安装。请重新下载。", Next.AGAIN),
        TIMEOUT("Android 没有在规定时间内完成", "下载的文件会保留。请重试。", Next.RETRY),
        INSTALLER("未安装", "Android 没有给出原因。下载的文件会保留。请重试，或者先重启设备。", Next.RETRY);

        public final String title, text;
        public final Next next;
        Why(String title, String text, Next next) { this.title = title; this.text = text; this.next = next; }
    }

    public final Why why;
    /** The sentence for the player: the Why's own, with a number or a time where one is known */
    public final String text;
    /** For the log only */
    public final String detail;

    public Problem(Why why, String detail) { this(why, why.text, detail); }

    Problem(Why why, String text, String detail) {
        super(why + (detail == null || detail.isEmpty() ? "" : " 里选「" + detail));
        this.why = why; this.text = text; this.detail = detail;
    }

    /** NO_SPACE, with how much is missing */
    static Problem space(long need, long free) {
        return new Problem(Why.NO_SPACE, "本次更新需要 " + mb(need) + " 空闲空间，当前只有 " + mb(free) + "。请先腾出 " + mb(Math.max(1 << 20, need - free)) + "，然后继续。", need + " needed, " + free + " free");
    }

    /** BUSY, with the time GitHub allows the next request ("X-RateLimit-Reset" or "Retry-After", as Unix seconds; 0 when it did not say) */
    static Problem busy(long until, long now, String detail) {
        long min = until <= 0 ? 0 : Math.max(1, (until - now + 59) / 60);
        return min == 0 || min > 24 * 60 ? new Problem(Why.BUSY, detail)
                : new Problem(Why.BUSY, "请 " + (min == 1 ? "1 分钟后" : min < 60 ? min + " 分钟后" : min < 90 ? "1 小时后" : (min + 30) / 60 + " 小时后") + "再试，或换一个网络。", detail);
    }

    /** A network failure as a Problem; check: while asking for the list (nothing is being downloaded) */
    public static Problem of(Throwable e, boolean check) {
        if (e instanceof Problem) return (Problem) e;
        String d = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " 里选「" + e.getMessage());
        if (e instanceof SSLException) return new Problem(Why.SECURE, d);
        if (e instanceof SocketTimeoutException) return check ? new Problem(Why.CHECK_OFFLINE, d) : new Problem(Why.SLOW, d);
        if (e instanceof UnknownHostException || e instanceof ConnectException || e instanceof NoRouteToHostException || e instanceof SocketException || e instanceof IOException && !check)
            return new Problem(check ? Why.CHECK_OFFLINE : Why.OFFLINE, d);
        if (check) return new Problem(e instanceof IOException ? Why.CHECK_OFFLINE : Why.LIST, d);
        return new Problem(Why.NOT_WRITTEN, d);
    }

    public static String mb(long bytes) { return bytes >= 1L << 30 ? String.format(Locale.US, "%.1f GB", bytes / 1073741824.0) : Math.max(1, Math.round(bytes / 1048576.0)) + " MB"; }
}
