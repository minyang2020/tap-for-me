package com.tapforme.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One-task-at-a-time outer state machine + constrained one-step ReAct loop.
 *
 *   screenshot -> model (one JSON decision) -> PolicyEngine whitelist -> ActionExecutor
 *   -> sleep -> screenshot again and let the model classify the new screen
 *
 * The model never writes state directly. Phase changes and success/failure are decided here from
 * the re-observed screen ("observed" + exact chat title) after the action has run. A policy
 * denial / invalid decision / uncertain execution gets at most one corrective retry.
 */
public final class AgentEngine {
    private static final String TAG = "TapForMe";
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static volatile boolean cancelRequested = false;
    private static volatile String cancelReason = "";
    private static volatile Result lastResult = null;

    private static final int MAX_LOOPS = 32;
    private static final int MAX_ACTIONS = 18;
    private static final int MAX_WAIT_STREAK = 3;
    private static final long MAX_RUN_MS = 120_000L;
    private static final int MAX_TOKENS = 1400;

    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_DRY_RUN_READY = "dry_run_ready";
    public static final String STATUS_CANCELLED = "cancelled";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_ABORTED = "aborted";
    public static final String STATUS_BUSY = "busy";

    private AgentEngine() {}

    public interface Listener {
        void onFinished(Result r);
    }

