package com.tapforme.assistant;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Executes ONE already-approved primitive on the phone. It contains no policy: callers must
 * evaluate the decision first. All gestures go through the accessibility service, which is the
 * only component that can inject touches on behalf of this app.
 */
public final class ActionExecutor {
    private static final String TAG = "TapForMe";

    private ActionExecutor() {}

    /** Outcome of a primitive, kept small for the trace. */
    public static final class Outcome {
        public boolean ok;
        public String error = "";
        public Outcome(boolean ok, String error) { this.ok = ok; this.error = error == null ? "" : error; }
    }

    /** Resolve a decision's target to raw screen pixels inside the snapshot that produced it. */
    public static int[] pointFor(ScreenSnapshot snap, AgentDecision d) {
        if (snap == null || d == null) return null;
        return pointFor(snap, d.target, d.x, d.y);
    }

    /** Same mapping as {@link #pointFor(ScreenSnapshot, AgentDecision)} for the generic agent. */
    public static int[] pointFor(ScreenSnapshot snap, ReActAction d) {
        if (snap == null || d == null) return null;
        return pointFor(snap, d.target, d.x, d.y);
    }

    private static int[] pointFor(ScreenSnapshot snap, Integer target, Integer x, Integer y) {
        if (snap == null) return null;
        if (x != null && y != null) {
            int imgW = Math.max(1, Math.round(snap.rawW * snap.scale));
            int imgH = Math.max(1, Math.round(snap.rawH * snap.scale));
            if (x < 0 || x > imgW || y < 0 || y > imgH) return null;
            int px = (int) Math.round(x / (double) snap.scale);
            int py = (int) Math.round(y / (double) snap.scale);
            px = Math.max(0, Math.min(snap.rawW - 1, px));
            py = Math.max(0, Math.min(snap.rawH - 1, py));
            return new int[]{px, py};
        }
        if (target != null) {
            JSONArray nodes = snap.json.optJSONArray("nodes");
            if (nodes == null) return null;
            for (int i = 0; i < nodes.length(); i++) {
                JSONObject o = nodes.optJSONObject(i);
                if (o == null || o.optInt("i", -1) != target) continue;
                JSONArray b = o.optJSONArray("bounds");
                if (b == null || b.length() != 4) return null;
                int cx = (b.optInt(0) + b.optInt(2)) / 2;
                int cy = (b.optInt(1) + b.optInt(3)) / 2;
                return new int[]{Math.max(0, Math.min(snap.rawW - 1, cx)),
                        Math.max(0, Math.min(snap.rawH - 1, cy))};
            }
        }
        return null;
    }

