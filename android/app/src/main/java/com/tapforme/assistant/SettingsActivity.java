package com.tapforme.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 家人设置: the setup checklist for the family, plus appearance and about. */
public class SettingsActivity extends Activity {
    private static final int REQ_MIC = 201;
    private LinearLayout body;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        render();
    }

    private void render() {
        body.removeAllViews();
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 32));
        body.addView(Ui.topBar(this, "家人设置"));

        TextView eyebrow = Ui.text(this, "给帮长辈准备手机的人", 12, 0xFF0B7F71, true);
        body.addView(eyebrow, Ui.matchWrap());
        TextView intro = Ui.text(this, "按清单检查一遍，准备好了就能交给长辈用。", 13.5f, Ui.INK_2, false);
        body.addView(intro, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 0));

        boolean overlay = Settings.canDrawOverlays(this);
        boolean access = HelperAccessibilityService.isEnabledInSettings(this);
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean model = Prefs.hasApiKey(this);
        List<Contact> contacts = Prefs.getContacts(this);
        boolean hasContacts = contacts != null && !contacts.isEmpty();
        int done = (overlay ? 1 : 0) + (access ? 1 : 0) + (mic ? 1 : 0) + (model ? 1 : 0) + (hasContacts ? 1 : 0);
        boolean allDone = done == 5;

        // ---- section head
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView sh = Ui.text(this, "准备情况", 14.5f, 0xFF263A4D, true);
        head.addView(sh, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = Ui.text(this, done + " / 5", 12.5f, allDone ? 0xFF0B7F71 : Ui.AMBER_INK, true);
        count.setPadding(Ui.dp(this, 10), Ui.dp(this, 3), Ui.dp(this, 10), Ui.dp(this, 3));
        count.setBackground(Ui.roundStroke(allDone ? 0xFFE6F7F3 : 0xFFFFF5E6, Ui.dp(this, 12), Ui.dp(this, 1),
                allDone ? 0xFFC8ECE2 : 0xFFFFE5C2));
        head.addView(count);
        LinearLayout.LayoutParams hp = Ui.matchWrap();
        hp.topMargin = Ui.dp(this, 18);
        hp.bottomMargin = Ui.dp(this, 8);
        body.addView(head, hp);

        // ---- progress track
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(Ui.round(0xFFE5EDF4, Ui.dp(this, 4)));
        View bar = new View(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                allDone ? new int[]{0xFF24C2AA, 0xFF0F9D8A} : new int[]{0xFFFFB45F, 0xFFFF8A3D});
        g.setCornerRadius(Ui.dp(this, 4));
        bar.setBackground(g);
        track.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(this, 5), Math.max(0.02f, done / 5f)));
        View rest = new View(this);
        track.addView(rest, new LinearLayout.LayoutParams(0, Ui.dp(this, 5), Math.max(0.0001f, (5 - done) / 5f)));
        body.addView(track, Ui.matchWrap());

        // ---- checklist card
        LinearLayout card = Ui.panel(this, 20, 14, 5);
        card.addView(checkRow(R.drawable.ic_eye, 0xFFFFF1E4, 0xFFE68136, "悬浮窗权限",
                "让小白点显示在其他应用上", overlay ? "已开启" : "去开启", overlay, v -> {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                }));
        card.addView(Ui.divider(this));
        card.addView(checkRow(R.drawable.ic_shield, 0xFFE4F7F1, 0xFF0F9D8A, "无障碍服务",
                "让小白点能替你点按屏幕", access ? "已开启" : "去开启", access, v -> {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                }));
        card.addView(Ui.divider(this));
        card.addView(checkRow(R.drawable.ic_mic, 0xFFEAF2FF, 0xFF3B82F6, "麦克风权限",
                "让你可以直接对小白点说话", mic ? "已允许" : "去允许", mic, v -> {
                    if (mic) { toast("麦克风权限已经允许了"); return; }
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                }));
        card.addView(Ui.divider(this));
        card.addView(checkRow(R.drawable.ic_bolt, 0xFFECECFF, 0xFF5B5BD6, "大模型",
                "看懂屏幕，听懂你说的话", model ? "已配置" : "去配置", model,
                v -> startActivity(new Intent(this, ModelSettingsActivity.class))));
        card.addView(Ui.divider(this));
        card.addView(checkRow(R.drawable.ic_user, 0xFFE9F3FF, 0xFF2E7CD6, "常用联系人",
                "视频时只会看到这里的人", hasContacts ? "已添加 " + contacts.size() + " 位" : "还没有", hasContacts,
                v -> startActivity(new Intent(this, ContactsActivity.class))));
        LinearLayout.LayoutParams cp = Ui.matchWrap();
        cp.topMargin = Ui.dp(this, 8);
        body.addView(card, cp);

        // ---- hint line
        LinearLayout hint = new LinearLayout(this);
        hint.setOrientation(LinearLayout.HORIZONTAL);
        ImageView hi = new ImageView(this);
        hi.setImageResource(R.drawable.ic_info);
        hi.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF8A9BAD));
        LinearLayout.LayoutParams hip = new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14));
        hip.topMargin = Ui.dp(this, 2);
        hint.addView(hi, hip);
        TextView ht = Ui.text(this, "重装或清理后，前几项可能要重新开启；回来这里会自动刷新。", 12, 0xFF8A9BAD, false);
        LinearLayout.LayoutParams htp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        htp.leftMargin = Ui.dp(this, 6);
        hint.addView(ht, htp);
        body.addView(hint, Ui.margins(this, Ui.matchWrap(), 2, 10, 2, 0));

        // ---- more
        TextView moreTitle = Ui.text(this, "更多", 14.5f, 0xFF263A4D, true);
        body.addView(moreTitle, Ui.margins(this, Ui.matchWrap(), 2, 16, 0, 8));
        LinearLayout more = Ui.panel(this, 20, 14, 0);
        more.addView(moreRowAppearance());
        more.addView(Ui.divider(this));
        more.addView(moreRow(R.drawable.ic_shield, 0xFFE4F7F1, 0xFF0F9D8A, "通用 Agent（实验）",
                "目标驱动 · 自己看屏幕决定步骤 · 默认只演练",
                v -> startActivity(new Intent(this, AgentPreviewActivity.class))));
        more.addView(Ui.divider(this));
        more.addView(moreRow(R.drawable.ic_eye, 0xFFEAF2FF, 0xFF3B82F6, "运行日志",
                "它做了什么、结果怎样 · 截图只留最近 " + RunStorage.KEEP_SCREENSHOTS + " 张",
                v -> startActivity(new Intent(this, LogActivity.class))));
        more.addView(Ui.divider(this));
        more.addView(moreRow(R.drawable.ic_bolt, 0xFFEAF2FF, 0xFF3B82F6, "在线更新",
                "当前版本 " + UpdateManager.currentVersionName(this) + " · 检查有没有新版本",
                v -> startActivity(new Intent(this, UpdateActivity.class))));
        more.addView(Ui.divider(this));
        more.addView(moreRow(R.drawable.ic_info, 0xFFF0ECFF, 0xFF7B5CE5, "关于与当前能力",
                "版本 " + UpdateManager.currentVersionName(this) + " · 能做什么、还没做什么",
                v -> startActivity(new Intent(this, AboutActivity.class))));
        body.addView(more, Ui.matchWrap());

        // ---- footer
        if (allDone) {
            LinearLayout banner = new LinearLayout(this);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            banner.setBackground(Ui.roundStroke(0xFFEAF8F4, Ui.dp(this, 16), Ui.dp(this, 1), 0xFFCFEEE4));
            banner.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            ImageView bi = new ImageView(this);
            bi.setImageResource(R.drawable.ic_shield);
            bi.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF146F62));
            banner.addView(bi, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView b1 = Ui.text(this, "都准备好了", 13.5f, 0xFF146F62, true);
            TextView b2 = Ui.text(this, "可以交给长辈用了，有问题再回来这里。", 12, 0xFF3F8077, false);
            col.addView(b1);
            col.addView(b2);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Ui.dp(this, 8);
            banner.addView(col, clp);
            body.addView(banner, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 10));

            Button start = Ui.primary(this, "开始使用  →", 0, 58, v -> {
                if (android.provider.Settings.canDrawOverlays(this)) {
                    try {
                        startForegroundService(new Intent(this, FloatingDotService.class));
                    } catch (Exception ignored) {}
                }
                finish();
            });
            body.addView(start, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 58)));
        } else {
            TextView foot = Ui.center(Ui.text(this, "还差 " + (5 - done) + " 项，准备好后这里会出现「开始使用」。",
                    12, 0xFF8A9BAD, false));
            body.addView(foot, Ui.margins(this, Ui.matchWrap(), 0, 18, 0, 0));
        }
    }

    private View checkRow(int iconRes, int bg, int tint, String title, String sub, String status, boolean ok,
                          View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 68));
        row.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8));
        row.setClickable(true);
        row.setBackground(Ui.round(0x00000000, Ui.dp(this, 12)));
        row.addView(Ui.iconBox(this, iconRes, bg, tint, 38, 13));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 15.5f, 0xFF1D2F40, true);
        TextView s = Ui.text(this, sub, 12, 0xFF7C8EA1, false);
        col.addView(t);
        col.addView(s);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(this, 12);
        row.addView(col, clp);

        TextView st = Ui.text(this, status, 12.5f, ok ? 0xFF0E9482 : Ui.AMBER_INK, true);
        if (ok) {
            Drawable d = getResources().getDrawable(R.drawable.ic_check, getTheme()).mutate();
            d.setTint(0xFF0E9482);
            d.setBounds(0, 0, Ui.dp(this, 13), Ui.dp(this, 13));
            st.setCompoundDrawablesRelative(d, null, null, null);
            st.setCompoundDrawablePadding(Ui.dp(this, 3));
        }
        row.addView(st);

        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron_right);
        ch.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFA6B5C4));
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        chp.leftMargin = Ui.dp(this, 2);
        row.addView(ch, chp);
        row.setOnClickListener(click);
        return row;
    }

    private View moreRowAppearance() {
        boolean custom = DotIcon.hasCustom(this);
        ImageView thumb = new ImageView(this);
        if (custom) {
            thumb.setImageBitmap(DotIcon.loadCustom(this));
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(Ui.round(0xFFEAF2F8, Ui.dp(this, 19)));
            thumb.setClipToOutline(true);
            thumb.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
            thumb.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        } else {
            thumb.setImageResource(R.drawable.tapforme_logo);
            thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        return moreRowView(thumb, 0, "小白点外观",
                custom ? "我的图片 · 点一下可以更换" : "默认 Logo，也可以换成自己的图片",
                v -> startActivity(new Intent(this, DotAppearanceActivity.class)));
    }

    private View moreRow(int iconRes, int bg, int tint, String title, String sub, View.OnClickListener click) {
        return moreRowView(Ui.iconBox(this, iconRes, bg, tint, 38, 13), 0, title, sub, click);
    }

    private View moreRowView(View icon, int unused, String title, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 66));
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        row.setClickable(true);
        row.setBackground(Ui.round(0x00000000, Ui.dp(this, 12)));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38));
        row.addView(icon, ip);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(this, title, 15.5f, 0xFF1D2F40, true));
        col.addView(Ui.text(this, sub, 12, 0xFF7C8EA1, false));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(this, 12);
        row.addView(col, clp);

        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.ic_chevron_right);
        ch.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFA6B5C4));
        row.addView(ch, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
        row.setOnClickListener(click);
        return row;
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}
