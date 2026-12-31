package com.tapforme.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * 小白点外观: choose the default TapForMe logo or a picture from the gallery. The picture is
 * cropped on-device and stored in private app storage; nothing is uploaded anywhere.
 */
public class DotAppearanceActivity extends Activity {
    private static final int REQ_PICK = 301;
    private static final int REQ_CROP = 302;
    private static final String[] OK_TYPES = {"image/jpeg", "image/png", "image/webp"};

    private LinearLayout body;
    private TextView errorHint;
    private String error = null;
    private boolean openedPicker = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 32));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (openedPicker) {
            openedPicker = false;
            // returning without a result (back from crop/picker): keep whatever is saved now
            render();
        }
    }

    private boolean hasCustom() {
        String p = Prefs.getDotImage(this);
        return p != null && !p.isEmpty() && DotIcon.hasCustom(this);
    }

    private void render() {
        body.removeAllViews();
        body.addView(Ui.topBar(this, "小白点外观"));
        boolean custom = hasCustom();
        final int size = Prefs.getDotSize(this);

        TextView lead = Ui.text(this, "换一张喜欢的图片，屏幕上的小白点就会变成这个样子。只保存在这台手机。", 13, 0xFF6A7D90, false);
        lead.setLineSpacing(Ui.dp(this, 3), 1f);
        body.addView(lead, Ui.margins(this, Ui.matchWrap(), 2, 10, 2, 12));

        // ---- preview stage
        FrameLayout stage = new FrameLayout(this);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFDCEBF6, 0xFFE4F5F1, 0xFFFFF2E3});
        sg.setCornerRadius(Ui.dp(this, 24));
        stage.setBackground(sg);
        stage.setClipToOutline(true);

        // decorative dots on the left
        int[][] deco = {{40, 50, 0xCCFFFFFF}, {78, 34, 0x99FFD9B8}, {116, 56, 0x99B9EBDF}, {54, 96, 0x99C7E3FA}, {98, 104, 0x99E7D9FF}, {140, 96, 0xCCFFFFFF}};
        for (int[] d : deco) {
            View v = new View(this);
            v.setBackground(Ui.round(d[2], Ui.dp(this, 10)));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.dp(this, 31), Ui.dp(this, 31));
            p.leftMargin = Ui.dp(this, d[0]);
            p.topMargin = Ui.dp(this, d[1]);
            stage.addView(v, p);
        }
        TextView tag = Ui.text(this, "屏幕预览", 11, 0xFF516478, true);
        tag.setBackground(Ui.round(0xCCFFFFFF, Ui.dp(this, 10)));
        tag.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = Ui.dp(this, 12);
        tp.topMargin = Ui.dp(this, 12);
        stage.addView(tag, tp);

        ImageView dot = new ImageView(this);
        dot.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int previewDp = Math.round(84f * size / Prefs.DEFAULT_DOT_SIZE_DP);
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(Ui.dp(this, previewDp), Ui.dp(this, previewDp));
        dp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        dp.rightMargin = Ui.dp(this, 26);
        Bitmap bm = custom ? DotIcon.circle(DotIcon.loadCustom(this), 256) : DotIcon.logoCircle(this, 256);
        if (bm != null) {
            dot.setImageBitmap(bm);
        } else {
            dot.setImageResource(R.drawable.tapforme_logo);
        }
        dot.setBackground(null);
        dot.setElevation(Ui.dp(this, 4));
        stage.addView(dot, dp);
        body.addView(stage, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));

        LinearLayout cap = new LinearLayout(this);
        cap.setOrientation(LinearLayout.HORIZONTAL);
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.addView(Ui.text(this, "屏幕上会显示成这样", 11.5f, 0xFF7F91A3, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cap.addView(Ui.text(this, (custom ? "圆形" : "品牌图标") + " · " + size + " dp", 11.5f, 0xFF7F91A3, false));
        body.addView(cap, Ui.margins(this, Ui.matchWrap(), 4, 7, 4, 0));

        // ---- choose a look
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.HORIZONTAL);
        sec.setGravity(Gravity.CENTER_VERTICAL);
        sec.addView(Ui.text(this, "选一个样子", 13.5f, 0xFF253C50, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sec.addView(Ui.text(this, "选好就生效", 11.5f, 0xFF8A9BAD, false));
        body.addView(sec, Ui.margins(this, Ui.matchWrap(), 2, 16, 2, 8));

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        grid.setBaselineAligned(false);
        LinearLayout cDefault = sourceCard(false, "默认 Logo", "帮我点手机品牌图标", !custom, v -> selectDefault());
        LinearLayout cMine = sourceCard(true, "我的图片", custom ? "已选：我的图片" : "从相册选一张", custom, v -> onMineClicked());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp1.rightMargin = Ui.dp(this, 5);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp2.leftMargin = Ui.dp(this, 5);
        grid.addView(cDefault, lp1);
        grid.addView(cMine, lp2);
        body.addView(grid, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 10));

        // ---- upload row
        LinearLayout up = Ui.panel(this, 18, 12, 10);
        up.setOrientation(LinearLayout.HORIZONTAL);
        up.setGravity(Gravity.CENTER_VERTICAL);
        up.addView(Ui.iconBox(this, R.drawable.ic_upload, 0xFFFFF1E4, 0xFFDD772F, 38, 13));
        LinearLayout upCol = new LinearLayout(this);
        upCol.setOrientation(LinearLayout.VERTICAL);
        upCol.addView(Ui.text(this, custom ? "重新选择图片" : "从相册选择图片", 14.5f, Ui.INK, true));
        upCol.addView(Ui.text(this, custom ? "已选好一张图片 · 点一下可以换" : "支持 JPG、PNG、WebP，不超过 10 MB", 11.5f, 0xFF7B8D9F, false));
        up.addView(upCol, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 11, 0, 0, 0));
        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF9AACBD));
        up.addView(chev, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        up.setOnClickListener(v -> openPicker());
        body.addView(up, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));

        // ---- size slider (applies immediately to the floating dot)
        LinearLayout sizeCard = Ui.panel(this, 18, 14, 10);
        sizeCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout sizeHead = new LinearLayout(this);
        sizeHead.setOrientation(LinearLayout.HORIZONTAL);
        sizeHead.setGravity(Gravity.CENTER_VERTICAL);
        sizeHead.addView(Ui.text(this, "小白点大小", 14.5f, Ui.INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView sizeVal = Ui.text(this, size + " dp", 13f, Ui.GREEN_STRONG, true);
        sizeHead.addView(sizeVal);
        sizeCard.addView(sizeHead, Ui.matchWrap());
        final SeekBar sb = new SeekBar(this);
        sb.setMax(Prefs.MAX_DOT_SIZE_DP - Prefs.MIN_DOT_SIZE_DP);
        sb.setProgress(size - Prefs.MIN_DOT_SIZE_DP);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF0F9D8A));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF0F9D8A));
        sb.setContentDescription("小白点大小");
        sizeCard.addView(sb, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        LinearLayout marks = new LinearLayout(this);
        marks.setOrientation(LinearLayout.HORIZONTAL);
        marks.addView(Ui.text(this, "小", 11.5f, 0xFF8596A8, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView midMark = Ui.text(this, "中", 11.5f, 0xFF8596A8, false);
        midMark.setGravity(Gravity.CENTER);
        marks.addView(midMark, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView bigMark = Ui.text(this, "大", 11.5f, 0xFF8596A8, false);
        bigMark.setGravity(Gravity.END);
        marks.addView(bigMark, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sizeCard.addView(marks, Ui.matchWrap());
        TextView sizeHint = Ui.text(this, "拖动滑杆，屏幕上的小白点会立刻跟着变大或变小。", 11.5f, 0xFF7B8D9F, false);
        sizeCard.addView(sizeHint, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int v = Prefs.MIN_DOT_SIZE_DP + progress;
                sizeVal.setText(v + " dp");
                if (fromUser) {
                    Prefs.setDotSize(DotAppearanceActivity.this, v);
                    FloatingDotService.reloadIcon(DotAppearanceActivity.this);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {}
        });
        body.addView(sizeCard, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));

        errorHint = Ui.text(this, error == null ? "" : error, 12, 0xFFC53A34, true);
        errorHint.setVisibility(error == null ? View.GONE : View.VISIBLE);
        errorHint.setLineSpacing(Ui.dp(this, 2), 1f);
        body.addView(errorHint, Ui.margins(this, Ui.matchWrap(), 2, 8, 2, 0));

        // ---- privacy tip
        LinearLayout tip = new LinearLayout(this);
        tip.setOrientation(LinearLayout.HORIZONTAL);
        tip.setGravity(Gravity.TOP);
        tip.addView(Ui.iconBox(this, R.drawable.ic_shield, Color.TRANSPARENT, 0xFF0F9D8A, 18, 9));
        TextView tt = Ui.text(this, "图片只保存在这台手机，不会上传，也不会发给大模型。", 12.5f, 0xFF5E768C, false);
        tip.addView(tt, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 8, 0, 0, 0));
        body.addView(tip, Ui.margins(this, Ui.matchWrap(), 2, 12, 2, 0));

        View spacer = new View(this);
        body.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 22)));

        if (custom) {
            LinearLayout ok = new LinearLayout(this);
            ok.setOrientation(LinearLayout.HORIZONTAL);
            ok.setGravity(Gravity.CENTER_VERTICAL);
            ok.setBackground(Ui.roundStroke(0xFFEAF8F4, Ui.dp(this, 15), Ui.dp(this, 1), 0xFFCDEDE4));
            ok.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
            ok.addView(Ui.iconBox(this, R.drawable.ic_check, Color.TRANSPARENT, 0xFF0F9D8A, 18, 9));
            ok.addView(Ui.text(this, "已换成你的图片，屏幕上的小白点已更新", 12.5f, 0xFF146F62, true), Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 8, 0, 0, 0));
            body.addView(ok, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 10));
        }

        Button done = Ui.primary(this, "完成", 0, 54, v -> finish());
        body.addView(done, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));

        if (custom) {
            TextView restore = Ui.text(this, "恢复默认 Logo", 13, 0xFF5E768C, true);
            restore.setGravity(Gravity.CENTER);
            restore.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            restore.setOnClickListener(v -> selectDefault());
            body.addView(restore, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        }
    }

    private LinearLayout sourceCard(boolean mine, String title, String sub, boolean selected, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                selected ? new int[]{0xFFFFFFFF, 0xFFF2FBF8} : new int[]{0xFFFFFFFF, 0xFFFFFFFF});
        bg.setCornerRadius(Ui.dp(this, 19));
        bg.setStroke(Math.max(1, Ui.dp(this, selected ? 2 : 1)), selected ? 0xFF24B6A0 : 0xFFE2EAF2);
        card.setBackground(bg);
        card.setPadding(Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11));
        card.setMinimumHeight(Ui.dp(this, 86));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout thumbWrap = new FrameLayout(this);
        ImageView thumb = new ImageView(this);
        if (mine) {
            Bitmap bm = DotIcon.loadCustom(this);
            if (bm != null) {
                thumb.setImageBitmap(DotIcon.circle(bm, 192));
            } else {
                thumb.setImageResource(R.drawable.ic_image);
                thumb.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF9AACBD));
                thumb.setPadding(Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11));
                thumb.setBackground(Ui.round(0xFFF1F5F9, Ui.dp(this, 23)));
            }
        } else {
            thumb.setImageResource(R.drawable.tapforme_logo);
            thumb.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            thumb.setBackground(Ui.round(0xFFFFF3E8, Ui.dp(this, 23)));
        }
        thumbWrap.addView(thumb, new FrameLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        top.addView(thumbWrap, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        View gap = new View(this);
        top.addView(gap, new LinearLayout.LayoutParams(0, 1, 1f));
        ImageView radio = new ImageView(this);
        if (selected) {
            radio.setBackground(Ui.round(0xFF0F9D8A, Ui.dp(this, 11)));
            radio.setImageResource(R.drawable.ic_check);
            radio.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
            radio.setPadding(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
        } else {
            radio.setBackground(Ui.roundStroke(Color.WHITE, Ui.dp(this, 11), Ui.dp(this, 1.5f), 0xFFCBD8E4));
        }
        top.addView(radio, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        card.addView(top, Ui.matchWrap());
        TextView t = Ui.text(this, title, 14, Ui.INK, true);
        card.addView(t, Ui.margins(this, Ui.matchWrap(), 1, 8, 0, 0));
        TextView s = Ui.text(this, sub, 11, 0xFF8596A8, false);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(s, Ui.margins(this, Ui.matchWrap(), 1, 2, 0, 0));
        card.setOnClickListener(click);
        return card;
    }

    private void selectDefault() {
        Prefs.setDotImage(this, "");
        FloatingDotService.reloadIcon(this);
        error = null;
        render();
    }

    private void onMineClicked() {
        if (hasCustom()) {
            render();
        } else {
            openPicker();
        }
    }

    private void openPicker() {
        openedPicker = true;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png", "image/webp"});
            startActivityForResult(i, REQ_PICK);
        } catch (Exception e) {
            openedPicker = false;
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                startActivityForResult(Intent.createChooser(i, "选择一张图片"), REQ_PICK);
            } catch (Exception e2) {
                openedPicker = false;
                error = "没有找到可用的相册，请先在手机上安装或打开相册。";
                render();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        openedPicker = false;
        if (requestCode == REQ_CROP) {
            if (resultCode == RESULT_OK) {
                error = null;
                FloatingDotService.reloadIcon(this);
            } else if (data != null && data.getStringExtra("error") != null) {
                error = data.getStringExtra("error");
            }
            render();
            return;
        }
        if (requestCode != REQ_PICK) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            // user backed out; keep the previous look
            render();
            return;
        }
        Uri uri = data.getData();
        String type = getContentResolver().getType(uri);
        boolean typeOk = false;
        if (type != null) {
            for (String t : OK_TYPES) if (t.equals(type)) { typeOk = true; break; }
        } else {
            String p = uri.getPath() == null ? "" : uri.getPath().toLowerCase();
            typeOk = p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png") || p.endsWith(".webp");
        }
        if (!typeOk) {
            error = "这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。";
            render();
            return;
        }
        openedPicker = true;
        Intent crop = new Intent(this, CropActivity.class);
        crop.setData(uri);
        crop.putExtra("mime", type);
        startActivityForResult(crop, REQ_CROP);
    }
}
