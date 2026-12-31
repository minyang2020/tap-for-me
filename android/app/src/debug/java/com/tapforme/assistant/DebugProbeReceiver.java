package com.tapforme.assistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * DEBUG ONLY (src/debug). Triggered with:
 *   adb shell am broadcast -a com.tapforme.assistant.DEBUG_PROBE -p com.momhelper --es cmd snapshot
 *   adb shell am broadcast -a com.tapforme.assistant.DEBUG_PROBE -p com.momhelper --es cmd ask --es task "打开微信"
 * It writes results under files/probe/ for adb pull. Nothing here exists in a release build.
 */
public class DebugProbeReceiver extends BroadcastReceiver {
    private static final String TAG = "TapForMe";

    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        final String cmd = intent.getStringExtra("cmd") == null ? "status" : intent.getStringExtra("cmd");
        final String task = intent.getStringExtra("task");
        final String phase = intent.getStringExtra("phase");
        final String goal = intent.getStringExtra("goal");
        final String text = intent.getStringExtra("text");
        final String key = intent.getStringExtra("key");
        new Thread(() -> {
            JSONObject res = new JSONObject();
            try {
                res.put("cmd", cmd);
                res.put("dir", probeDir(app).getAbsolutePath());
                switch (cmd) {
                    case "startdot": {
                        Intent si = new Intent(app, FloatingDotService.class);
                        if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(si);
                        else app.startService(si);
                        res.put("ok", true).put("started", true);
                        break;
                    }
                    case "stopdot": {
                        app.stopService(new Intent(app, FloatingDotService.class));
                        res.put("ok", true).put("stopped", true);
                        break;
                    }
                    case "snapshot": {
                        ScreenSnapshot snap = ScreenSnapshot.capture(app, true);
                        JSONObject files = saveSnapshot(app, snap);
                        res.put("ok", true).put("package", snap.json.optString("package"))
                                .put("nodes", snap.json.optJSONArray("nodes") == null ? 0 : snap.json.optJSONArray("nodes").length())
                                .put("image", snap.rawW + "x" + snap.rawH)
                                .put("screenshot_error", snap.json.optString("screenshot_error", ""))
                                .put("files", files);
                        break;
                    }
                    case "ask": {
                        ScreenSnapshot snap = ScreenSnapshot.capture(app, true);
                        JSONObject files = saveSnapshot(app, snap);
                        String actualTask = task == null || task.isEmpty()
                                ? "打开微信（只读探针：只判断下一步，不真的操作）" : task;
                        String user = AgentPrompt.buildUser(snap.json, actualTask, phase == null ? "只读探针" : phase);
                        byte[] jpeg = snap.annotated == null ? null : jpeg(snap.annotated, 85);
                        ArkClient.Result r = ArkClient.complete(app, AgentPrompt.SYSTEM_PROBE, user, jpeg, true, 1400);
                        JSONObject m = r.toJson();
                        writeText(app, "latest_model.json", m.toString(2));
                        res.put("ok", r.ok).put("snapshot", snap.json.optString("package") + " " + snap.rawW + "x" + snap.rawH
                                + " nodes=" + (snap.json.optJSONArray("nodes") == null ? 0 : snap.json.optJSONArray("nodes").length()));
                        res.put("model", m);
                        if (r.ok) {
                            AgentDecision d = AgentDecision.parse(r.content);
                            JSONObject dj = d.toJson();
                            writeText(app, "latest_decision.json", dj.toString(2));
                            res.put("decision", dj);
                        } else {
                            res.put("error", r.error);
                        }
                        res.put("files", files);
                        break;
                    }
                    case "status": {
                        res.put("ok", true);
                        try {
                            res.put("app_version", app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName);
                        } catch (Exception ignored) {}
                        res.put("device", Build.MANUFACTURER + " " + Build.MODEL + " Android " + Build.VERSION.RELEASE);
                        res.put("overlay", Settings.canDrawOverlays(app));
                        res.put("accessibility_enabled", HelperAccessibilityService.isEnabledInSettings(app));
                        res.put("accessibility_connected", HelperAccessibilityService.get() != null);
                        res.put("dot_running", FloatingDotService.isRunning());
                        res.put("model", Prefs.getModel(app));
                        res.put("endpoint", Prefs.getEndpoint(app));
                        res.put("has_key", Prefs.hasApiKey(app));
                        res.put("provider", Prefs.getProvider(app));
                        res.put("custom_dot", DotIcon.hasCustom(app));
                        res.put("dot_size", Prefs.getDotSize(app));
                        res.put("voice_recognizer", android.speech.SpeechRecognizer.isRecognitionAvailable(app));
                        res.put("contacts", Prefs.getContacts(app).size());
                        res.put("dial_gate_open", Prefs.isDialGateOpen(app));
                        res.put("agent_running", AgentEngine.isRunning());
                        res.put("last_agent_status", AgentEngine.getLastResult() == null
                                ? "" : AgentEngine.getLastResult().status);
                        res.put("react_gate_open", Prefs.isPhoneAgentGateOpen(app));
                        res.put("react_running", PhoneAgentEngine.isRunning());
                        res.put("react_last_status", PhoneAgentEngine.getLastResult() == null
                                ? "" : PhoneAgentEngine.getLastResult().status);
                        break;
                    }
                    case "contacts": {
                        res.put("ok", true).put("contacts", contactsJson(app));
                        break;
                    }
                    case "clearcontacts": {
                        Prefs.setContacts(app, new java.util.ArrayList<>());
                        res.put("ok", true).put("contacts", contactsJson(app));
                        break;
                    }
                    case "addcontact": {
                        String nick = intent.getStringExtra("nickname");
                        String wx = intent.getStringExtra("wechat");
                        String id = intent.getStringExtra("id");
                        if (wx == null || wx.trim().isEmpty()) {
                            res.put("ok", false).put("error", "wechat extra is empty");
                            break;
                        }
                        wx = wx.trim();
                        if (nick == null || nick.trim().isEmpty()) nick = wx;
                        if (id == null || id.trim().isEmpty()) id = UUID.randomUUID().toString();
                        List<Contact> list = Prefs.getContacts(app);
                        for (int i = list.size() - 1; i >= 0; i--) {
                            Contact old = list.get(i);
                            if (old.id.equals(id) || old.wechatName.trim().equals(wx)) list.remove(i);
                        }
                        Contact c = new Contact(id.trim(), nick.trim(), wx, "");
                        list.add(c);
                        Prefs.setContacts(app, list);
                        res.put("ok", true).put("added", contactJson(c)).put("contacts", contactsJson(app));
                        break;
                    }
                    case "setdial": {
                        boolean on = intent.getBooleanExtra("on", false);
                        Prefs.setDialGateOpen(app, on);
                        res.put("ok", true).put("dial_gate_open", Prefs.isDialGateOpen(app));
                        break;
                    }
                    case "setreactgate": {
                        boolean on = intent.getBooleanExtra("on", false);
                        Prefs.setPhoneAgentGateOpen(app, on);
                        res.put("ok", true).put("react_gate_open", Prefs.isPhoneAgentGateOpen(app));
                        break;
                    }
                    case "run_goal": {
                        if (PhoneAgentEngine.isRunning() || AgentEngine.isRunning()) {
                            res.put("ok", false).put("started", false).put("error", "already_running");
                            break;
                        }
                        String g = goal == null ? task : goal;
                        if (g == null || g.trim().isEmpty()) {
                            res.put("ok", false).put("started", false).put("error", "goal is empty");
                            break;
                        }
                        final String finalGoal = g.trim();
                        res.put("ok", true).put("started", true).put("goal", finalGoal)
                                .put("react_gate_open", Prefs.isPhoneAgentGateOpen(app))
                                .put("dial_gate_open", Prefs.isDialGateOpen(app));
                        new Thread(() -> {
                            PhoneAgentEngine.Result gr = PhoneAgentEngine.executeGoal(app, finalGoal, null);
                            try { writeText(app, "react_result.json", gr.toJson().toString(2)); }
                            catch (Exception ignored) {}
                        }, "react-goal-debug").start();
                        break;
                    }
                    case "cancel_goal": {
                        PhoneAgentEngine.cancel();
                        res.put("ok", true).put("react_running", PhoneAgentEngine.isRunning());
                        break;
                    }
                    case "goal_result": {
                        res.put("ok", true).put("react_running", PhoneAgentEngine.isRunning());
                        res.put("last_status", PhoneAgentEngine.getLastResult() == null
                                ? "" : PhoneAgentEngine.getLastResult().status);
                        File gf = new File(app.getFilesDir(), "agent/react_run.json");
                        if (gf.exists()) {
                            try { res.put("react", new JSONObject(readTextFile(gf))); }
                            catch (Exception e) { res.put("read_error", e.getClass().getSimpleName()); }
                        } else {
                            res.put("react", JSONObject.NULL);
                        }
                        break;
                    }
                    case "run_video":
                    case "run_voice": {
                        if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning()) {
                            res.put("ok", false).put("started", false).put("error", "already_running");
                            break;
                        }
                        String q = intent.getStringExtra("contact");
                        Contact target = null;
                        List<Contact> list = Prefs.getContacts(app);
                        if (q != null && !q.trim().isEmpty()) {
                            for (Contact c : list) {
                                if (c.id.equals(q) || c.nickname.equals(q) || c.wechatName.equals(q)) {
                                    target = c;
                                    break;
                                }
                            }
                        } else if (!list.isEmpty()) {
                            target = list.get(0);
                        }
                        if (target == null) {
                            res.put("ok", false).put("started", false)
                                    .put("error", q == null ? "no contacts configured" : "contact not found: " + q);
                            break;
                        }
                        final Contact t = target;
                        final boolean allowDial = Prefs.isDialGateOpen(app);
                        final String callMode = ("run_voice".equals(cmd) || "voice".equals(intent.getStringExtra("mode")))
                                ? PolicyEngine.MODE_VOICE : PolicyEngine.MODE_VIDEO;
                        res.put("ok", true).put("started", true).put("contact", contactJson(t))
                                .put("allow_dial", allowDial).put("mode", callMode);
                        new Thread(() -> {
                            AgentEngine.Result ar = AgentEngine.execute(app, t, allowDial, callMode, null);
                            try { writeText(app, "last_agent_result.json", ar.toJson().toString(2)); }
                            catch (Exception ignored) {}
                        }, "agent-debug").start();
                        break;
                    }
                    case "setdotsize": {
                        int dp = intent.getIntExtra("dp", Prefs.DEFAULT_DOT_SIZE_DP);
                        Prefs.setDotSize(app, dp);
                        FloatingDotService.reloadIcon(app);
                        res.put("ok", true).put("dot_size", Prefs.getDotSize(app));
                        break;
                    }
                    case "cancel": {
                        AgentEngine.cancel("debug cancel");
                        PhoneAgentEngine.cancel();
                        res.put("ok", true).put("agent_running", AgentEngine.isRunning())
                                .put("react_running", PhoneAgentEngine.isRunning());
                        break;
                    }
                    case "result": {
                        res.put("ok", true).put("agent_running", AgentEngine.isRunning());
                        res.put("react_running", PhoneAgentEngine.isRunning());
                        res.put("last_status", AgentEngine.getLastResult() == null
                                ? "" : AgentEngine.getLastResult().status);
                        res.put("react_last_status", PhoneAgentEngine.getLastResult() == null
                                ? "" : PhoneAgentEngine.getLastResult().status);
                        File f = new File(app.getFilesDir(), "agent/run.json");
                        if (f.exists()) {
                            try { res.put("agent", new JSONObject(readTextFile(f))); }
                            catch (Exception e) { res.put("read_error", e.getClass().getSimpleName()); }
                        } else {
                            res.put("agent", JSONObject.NULL);
                        }
                        File rf = new File(app.getFilesDir(), "agent/react_run.json");
                        if (rf.exists()) {
                            try { res.put("react", new JSONObject(readTextFile(rf))); }
                            catch (Exception e) { res.put("react_read_error", e.getClass().getSimpleName()); }
                        } else {
                            res.put("react", JSONObject.NULL);
                        }
                        break;
                    }
                    case "speak": {
                        TtsSpeaker.get(app).speak(text == null ? "你好" : text);
                        res.put("ok", true);
                        break;
                    }
                    case "setkey": {
                        if (key == null || key.trim().isEmpty()) {
                            res.put("ok", false).put("error", "empty key");
                        } else {
                            Prefs.setApiKey(app, key.trim());
                            res.put("ok", true).put("has_key", Prefs.hasApiKey(app));
                        }
                        break;
                    }
                    case "asr_info": {
                        res.put("ok", true);
                        res.put("available", android.speech.SpeechRecognizer.isRecognitionAvailable(app));
                        res.put("default_service", Settings.Secure.getString(app.getContentResolver(), "voice_recognition_service"));
                        org.json.JSONArray svcs = new org.json.JSONArray();
                        try {
                            for (android.content.pm.ResolveInfo ri : app.getPackageManager().queryIntentServices(
                                    new Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0)) {
                                svcs.put(ri.serviceInfo.packageName + "/" + ri.serviceInfo.name);
                            }
                        } catch (Exception ignored) {}
                        res.put("services", svcs);
                        break;
                    }
                    case "voice_parse": {
                        String said = text == null ? "" : text;
                        VoiceCommandParser.Result vr = VoiceCommandParser.resolve(app, said, Prefs.getContacts(app));
                        res.put("ok", vr.ok()).put("transcript", said).put("result", vr.toJson());
                        break;
                    }
                    case "dot_appearance": {
                        String p = Prefs.getDotImage(app);
                        res.put("ok", true).put("path", p == null ? "" : p).put("custom", DotIcon.hasCustom(app));
                        if (p != null && !p.isEmpty()) {
                            File df = new File(p);
                            res.put("exists", df.exists()).put("bytes", df.length());
                            Bitmap bm = DotIcon.loadCustom(app);
                            res.put("decoded", bm == null ? "" : bm.getWidth() + "x" + bm.getHeight());
                        }
                        break;
                    }
                    case "storage": {
                        res.put("ok", true)
                                .put("screenshot_count", RunStorage.countScreenshots(app))
                                .put("screenshot_bytes", RunStorage.screenshotsBytes(app))
                                .put("runlog_lines", RunLog.recent(app).size())
                                .put("runlog", RunLog.exportText(app));
                        break;
                    }
                    case "clear_screenshots": {
                        int removed = RunStorage.clearScreenshots(app);
                        res.put("ok", true).put("deleted", removed)
                                .put("remaining", RunStorage.countScreenshots(app));
                        break;
                    }
                    case "clear_runlog": {
                        RunLog.clear(app);
                        res.put("ok", true).put("remaining", RunLog.recent(app).size());
                        break;
                    }
                    case "check_update": {
                        UpdateManager.Info ui = UpdateManager.check(app);
                        res.put("ok", true).put("update", ui.toJson());
                        break;
                    }
                    case "open": {
                        String page = text == null ? "" : text.trim();
                        Class<?> cls;
                        switch (page) {
                            case "settings": cls = SettingsActivity.class; break;
                            case "model": cls = ModelSettingsActivity.class; break;
                            case "contacts": cls = ContactsActivity.class; break;
                            case "contact_edit": cls = ContactEditActivity.class; break;
                            case "about": cls = AboutActivity.class; break;
                            case "appearance": cls = DotAppearanceActivity.class; break;
                            case "crop": cls = CropActivity.class; break;
                            case "update": cls = UpdateActivity.class; break;
                            case "agent": cls = AgentPreviewActivity.class; break;
                            case "log": cls = LogActivity.class; break;
                            default: cls = MainActivity.class; break;
                        }
                        Intent oi = new Intent(app, cls);
                        oi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        app.startActivity(oi);
                        res.put("ok", true).put("opened", page);
                        break;
                    }
                    case "reset_appearance": {
                        Prefs.setDotImage(app, "");
                        FloatingDotService.reloadIcon(app);
                        res.put("ok", true).put("custom", DotIcon.hasCustom(app));
                        break;
                    }
                    default:
                        res.put("ok", false).put("error", "unknown cmd");
                }
            } catch (Throwable t) {
                try { res.put("ok", false).put("error", t.getClass().getSimpleName() + ": " + t.getMessage()); } catch (Exception ignored) {}
                Log.e(TAG, "probe failed: " + t, t);
            }
            try {
                writeText(app, "latest_result.json", res.toString(2));
                String s = res.toString();
                if (s.length() > 1200) s = s.substring(0, 1200) + "…";
                Log.i(TAG, "probe result: " + s);
            } catch (Exception e) {
                Log.w(TAG, "probe result write failed: " + e.getClass().getSimpleName());
            } finally {
                pending.finish();
            }
        }, "probe").start();
    }

    private static JSONObject contactJson(Contact c) throws Exception {
        return new JSONObject().put("id", c.id).put("nickname", c.nickname).put("wechatName", c.wechatName);
    }

    private static org.json.JSONArray contactsJson(Context app) throws Exception {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Contact c : Prefs.getContacts(app)) arr.put(contactJson(c));
        return arr;
    }

    private static String readTextFile(File f) throws Exception {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static File probeDir(Context app) {
        File d = new File(app.getFilesDir(), "probe");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static JSONObject saveSnapshot(Context app, ScreenSnapshot snap) throws Exception {
        JSONObject files = new JSONObject();
        writeText(app, "latest_snapshot.json", snap.json.toString(2));
        files.put("snapshot", "latest_snapshot.json");
        if (snap.annotated != null) {
            writeBytes(app, "latest.jpg", jpeg(snap.annotated, 88));
            files.put("annotated", "latest.jpg");
        }
        if (snap.raw != null) {
            writeBytes(app, "latest_raw.jpg", jpeg(snap.raw, 90));
            files.put("raw", "latest_raw.jpg");
        }
        return files;
    }

    private static byte[] jpeg(Bitmap bmp, int quality) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        return bos.toByteArray();
    }

    private static void writeBytes(Context app, String name, byte[] data) throws Exception {
        File f = new File(probeDir(app), name);
        File tmp = new File(probeDir(app), name + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
        }
        if (f.exists() && !f.delete()) {
            // fall through: renameTo below will fail and be reported
        }
        if (!tmp.renameTo(f)) throw new IllegalStateException("cannot write " + name);
    }

    private static void writeText(Context app, String name, String text) throws Exception {
        writeBytes(app, name, text.getBytes(StandardCharsets.UTF_8));
    }
}