    public static final class Result {
        public boolean ok = false;
        public String status = "";
        public String message = "";
        public String error = "";
        public boolean needsHuman = false;
        public int actions = 0;
        public int loops = 0;
        public int modelCalls = 0;
        public String contactNickname = "";
        public String contactWechat = "";
        public String mode = PolicyEngine.MODE_VIDEO;
        public String phase = "";
        public String startedAt = "";
        public String finishedAt = "";
        public String dir = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("ok", ok);
                o.put("status", status);
                o.put("message", message);
                o.put("error", error);
                o.put("needs_human", needsHuman);
                o.put("actions", actions);
                o.put("loops", loops);
                o.put("model_calls", modelCalls);
                o.put("contact_nickname", contactNickname);
                o.put("contact_wechat", contactWechat);
                o.put("mode", mode);
                o.put("phase", phase);
                o.put("started_at", startedAt);
                o.put("finished_at", finishedAt);
                o.put("dir", dir);
            } catch (Exception ignored) {}
            return o;
        }
    }

    public static boolean isRunning() { return RUNNING.get(); }

    public static Result getLastResult() { return lastResult; }

    /** Ask the running task to stop at the next safe boundary (never interrupts a gesture). */
    public static void cancel(String reason) {
        if (RUNNING.get()) {
            cancelRequested = true;
            cancelReason = reason == null ? "" : reason;
            Log.i(TAG, "Agent cancel requested: " + cancelReason);
        }
    }

    public static Result execute(Context ctx, Contact contact, boolean allowDial, Listener listener) {
        return execute(ctx, contact, allowDial, PolicyEngine.MODE_VIDEO, listener);
    }

    /**
     * @param mode PolicyEngine.MODE_VIDEO (打微信视频) or PolicyEngine.MODE_VOICE (打微信语音通话).
     *             The caller only passes it after the user confirmed that exact mode in the card.
     */
    public static Result execute(Context ctx, Contact contact, boolean allowDial, String mode, Listener listener) {
        if (!PolicyEngine.MODE_VOICE.equals(mode)) mode = PolicyEngine.MODE_VIDEO;
        Result r = new Result();
        r.mode = mode;
        final Context app = ctx.getApplicationContext();
        if (!RUNNING.compareAndSet(false, true)) {
            r.status = STATUS_BUSY;
            r.message = "正在办另一件事，请稍等";
            r.error = "already_running";
            return r;
        }
        try { FloatingDotService.refreshDot(); } catch (Throwable ignored) {}
        long t0 = System.currentTimeMillis();
        cancelRequested = false;
        cancelReason = "";
        r.startedAt = iso(t0);
        r.finishedAt = "";
        r.dir = dir(app).getAbsolutePath();
        if (contact != null) {
            r.contactNickname = contact.nickname == null ? "" : contact.nickname;
            r.contactWechat = contact.wechatName == null ? "" : contact.wechatName;
        }
        RunLog.info(app, "开始：给「" + displayName(contact) + "」打"
                + (PolicyEngine.MODE_VOICE.equals(mode) ? "微信语音" : "微信视频"));
        JSONObject root = new JSONObject();
        JSONArray trace = new JSONArray();
        try {
            root.put("started_at", r.startedAt);
            root.put("contact_nickname", r.contactNickname);
            root.put("contact_wechat", r.contactWechat);
            root.put("mode", mode);
            root.put("allow_dial_requested", allowDial);
            root.put("trace", trace);
            cleanOldFiles(app);
        } catch (Exception ignored) {}
        try {
            runInternal(app, contact, allowDial, mode, r, root, trace);
        } catch (Throwable t) {
            Log.e(TAG, "Agent loop failed: " + t, t);
            r.ok = false;
            r.status = STATUS_FAILED;
            r.message = "没办成，请找家人帮帮忙。";
            r.error = t.getClass().getSimpleName() + ": " + (t.getMessage() == null ? "" : t.getMessage());
            r.needsHuman = true;
        } finally {
            r.finishedAt = iso(System.currentTimeMillis());
            try {
                root.put("updated_at", r.finishedAt);
                root.put("result", r.toJson());
                writeText(new File(dir(app), "run.json"), root.toString(2));
            } catch (Exception e) {
                Log.w(TAG, "write run.json failed: " + e.getClass().getSimpleName());
            }
            lastResult = r;
            RUNNING.set(false);
            try { FloatingDotService.refreshDot(); } catch (Throwable ignored) {}
            cancelRequested = false;
            cancelReason = "";
            try { RunStorage.prune(app); } catch (Throwable ignored) {}
            logFinal(app, r);
            if (listener != null) {
                try { listener.onFinished(r); } catch (Exception e) { Log.w(TAG, "listener failed", e); }
            }
        }
        return r;
    }

    // -------------------------------------------------------------------------------------

    private static void runInternal(Context app, Contact contact, boolean allowDial, String mode, Result r,
                                    JSONObject root, JSONArray trace) throws Exception {
        if (contact == null || contact.wechatName == null || contact.wechatName.trim().isEmpty()) {
            fail(r, STATUS_FAILED, "还没设置这个联系人的微信显示名，先停下来了。",
                    "contact missing wechatName", true);
            return;
        }
        if (HelperAccessibilityService.get() == null) {
            fail(r, STATUS_FAILED, "无障碍服务还没有连接，请先打开帮我点手机的无障碍。",
                    "accessibility service not connected", true);
            return;
        }
        if (Prefs.getApiKey(app).isEmpty()) {
            fail(r, STATUS_FAILED, "还没有设置模型钥匙，先停下来了。",
                    "API key missing", true);
            return;
        }

        PolicyEngine.State st = new PolicyEngine.State();
        st.contact = contact;
        st.mode = mode;
        st.phase = PolicyEngine.PHASE_FIND;
        // Double gate: caller must pass true AND the on-device safety switch must be open.
        st.allowDial = allowDial && Prefs.isDialGateOpen(app);
        r.phase = st.phase;

        int loops = 0, actions = 0, modelCalls = 0, retries = 0, waitStreak = 0, apiFailStreak = 0;
        int nonWechatStreak = 0;
        String feedback = "";
        long deadline = System.currentTimeMillis() + MAX_RUN_MS;

        try {
            ActionExecutor.Outcome launch = ActionExecutor.openApp(app, PolicyEngine.WECHAT_PKG);
            if (!launch.ok) {
                fail(r, STATUS_FAILED, "微信没有打开，没办成。", launch.error, true);
                return;
            }
            sleepInterruptible(1700);
        } catch (Exception e) {
            fail(r, STATUS_FAILED, "微信没有打开，没办成。", "openApp: " + e, true);
            return;
        }

        while (true) {
            if (cancelRequested) {
                cancelled(r, "用户点了停止");
                return;
            }
            if (System.currentTimeMillis() > deadline) {
                fail(r, STATUS_FAILED, "等太久了，先停下来了，没办成。", "overall timeout", true);
                return;
            }
            if (loops >= MAX_LOOPS || actions >= MAX_ACTIONS) {
                fail(r, STATUS_FAILED, "步骤太多，先停下来了，没办成。",
                        "limits reached loops=" + loops + " actions=" + actions, true);
                return;
            }
            loops++;
            r.loops = loops;
            r.phase = st.phase;

            ScreenSnapshot snap = ScreenSnapshot.capture(app, true);
            String pkg = snap.json.optString("package", "");
            int nodeCount = snap.json.optJSONArray("nodes") == null
                    ? 0 : snap.json.optJSONArray("nodes").length();
            String imageName = String.format(Locale.ROOT, "step-%03d.jpg", loops);
            if (snap.annotated != null) {
                try { saveJpeg(new File(dir(app), imageName), snap.annotated, 82); } catch (Exception ignored) {}
                try { RunStorage.prune(app); } catch (Throwable ignored) {}
            }
            try { writeText(new File(dir(app), "latest_snapshot.json"), snap.json.toString(2)); } catch (Exception ignored) {}

            JSONObject ev = new JSONObject();
            ev.put("n", loops);
            ev.put("phase", st.phase);
            ev.put("ts", System.currentTimeMillis());
            ev.put("pkg", pkg);
            ev.put("nodes", nodeCount);
            ev.put("image", imageName);
            ev.put("engine_state", "pasteSeeded=" + st.pasteSeeded + " pasted=" + st.pasted
                    + " allowDial=" + st.allowDial + " mode=" + st.mode);
            if (!feedback.isEmpty()) ev.put("feedback_in", feedback);
            trace.put(ev);

            if (cancelRequested) {
                cancelled(r, "用户点了停止");
                return;
            }

            // Never let the model click inside a system permission dialog or another app.
            if (!PolicyEngine.WECHAT_PKG.equals(pkg)) {
                boolean maybePermission = pkg.toLowerCase(Locale.ROOT).contains("permission");
                if (maybePermission) {
                    ev.put("terminal", "permission_dialog_foreground");
                    ev.put("terminal_reason", "foreground package=" + pkg);
                    fail(r, STATUS_FAILED, "手机弹出了权限询问，先停下来了，需要家人点一下允许。",
                            "foreground package=" + pkg, true);
                    return;
                }
                // The user may have left WeChat somewhere else (or pressed back to the launcher).
                // Bring WeChat back to the front and keep going instead of giving up.
                nonWechatStreak++;
                if (nonWechatStreak <= 3) {
                    ev.put("recover", "bring_wechat_to_front");
                    ev.put("foreground", pkg);
                    ActionExecutor.Outcome back = ActionExecutor.openApp(app, PolicyEngine.WECHAT_PKG);
                    if (back.ok) {
                        sleepInterruptible(1200);
                        feedback = "刚才最前面不是微信（" + pkg + "），已经重新切回微信。请根据最新截图继续，不要放弃。";
                        continue;
                    }
                }
                ev.put("terminal", "not_wechat");
                ev.put("terminal_reason", "foreground package=" + pkg);
                fail(r, STATUS_FAILED, "微信不在最前面了，先停下来了。", "foreground package=" + pkg, true);
                return;
            }
            nonWechatStreak = 0;

            boolean voiceMode = PolicyEngine.MODE_VOICE.equals(st.mode);
            String task = "给「" + safe(contact.nickname) + "」打" + (voiceMode ? "微信语音通话" : "微信视频") + "。目标微信显示名必须完全等于「"
                    + contact.wechatName + "」。只进入配置的那一个联系人；不确定就停。";
            String userTask = task + "\n【引擎状态】" + (st.pasteSeeded
                    ? "已通过剪贴板+长按请求输入显示名，正在等点『粘贴』。"
                    : (st.pasted ? "刚点过『粘贴』，请如实看当前屏幕。" : "尚未输入。"))
                    + (feedback.isEmpty() ? "" : "\n【上一步反馈】" + feedback);
            String user = AgentPrompt.buildUser(snap.json, userTask, st.phase);
            byte[] jpeg = snap.annotated == null ? null : jpegBytes(snap.annotated, 82);
            ev.put("model_started", true);
            persist(app, root, trace, r, st.phase);

            ArkClient.Result mr = ArkClient.complete(app, AgentPrompt.SYSTEM_TASK, user, jpeg, true, MAX_TOKENS);
            modelCalls++;
            r.modelCalls = modelCalls;
            ev.put("model_ok", mr.ok);
            ev.put("model_ms", mr.ms);
            ev.put("model_tokens", mr.totalTokens);
            ev.put("model_finish", mr.finishReason);
            if (!mr.ok) {
                ev.put("model_error", mr.error);
                apiFailStreak++;
                if (apiFailStreak > 1) {
                    ev.put("terminal", "model_failed");
                    fail(r, STATUS_FAILED, "模型没有回应，没办成，请找家人帮帮忙。", "Ark: " + mr.error, true);
                    return;
                }
                feedback = "上一次模型调用失败（" + mr.error + "），请再试一次并只输出 JSON。";
                persist(app, root, trace, r, st.phase);
                continue;
            }
            apiFailStreak = 0;
            ev.put("model_content", mr.content);
            if (cancelRequested) {
                cancelled(r, "用户点了停止");
                return;
            }

            AgentDecision d = AgentDecision.parse(mr.content);
            ev.put("decision", d.toJson());
            if (d.parseError.isEmpty() && "abort".equals(d.action)) {
                ev.put("terminal", "model_abort");
                String why = d.why.isEmpty() ? "模型不确定，选择停下" : d.why;
                fail(r, STATUS_ABORTED, "这次没有乱点，先停下来了。", "模型主动放弃: " + why, false);
                return;
            }
            boolean reliableObservation = d.isValid() && d.confidence >= 0.5;
            String obs = d.observed;

            if (reliableObservation) {
                if ("login_or_security".equals(obs)) {
                    ev.put("terminal", "login_or_security");
                    fail(r, STATUS_FAILED, "微信好像需要重新登录或验证，先停下来了，请让家人看看。",
                            "observed login_or_security", true);
                    return;
                }
                if (PolicyEngine.PHASE_FIND.equals(st.phase) && "chat".equals(obs)) {
                    if (PolicyEngine.titleMatches(contact, d.chatTitle)) {
                        ev.put("transition", "FIND_CONTACT -> OPEN_MORE");
                        st.phase = PolicyEngine.PHASE_OPEN_MORE;
                        r.phase = st.phase;
                        retries = 0;
                        waitStreak = 0;
                        feedback = "";
                        persist(app, root, trace, r, st.phase);
                        continue;
                    }
                    // Opened the wrong chat (WeChat often reopens the last chat). Press back and
                    // let the loop find the right contact instead of aborting.
                    ActionExecutor.Outcome bo = ActionExecutor.back();
                    actions++;
                    r.actions = actions;
                    ev.put("recover", "back_from_wrong_chat");
                    ev.put("wrong_chat_title", d.chatTitle);
                    ev.put("back_ok", bo.ok);
                    st.pasteSeeded = false;
                    st.pasted = false;
                    retries = 0;
                    waitStreak = 0;
                    feedback = "刚才打开的是「" + d.chatTitle + "」的聊天，不是目标「" + contact.wechatName
                            + "」，已经自动返回。没有发送任何内容。请继续从当前页面找目标联系人。";
                    persist(app, root, trace, r, st.phase);
                    sleepInterruptible(750);
                    continue;
                }
                if (PolicyEngine.PHASE_OPEN_MORE.equals(st.phase) && "chat".equals(obs)
                        && !PolicyEngine.titleMatches(contact, d.chatTitle)) {
                    ActionExecutor.Outcome bo = ActionExecutor.back();
                    actions++;
                    r.actions = actions;
                    ev.put("recover", "back_from_wrong_chat");
                    ev.put("wrong_chat_title", d.chatTitle);
                    ev.put("back_ok", bo.ok);
                    st.phase = PolicyEngine.PHASE_FIND;
                    r.phase = st.phase;
                    st.pasteSeeded = false;
                    st.pasted = false;
                    retries = 0;
                    waitStreak = 0;
                    feedback = "刚才的聊天标题是「" + d.chatTitle + "」，不是目标「" + contact.wechatName
                            + "」，已经自动返回并回到找联系人阶段。请继续找目标联系人。";
                    persist(app, root, trace, r, st.phase);
                    sleepInterruptible(750);
                    continue;
                }
                if (PolicyEngine.PHASE_VERIFY_CALL.equals(st.phase)) {
                    if ("call_page".equals(obs)) {
                        ev.put("terminal", "call_page_verified");
                        r.ok = true;
                        r.status = STATUS_SUCCESS;
                        r.message = (voiceMode ? "语音通话已经拨给" : "视频已经拨给") + displayName(contact) + "了。";
                        r.error = "";
                        r.needsHuman = false;
                        r.phase = st.phase;
                        persist(app, root, trace, r, st.phase);
                        return;
                    }
                    if ("permission_dialog".equals(obs)) {
                        ev.put("terminal", "permission_dialog");
                        fail(r, STATUS_FAILED, "手机弹出了权限询问，先停下来了，需要家人点一下允许。",
                                "observed permission_dialog", true);
                        return;
                    }
                }
                if (PolicyEngine.PHASE_CALL_SHEET.equals(st.phase) && "call_page".equals(obs)) {
                    // 选择面板弹出时，“+”面板的图标仍在背后可见。视频模式下模型可能把整屏
                    // 归类为 more_panel 并直接点了“视频通话”——那一下其实已经拨出，属于期望结果。
                    // 语音模式下出现视频呼叫页则说明拨错了类型，立刻停止，不能报成功。
                    if (!voiceMode) {
                        ev.put("terminal", "call_page_verified_after_video_tap");
                        r.ok = true;
                        r.status = STATUS_SUCCESS;
                        r.message = "视频已经拨给" + displayName(contact) + "了。";
                        r.error = "";
                        r.needsHuman = false;
                        r.phase = st.phase;
                        persist(app, root, trace, r, st.phase);
                        return;
                    }
                    ev.put("terminal", "unexpected_call_page_in_voice_mode");
                    fail(r, STATUS_FAILED, "没办成，请找家人帮帮忙。",
                            "observed call_page while waiting for the voice option (voice mode)", true);
                    return;
                }
            }

            PolicyEngine.Verdict v = PolicyEngine.evaluate(snap, d, st);
            JSONObject vj = new JSONObject();
            vj.put("allowed", v.allowed);
            vj.put("fatal", v.fatal);
            vj.put("dry_run_blocked", v.dryRunBlocked);
            vj.put("reason", v.reason);
            ev.put("policy", vj);

            if (!v.allowed) {
                if (v.dryRunBlocked) {
                    ev.put("terminal", "dry_run_ready");
                    r.ok = false;
                    r.status = STATUS_DRY_RUN_READY;
                    r.message = "演练已经到通话入口，这次没有真的拨出。";
                    r.error = "";
                    r.needsHuman = false;
                    r.phase = st.phase;
                    persist(app, root, trace, r, st.phase);
                    return;
                }
                if (v.fatal) {
                    ev.put("terminal", "policy_fatal");
                    boolean human = obs.contains("login") || obs.contains("security");
                    String msg = human
                            ? "微信好像需要重新登录或验证，先停下来了，请让家人看看。"
                            : "没办成，请找家人帮帮忙。";
                    fail(r, STATUS_FAILED, msg, "policy: " + v.reason, human);
                    return;
                }
                retries++;
                if (retries > 1) {
                    ev.put("terminal", "policy_denied_twice");
                    fail(r, STATUS_FAILED, "没办成，请找家人帮帮忙。",
                            "模型连续给出不允许的动作：" + v.reason, true);
                    return;
                }
                feedback = "上一步没有执行，原因：" + v.reason
                        + "。请根据最新截图重新选择符合本阶段白名单的动作。";
                persist(app, root, trace, r, st.phase);
                continue;
            }

            int[] pt = null;
            if ("tap".equals(d.action) || "type".equals(d.action)) {
                pt = ActionExecutor.pointFor(snap, d);
                if (pt == null) {
                    retries++;
                    if (retries > 1) {
                        fail(r, STATUS_FAILED, "没办成，请找家人帮帮忙。", "无法解析点击坐标", true);
                        return;
                    }
                    feedback = "坐标无法使用：xy 必须是本次图片的像素坐标（x 在 0–" + Math.round(snap.rawW * snap.scale)
                            + "，y 在 0–" + Math.round(snap.rawH * snap.scale)
                            + "；不要归一化到 1000，也不要用原屏尺寸）。请先在图上定位真实存在的控件中心，再重试。";
                    persist(app, root, trace, r, st.phase);
                    continue;
                }
                ev.put("point", new JSONArray().put(pt[0]).put(pt[1]));
            }

            String action = d.action;
            ActionExecutor.Outcome out;
            if ("tap".equals(action)) {
                out = ActionExecutor.tap(pt[0], pt[1]);
            } else if ("type".equals(action)) {
                out = ActionExecutor.seedPasteAt(app, pt[0], pt[1], d.text);
            } else if ("back".equals(action)) {
                out = ActionExecutor.back();
            } else if ("wait".equals(action)) {
                out = new ActionExecutor.Outcome(true, "");
            } else if ("swipe".equals(action)) {
                out = ActionExecutor.swipe(snap.rawW, snap.rawH, d.swipe);
            } else {
                out = new ActionExecutor.Outcome(false, "本阶段不支持动作 " + action);
            }
            JSONObject oj = new JSONObject();
            oj.put("ok", out.ok);
            oj.put("error", out.error);
            ev.put("exec", oj);

            if (!out.ok) {
                retries++;
                if (retries > 1) {
                    ev.put("terminal", "exec_failed_twice");
                    fail(r, STATUS_FAILED, "没办成，请找家人帮帮忙。", "动作执行失败：" + out.error, true);
                    return;
                }
                feedback = "上一步动作执行失败或结果不确定（" + out.error
                        + "）。请先看最新截图确认它是否已生效；不确定就 wait，不要盲目重复提交。";
                persist(app, root, trace, r, st.phase);
                continue;
            }

            actions++;
            r.actions = actions;
            retries = 0;
            feedback = "";
            RunLog.info(app, "第 " + loops + " 步：" + stepText(d));
            if ("wait".equals(action)) {
                waitStreak++;
                if (waitStreak > MAX_WAIT_STREAK) {
                    ev.put("terminal", "wait_timeout");
                    fail(r, STATUS_FAILED, "等了好久界面还是没变化，先停下来了。",
                            "wait streak exceeded", true);
                    return;
                }
            } else {
                waitStreak = 0;
            }

            if (PolicyEngine.PHASE_FIND.equals(st.phase)) {
                if ("type".equals(action)) {
                    // seedPasteAt already tapped the field and opened the long-press menu.
                    st.pasteSeeded = true;
                    st.pasted = false;
                } else if ("tap".equals(action) && PolicyEngine.isPaste(d.targetText)) {
                    st.pasteSeeded = false;
                    st.pasted = true;
                } else if ("tap".equals(action) && PolicyEngine.isClearSearch(d.targetText)) {
                    // 搜索框里残留了旧文字（例如上一次搜索的名字）：清空后重新输入，避免叠加。
                    st.pasteSeeded = false;
                    st.pasted = false;
                } else if ("back".equals(action)) {
                    st.pasteSeeded = false;
                    st.pasted = false;
                }
            }
            if (PolicyEngine.PHASE_OPEN_MORE.equals(st.phase)
                    && "tap".equals(action) && PolicyEngine.isVideo(d.targetText)) {
                // The "+" panel's 视频通话 icon only opens a bottom sheet (视频通话 / 语音通话 / 取消).
                // The actual call is placed in the next phase after re-observing that sheet.
                st.phase = PolicyEngine.PHASE_CALL_SHEET;
                r.phase = st.phase;
                ev.put("transition", "OPEN_MORE -> CALL_SHEET");
                persist(app, root, trace, r, st.phase);
                sleepInterruptible(1100);
            } else if (PolicyEngine.PHASE_CALL_SHEET.equals(st.phase) && "tap".equals(action)
                    && ((voiceMode && PolicyEngine.isVoice(d.targetText))
                        || (!voiceMode && PolicyEngine.isVideo(d.targetText)))) {
                st.phase = PolicyEngine.PHASE_VERIFY_CALL;
                r.phase = st.phase;
                ev.put("transition", "CALL_SHEET -> VERIFY_CALL");
                ev.put("call_mode", st.mode);
                persist(app, root, trace, r, st.phase);
                sleepInterruptible(1800);
            } else if (PolicyEngine.PHASE_OPEN_MORE.equals(st.phase) && "tap".equals(action)
                    && voiceMode && PolicyEngine.isVoice(d.targetText)) {
                // 通话方式选择面板已经弹在“+”面板上面（上一步没点中，或面板本来就开着），
                // 模型直接点了“语音通话”：这就是拨出动作。
                st.phase = PolicyEngine.PHASE_VERIFY_CALL;
                r.phase = st.phase;
                ev.put("transition", "OPEN_MORE -> VERIFY_CALL");
                ev.put("call_mode", st.mode);
                persist(app, root, trace, r, st.phase);
                sleepInterruptible(1800);
            } else if (PolicyEngine.PHASE_VERIFY_CALL.equals(st.phase) && "tap".equals(action)
                    && ((voiceMode && PolicyEngine.isVoice(d.targetText))
                        || (!voiceMode && PolicyEngine.isVideo(d.targetText)))) {
                ev.put("retry_tap", "call_sheet_still_visible");
                sleepInterruptible(1800);
            } else if ("wait".equals(action)) {
                sleepInterruptible(PolicyEngine.PHASE_VERIFY_CALL.equals(st.phase) ? 1300 : 1100);
            } else if ("type".equals(action)) {
                sleepInterruptible(420);
            } else if ("tap".equals(action)) {
                sleepInterruptible(760);
            } else if ("back".equals(action)) {
                sleepInterruptible(650);
            }

            if (cancelRequested) {
                cancelled(r, "用户点了停止");
                return;
            }
            persist(app, root, trace, r, st.phase);
        }
    }

    private static void cancelled(Result r, String reason) {
        r.ok = false;
        r.status = STATUS_CANCELLED;
        r.message = "好的，已经停下来了。";
        r.error = reason == null ? "" : reason;
        r.needsHuman = false;
    }

    private static void fail(Result r, String status, String message, String error, boolean needsHuman) {
        r.ok = false;
        r.status = status;
        r.message = message;
        r.error = error == null ? "" : error;
        r.needsHuman = needsHuman;
    }

    private static String displayName(Contact c) {
        return c == null ? "" : (c.nickname == null || c.nickname.trim().isEmpty() ? c.wechatName : c.nickname);
    }

    /** One plain-language line describing a step, without logging any typed text. */
    private static String stepText(AgentDecision d) {
        if (d == null) return "";
        String what = d.targetText == null ? "" : d.targetText.trim();
        if ("tap".equals(d.action)) return what.isEmpty() ? "点了一下屏幕" : "点了「" + what + "」";
        if ("type".equals(d.action)) return "准备输入文字";
        if ("back".equals(d.action)) return "按了返回";
        if ("swipe".equals(d.action)) return "滑动屏幕";
        if ("wait".equals(d.action)) return "等了一下";
        return d.action;
    }

    private static void logFinal(Context app, Result r) {
        if (r == null) return;
        String msg = r.message == null ? "" : r.message.trim();
        if (msg.isEmpty()) msg = r.error == null ? "" : r.error;
        if (STATUS_SUCCESS.equals(r.status)) RunLog.ok(app, "完成：" + msg);
        else if (STATUS_DRY_RUN_READY.equals(r.status)) RunLog.warn(app, "演练：" + msg);
        else if (STATUS_CANCELLED.equals(r.status)) RunLog.warn(app, "已停止：" + msg);
        else RunLog.error(app, "没办成：" + msg);
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private static void sleepInterruptible(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (cancelRequested) return;
            try { Thread.sleep(Math.min(80, Math.max(1, end - System.currentTimeMillis()))); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    // -------------------------------------------------------------------------------------

    private static File dir(Context app) {
        File d = new File(app.getFilesDir(), "agent");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static void cleanOldFiles(Context app) {
        File[] fs = dir(app).listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (!f.isFile()) continue;
            String n = f.getName();
            if (n.startsWith("step-") || n.equals("run.json") || n.equals("latest_snapshot.json")) {
                try { f.delete(); } catch (Exception ignored) {}
            }
        }
    }

    private static void persist(Context app, JSONObject root, JSONArray trace, Result r, String phase)
            throws Exception {
        root.put("updated_at", System.currentTimeMillis());
        root.put("phase", phase);
        root.put("trace", trace);
        JSONObject snapshot = r.toJson();
        snapshot.put("phase", phase);
        snapshot.put("running_partial", true);
        root.put("result", snapshot);
        writeText(new File(dir(app), "run.json"), root.toString(2));
    }

    private static String iso(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(new Date(ms));
    }

    private static byte[] jpegBytes(Bitmap bmp, int quality) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        return bos.toByteArray();
    }

    private static void saveJpeg(File f, Bitmap bmp, int quality) throws Exception {
        byte[] data = jpegBytes(bmp, quality);
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(data);
        }
    }

    private static void writeText(File f, String s) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(s.getBytes(StandardCharsets.UTF_8));
        }
    }
}
