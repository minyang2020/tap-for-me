package com.tapforme.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Goal-driven phone-use agent (v0.4 preview).
 *
 * There is NO phase machine and no per-task step plan. Every iteration:
 *   observe (screenshot + accessibility nodes) -> ask the model for ONE tool call from
 *   {@link ReActAction} -> let {@link ReActPolicy} allow / require confirmation / stop ->
 *   execute the primitive -> append the outcome to history -> observe again.
 *
 * The only hard-coded parts are safety guardrails (app allow-list, forbidden actions,
 * confirmation gate) and resource budgets. The model decides what to tap, type, scroll,
 * go back from, what to note, and when the goal is done.
 */
public final class PhoneAgentEngine {
    private static final String TAG = "TapForMe";

    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_DRY_RUN_READY = "dry_run_ready";
    public static final String STATUS_CANCELLED = "cancelled";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_ABORTED = "aborted";
    public static final String STATUS_BUSY = "busy";
    public static final String STATUS_NEEDS_USER = "needs_user";

    public static final int MAX_LOOPS = 40;
    public static final int MAX_ACTIONS = 28;
    public static final int MAX_TOKENS = 1400;
    private static final long MAX_RUN_MS = 180_000L;
    private static final int MAX_FORMAT_FAILS = 3;
    private static final int MAX_BLOCKED_STREAK = 4;
    private static final int MAX_WAIT_STREAK = 4;

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static volatile boolean cancelRequested = false;
    private static volatile Result lastResult = null;

    private PhoneAgentEngine() {}

    public interface Listener {
        void onFinished(Result r);
    }

