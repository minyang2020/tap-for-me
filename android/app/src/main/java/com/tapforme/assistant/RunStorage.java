package com.tapforme.assistant;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Keeps the debug screenshots the app writes to its own private storage small.
 *
 * The agent saves one annotated screenshot per step while it runs; before this class existed
 * every run left up to 40 images behind and old files piled up. Now only the newest
 * {@link #KEEP_SCREENSHOTS} images are kept on the phone (across both engines), and the rest
 * are deleted after every save, at the end of a run, and when the app or the floating dot starts.
 *
 * This only touches the app's private files directory (files/agent and files/probe). It never
 * looks at the phone gallery or at screenshots taken by other apps.
 */
public final class RunStorage {
    /** How many step screenshots are kept on the phone, across both engines. */
    public static final int KEEP_SCREENSHOTS = 4;

    private RunStorage() {}

    private static File agentDir(Context c) {
        File d = new File(c.getFilesDir(), "agent");
        if (!d.exists()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        return d;
    }

    private static boolean isStepScreenshot(String name) {
        if (!name.endsWith(".jpg")) return false;
        return name.startsWith("step-") || name.startsWith("react-step-");
    }

    /** Delete old step screenshots, keeping only the newest {@link #KEEP_SCREENSHOTS}. */
    public static int prune(Context c) {
        return prune(c, KEEP_SCREENSHOTS);
    }

    /**
     * Keep at most {@code keep} step screenshots (newest first). {@code keep == 0} clears all.
     * Also removes leftover *.tmp files in the app's private debug folders.
     *
     * @return how many files were deleted
     */
    public static synchronized int prune(Context c, int keep) {
        if (c == null) return 0;
        int deleted = 0;
        try {
            File dir = agentDir(c);
            File[] files = dir.listFiles();
            if (files != null) {
                List<File> shots = new ArrayList<>();
                for (File f : files) {
                    if (!f.isFile()) continue;
                    String n = f.getName();
                    if (n.endsWith(".tmp")) {
                        if (f.delete()) deleted++;
                    } else if (isStepScreenshot(n)) {
                        shots.add(f);
                    }
                }
                shots.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                for (int i = Math.max(0, keep); i < shots.size(); i++) {
                    if (shots.get(i).delete()) deleted++;
                }
            }
            // The probe overwrites latest*.jpg on every snapshot, but clean stray temp files too.
            File probe = new File(c.getFilesDir(), "probe");
            File[] pf = probe.listFiles();
            if (pf != null) {
                for (File f : pf) {
                    if (f.isFile() && f.getName().endsWith(".tmp") && f.delete()) deleted++;
                }
            }
        } catch (Exception ignored) {}
        return deleted;
    }

    /**
     * Delete all screenshots the app saved (step images and probe snapshots).
     * Used by the "清理截图" button on the log page. Returns how many image files were removed.
     */
    public static synchronized int clearScreenshots(Context c) {
        if (c == null) return 0;
        int deleted = prune(c, 0);
        try {
            File probe = new File(c.getFilesDir(), "probe");
            File[] pf = probe.listFiles();
            if (pf != null) {
                for (File f : pf) {
                    if (!f.isFile()) continue;
                    String n = f.getName();
                    if (n.endsWith(".jpg") || n.endsWith(".png")) {
                        if (f.delete()) deleted++;
                    }
                }
            }
        } catch (Exception ignored) {}
        return deleted;
    }

    /** Number of screenshots currently kept in the app's private agent and probe folders. */
    public static int countScreenshots(Context c) {
        if (c == null) return 0;
        int n = 0;
        try {
            File[] files = new File(c.getFilesDir(), "agent").listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && isStepScreenshot(f.getName())) n++;
                }
            }
            File[] pf = new File(c.getFilesDir(), "probe").listFiles();
            if (pf != null) {
                for (File f : pf) {
                    if (isImage(f.getName())) n++;
                }
            }
        } catch (Exception ignored) {}
        return n;
    }

    /** Total bytes of the screenshots currently kept. */
    public static long screenshotsBytes(Context c) {
        if (c == null) return 0;
        long total = 0;
        try {
            File[] files = new File(c.getFilesDir(), "agent").listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && isStepScreenshot(f.getName())) total += f.length();
                }
            }
            File[] pf = new File(c.getFilesDir(), "probe").listFiles();
            if (pf != null) {
                for (File f : pf) {
                    if (isImage(f.getName())) total += f.length();
                }
            }
        } catch (Exception ignored) {}
        return total;
    }

    private static boolean isImage(String name) {
        return name.endsWith(".jpg") || name.endsWith(".png");
    }

    /** Human readable size, e.g. "320 KB" or "1.2 MB". */
    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