    public static Outcome openApp(Context ctx, String pkg) {
        try {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null && "com.tencent.mm".equals(pkg)) {
                launch = new Intent().setComponent(new ComponentName("com.tencent.mm", "com.tencent.mm.ui.LauncherUI"));
            }
            if (launch == null) return new Outcome(false, "没有找到应用 " + pkg);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(launch);
            return new Outcome(true, "");
        } catch (Exception e) {
            return new Outcome(false, "打开应用失败: " + e.getClass().getSimpleName());
        }
    }

    public static Outcome tap(int x, int y) {
        return gesture(x, y, x, y, 70);
    }

    public static Outcome longPress(int x, int y) {
        return gesture(x, y, x, y, 720);
    }

    public static Outcome swipe(int screenW, int screenH, String direction) {
        int cx = screenW / 2, cy = screenH / 2;
        if ("up".equals(direction)) return gesture(cx, (int) (screenH * 0.72), cx, (int) (screenH * 0.28), 320);
        if ("down".equals(direction)) return gesture(cx, (int) (screenH * 0.28), cx, (int) (screenH * 0.72), 320);
        if ("left".equals(direction)) return gesture((int) (screenW * 0.78), cy, (int) (screenW * 0.22), cy, 320);
        if ("right".equals(direction)) return gesture((int) (screenW * 0.22), cy, (int) (screenW * 0.78), cy, 320);
        return new Outcome(false, "滑动方向无效");
    }

    /** Free-form swipe between two raw-screen points (used for precise drags / scrolls). */
    public static Outcome swipe(int x1, int y1, int x2, int y2, long durationMs) {
        return gesture(x1, y1, x2, y2, Math.max(50L, Math.min(1500L, durationMs)));
    }

    public static Outcome back() {
        HelperAccessibilityService svc = HelperAccessibilityService.get();
        if (svc == null) return new Outcome(false, "无障碍服务没有连接");
        try {
            final boolean[] ok = new boolean[1];
            runOnMain(() -> {
                ok[0] = svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                return null;
            });
            return ok[0] ? new Outcome(true, "") : new Outcome(false, "系统返回键未执行");
        } catch (Exception e) {
            return new Outcome(false, "系统返回键失败: " + e.getClass().getSimpleName());
        }
    }

    /** Put an explicit, task-provided string on the clipboard (never reads the clipboard). */
    public static Outcome setClipboard(Context ctx, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return new Outcome(false, "剪贴板不可用");
            cm.setPrimaryClip(ClipData.newPlainText("帮我点手机", text));
            return new Outcome(true, "");
        } catch (Exception e) {
            return new Outcome(false, "写剪贴板失败: " + e.getClass().getSimpleName());
        }
    }

    /**
     * Vision-mode typing primitive for custom-drawn inputs (WeChat exposes no accessibility
     * nodes, so ACTION_SET_TEXT cannot be used): put only the task-provided text on the
     * clipboard, tap the input, then long-press it to open the edit menu. The next model step
     * must explicitly recognise and tap "粘贴"; nothing is inserted until that separate step.
     */
    public static Outcome seedPasteAt(Context ctx, int x, int y, String text) {
        Outcome clip = setClipboard(ctx, text);
        if (!clip.ok) return clip;
        SystemClock.sleep(220);
        Outcome t = tap(x, y);
        if (!t.ok) return t;
        SystemClock.sleep(380);
        Outcome lp = longPress(x, y);
        if (!lp.ok) return lp;
        SystemClock.sleep(520);
        return new Outcome(true, "");
    }

    private static Outcome gesture(int x1, int y1, int x2, int y2, long durationMs) {
        HelperAccessibilityService svc = HelperAccessibilityService.get();
        if (svc == null) return new Outcome(false, "无障碍服务没有连接");
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicBoolean completed = new AtomicBoolean(false);
        final boolean[] dispatched = new boolean[1];
        final String[] dispatchError = new String[1];
        try {
            Path path = new Path();
            path.moveTo(x1, y1);
            if (x2 != x1 || y2 != y1) path.lineTo(x2, y2);
            final GestureDescription g = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, Math.max(30, durationMs)))
                    .build();
            final AccessibilityService.GestureResultCallback cb = new AccessibilityService.GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    completed.set(true);
                    latch.countDown();
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    latch.countDown();
                }
            };
            runOnMain(() -> {
                try {
                    dispatched[0] = svc.dispatchGesture(g, cb, null);
                } catch (Exception e) {
                    dispatchError[0] = e.getClass().getSimpleName();
                }
                return null;
            });
            if (dispatchError[0] != null) return new Outcome(false, "手势异常: " + dispatchError[0]);
            if (!dispatched[0]) return new Outcome(false, "系统拒绝注入手势");
            boolean finished = latch.await(Math.max(2500, durationMs + 2500), TimeUnit.MILLISECONDS);
            if (!finished) return new Outcome(false, "手势超时");
            if (!completed.get()) return new Outcome(false, "手势被系统取消");
            Log.i(TAG, "Gesture ok x=" + x1 + "," + y1 + (x2 != x1 || y2 != y1 ? " -> " + x2 + "," + y2 : "")
                    + " duration=" + durationMs);
            return new Outcome(true, "");
        } catch (Exception e) {
            return new Outcome(false, "手势失败: " + e.getClass().getSimpleName());
        }
    }

    private interface Callable<T> { T call() throws Exception; }

    private static <T> T runOnMain(Callable<T> c) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) return c.call();
        FutureTask<T> task = new FutureTask<>(c::call);
        new Handler(Looper.getMainLooper()).post(task);
        return task.get(5, TimeUnit.SECONDS);
    }
}
