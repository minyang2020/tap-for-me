package com.tapforme.assistant;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * One frozen look at the phone: screenshot + every visible accessibility node, numbered so the
 * image and the JSON list share the same ids. Pure observation; no actions.
 */
public class ScreenSnapshot {
    private static final String TAG = "TapForMe";
    private static final int MAX_NODES = 80;
    private static final int MAX_VISITED = 5000;
    private static final int MAX_LONG_EDGE = 1560;

    public JSONObject json = new JSONObject();
    public Bitmap raw;
    public Bitmap annotated;
    public float scale = 1f;
    public int rawW;
    public int rawH;
    public long ts;

    private ScreenSnapshot() {}

    public static ScreenSnapshot capture(Context ctx, boolean drawAnnotations) throws Exception {
        final HelperAccessibilityService svc = HelperAccessibilityService.get();
        if (svc == null) throw new IllegalStateException("无障碍服务没有连接");

        ScreenSnapshot snap = new ScreenSnapshot();
        snap.ts = System.currentTimeMillis();

        // The assistant's own floating windows must never appear in what the model sees.
        onMain(() -> { FloatingDotService.hideForCapture(); return null; });
        Thread.sleep(110);
        try {
            final AtomicReference<Bitmap> rawRef = new AtomicReference<>();
            final AtomicReference<String> shotErr = new AtomicReference<>("");
            final CountDownLatch latch = new CountDownLatch(1);
            svc.takeScreenshot(Display.DEFAULT_DISPLAY, svc.getMainExecutor(),
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(AccessibilityService.ScreenshotResult result) {
                            try {
                                HardwareBuffer hb = result.getHardwareBuffer();
                                if (hb == null) {
                                    shotErr.set("HardwareBuffer=null");
                                } else {
                                    Bitmap wrapped = Bitmap.wrapHardwareBuffer(hb, result.getColorSpace());
                                    if (wrapped != null) rawRef.set(wrapped.copy(Bitmap.Config.ARGB_8888, false));
                                    hb.close();
                                }
                            } catch (Exception e) {
                                shotErr.set(e.getClass().getSimpleName());
                            } finally {
                                latch.countDown();
                            }
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            shotErr.set("errorCode=" + errorCode);
                            latch.countDown();
                        }
                    });
            if (!latch.await(8, TimeUnit.SECONDS)) shotErr.set("timeout");
            snap.raw = rawRef.get();

            final Bitmap raw = snap.raw;
            JSONObject tree = onMain(() -> collectTree(svc, raw));

            if (raw != null) {
                snap.rawW = raw.getWidth();
                snap.rawH = raw.getHeight();
                snap.scale = Math.min(1f, MAX_LONG_EDGE / (float) Math.max(snap.rawW, snap.rawH));
                int w = Math.max(1, Math.round(snap.rawW * snap.scale));
                int h = Math.max(1, Math.round(snap.rawH * snap.scale));
                Bitmap scaled = Bitmap.createScaledBitmap(raw, w, h, true);
                if (drawAnnotations) {
                    Bitmap ann = scaled.copy(Bitmap.Config.ARGB_8888, true);
                    drawAnnotations(ann, tree.optJSONArray("nodes"), snap.scale);
                    snap.annotated = ann;
                    if (scaled != ann) scaled.recycle();
                } else {
                    snap.annotated = scaled;
                }
                tree.put("image_w", w);
                tree.put("image_h", h);
                tree.put("scale", snap.scale);
            } else {
                DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
                snap.rawW = dm.widthPixels;
                snap.rawH = dm.heightPixels;
                snap.scale = 1f;
                tree.put("image_w", 0);
                tree.put("image_h", 0);
                tree.put("scale", 1f);
            }
            tree.put("ts", snap.ts);
            tree.put("screen_w", snap.rawW);
            tree.put("screen_h", snap.rawH);
            if (!shotErr.get().isEmpty()) tree.put("screenshot_error", shotErr.get());
            snap.json = tree;
            Log.i(TAG, "Snapshot pkg=" + tree.optString("package") + " nodes="
                    + (tree.optJSONArray("nodes") == null ? 0 : tree.optJSONArray("nodes").length())
                    + " image=" + snap.rawW + "x" + snap.rawH
                    + (shotErr.get().isEmpty() ? "" : " shotErr=" + shotErr.get()));
        } finally {
            onMain(() -> { FloatingDotService.restoreAfterCapture(); return null; });
        }
        return snap;
    }

    private interface MainCallable<T> {
        T call() throws Exception;
    }

    private static <T> T onMain(MainCallable<T> c) throws Exception {
        FutureTask<T> task = new FutureTask<>(c::call);
        new Handler(Looper.getMainLooper()).post(task);
        return task.get(8, TimeUnit.SECONDS);
    }

    private static JSONObject collectTree(HelperAccessibilityService svc, Bitmap raw) throws Exception {
        JSONObject out = new JSONObject();
        JSONArray nodes = new JSONArray();
        AccessibilityNodeInfo root = svc.getRootInActiveWindow();
        String pkg = svc.getLastPackage();
        if (root != null) {
            try {
                CharSequence p = root.getPackageName();
                if (p != null) pkg = p.toString();
            } catch (Exception ignored) {}
        }
        out.put("package", pkg == null ? "" : pkg);
        out.put("window_class", svc.getLastClass() == null ? "" : svc.getLastClass());
        int sw = raw != null ? raw.getWidth() : svc.getResources().getDisplayMetrics().widthPixels;
        int sh = raw != null ? raw.getHeight() : svc.getResources().getDisplayMetrics().heightPixels;
        int[] state = new int[]{0, 0}; // kept, visited
        if (root != null) walk(root, nodes, 0, state, sw, sh);
        out.put("nodes", nodes);
        return out;
    }

    private static void walk(AccessibilityNodeInfo n, JSONArray out, int depth, int[] state, int sw, int sh) {
        if (n == null || depth > 60 || state[0] >= MAX_NODES || state[1] >= MAX_VISITED) return;
        state[1]++;
        try {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            boolean onScreen = r.width() > 1 && r.height() > 1 && r.right > 0 && r.bottom > 0 && r.left < sw && r.top < sh;
            if (onScreen && n.isVisibleToUser()) {
                boolean clickable = n.isClickable();
                boolean longClickable = n.isLongClickable();
                boolean editable = n.isEditable();
                boolean scrollable = n.isScrollable();
                boolean checkable = n.isCheckable();
                boolean password = n.isPassword();
                String text = safe(n.getText());
                String desc = safe(n.getContentDescription());
                if (password) {
                    text = "";
                    desc = "";
                }
                if (text.length() > 160) text = text.substring(0, 160) + "…";
                if (desc.length() > 100) desc = desc.substring(0, 100) + "…";
                if (clickable || longClickable || editable || scrollable || checkable
                        || !text.trim().isEmpty() || !desc.trim().isEmpty()) {
                    JSONObject o = new JSONObject();
                    o.put("i", state[0]);
                    o.put("text", text);
                    if (!desc.isEmpty()) o.put("desc", desc);
                    String cls = safe(n.getClassName());
                    int dot = cls.lastIndexOf('.');
                    o.put("cls", dot >= 0 ? cls.substring(dot + 1) : cls);
                    if (clickable) o.put("clickable", true);
                    if (longClickable) o.put("long_clickable", true);
                    if (editable) o.put("editable", true);
                    if (scrollable) o.put("scrollable", true);
                    if (checkable) {
                        o.put("checkable", true);
                        o.put("checked", n.isChecked());
                    }
                    if (!n.isEnabled()) o.put("enabled", false);
                    if (n.isSelected()) o.put("selected", true);
                    if (password) o.put("password", true);
                    if (n.isFocused()) o.put("focused", true);
                    String vid = n.getViewIdResourceName();
                    if (vid != null && !vid.isEmpty()) o.put("view_id", vid);
                    // Clamp to the screenshot.
                    int left = Math.max(0, r.left), top = Math.max(0, r.top);
                    int right = Math.min(sw, r.right), bottom = Math.min(sh, r.bottom);
                    o.put("bounds", new JSONArray().put(left).put(top).put(right).put(bottom));
                    out.put(o);
                    state[0]++;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "node read failed: " + e.getClass().getSimpleName());
        }
        if (state[0] >= MAX_NODES || state[1] >= MAX_VISITED) return;
        try {
            int count = n.getChildCount();
            for (int i = 0; i < count; i++) {
                AccessibilityNodeInfo child = n.getChild(i);
                if (child != null) walk(child, out, depth + 1, state, sw, sh);
                if (state[0] >= MAX_NODES || state[1] >= MAX_VISITED) break;
            }
        } catch (Exception ignored) {}
    }

    private static String safe(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    /** Paint numbered boxes on the clickable/editable nodes; plain text stays unboxed. */
    private static void drawAnnotations(Bitmap bmp, JSONArray nodes, float scale) {
        if (bmp == null || nodes == null) return;
        Canvas c = new Canvas(bmp);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(2f, 3f * scale));
        stroke.setColor(Color.rgb(0, 230, 118));
        Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        boxFill.setStyle(Paint.Style.FILL);
        boxFill.setColor(0x2200E676);
        Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
        badge.setStyle(Paint.Style.FILL);
        badge.setColor(Color.rgb(255, 235, 59));
        Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeStroke.setStyle(Paint.Style.STROKE);
        badgeStroke.setColor(Color.rgb(38, 50, 56));
        badgeStroke.setStrokeWidth(Math.max(1f, 1.5f * scale));
        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(Color.rgb(38, 50, 56));
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        label.setTextAlign(Paint.Align.CENTER);
        float badgeR = Math.max(11f, 20f * scale);
        label.setTextSize(badgeR * 1.25f);
        float screenArea = bmp.getWidth() * (float) bmp.getHeight();
        int drawn = 0;
        for (int k = 0; k < nodes.length() && drawn < 70; k++) {
            JSONObject o = nodes.optJSONObject(k);
            if (o == null) continue;
            boolean actionable = o.optBoolean("clickable") || o.optBoolean("long_clickable") || o.optBoolean("editable");
            if (!actionable || !o.optBoolean("enabled", true)) continue;
            JSONArray b = o.optJSONArray("bounds");
            if (b == null || b.length() != 4) continue;
            RectF rf = new RectF((float) b.optDouble(0) * scale, (float) b.optDouble(1) * scale,
                    (float) b.optDouble(2) * scale, (float) b.optDouble(3) * scale);
            if (rf.width() < 2f || rf.height() < 2f) continue;
            if (rf.width() * rf.height() > screenArea * 0.88f) continue; // root-sized container: listed, not boxed
            c.drawRoundRect(rf, 7f, 7f, boxFill);
            c.drawRoundRect(rf, 7f, 7f, stroke);
            float cx = Math.max(badgeR + 1f, Math.min(bmp.getWidth() - badgeR - 1f, rf.left));
            float cy = Math.max(badgeR + 1f, Math.min(bmp.getHeight() - badgeR - 1f, rf.top));
            c.drawCircle(cx, cy, badgeR, badge);
            c.drawCircle(cx, cy, badgeR, badgeStroke);
            Paint.FontMetrics fm = label.getFontMetrics();
            float baseline = cy - (fm.ascent + fm.descent) / 2f;
            c.drawText(String.valueOf(o.optInt("i")), cx, baseline, label);
            drawn++;
        }
    }
}
