package dev.peanuts.mods;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * .pchtxt → IPS（用户令「Mod 也要在线下载」）。网上的 Mod 包十有八九是模拟器那一套：{@code exefs/<版本>.pchtxt}，即 switch-pchtxt 格式的
 * 文本补丁；Atmosphère / 本应用的构建只认 {@code exefs_patches/<set>/<build id>.ips(32)}（{@code dm/tools/patch_ips.py}）。不转换就等于装了个
 * 什么也不做的 Mod，所以导入时在这里就地转成 IPS。
 * <p>
 * pchtxt 的要点（{@code switch-pchtxt} 的格式）：
 * <ul>
 * <li>{@code @nsobid-<32+ 位十六进制>}：补丁针对的模块构建 ID。{@code 32} 位 = 0x20 字节 NSO 头里前 16 字节的模块 ID；写出时按本应用的
 *     约定取<b>前 16 位</b>作文件名（{@code patch_ips.py stem_matches} 对 16 位前缀一律命中，更长的名字还要求后面的字节全为零，
 *     而 NSO 的 0x20 字节里后面往往是别的值）。</li>
 * <li>{@code @flag offset_shift 0x100}：后面偏移要加的基数——IPS 的偏移是"从 NSO 文件开头算"，而 NSO 有 0x100 字节头，模块的内存偏移要
 *     +0x100 才是文件偏移（Atmosphère 的 ldr_patcher 反过来减 0x100）。没写这一行时按 0x100 处理（main 都是这种）。</li>
 * <li>{@code @enabled} … {@code @stop}：一段生效的补丁；每行 {@code <偏移> <数据…>}，{@code //} 之后是注释。一段里可以有多行，也可以有多段。</li>
 * </ul>
 * 认不出的行一律跳过（{@code @flag print_values}、{@code @Created by …} 这类标注没有作用）。一条补丁都读不出来时返回 null，让调用方保留原件，
 * 不把一个空补丁当成功。
 */
final class Pchtxt {
    private Pchtxt() {}

    /** 一次转换的结果：文件名（构建 ID 前 16 位 + ".ips"）、IPS 内容；认不出时 null */
    static final class Converted {
        final String name, build16;
        final byte[] ips;
        Converted(String build16, byte[] ips) { this.build16 = build16; this.name = build16 + ".ips"; this.ips = ips; }
    }

    /** 一个 .pchtxt 文件转成 IPS；认不出构建 ID 或没有任何 @enabled 行时 null */
    static Converted convert(File f) {
        try { return convert(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); }
        catch (IOException | RuntimeException e) { return null; }
    }

    static Converted convert(String text) {
        String build = null;
        long shift = 0x100, shiftSeen = 0;
        boolean enabled = false;
        List<long[]> offsets = new ArrayList<>();     // 与 records 一一对应
        List<byte[]> records = new ArrayList<>();
        for (String raw : text.replace("\r\n", "\n").split("\n")) {
            String line = raw;
            int cm = line.indexOf("//");
            if (cm >= 0) line = line.substring(0, cm);
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("@")) {
                String l = line.toLowerCase(Locale.ROOT);
                if (l.startsWith("@nsobid-")) {
                    String id = line.substring(8).trim();
                    int sp = id.indexOf(' ');
                    if (sp > 0) id = id.substring(0, sp);
                    if (id.matches("[0-9A-Fa-f]{16,}")) build = id.substring(0, 16).toUpperCase(Locale.ROOT);
                } else if (l.startsWith("@flag")) {
                    String[] p = line.split("\\s+");
                    if (p.length >= 3 && p[1].equalsIgnoreCase("offset_shift")) {
                        try { shift = Long.decode(p[2].replaceAll("^0[xX]", "0x")); shiftSeen = 1; } catch (NumberFormatException ignored) { }
                    }
                } else if (l.equals("@enabled")) enabled = true;
                else if (l.equals("@stop")) enabled = false;
                continue;
            }
            if (!enabled) continue;
            String[] tok = line.split("\\s+");
            if (tok.length < 2 || !tok[0].matches("[0-9A-Fa-f]{1,8}")) continue;
            long off;
            try { off = Long.parseLong(tok[0], 16); } catch (NumberFormatException e) { continue; }
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            boolean ok = true;
            for (int i = 1; i < tok.length; i++) {
                String h = tok[i];
                if (!h.matches("[0-9A-Fa-f]{2,}") || h.length() % 2 != 0) { ok = false; break; }   // 不是十六进制：这一行不要
                for (int j = 0; j + 2 <= h.length(); j += 2) data.write(Integer.parseInt(h.substring(j, j + 2), 16));
            }
            if (!ok || data.size() == 0) continue;
            offsets.add(new long[] {off + (shiftSeen == 1 ? shift : 0x100)});
            records.add(data.toByteArray());
        }
        if (build == null || records.isEmpty()) return null;
        byte[] ips = ips(offsets, records);
        return ips == null ? null : new Converted(build, ips);
    }

    /** IPS（偏移在 3 字节内）或 IPS32（超出时）；两者都是 Atmosphère 的格式，见 dm/tools/ips.py 的文件头注释 */
    private static byte[] ips(List<long[]> offsets, List<byte[]> records) {
        boolean wide = false;
        for (long[] o : offsets) if (o[0] > 0xFFFFFFL) wide = true;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] magic = (wide ? "IPS32" : "PATCH").getBytes(StandardCharsets.US_ASCII);
        o.write(magic, 0, magic.length);
        for (int i = 0; i < records.size(); i++) {
            long off = offsets.get(i)[0];
            byte[] data = records.get(i);
            int at = 0;
            while (at < data.length) {                       // 一条记录最多 0xFFFF 字节，长的切开
                int n = Math.min(data.length - at, 0xFFFF);
                if (wide) { for (int b = 3; b >= 0; b--) o.write((int) (off >> (8 * b)) & 0xFF); }
                else { for (int b = 2; b >= 0; b--) o.write((int) (off >> (8 * b)) & 0xFF); }
                o.write((n >> 8) & 0xFF); o.write(n & 0xFF);
                o.write(data, at, n);
                at += n; off += n;
            }
        }
        byte[] end = (wide ? "EEOF" : "EOF").getBytes(StandardCharsets.US_ASCII);
        o.write(end, 0, end.length);
        return o.toByteArray();
    }
}
