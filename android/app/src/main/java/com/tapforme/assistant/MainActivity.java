package com.tapforme.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The son's setup page: permissions, model config, contacts. The key is encrypted on-device. */
public class MainActivity extends Activity {
    private static final int REQ_NOTIF = 101;

    private TextView overlayStatus, accessStatus, savedStatus, modelResult, emptyContacts;
    private Button overlayBtn, accessBtn, startBtn, stopBtn, saveBtn, testBtn, addContactBtn;
    private EditText endpointEt, modelEt, keyEt, nickEt, wxEt;
    private LinearLayout contactsBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BG);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        refreshContacts();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 36));
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView brandIcon = new ImageView(this);
        brandIcon.setImageResource(R.drawable.ic_notification);
        brandIcon.setColorFilter(Color.WHITE);
        brandIcon.setBackground(Ui.ovalGradient(new int[]{0xFFFFB067, 0xFFF97316}));
        brandIcon.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        brandIcon.setElevation(Ui.dp(this, 4));
        brandIcon.setContentDescription("帮我点手机");
        header.addView(brandIcon, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(Ui.dp(this, 12), 0, 0, 0);
        titleCol.addView(Ui.text(this, "帮我点手机", 28, Ui.INK, true));
        titleCol.addView(Ui.text(this, "TapForMe · 给长辈的手机小帮手 · 原型 0.1", 13, Ui.GRAY, false));
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 8));

        // ---------------- 1. permissions
        root.addView(sectionTitle("一、准备工作", R.drawable.ic_shield));
        LinearLayout prep = Ui.card(this, Color.WHITE, 18, 16);
        overlayStatus = Ui.text(this, "悬浮窗：检查中…", 16, Ui.INK, true);
        prep.addView(overlayStatus);
        overlayBtn = Ui.button(this, "开启悬浮窗权限", 0xFFE8F1FF, 0xFF2563EB, R.drawable.ic_eye);
        overlayBtn.setOnClickListener(v -> openOverlaySettings());
        prep.addView(overlayBtn, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 12));

        accessStatus = Ui.text(this, "无障碍：检查中…", 16, Ui.INK, true);
        prep.addView(accessStatus);
        accessBtn = Ui.button(this, "开启无障碍服务（帮我点手机）", 0xFFE8F1FF, 0xFF2563EB, R.drawable.ic_shield);
        accessBtn.setOnClickListener(v -> openAccessibilitySettings());
        prep.addView(accessBtn, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 12));

        prep.addView(Ui.text(this, "在系统列表里找到“帮我点手机”并打开。它只按你确认的事情操作屏幕，不会自己乱点。", 13, Ui.GRAY, false));

        LinearLayout startRow = new LinearLayout(this);
        startRow.setOrientation(LinearLayout.HORIZONTAL);
        startBtn = Ui.button(this, "启动小白点", Ui.GREEN, Color.WHITE, R.drawable.ic_play);
        stopBtn = Ui.button(this, "停止小白点", 0xFFEEF2F6, Ui.INK, R.drawable.ic_stop);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        sp.setMargins(0, Ui.dp(this, 12), Ui.dp(this, 5), 0);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        stp.setMargins(Ui.dp(this, 5), Ui.dp(this, 12), 0, 0);
        startRow.addView(startBtn, sp);
        startRow.addView(stopBtn, stp);
        prep.addView(startRow);
        startBtn.setOnClickListener(v -> requestStartDot());
        stopBtn.setOnClickListener(v -> stopDot());
        root.addView(prep, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 8));

        // ---------------- 2. model
        root.addView(sectionTitle("二、大模型（火山方舟 Agent Plan）", R.drawable.ic_bolt));
        LinearLayout model = Ui.card(this, Color.WHITE, 18, 16);
        model.addView(label("接口地址"));
        endpointEt = editText(Prefs.getEndpoint(this), false, InputType.TYPE_TEXT_VARIATION_URI);
        model.addView(endpointEt, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 10));
        model.addView(label("模型"));
        modelEt = editText(Prefs.getModel(this), false, InputType.TYPE_TEXT_VARIATION_NORMAL);
        model.addView(modelEt, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 10));
        model.addView(label("API Key（只保存在本机，用系统密钥库加密）"));
        keyEt = editText("", true, InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyEt.setHint(Prefs.hasApiKey(this) ? "已保存（留空则不改）" : "粘贴 API Key");
        keyEt.setHintTextColor(Ui.GRAY);
        keyEt.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        model.addView(keyEt, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 8));
        savedStatus = Ui.text(this, "", 13, Ui.GRAY, false);
        model.addView(savedStatus);

        LinearLayout modelRow = new LinearLayout(this);
        modelRow.setOrientation(LinearLayout.HORIZONTAL);
        saveBtn = Ui.button(this, "保存模型配置", Ui.GREEN, Color.WHITE, R.drawable.ic_check);
        testBtn = Ui.button(this, "测试模型", 0xFFE8F1FF, 0xFF2563EB, R.drawable.ic_bolt);
        LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bp1.setMargins(0, Ui.dp(this, 10), Ui.dp(this, 5), 0);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bp2.setMargins(Ui.dp(this, 5), Ui.dp(this, 10), 0, 0);
        modelRow.addView(saveBtn, bp1);
        modelRow.addView(testBtn, bp2);
        model.addView(modelRow);
        saveBtn.setOnClickListener(v -> saveConfig());
        testBtn.setOnClickListener(v -> testModel());

        modelResult = Ui.text(this, "还没有测试。保存后可点“测试模型”，确认 Key 和模型能通。", 13, Ui.GRAY, false);
        modelResult.setPadding(0, Ui.dp(this, 10), 0, 0);
        model.addView(modelResult);
        root.addView(model, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 8));

        // ---------------- 3. contacts
        root.addView(sectionTitle("三、常用联系人（给谁打视频）", R.drawable.ic_person_add));
        LinearLayout contacts = Ui.card(this, Color.WHITE, 18, 16);
        contacts.addView(Ui.text(this, "昵称是操作时显示和念出来的称呼；微信显示名必须和微信里显示的一字不差。", 13, Ui.GRAY, false));
        contacts.addView(label("昵称，比如：妈妈、姐姐"));
        nickEt = editText("", false, InputType.TYPE_TEXT_VARIATION_NORMAL);
        nickEt.setHint("昵称（大字显示）");
        nickEt.setHintTextColor(Ui.GRAY);
        contacts.addView(nickEt, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 8));
        contacts.addView(label("微信里显示的准确名字或备注"));
        wxEt = editText("", false, InputType.TYPE_TEXT_VARIATION_NORMAL);
        wxEt.setHint("微信显示名（用于查找，必须唯一）");
        wxEt.setHintTextColor(Ui.GRAY);
        contacts.addView(wxEt, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 8));
        addContactBtn = Ui.button(this, "添加联系人", Ui.GREEN, Color.WHITE, R.drawable.ic_person_add);
        addContactBtn.setOnClickListener(v -> addContact());
        contacts.addView(addContactBtn, Ui.margins(this, Ui.matchWrap(), 0, 2, 0, 8));
        contactsBox = new LinearLayout(this);
        contactsBox.setOrientation(LinearLayout.VERTICAL);
        contacts.addView(contactsBox, Ui.matchWrap());
        root.addView(contacts, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 8));

        // ---------------- 4. progress
        root.addView(sectionTitle("四、当前进度（实话实说）", R.drawable.ic_check));
        LinearLayout progress = Ui.card(this, 0xFFFFF8E1, 18, 16);
        progress.addView(Ui.text(this,
                "已接通：小白点、拖动贴边、打车/视频菜单、常用联系人、语音播报、无障碍采集、截图编号、方舟视觉决策，以及微信视频演练（默认停在“视频通话”按钮前，不会真的拨出）。\n\n"
                + "还没接通：滴滴叫车（仍是占位，不会叫车下单）。微信真实拨出默认关闭，只有打开调试用拨号闸门后才会点最后一下，且尚未做真人拨出验收。",
                14, 0xFF5D4037, false));
        root.addView(progress, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 12));

        root.addView(Ui.center(Ui.text(this, "本机原型 · 屏幕截图只发送给你配置的模型接口，用于当次决策\nAPI Key 只保存在本机；公开发布前仍需完成安全审计", 12, Ui.GRAY, false)));
    }

    private View sectionTitle(String s, int iconRes) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 8));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(0xFF0D9488);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 21), Ui.dp(this, 21)));
        TextView t = Ui.text(this, s, 18, 0xFF0F766E, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = Ui.dp(this, 8);
        row.addView(t, tp);
        return row;
    }

    private TextView label(String s) {
        return Ui.text(this, s, 14, Ui.INK, true);
    }

    private EditText editText(String value, boolean password, int variation) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(16);
        e.setTextColor(Ui.INK);
        e.setSingleLine(true);
        e.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        e.setBackground(Ui.roundStroke(0xFFF7F9FC, Ui.dp(this, 10), Ui.dp(this, 1), 0xFFD9E0E8));
        int type = InputType.TYPE_CLASS_TEXT | variation;
        if (password) type |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
        e.setInputType(type);
        e.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        return e;
    }

    // ---------------------------------------------------------------- status & permissions

    private void refreshStatus() {
        boolean ov = Settings.canDrawOverlays(this);
        overlayStatus.setText("悬浮窗：" + (ov ? "已开启" : "未开启"));
        overlayStatus.setTextColor(ov ? Ui.GREEN : Ui.RED);
        overlayBtn.setText(ov ? "悬浮窗已开启（点此可再进设置）" : "去开启悬浮窗权限（显示在其它应用上面）");

        boolean enabled = HelperAccessibilityService.isEnabledInSettings(this);
        boolean connected = HelperAccessibilityService.get() != null;
        String acc;
        if (!enabled) acc = "未开启";
        else if (connected) acc = "已连接";
        else acc = "已在系统开启，等待连接";
        accessStatus.setText("无障碍：" + acc);
        accessStatus.setTextColor(connected ? Ui.GREEN : Ui.RED);
        accessBtn.setText(enabled ? "无障碍已开启（点此查看系统设置）" : "去开启无障碍服务（帮我点手机）");

        boolean running = FloatingDotService.isRunning();
        startBtn.setText(running ? "重启小白点" : "启动小白点");
        stopBtn.setEnabled(running);
        stopBtn.setAlpha(running ? 1f : 0.45f);

        if (Prefs.hasApiKey(this)) {
            if (keyEt.getText().length() == 0) keyEt.setHint("已保存（留空则不改）");
            savedStatus.setText("已保存配置：Key 已在本机加密存储；接口 " + Prefs.getEndpoint(this) + "；模型 " + Prefs.getModel(this));
        } else {
            savedStatus.setText("还没有保存 API Key。");
        }
    }

    private void openOverlaySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Exception e2) {
                Toast.makeText(this, "请到系统设置里给“帮我点手机”开启悬浮窗权限", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                Toast.makeText(this, "请找到“帮我点手机”并打开；不要关闭其它已开启的无障碍服务", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
                Toast.makeText(this, "请到系统设置 → 更多设置 → 无障碍 里开启“帮我点手机”", Toast.LENGTH_LONG).show();
        }
    }

    private void requestStartDot() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "先开启悬浮窗权限，才能看到小白点", Toast.LENGTH_LONG).show();
            openOverlaySettings();
            return;
        }
        if (!HelperAccessibilityService.isEnabledInSettings(this)) {
            Toast.makeText(this, "先开启无障碍服务，否则小白点看不到屏幕。可以先开启权限再启动。", Toast.LENGTH_LONG).show();
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            return;
        }
        startDotInternal();
    }

    private void startDotInternal() {
        try {
            Intent i = new Intent(this, FloatingDotService.class);
            startForegroundService(i);
            Toast.makeText(this, "小白点已启动，回到桌面就能看到", Toast.LENGTH_LONG).show();
            refreshStatus();
        } catch (Exception e) {
            Toast.makeText(this, "启动失败：" + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF) startDotInternal();
    }

    private void stopDot() {
        stopService(new Intent(this, FloatingDotService.class));
        Toast.makeText(this, "小白点已停止", Toast.LENGTH_SHORT).show();
        refreshStatus();
    }

    // ---------------------------------------------------------------- model config

    private boolean saveConfig() {
        String ep = endpointEt.getText().toString().trim();
        String model = modelEt.getText().toString().trim();
        String key = keyEt.getText().toString().trim();
        if (ep.isEmpty()) ep = Prefs.DEFAULT_ENDPOINT;
        if (model.isEmpty()) model = Prefs.DEFAULT_MODEL;
        if (!ep.startsWith("https://")) {
            Toast.makeText(this, "接口地址必须以 https:// 开头", Toast.LENGTH_LONG).show();
            return false;
        }
        if (key.isEmpty() && !Prefs.hasApiKey(this)) {
            Toast.makeText(this, "请先粘贴 API Key", Toast.LENGTH_LONG).show();
            keyEt.requestFocus();
            return false;
        }
        Prefs.setEndpoint(this, ep);
        Prefs.setModel(this, model);
        if (!key.isEmpty()) {
            try {
                Prefs.setApiKey(this, key);
                keyEt.setText("");
                keyEt.setHint("已保存（留空则不改）");
            } catch (Exception e) {
                Toast.makeText(this, "API Key 加密保存失败，没有保存", Toast.LENGTH_LONG).show();
                return false;
            }
        }
        endpointEt.setText(ep);
        modelEt.setText(model);
        hideKeyboard();
        refreshStatus();
        Toast.makeText(this, "已保存。" + (key.isEmpty() ? "Key 没有改动。" : "Key 已用本机密钥库加密。"), Toast.LENGTH_LONG).show();
        return true;
    }

    private void testModel() {
        if (!saveConfig()) return; // saveConfig shows its own error toast
        modelResult.setTextColor(Ui.GRAY);
        modelResult.setText("正在请求模型（文字短测）…");
        final Context app = getApplicationContext();
        new Thread(() -> {
            ArkClient.Result r = ArkClient.complete(app,
                    "你是连通性测试助手。只输出用户要求的那几个字，不要解释。",
                    "请只回复两个字：收到", null, false, 400);
            runOnUiThread(() -> {
                if (r.ok) {
                    modelResult.setTextColor(Ui.GREEN);
                    modelResult.setText("模型连通 ✓  " + r.model + " · " + r.ms + "ms\n回复：" + r.content.trim()
                            + "\n用量：prompt " + r.promptTokens + " / completion " + r.completionTokens + "（reasoning " + r.reasoningTokens + "）");
                } else {
                    modelResult.setTextColor(Ui.RED);
                    modelResult.setText("模型调用失败：" + r.error + (r.httpCode > 0 ? "（HTTP " + r.httpCode + "）" : "")
                            + (r.ms > 0 ? " · " + r.ms + "ms" : ""));
                }
            });
        }, "model-test").start();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            View f = getCurrentFocus();
            if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
            if (f != null) f.clearFocus();
        } catch (Exception ignored) {}
    }

    // ---------------------------------------------------------------- contacts

    private void addContact() {
        String nick = nickEt.getText().toString().trim();
        String wx = wxEt.getText().toString().trim();
        if (nick.isEmpty() || wx.isEmpty()) {
            Toast.makeText(this, "昵称和微信显示名都要填", Toast.LENGTH_LONG).show();
            return;
        }
        List<Contact> list = new ArrayList<>(Prefs.getContacts(this));
        for (Contact c : list) {
            if (wx.equals(c.wechatName)) {
                Toast.makeText(this, "微信显示名“" + wx + "”已经添加过了", Toast.LENGTH_LONG).show();
                return;
            }
        }
        list.add(new Contact(UUID.randomUUID().toString(), nick, wx, ""));
        Prefs.setContacts(this, list);
        nickEt.setText("");
        wxEt.setText("");
        hideKeyboard();
        refreshContacts();
        Toast.makeText(this, "已添加：" + nick, Toast.LENGTH_SHORT).show();
    }

    private void refreshContacts() {
        if (contactsBox == null) return;
        contactsBox.removeAllViews();
        List<Contact> list = Prefs.getContacts(this);
        if (list.isEmpty()) {
            TextView t = Ui.text(this, "还没有联系人。添加后，点“视频”就会看到这里的大头像和名字。", 13, Ui.GRAY, false);
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
            contactsBox.addView(t, Ui.matchWrap());
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final Contact c = list.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.gradient(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFFFCFDFF, 0xFFF2F6FA}, Ui.dp(this, 18), Ui.dp(this, 1), 0xFFE4EBF3));
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));

            TextView av = Ui.center(Ui.text(this, firstChar(c.nickname), 19, Color.WHITE, true));
            av.setBackground(Ui.ovalGradient(Ui.avatarGradient(c.id + c.nickname)));
            row.addView(av, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 6), 0);
            texts.addView(Ui.text(this, c.nickname, 17, Ui.INK, true));
            texts.addView(Ui.text(this, "微信显示名：" + c.wechatName, 13, Ui.GRAY, false));
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button del = Ui.button(this, "删除", 0xFFFFF1F2, Ui.RED, R.drawable.ic_delete);
            del.setTextSize(13);
            del.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            del.setMinHeight(Ui.dp(this, 42));
            del.setMinimumHeight(Ui.dp(this, 42));
            del.setMinimumWidth(0);
            del.setElevation(0);
            del.setOnClickListener(v -> {
                List<Contact> cur = new ArrayList<>(Prefs.getContacts(this));
                List<Contact> next = new ArrayList<>();
                for (Contact x : cur) if (!x.id.equals(c.id)) next.add(x);
                Prefs.setContacts(this, next);
                refreshContacts();
            });
            row.addView(del);
            contactsBox.addView(row, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
        }
    }

    private String firstChar(String s) {
        if (s == null || s.trim().isEmpty()) return "?";
        return new String(Character.toChars(s.trim().codePointAt(0)));
    }
}
