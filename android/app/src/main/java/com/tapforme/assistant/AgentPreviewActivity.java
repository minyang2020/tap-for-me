package com.tapforme.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Family-facing preview for the goal-driven agent. This is where the experiment can be tried
 * without adb: type a goal in plain Chinese, optionally open the irreversible-action gate, and
 * watch what the model chooses. It deliberately shows the run status only; the real proof is
 * what happens on the phone screen.
 */
public class AgentPreviewActivity extends Activity {
    private EditText goalEdit;
    private Switch gateSwitch;
    private TextView gateHint;
    private TextView statusTitle;
    private TextView statusDetail;
    private Button startBtn;
    private Button stopBtn;
    private volatile boolean alive = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        alive = true;
        Ui.setStatusBar(this, Ui.BG);
        ScrollView[] out = new ScrollView[1];
        LinearLayout body = Ui.scrollBody(this, out);
        setContentView(out[0]);

        body.addView(Ui.topBar(this, "通用 Agent（实验）"));
        TextView eyebrow = Ui.text(this, "目标驱动 · 自己看屏幕决定下一步", 12, Ui.GREEN_STRONG, true);
        body.addView(eyebrow, Ui.matchWrap());
        TextView intro = Ui.text(this,
                "你只告诉它「想做什么」，不规定先点哪里、再点哪里。它每一轮看最新屏幕，自己选一个动作；做完再看屏幕确认。",
                13.5f, Ui.INK_2, false);
        body.addView(intro, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 0));

        // ---- goal card
        LinearLayout goalCard = Ui.panel(this, 20, 14, 14);
        goalCard.addView(Ui.sectionLabel(this, "想让它做什么？"));
        goalEdit = new EditText(this);
        goalEdit.setTextSize(15.5f);
        goalEdit.setTextColor(Ui.INK);
        goalEdit.setHintTextColor(Ui.MUTED);
        goalEdit.setHint("例如：打开微信里的滴滴出行小程序，看看现在是什么页面");
        goalEdit.setGravity(Gravity.TOP | Gravity.START);
        goalEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        goalEdit.setMinLines(3);
        goalEdit.setMaxLines(6);
        goalEdit.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        goalEdit.setBackground(Ui.roundStroke(0xFFF8FAFC, Ui.dp(this, 14), Ui.dp(this, 1), 0xFFE2EAF2));
        goalEdit.setText("打开微信里的滴滴出行小程序，看看现在是什么页面、页面上有什么。先不要叫车或下单。");
        goalCard.addView(goalEdit, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
        TextView tip = Ui.text(this, "实验版目前只允许操作微信，不会点支付、密码、验证码、授权或系统设置。",
                12, Ui.MUTED, false);
        goalCard.addView(tip, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
        body.addView(goalCard, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));

        // ---- gate card
        LinearLayout gateCard = Ui.panel(this, 20, 14, 12);
        gateSwitch = new Switch(this);
        gateSwitch.setText("允许执行需要确认的操作");
        gateSwitch.setTextSize(15.5f);
        gateSwitch.setTextColor(Ui.INK);
        gateSwitch.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        gateSwitch.setChecked(Prefs.isPhoneAgentGateOpen(this));
        gateSwitch.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        gateCard.addView(gateSwitch, Ui.matchWrap());
        gateHint = Ui.text(this, "", 12.5f, Ui.MUTED, false);
        gateCard.addView(gateHint, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        gateSwitch.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setPhoneAgentGateOpen(this, checked);
            updateGateHint();
        });
        updateGateHint();
        body.addView(gateCard, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));

        // ---- buttons
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        startBtn = new Button(this);
        startBtn.setText("开始试");
        startBtn.setTextSize(17);
        startBtn.setTextColor(Color.WHITE);
        startBtn.setAllCaps(false);
        startBtn.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        startBtn.setBackground(Ui.gradient(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF1BB9A0, 0xFF0B8B7C}, Ui.dp(this, 18), 0, 0));
        startBtn.setMinHeight(Ui.dp(this, 56));
        startBtn.setElevation(Ui.dp(this, 2));
        startBtn.setStateListAnimator(null);
        Ui.setButtonIcon(startBtn, R.drawable.ic_play, Color.WHITE, 20);
        stopBtn = Ui.button(this, "停 下", 0xFFEEF2F6, Ui.INK, R.drawable.ic_stop);
        stopBtn.setTextSize(17);
        stopBtn.setMinHeight(Ui.dp(this, 56));
        stopBtn.setEnabled(false);
        startBtn.setOnClickListener(v -> startGoal());
        stopBtn.setOnClickListener(v -> {
            PhoneAgentEngine.cancel();
            setBusy(true, "正在停下…");
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, Ui.dp(this, 56), 1.45f);
        sp.setMargins(0, 0, Ui.dp(this, 5), 0);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, Ui.dp(this, 56), 1f);
        tp.setMargins(Ui.dp(this, 5), 0, 0, 0);
        row.addView(startBtn, sp);
        row.addView(stopBtn, tp);
        body.addView(row, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));

        // ---- status card
        LinearLayout statusCard = Ui.panel(this, 20, 16, 14);
        statusTitle = Ui.text(this, "还没开始", 16, Ui.INK, true);
        statusDetail = Ui.text(this, "点「开始试」，它会接管手机屏幕去尝试。想停的时候点「停 下」，或者点屏幕边上的小白点。",
                13, Ui.MUTED, false);
        statusCard.addView(statusTitle, Ui.matchWrap());
        statusCard.addView(statusDetail, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        body.addView(statusCard, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));

        TextView foot = Ui.text(this,
                "实验版说明：确认卡上的文字是模型对当前这一步的大白话概括；遇到支付、密码、验证码、开通免密、授权或安装等，程序会直接停下，确认也不能放行。",
                12, 0xFF8A9BAD, false);
        body.addView(foot, Ui.margins(this, Ui.matchWrap(), 2, 14, 2, 0));

        boolean running = AgentEngine.isRunning() || PhoneAgentEngine.isRunning();
        if (running) setBusy(true, "正在运行…");
    }

    private void updateGateHint() {
        if (gateSwitch.isChecked()) {
            gateHint.setText("已允许：叫车、下单、发起通话等动作仍会先弹确认卡，必须你亲手点「确认」才会执行。支付、密码、验证码等永远不能代替。");
            gateHint.setTextColor(Ui.AMBER_INK);
        } else {
            gateHint.setText("现在是演练模式：只做可逆操作；遇到叫车、下单、发起通话等需要确认的动作会停下来，不会真的执行。");
            gateHint.setTextColor(Ui.MUTED);
        }
    }

    private void startGoal() {
        String goal = goalEdit.getText() == null ? "" : goalEdit.getText().toString().trim();
        if (goal.isEmpty()) {
            toast("先告诉它想做什么");
            return;
        }
        if (goal.length() > 500) {
            toast("说得短一点，最多 500 字");
            return;
        }
        if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning()) {
            toast("正在办另一件事，请稍等");
            return;
        }
        if (HelperAccessibilityService.get() == null) {
            toast("无障碍服务还没连接，请先到家人设置里打开");
            return;
        }
        if (!Prefs.hasApiKey(this)) {
            toast("还没有配置大模型，请先到家人设置里配置");
            return;
        }
        if (!FloatingDotService.isRunning()) {
            if (!Settings.canDrawOverlays(this)) {
                toast("请先允许悬浮窗，确认卡才能显示");
                return;
            }
            startForegroundService(new Intent(this, FloatingDotService.class));
        }
        hideKeyboard(goalEdit);
        goalEdit.clearFocus();
        setBusy(true, "它正在看屏幕、想办法…");
        final android.content.Context app = getApplicationContext();
        final String finalGoal = goal;
        new Thread(() -> PhoneAgentEngine.executeGoal(app, finalGoal, result -> runOnUiThread(() -> {
            if (!alive || isFinishing() || isDestroyed()) return;
            showResult(result);
        })), "PhoneAgentPreview").start();
    }

    private void setBusy(boolean busy, String line) {
        startBtn.setEnabled(!busy);
        stopBtn.setEnabled(busy);
        startBtn.setAlpha(busy ? 0.55f : 1f);
        stopBtn.setAlpha(busy ? 1f : 0.55f);
        statusTitle.setTextColor(Ui.INK);
        statusTitle.setText(line);
        if (busy) {
            statusDetail.setText("可以看到屏幕上的操作。模型每轮只决定一个动作；遇到需要确认的按钮会弹确认卡。");
        }
    }

    private void showResult(PhoneAgentEngine.Result r) {
        String title;
        String detail;
        switch (r.status) {
            case PhoneAgentEngine.STATUS_SUCCESS:
                title = "它说已经办好了";
                detail = r.message + "\n\n请自己看一眼手机屏幕，确认真的办好了。";
                break;
            case PhoneAgentEngine.STATUS_DRY_RUN_READY:
                title = "演练到确认点，先停住了";
                detail = r.message + "\n\n如果想让它真的做这一步，把上面的「允许执行需要确认的操作」打开，再点开始试；到时仍会先弹确认卡，要你亲手点确认。";
                break;
            case PhoneAgentEngine.STATUS_NEEDS_USER:
                title = "它在问你";
                detail = r.message + "\n\n本轮已经停下，需要你来补充信息或拿主意。";
                break;
            case PhoneAgentEngine.STATUS_ABORTED:
                title = "它决定先停下";
                detail = r.message == null || r.message.isEmpty() ? "它觉得这一步不适合继续，先停下来了。" : r.message;
                break;
            case PhoneAgentEngine.STATUS_CANCELLED:
                title = "已经停下了";
                detail = r.message == null || r.message.isEmpty() ? "好的，已经停下了。" : r.message;
                break;
            default:
                title = "这次没办成";
                detail = (r.message == null || r.message.isEmpty() ? "它没能完成这件事，先停下来了。" : r.message)
                        + (r.error == null || r.error.isEmpty() ? "" : "\n\n原因：" + r.error);
                break;
        }
        startBtn.setEnabled(true);
        stopBtn.setEnabled(false);
        startBtn.setAlpha(1f);
        stopBtn.setAlpha(0.55f);
        statusTitle.setText(title);
        statusTitle.setTextColor(PhoneAgentEngine.STATUS_FAILED.equals(r.status) ? Ui.RED
                : PhoneAgentEngine.STATUS_SUCCESS.equals(r.status) ? Ui.GREEN_STRONG : Ui.INK);
        statusDetail.setText(detail + "\n\n步数 " + r.loops + " · 动作 " + r.actions + " · 模型调用 " + r.modelCalls);
    }

    private void hideKeyboard(View v) {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        } catch (Exception ignored) {}
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        alive = false;
        super.onDestroy();
    }
}
