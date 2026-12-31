package com.tapforme.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.Toast;

import java.util.List;

/**
 * Home for the elder: one big illustration of the little dot, one big button, and a single
 * "家人设置" entry for the family. Three states: ready / not-ready / busy.
 */
public class MainActivity extends Activity {
    private static final int REQ_PERM = 102;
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
        // Keep the app's own debug screenshots small: drop old step images when the app opens.
        RunStorage.prune(getApplicationContext());
        askRuntimePermissions();
    }

    private void askRuntimePermissions() {
        boolean needMic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED;
        boolean needNotif = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
        if (needMic || needNotif) {
            java.util.ArrayList<String> ask = new java.util.ArrayList<>();
            if (needMic) ask.add(Manifest.permission.RECORD_AUDIO);
            if (needNotif) ask.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(ask.toArray(new String[0]), REQ_PERM);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private boolean[] checks() {
        boolean overlay = Settings.canDrawOverlays(this);
        boolean access = HelperAccessibilityService.isEnabledInSettings(this);
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean model = Prefs.hasApiKey(this);
        List<Contact> cs = Prefs.getContacts(this);
        boolean contacts = cs != null && !cs.isEmpty();
        return new boolean[]{overlay, access, mic, model, contacts};
    }

    private void render() {
        body.removeAllViews();
        body.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 28));
        boolean[] ok = checks();
        int done = 0;
        for (boolean b : ok) if (b) done++;
        boolean ready = done == 5;
        boolean busy = FloatingDotService.isBusy() || AgentEngine.isRunning();
        boolean dotRunning = FloatingDotService.isRunning();

        body.addView(buildTopBar());

        // ---- hero illustration
        HeroView hero = new HeroView(this);
        hero.setBusy(busy);
        hero.setSoft(!ready && !busy);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 218));
        hp.topMargin = Ui.dp(this, 6);
        body.addView(hero, hp);

        // ---- headline
        String title, sub;
        if (busy) {
            title = "正在帮你办事…";
            sub = "请稍等，别着急；做完了我会告诉你。";
        } else if (ready && dotRunning) {
            title = "小白点准备好啦";
            sub = "点一下，我来帮你打视频、打语音或打车。";
        } else if (ready) {
            title = "点一下，把小白点叫出来";
            sub = "打开后，屏幕上就有小白点，点它就能用。";
        } else {
            title = "还差一点就能用了";
            sub = "请家人帮忙准备 " + (5 - done) + " 项设置，马上就好。";
        }
        TextView tvTitle = Ui.center(Ui.text(this, title, 29, 0xFF142433, true));
        body.addView(tvTitle, Ui.matchWrap());
        TextView tvSub = Ui.center(Ui.text(this, sub, 15.5f, 0xFF66798C, false));
        LinearLayout.LayoutParams sp = Ui.matchWrap();
        sp.topMargin = Ui.dp(this, 6);
        body.addView(tvSub, sp);

        Ui.addSpace(body, this, busy ? 20 : 22);

        if (busy) {
            Button stop = Ui.danger(this, "停 下", R.drawable.ic_stop, v -> {
                FloatingDotService.cancelBusy(this);
                Toast.makeText(this, "正在停下…", Toast.LENGTH_SHORT).show();
                scroll.postDelayed(this::render, 300);
            });
            stop.setContentDescription("停下");
            body.addView(stop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 68)));
            TextView note = Ui.center(Ui.text(this, "点「停下」只会结束正在办的这件事，小白点还在。", 13.5f, 0xFF6C7F93, false));
            LinearLayout.LayoutParams np = Ui.matchWrap();
            np.topMargin = Ui.dp(this, 10);
            body.addView(note, np);
            TextView hide = Ui.center(Ui.text(this, "先隐藏小白点", 14, 0xFF5E768C, true));
            hide.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            hide.setOnClickListener(v -> {
                stopService(new Intent(this, FloatingDotService.class));
                Toast.makeText(this, "小白点先藏起来了，回来这里可以再打开", Toast.LENGTH_SHORT).show();
                scroll.postDelayed(this::render, 200);
            });
            LinearLayout.LayoutParams hp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hp2.gravity = Gravity.CENTER_HORIZONTAL;
            hp2.topMargin = Ui.dp(this, 4);
            body.addView(hide, hp2);
            return;
        }

        if (ready) {
            if (!dotRunning) {
                Button open = Ui.primary(this, "打开小白点  →", 0, 66, v -> {
                    if (!Settings.canDrawOverlays(this)) { render(); return; }
                    try {
                        startForegroundService(new Intent(this, FloatingDotService.class));
                        Toast.makeText(this, "小白点打开啦，点它就能用", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "小白点没打开，请再点一次", Toast.LENGTH_SHORT).show();
                    }
                    scroll.postDelayed(this::render, 600);
                });
                body.addView(open, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 66)));
            } else {
                Button go = Ui.primary(this, "点我，帮我做  →", 0, 66, v -> {
                    if (!Settings.canDrawOverlays(this)) { render(); return; }
                    FloatingDotService.showPanelFromHome(this);
                    scroll.postDelayed(this::render, 400);
                });
                body.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 66)));
            }
            body.addView(trustLine(R.drawable.ic_shield, 0xFF0E9482, "只做你确认的事，不会乱点东西"));
        } else {
            // progress pill
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setBackground(Ui.roundStroke(0xE6FFFFFF, Ui.dp(this, 99), Ui.dp(this, 1), 0xFFFFE2CC));
            pill.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
            for (int i = 0; i < 5; i++) {
                View dot = new View(this);
                dot.setBackground(Ui.round(ok[i] ? 0xFFFF964D : 0xFFDCE6EF, Ui.dp(this, 4)));
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(this, 7), Ui.dp(this, 7));
                dp.rightMargin = Ui.dp(this, 4);
                pill.addView(dot, dp);
            }
            TextView pt = Ui.text(this, "准备进度 " + done + " / 5", 13, Ui.AMBER_INK, true);
            LinearLayout.LayoutParams ptp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ptp.leftMargin = Ui.dp(this, 6);
            pill.addView(pt, ptp);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pp.gravity = Gravity.CENTER_HORIZONTAL;
            pp.topMargin = Ui.dp(this, 2);
            pp.bottomMargin = Ui.dp(this, 2);
            body.addView(pill, pp);

            Button prep = Ui.primary(this, "开始准备  →", 0, 56, v -> startActivity(new Intent(this, SettingsActivity.class)));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56));
            bp.topMargin = Ui.dp(this, 16);
            body.addView(prep, bp);
            body.addView(trustLine(R.drawable.ic_lock, 0xFF8A9BAD, "现在还不能替你操作手机，避免点错。"));
        }
    }

    private View trustLine(int iconRes, int tint, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        ImageView ic = new ImageView(this);
        ic.setImageResource(iconRes);
        ic.setImageTintList(android.content.res.ColorStateList.valueOf(tint));
        row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16)));
        TextView t = Ui.text(this, text, 12.5f, 0xFF7B8D9F, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = Ui.dp(this, 6);
        row.addView(t, tp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(this, 14);
        row.setLayoutParams(lp);
        return row;
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.tapforme_logo);
        bar.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        TextView name = Ui.text(this, "帮我点手机", 18, 0xFF162737, true);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        np.leftMargin = Ui.dp(this, 10);
        bar.addView(name, np);

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(Ui.roundStroke(Color.WHITE, Ui.dp(this, 20), Ui.dp(this, 1), 0xFFDCE7F0));
        pill.setPadding(Ui.dp(this, 11), Ui.dp(this, 8), Ui.dp(this, 13), Ui.dp(this, 8));
        ImageView si = new ImageView(this);
        si.setImageResource(R.drawable.ic_sliders);
        si.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF3D556B));
        pill.addView(si, new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)));
        TextView st = Ui.text(this, "家人设置", 13, 0xFF3D556B, true);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.leftMargin = Ui.dp(this, 5);
        pill.addView(st, stp);
        pill.setContentDescription("家人设置");
        pill.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        bar.addView(pill);
        return bar;
    }

    /** The hero illustration: warm halo, soft rings, brand logo (or the family's own picture). */
    private class HeroView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Bitmap logo;
        private final Bitmap customCircle;
        private boolean busy;
        private boolean soft;

        HeroView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            logo = DotIcon.logo(c);
            Bitmap cu = DotIcon.loadCustom(c);
            customCircle = cu == null ? null : DotIcon.circle(cu, 384);
        }

        void setBusy(boolean b) { busy = b; }
        void setSoft(boolean s) { soft = s; }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float unit = Math.min(getWidth(), getHeight()) / 218f;
            float dp = getResources().getDisplayMetrics().density;

            // warm halo
            fill.setShader(new RadialGradient(cx, cy, 104 * dp, new int[]{0x40FFE1C4, 0x18FFE9D2, 0x00FFF3E6},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            fill.setAlpha(255);
            canvas.drawCircle(cx, cy, 104 * dp, fill);
            fill.setShader(null);

            // soft outer ring
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.4f * dp);
            stroke.setColor(0xFFE7EFF6);
            canvas.drawCircle(cx, cy, 96 * dp, stroke);

            // inner warm ring / dashed orbit when busy
            if (busy) {
                stroke.setColor(0xFFFFB27A);
                stroke.setStrokeWidth(2f * dp);
                stroke.setPathEffect(new DashPathEffect(new float[]{5 * dp, 7 * dp}, 0));
            } else {
                stroke.setColor(0xFFFFD9B8);
                stroke.setStrokeWidth(2f * dp);
                stroke.setPathEffect(null);
            }
            canvas.drawCircle(cx, cy, 78 * dp, stroke);
            stroke.setPathEffect(null);

            // sparkles
            fill.setColor(0xFFFFC266);
            canvas.drawCircle(cx - 92 * dp, cy - 44 * dp, 4.5f * dp, fill);
            fill.setColor(0xFF3DD9B0);
            canvas.drawCircle(cx + 88 * dp, cy + 26 * dp, 3.5f * dp, fill);
            fill.setColor(0xFFFFD166);
            canvas.drawCircle(cx - 74 * dp, cy + 52 * dp, 3f * dp, fill);

            // the dot itself
            float size = (busy ? 96 : 118) * dp;
            float alpha = soft ? 190 : 255;
            bmp.setAlpha((int) alpha);
            if (customCircle != null) {
                // soft white disc behind a custom picture
                fill.setColor(0xFFFFFFFF);
                fill.setAlpha(soft ? 180 : 230);
                fill.setShadowLayer(10 * dp, 0, 4 * dp, 0x22000000);
                canvas.drawCircle(cx, cy, size * 0.55f, fill);
                fill.clearShadowLayer();
                fill.setAlpha(255);
                canvas.drawBitmap(customCircle, null, new android.graphics.RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2), bmp);
            } else if (logo != null) {
                // warm rounded-square backdrop with a soft shadow, logo on top
                fill.setColor(0xFFFFF3E8);
                fill.setAlpha(soft ? 170 : 255);
                fill.setShadowLayer(14 * dp, 0, 6 * dp, 0x26B5651D);
                float back = size * 1.0f;
                canvas.drawRoundRect(new android.graphics.RectF(cx - back / 2, cy - back / 2, cx + back / 2, cy + back / 2), size * 0.27f, size * 0.27f, fill);
                fill.clearShadowLayer();
                fill.setAlpha(255);
                canvas.drawBitmap(logo, null, new android.graphics.RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2), bmp);
            }
            bmp.setAlpha(255);
        }
    }
}
