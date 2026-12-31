package com.tapforme.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 关于与当前能力: honest capability / limitation / privacy statements. */
public class AboutActivity extends Activity {
    private static final String REPO = "https://github.com/minyang2020/tap-for-me";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 32));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        body.addView(Ui.topBar(this, "关于与当前能力"));

        // ---- brand row
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.tapforme_logo);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackground(Ui.round(0xFFFFF3E8, Ui.dp(this, 18)));
        logo.setClipToOutline(true);
        brand.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(this, "帮我点手机", 21, 0xFF192B3C, true));
        col.addView(Ui.text(this, "TapForMe · 版本 " + UpdateManager.currentVersionName(this) + " · 原型", 11.8f, 0xFF7D90A3, false));
        brand.addView(col, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 12, 0, 0, 0));
        TextView mit = Ui.text(this, "MIT", 11.5f, 0xFF0B7F71, true);
        mit.setBackground(Ui.roundStroke(0xFFE6F7F3, Ui.dp(this, 8), Ui.dp(this, 1), 0xFFC9EDE3));
        mit.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        brand.addView(mit);
        body.addView(brand, Ui.margins(this, Ui.matchWrap(), 2, 8, 2, 4));

        // ---- now works
        body.addView(label("现在能做什么"), Ui.margins(this, Ui.matchWrap(), 2, 14, 2, 8));
        LinearLayout now = Ui.panel(this, 18, 14, 5);
        now.addView(line(R.drawable.ic_check, 0xFFE4F7F1, 0xFF0F9D8A, "小白点在屏幕上，可以拖动贴边、长按收起；点开能打视频、打语音或打车，还能换图片和调大小。"));
        now.addView(Ui.divider(this));
        now.addView(line(R.drawable.ic_action_video, 0xFFE9F3FF, 0xFF2E7CD6, "确认后会自己找到微信里的家人，打视频或打语音；中途打开错了聊天会自己退回来重新找。"));
        now.addView(Ui.divider(this));
        now.addView(line(R.drawable.ic_mic, 0xFFE4F7F1, 0xFF0F9D8A, "按住说话，说完松开：会显示说了多久和听到了什么，系统识别成文字后由大模型结合联系人纠错，仍然要你确认。"));
        now.addView(Ui.divider(this));
        now.addView(line(R.drawable.ic_message, 0xFFE4F7F1, 0xFF0F9D8A, "常用联系人、语音播报、小白点外观和大小；设置只保存在这台手机。"));
        now.addView(Ui.divider(this));
        now.addView(line(R.drawable.ic_external, 0xFFEAF2FF, 0xFF3B82F6, "在线更新：在 App 里就能从 GitHub Releases 检查、下载并安装新版本，不用再连电脑。"));
        body.addView(now);

        // ---- not yet done
        body.addView(label("还没做好"), Ui.margins(this, Ui.matchWrap(), 2, 16, 2, 8));
        LinearLayout warn = new LinearLayout(this);
        warn.setOrientation(LinearLayout.VERTICAL);
        warn.setBackground(Ui.roundStroke(0xFFFFF8ED, Ui.dp(this, 18), Ui.dp(this, 1), 0xFFFFE7C6));
        warn.setPadding(Ui.dp(this, 14), Ui.dp(this, 5), Ui.dp(this, 14), Ui.dp(this, 5));
        warn.addView(line(R.drawable.ic_info, 0xFFFFF1DC, 0xFFC47A22, "滴滴叫车仍是占位：不会叫车、下单或支付。"));
        warn.addView(Ui.divider(this));
        warn.addView(line(R.drawable.ic_shield, 0xFFFFF1DC, 0xFFC47A22, "通话只在你点下确认按钮后才会拨出；请只对信任的家人使用。"));
        warn.addView(Ui.divider(this));
        warn.addView(line(R.drawable.ic_mic, 0xFFFFF1DC, 0xFFC47A22, "语音用手机自带的识别服务（可能是小米小爱）；识别不准时会请您再说一次。"));
        body.addView(warn);

        // ---- privacy
        body.addView(label("隐私与数据"), Ui.margins(this, Ui.matchWrap(), 2, 16, 2, 8));
        LinearLayout priv = Ui.panel(this, 18, 14, 5);
        priv.addView(line(R.drawable.ic_lock, 0xFFE4F7F1, 0xFF0F9D8A, "截图只发给您配置的大模型接口；语音识别由手机系统的语音服务完成。应用不另设服务器，不收集统计。"));
        priv.addView(Ui.divider(this));
        priv.addView(line(R.drawable.ic_key, 0xFFF0ECFF, 0xFF7B5CE5, "API Key 用系统密钥库加密保存在本机，不会回显，也不会写进日志。"));
        priv.addView(Ui.divider(this));
        priv.addView(line(R.drawable.ic_image, 0xFFE9F3FF, 0xFF2E7CD6, "小白点自定义图片只保存在这台手机，不会上传，也不会发给大模型。"));
        body.addView(priv);

        // ---- license
        LinearLayout lic = Ui.panel(this, 18, 12, 11);
        lic.setOrientation(LinearLayout.HORIZONTAL);
        lic.setGravity(Gravity.CENTER_VERTICAL);
        lic.addView(Ui.iconBox(this, R.drawable.ic_link, 0xFFF1F5F9, 0xFF5B7389, 34, 12));
        LinearLayout licCol = new LinearLayout(this);
        licCol.setOrientation(LinearLayout.VERTICAL);
        licCol.addView(Ui.text(this, "MIT License · 开源", 13, Ui.INK, true));
        licCol.addView(Ui.text(this, "github.com/minyang2020/tap-for-me", 11, 0xFF7E91A4, false));
        lic.addView(licCol, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 11, 0, 0, 0));
        ImageView ext = new ImageView(this);
        ext.setImageResource(R.drawable.ic_external);
        ext.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF9AACBD));
        lic.addView(ext, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
        lic.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO)));
            } catch (Exception e) {
                android.widget.Toast.makeText(this, REPO, android.widget.Toast.LENGTH_LONG).show();
            }
        });
        body.addView(lic, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));

        TextView foot = Ui.text(this, "TapForMe · " + UpdateManager.currentVersionName(this) + " · 2026-12-31", 11.5f, 0xFF9AACBD, false);
        foot.setGravity(Gravity.CENTER);
        body.addView(foot, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 12.8f, 0xFF3A5065, true);
        t.setBackground(Ui.round(0xFFF4F7FB, Ui.dp(this, 4)));
        return t;
    }

    private LinearLayout line(int icon, int iconBg, int tint, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        ImageView ic = Ui.iconBox(this, icon, iconBg, tint, 26, 9);
        row.addView(ic);
        TextView t = Ui.text(this, text, 13, 0xFF465B70, false);
        t.setLineSpacing(Ui.dp(this, 2.5f), 1f);
        row.addView(t, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 10, 1, 0, 0));
        return row;
    }
}