    public static final class Result {
        public boolean ok = false;
        public String status = STATUS_FAILED;
        public String message = "";
        public String error = "";
        public String goal = "";
        public int actions = 0;
        public int loops = 0;
        public int modelCalls = 0;
        public long startedAt = 0L;
        public long finishedAt = 0L;
        public String dir = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("mode", "react");
                o.put("ok", ok);
                o.put("status", status);
                o.put("message", message);
                o.put("error", error);
                o.put("goal", goal);
                o.put("actions", actions);
                o.put("loops", loops);
                o.put("model_calls", modelCalls);
                o.put("started_at", startedAt);
                o.put("finished_at", finishedAt);
                o.put("dir", dir);
            } catch (Exception ignored) {}
            return o;
        }
    }

    private static final class Session {
        Context app;
        Result r;
        JSONArray history = new JSONArray();
        String notes = "";
        int formatFails = 0;
        int blockedStreak = 0;
        int waitStreak = 0;
        boolean gateOpen = false;
    }

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static Result getLastResult() {
        return lastResult;
    }

    /** Ask the agent to stop as soon as the current model call / gesture returns. */
    public static void cancel() {
        if (RUNNING.get()) {
            cancelRequested = true;
            // If a one-shot confirmation card is waiting, close it so the loop wakes up promptly.
            FloatingDotService.dismissPendingConfirmation();
            Log.i(TAG, "ReAct cancel requested");
        }
    }

    public static Result executeGoal(Context ctx, String goal, Listener listener) {
        Result r = new Result();
        r.goal = goal == null ? "" : goal.trim();
        r.startedAt = System.currentTimeMillis();
        if (r.goal.isEmpty()) {
            r.status = STATUS_FAILED;
            r.error = "empty_goal";
            r.message = "没听清要做什么。";
            r.finishedAt = System.currentTimeMillis();
            lastResult = r;
            if (listener != null) notifyListener(listener, r);
            return r;
        }
        if (r.goal.length() > 500) r.goal = r.goal.substring(0, 500);
        if (!RUNNING.compareAndSet(false, true)) {
            Result b = new Result();
            b.status = STATUS_BUSY;
            b.error = "busy";
            b.message = "我正在办另一件事，请稍等。";
            b.startedAt = b.finishedAt = System.currentTimeMillis();
            if (listener != null) notifyListener(listener, b);
            return b;
        }
        cancelRequested = false;
        Session s = new Session();
        s.app = ctx.getApplicationContext();
        s.r = r;
        Log.i(TAG, "ReAct start goal=" + r.goal);
        RunLog.info(s.app, "开始：" + abbreviate(r.goal, 90));
        try {
            runLoop(s);
        } catch (Throwable t) {
            Log.e(TAG, "ReAct crashed: " + t, t);
            fail(s, "刚才出了点问题，我先停下来了。请家人来看看。", "exception: " + t.getClass().getSimpleName());
        } finally {
            r.finishedAt = System.currentTimeMillis();
            r.ok = STATUS_SUCCESS.equals(r.status) || STATUS_NEEDS_USER.equals(r.status)
                    || STATUS_DRY_RUN_READY.equals(r.status);
            RUNNING.set(false);
            cancelRequested = false;
            lastResult = r;
            persist(s);
            Log.i(TAG, "ReAct finish status=" + r.status + " loops=" + r.loops + " actions=" + r.actions
                    + " modelCalls=" + r.modelCalls + " message=" + r.message + " error=" + r.error);
            try { RunStorage.prune(s.app); } catch (Throwable ignored) {}
            logFinal(s.app, r);
            if (listener != null) notifyListener(listener, r);
        }
        return r;
    }

    private static void notifyListener(Listener l, Result r) {
        try { l.onFinished(r); } catch (Exception e) { Log.w(TAG, "ReAct listener failed: " + e); }
    }

    private static void runLoop(Session s) throws Exception {
        Context app = s.app;
        Result r = s.r;
        if (HelperAccessibilityService.get() == null) {
            fail(s, "无障碍服务还没有打开，没法替你点手机。请让家人先打开。", "accessibility_not_connected");
            return;
        }
        File dir = new File(app.getFilesDir(), "agent");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        r.dir = dir.getAbsolutePath();
        cleanupOldSteps(dir);
        RunStorage.prune(app);

        for (int step = 1; step <= MAX_LOOPS; step++) {
            if (stopIfCancelled(s)) return;
            if (System.currentTimeMillis() - r.startedAt > MAX_RUN_MS) {
                fail(s, "花的时间有点长了，我先停下来了。", "time_budget_exceeded");
                return;
            }
            r.loops = step;
            ScreenSnapshot snap = null;
            String captureError = "";
            try {
                snap = ScreenSnapshot.capture(app, true);
            } catch (Exception e) {
                captureError = e.getClass().getSimpleName();
            }
            if (snap == null || snap.raw == null || snap.json == null) {
                fail(s, "没能看清手机屏幕，我先停下来了。请确认手机没有锁屏。",
                        "snapshot_failed" + (captureError.isEmpty() ? "" : ": " + captureError));
                return;
            }
            saveStep(s, step, snap);
            s.gateOpen = Prefs.isPhoneAgentGateOpen(app);
            String user = ReActPrompt.buildUser(r.goal, snap, s.history, s.notes, s.gateOpen, step, MAX_LOOPS);

            ArkClient.Result mr = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                if (stopIfCancelled(s)) return;
                r.modelCalls++;
                mr = ArkClient.complete(app, ReActPrompt.SYSTEM, user, jpegOf(snap), true, MAX_TOKENS);
                if (mr != null && mr.ok && mr.content != null && !mr.content.trim().isEmpty()) break;
                Log.w(TAG, "ReAct model call failed attempt=" + (attempt + 1) + " err="
                        + (mr == null ? "null" : mr.error));
                if (attempt == 0) sleepQuietly(450);
            }
            if (stopIfCancelled(s)) return;
            if (mr == null || !mr.ok || mr.content == null || mr.content.trim().isEmpty()) {
                fail(s, "我问不到怎么办了，先停下来了。请让家人看看网络或模型设置。",
                        "model_error: " + (mr == null ? "null" : mr.error));
                return;
            }
            if (System.currentTimeMillis() - r.startedAt > MAX_RUN_MS) {
                fail(s, "花的时间有点长了，我先停下来了。", "time_budget_exceeded");
                return;
            }

            ReActAction d = ReActAction.parse(mr.content);
            if (!d.ok()) {
                s.formatFails++;
                Log.w(TAG, "ReAct bad decision: " + d.error + " raw=" + abbreviate(mr.content, 300));
                addHistory(s, "(输出格式不对)", "", "", "没有执行任何动作。原因：" + d.error
                        + "。请重新输出一个严格符合格式的 JSON 动作。");
                if (s.formatFails >= MAX_FORMAT_FAILS) {
                    fail(s, "我没想清楚下一步，先停下来了。请家人来看看。", "invalid_model_output");
                    return;
                }
                persist(s);
                continue;
            }
            s.formatFails = 0;

            boolean primitive = !ReActAction.FINISH.equals(d.action) && !ReActAction.ABORT.equals(d.action)
                    && !ReActAction.ASK_USER.equals(d.action) && !ReActAction.NOTE.equals(d.action);
            if (primitive && r.actions >= MAX_ACTIONS) {
                fail(s, "能试的办法都试了，还是没办成，我先停下来了。", "action_budget_exceeded");
                return;
            }

            ReActPolicy.Verdict v = ReActPolicy.evaluate(snap, d, s.gateOpen);
            if (v.fatal) {
                Log.i(TAG, "ReAct policy fatal: " + v.reason);
                fail(s, v.message, "policy: " + v.reason);
                return;
            }
            if (v.dryRunBlocked) {
                addHistory(s, d.describe(), d.why, d.observed, "被闸门拦下，未执行：" + v.reason);
                r.status = STATUS_DRY_RUN_READY;
                r.message = v.message;
                r.error = "";
                persist(s);
                return;
            }
            if (!v.allowed) {
                s.blockedStreak++;
                addHistory(s, d.describe(), d.why, d.observed, "没有执行（安全规则）：" + v.reason);
                persist(s);
                if (s.blockedStreak >= MAX_BLOCKED_STREAK) {
                    fail(s, "我在这一步卡住了，先停下来了。请家人来看看。", "blocked: " + v.reason);
                    return;
                }
                continue;
            }
            s.blockedStreak = 0;
            String label = ReActPolicy.labelFor(snap, d);

            if (ReActAction.NOTE.equals(d.action)) {
                s.notes = appendNote(s.notes, d.note);
                r.actions++;
                addHistory(s, d.describe(), d.why, d.observed, "已记到小本子。小本子现在：" + s.notes);
                persist(s);
                continue;
            }
            if (ReActAction.ASK_USER.equals(d.action)) {
                addHistory(s, d.describe(), d.why, d.observed, "已向用户提问，本轮结束：" + d.question);
                r.status = STATUS_NEEDS_USER;
                r.message = d.question;
                r.error = "";
                persist(s);
                return;
            }
            if (ReActAction.ABORT.equals(d.action)) {
                String msg = d.message.isEmpty()
                        ? (d.why.isEmpty() ? "这件事我先停下来了，请家人来看看。" : d.why) : d.message;
                addHistory(s, d.describe(), d.why, d.observed, "模型决定停止：" + msg);
                r.status = STATUS_ABORTED;
                r.message = msg;
                r.error = "model_abort";
                persist(s);
                return;
            }
            if (ReActAction.FINISH.equals(d.action)) {
                String msg = d.message.isEmpty()
                        ? (d.why.isEmpty() ? "已经办好了。" : d.why) : d.message;
                addHistory(s, d.describe(), d.why, d.observed, "模型根据当前截图判断目标已完成：" + msg);
                r.status = STATUS_SUCCESS;
                r.message = msg;
                r.error = "";
                persist(s);
                return;
            }
            if (ReActAction.WAIT.equals(d.action)) {
                s.waitStreak++;
                if (s.waitStreak > MAX_WAIT_STREAK) {
                    addHistory(s, d.describe(), d.why, d.observed,
                            "已经连续等了好几次，没有执行。不要再等，请重新看屏幕并换一个动作，或 ask_user / abort。");
                    persist(s);
                    continue;
                }
                sleepQuietly(900);
                r.actions++;
                addHistory(s, d.describe(), d.why, d.observed, "已等待约 0.9 秒，页面应已刷新，请看最新截图。");
                RunLog.info(app, "第 " + step + " 步：等页面刷新");
                persist(s);
                continue;
            }
            // Any real operation on the phone resets the idle counters.
            s.waitStreak = 0;

            if (ReActAction.BACK.equals(d.action)) {
                if (stopIfCancelled(s)) return;
                ActionExecutor.Outcome o = ActionExecutor.back();
                sleepQuietly(850);
                r.actions++;
                if (o.ok) RunLog.info(app, "第 " + step + " 步：按了返回");
                addHistory(s, d.describe(), d.why, d.observed,
                        o.ok ? "已按系统返回键，请看最新截图确认有没有退到想要的页面。" : "返回失败：" + o.error);
                persist(s);
                continue;
            }

            if (ReActAction.OPEN_APP.equals(d.action)) {
                if (stopIfCancelled(s)) return;
                ActionExecutor.Outcome o = ActionExecutor.openApp(app, d.packageName);
                sleepQuietly(1400);
                r.actions++;
                if (o.ok) RunLog.info(app, "第 " + step + " 步：打开了微信");
                addHistory(s, d.describe(), d.why, d.observed,
                        o.ok ? "已请求打开 " + d.packageName + "，请根据最新截图确认。" : "打开失败：" + o.error);
                persist(s);
                continue;
            }

            if (ReActAction.SWIPE.equals(d.action)) {
                if (stopIfCancelled(s)) return;
                ActionExecutor.Outcome o;
                if (!d.swipe.isEmpty()) {
                    o = ActionExecutor.swipe(snap.rawW, snap.rawH, d.swipe);
                } else {
                    int imgW = Math.max(1, Math.round(snap.rawW * snap.scale));
                    int imgH = Math.max(1, Math.round(snap.rawH * snap.scale));
                    if (d.fromX < 0 || d.fromY < 0 || d.toX < 0 || d.toY < 0
                            || d.fromX > imgW || d.toX > imgW || d.fromY > imgH || d.toY > imgH) {
                        addHistory(s, d.describe(), d.why, d.observed,
                                "滑动坐标超出当前截图 " + imgW + "x" + imgH + "，没有执行。请按截图坐标重写。");
                        persist(s);
                        continue;
                    }
                    o = ActionExecutor.swipe(
                            clamp(Math.round(d.fromX / snap.scale), 0, snap.rawW - 1),
                            clamp(Math.round(d.fromY / snap.scale), 0, snap.rawH - 1),
                            clamp(Math.round(d.toX / snap.scale), 0, snap.rawW - 1),
                            clamp(Math.round(d.toY / snap.scale), 0, snap.rawH - 1),
                            d.durationMs);
                }
                sleepQuietly(550);
                r.actions++;
                if (o.ok) RunLog.info(app, "第 " + step + " 步：滑动屏幕");
                addHistory(s, d.describe(), d.why, d.observed,
                        o.ok ? "滑动已执行，请看最新截图确认页面有没有滚动/变化。" : "滑动失败：" + o.error);
                persist(s);
                continue;
            }

            int[] pt = ActionExecutor.pointFor(snap, d);
            if (pt == null) {
                addHistory(s, d.describe(), d.why, d.observed,
                        "没有找到可用的点击位置，没有执行。请重新看截图并给出 xy 或存在的 target。");
                persist(s);
                continue;
            }
            if (ReActAction.TAP.equals(d.action) || ReActAction.TAP_CONFIRMED.equals(d.action)) {
                boolean confirmed = ReActAction.TAP_CONFIRMED.equals(d.action);
                if (confirmed) {
                    if (!s.gateOpen) {
                        // Policy normally catches this before we get here; keep a second lock.
                        r.status = STATUS_DRY_RUN_READY;
                        r.message = "已经到需要用户确认的一步了（" + d.summary + "）。现在是演练模式，这次不会真的执行。";
                        persist(s);
                        return;
                    }
                    RunLog.info(app, "第 " + step + " 步：想" + abbreviate(d.summary, 50) + "，需要你确认");
                    int answer = FloatingDotService.askAgentConfirmation(d.summary, label.isEmpty() ? "确认" : label, 75_000L);
                    if (answer == 1) {
                        sleepQuietly(260);
                    } else if (answer == 0) {
                        addHistory(s, d.describe(), d.why, d.observed, "用户点了「算了」，没有执行这次点击。");
                        r.status = STATUS_CANCELLED;
                        r.message = "好的，没有执行，已经停下了。";
                        r.error = "user_declined";
                        persist(s);
                        return;
                    } else if (answer == -2) {
                        addHistory(s, d.describe(), d.why, d.observed, "等待用户确认超时，没有执行这次点击。");
                        r.status = STATUS_CANCELLED;
                        r.message = "等了一会儿没有确认，已经停下了。";
                        r.error = "confirmation_timeout";
                        persist(s);
                        return;
                    } else {
                        addHistory(s, d.describe(), d.why, d.observed, "当前无法弹出确认卡，没有执行这次点击。");
                        fail(s, "现在没法让你确认，我先停下来了。请让家人来看看。", "confirm_ui_unavailable");
                        return;
                    }
                }
                if (stopIfCancelled(s)) return;
                ActionExecutor.Outcome o = ActionExecutor.tap(pt[0], pt[1]);
                sleepQuietly(950);
                r.actions++;
                if (o.ok) {
                    RunLog.info(app, "第 " + step + " 步：" + (confirmed ? "你确认后，" : "")
                            + (label.isEmpty() ? "点了一下屏幕" : "点了「" + abbreviate(label, 24) + "」"));
                }
                String did = d.describe();
                String res = o.ok
                        ? (confirmed ? "用户已点确认，已点击「" + label + "」。请重新看最新截图确认是否生效，不要重复点。"
                        : "已点击「" + label + "」。请重新看最新截图确认有没有点中、页面有没有变化。")
                        : "点击失败：" + o.error;
                addHistory(s, did, d.why, d.observed, res);
                persist(s);
                continue;
            }
            if (ReActAction.LONG_PRESS.equals(d.action)) {
                if (stopIfCancelled(s)) return;
                ActionExecutor.Outcome o = ActionExecutor.longPress(pt[0], pt[1]);
                sleepQuietly(900);
                r.actions++;
                if (o.ok) RunLog.info(app, "第 " + step + " 步：" + (label.isEmpty() ? "在屏幕上长按" : "在「" + abbreviate(label, 24) + "」上长按"));
                addHistory(s, d.describe(), d.why, d.observed,
                        o.ok ? "已在「" + label + "」长按约 0.7 秒，请看最新截图确认是否弹出菜单或开始录音。"
                                : "长按失败：" + o.error);
                persist(s);
                continue;
            }
            if (ReActAction.TYPE.equals(d.action)) {
                if (stopIfCancelled(s)) return;
                ActionExecutor.Outcome o = ActionExecutor.seedPasteAt(app, pt[0], pt[1], d.text);
                sleepQuietly(650);
                r.actions++;
                if (o.ok) RunLog.info(app, "第 " + step + " 步：" + (label.isEmpty() ? "准备输入文字" : "准备在「" + abbreviate(label, 24) + "」输入文字"));
                addHistory(s, d.describe(), d.why, d.observed,
                        o.ok ? "已把文字放进剪贴板，点了「" + label + "」并长按，编辑菜单应已弹出。注意：文字还没有真正输入！"
                                + "请根据最新截图找「粘贴」并点击，然后再看文字是否正确。"
                                : "准备输入失败：" + o.error);
                persist(s);
                continue;
            }
            // Unknown-but-parsed action reaching here should not happen; record it and keep safe.
            addHistory(s, d.describe(), d.why, d.observed, "这个动作没有被执行，请换一个工具。");
            persist(s);
        }
        fail(s, "试了很多步还是没办成，我先停下来了。请家人来看看。", "loop_budget_exceeded");
    }

    private static boolean stopIfCancelled(Session s) {
        if (!cancelRequested && !Thread.currentThread().isInterrupted()) return false;
        s.r.status = STATUS_CANCELLED;
        s.r.message = "好的，已经停下了。";
        s.r.error = "cancelled";
        addHistory(s, "(用户按了停)", "", "", "用户在运行中要求停止，没有继续后面的步骤。");
        persist(s);
        return true;
    }

    private static void fail(Session s, String message, String error) {
        s.r.status = STATUS_FAILED;
        s.r.message = message == null ? "没办成，请家人来看看。" : message;
        s.r.error = error == null ? "" : error;
    }

    private static void addHistory(Session s, String did, String why, String observed, String result) {
        try {
            JSONObject e = new JSONObject();
            e.put("step", Math.max(1, s.r.loops));
            e.put("did", did == null ? "" : did);
            e.put("why", abbreviate(why == null ? "" : why, 200));
            e.put("observed", abbreviate(observed == null ? "" : observed, 200));
            e.put("result", abbreviate(result == null ? "" : result, 320));
            s.history.put(e);
            while (s.history.length() > 24) s.history.remove(0);
        } catch (Exception ignored) {}
    }

    private static String appendNote(String old, String addition) {
        String base = old == null ? "" : old.trim();
        String a = addition == null ? "" : addition.trim();
        if (a.isEmpty()) return base;
        String combined = base.isEmpty() ? a : base + "\n" + a;
        if (combined.length() > 900) combined = combined.substring(combined.length() - 900);
        return combined;
    }

    private static void cleanupOldSteps(File dir) {
        try {
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File f : files) {
                String n = f.getName();
                if (f.isFile() && (n.startsWith("react-step-") || n.equals("react_run.json"))) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Exception ignored) {}
    }

    private static void saveStep(Session s, int step, ScreenSnapshot snap) {
        if (snap == null || snap.annotated == null || s.r.dir == null || s.r.dir.isEmpty()) return;
        FileOutputStream fos = null;
        try {
            File f = new File(s.r.dir, String.format(Locale.ROOT, "react-step-%03d.jpg", step));
            fos = new FileOutputStream(f);
            snap.annotated.compress(Bitmap.CompressFormat.JPEG, 82, fos);
        } catch (Exception e) {
            Log.w(TAG, "ReAct save step failed: " + e.getClass().getSimpleName());
        } finally {
            if (fos != null) try { fos.close(); } catch (Exception ignored) {}
        }
        RunStorage.prune(s.app);
    }

    private static byte[] jpegOf(ScreenSnapshot snap) {
        if (snap == null || snap.annotated == null) return null;
        try {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            snap.annotated.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            return bos.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static void persist(Session s) {
        if (s == null || s.r == null || s.r.dir == null || s.r.dir.isEmpty()) return;
        FileOutputStream fos = null;
        try {
            JSONObject root = s.r.toJson();
            root.put("gate_open", s.gateOpen);
            root.put("notes", s.notes);
            root.put("history", s.history);
            root.put("dry_run", STATUS_DRY_RUN_READY.equals(s.r.status));
            File dir = new File(s.r.dir);
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File tmp = new File(dir, "react_run.json.tmp");
            fos = new FileOutputStream(tmp);
            fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
            fos.close();
            fos = null;
            File out = new File(dir, "react_run.json");
            if (out.exists()) //noinspection ResultOfMethodCallIgnored
                out.delete();
            if (!tmp.renameTo(out)) Log.w(TAG, "ReAct persist rename failed");
        } catch (Exception e) {
            Log.w(TAG, "ReAct persist failed: " + e.getClass().getSimpleName());
        } finally {
            if (fos != null) try { fos.close(); } catch (Exception ignored) {}
        }
    }

    private static String abbreviate(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }

    private static int clamp(int v, int lo, int hi) {
        if (hi < lo) return lo;
        return Math.max(lo, Math.min(hi, v));
    }

    private static void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** One simple Chinese line for the in-app run log, based on how the run ended. */
    private static void logFinal(Context app, Result r) {
        if (r == null) return;
        String msg = r.message == null ? "" : r.message.trim();
        if (msg.isEmpty()) msg = r.error == null ? "" : r.error;
        if (STATUS_SUCCESS.equals(r.status)) RunLog.ok(app, "完成：" + msg);
        else if (STATUS_DRY_RUN_READY.equals(r.status)) RunLog.warn(app, "演练：" + msg);
        else if (STATUS_NEEDS_USER.equals(r.status)) RunLog.warn(app, "需要你回答：" + msg);
        else if (STATUS_CANCELLED.equals(r.status)) RunLog.warn(app, "已停止：" + msg);
        else if (STATUS_ABORTED.equals(r.status)) RunLog.warn(app, "停下了：" + msg);
        else RunLog.error(app, "没办成：" + msg);
    }
}
