package com.tapforme.assistant;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * A tiny plain-language run log stored on the phone (files/runlog.txt).
 *
 * Only key events are recorded: the task started, what it tapped, what needed confirmation,
 * and how it ended. Lines are written in everyday Chinese (e.g. "第 3 步：点了「视频通话」")
 * instead of raw model / policy codes. API keys, passwords and typed text are never logged.
 * The file is capped at {@link #MAX_LINES} lines; older lines fall off automatically.
 */
public final class RunLog {
    private static final String TAG = "TapForMe";
    private static final String FILE_NAME = "runlog.txt";
    private static final int MAX_LINES = 120;
    private static final Object LOCK = new Object();

    public static final String INFO = "信息";
    public static final String OK = "成功";
    public static final String WARN = "提醒";
    public static final String ERROR = "错误";

    private RunLog() {}

    public static final class Entry {
        public final String time;
        public final String level;
        public final String message;
        public final String line;

        Entry(String time, String level, String message, String line) {
            this.time = time;
            this.level = level;
            this.message = message;
            this.line = line;
        }

        static Entry parse(String raw) {
            if (raw == null) return null;
            String[] parts = raw.split(" \\| ", 3);
            if (parts.length != 3) return null;
            return new Entry(parts[0], parts[1], parts[2], raw);
        }
    }

    public static void info(Context c, String msg) { add(c, INFO, msg); }
    public static void ok(Context c, String msg) { add(c, OK, msg); }
    public static void warn(Context c, String msg) { add(c, WARN, msg); }
    public static void error(Context c, String msg) { add(c, ERROR, msg); }

    /** Append one simple line. Safe to call from any thread. */
    public static void add(Context c, String level, String msg) {
        if (c == null || msg == null) return;
        String clean = msg.replace('\n', ' ').replace('\r', ' ').trim();
        if (clean.isEmpty()) return;
        if (clean.length() > 160) clean = clean.substring(0, 160) + "…";
        Context app = c.getApplicationContext();
        String stamp = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
        String line = stamp + " | " + level + " | " + clean;
        synchronized (LOCK) {
            try {
                File dir = app.getFilesDir();
                File f = new File(dir, FILE_NAME);
                List<String> lines = readLines(f);
                lines.add(line);
                while (lines.size() > MAX_LINES) lines.remove(0);
                StringBuilder sb = new StringBuilder();
                for (String l : lines) sb.append(l).append('\n');
                byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
                File tmp = new File(dir, FILE_NAME + ".tmp");
                FileOutputStream fos = new FileOutputStream(tmp);
                try {
                    fos.write(data);
                } finally {
                    try { fos.close(); } catch (Exception ignored) {}
                }
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
                if (!tmp.renameTo(f)) {
                    // Fallback: write directly so a rename quirk never loses the log.
                    FileOutputStream direct = new FileOutputStream(f);
                    try {
                        direct.write(data);
                    } finally {
                        try { direct.close(); } catch (Exception ignored) {}
                    }
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            } catch (Exception e) {
                Log.w(TAG, "runlog write failed: " + e.getClass().getSimpleName());
            }
        }
        Log.i(TAG, "[log] " + level + " " + clean);
    }

    /** All kept entries, newest first. */
    public static List<Entry> recent(Context c) {
        List<Entry> out = new ArrayList<>();
        if (c == null) return out;
        synchronized (LOCK) {
            for (String line : readLines(new File(c.getApplicationContext().getFilesDir(), FILE_NAME))) {
                Entry e = Entry.parse(line);
                if (e != null) out.add(e);
            }
        }
        Collections.reverse(out);
        return out;
    }

    public static void clear(Context c) {
        if (c == null) return;
        synchronized (LOCK) {
            File f = new File(c.getApplicationContext().getFilesDir(), FILE_NAME);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    /** Plain text of all kept entries, oldest first (handy for copying or sharing). */
    public static String exportText(Context c) {
        List<Entry> list = recent(c);
        StringBuilder sb = new StringBuilder();
        for (int i = list.size() - 1; i >= 0; i--) sb.append(list.get(i).line).append('\n');
        return sb.toString();
    }

    private static List<String> readLines(File f) {
        List<String> out = new ArrayList<>();
        if (f == null || !f.exists()) return out;
        try {
            byte[] data = new byte[(int) Math.min(f.length(), 256 * 1024)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int off = 0;
                while (off < data.length) {
                    int n = in.read(data, off, data.length - off);
                    if (n < 0) break;
                    off += n;
                }
                if (off < data.length) {
                    byte[] cut = new byte[off];
                    System.arraycopy(data, 0, cut, 0, off);
                    data = cut;
                }
            }
            for (String l : new String(data, StandardCharsets.UTF_8).split("\n")) {
                String t = l.trim();
                if (!t.isEmpty()) out.add(t);
            }
        } catch (Exception ignored) {}
        return out;
    }
}
