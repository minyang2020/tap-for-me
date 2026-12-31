package com.tapforme.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * 调整图片: drag the picture inside the circle and zoom with the slider; the circle is exactly
 * what the floating dot will show. The cropped 512px PNG is stored in private app storage only.
 */
public class CropActivity extends Activity {
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int OUT = 512;
    private static final int REQ_REPICK = 311;

    private CropView cropView;
    private SeekBar zoomBar;
    private TextView zoomLabel;
    private Bitmap bitmap;
    private boolean rendering = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        Uri uri = getIntent().getData();
        if (uri == null) {
            finishWithError("没有拿到图片，请重新选择。");
            return;
        }
        if (!loadFromUri(uri)) return;
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 24));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        body.addView(Ui.topBar(this, "调整图片"));
        TextView lead = Ui.text(this, "拖动图片换位置，用下面的滑杆缩放，把想露出来的部分放进圆圈里。", 13, 0xFF6A7D90, false);
        lead.setLineSpacing(Ui.dp(this, 3), 1f);
        body.addView(lead, Ui.margins(this, Ui.matchWrap(), 2, 10, 2, 12));

        cropView = new CropView(this);
        cropView.setBitmap(bitmap);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 280));
        body.addView(cropView, Ui.margins(this, cp, 0, 0, 0, 8));

        TextView hint = Ui.text(this, "圆框里面就是小白点显示的样子", 12, 0xFF7F91A3, false);
        hint.setGravity(Gravity.CENTER);
        body.addView(hint, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 10));

        // ---- zoom card
        LinearLayout zc = Ui.panel(this, 18, 14, 11);
        zc.setOrientation(LinearLayout.VERTICAL);
        LinearLayout zr = new LinearLayout(this);
        zr.setOrientation(LinearLayout.HORIZONTAL);
        zr.setGravity(Gravity.CENTER_VERTICAL);
        zr.addView(Ui.text(this, "图片大小", 13, Ui.INK_2, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        zoomLabel = Ui.text(this, "1.0 倍", 12.5f, 0xFF516478, true);
        zr.addView(zoomLabel);
        zc.addView(zr, Ui.matchWrap());

        LinearLayout zrow = new LinearLayout(this);
        zrow.setOrientation(LinearLayout.HORIZONTAL);
        zrow.setGravity(Gravity.CENTER_VERTICAL);
        View minus = zoomButton(R.drawable.ic_minus, v -> zoomBar.setProgress(Math.max(0, zoomBar.getProgress() - 10)));
        zrow.addView(minus, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        zoomBar = new SeekBar(this);
        zoomBar.setMax(200);
        zoomBar.setProgress(0);
        zoomBar.setSplitTrack(false);
        zoomBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFFF964D));
        zoomBar.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        zoomBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float z = 1f + progress / 100f;
                zoomLabel.setText(String.format(Locale.CHINA, "%.1f 倍", z));
                if (cropView != null) cropView.setZoom(z);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        zrow.addView(zoomBar, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 8, 0, 8, 0));
        View plus = zoomButton(R.drawable.ic_plus, v -> zoomBar.setProgress(Math.min(200, zoomBar.getProgress() + 10)));
        zrow.addView(plus, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        zc.addView(zrow, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        body.addView(zc, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 10));

        LinearLayout tip = new LinearLayout(this);
        tip.setOrientation(LinearLayout.HORIZONTAL);
        tip.setGravity(Gravity.TOP);
        tip.addView(Ui.iconBox(this, R.drawable.ic_info, Color.TRANSPARENT, 0xFF7B8D9F, 18, 9));
        tip.addView(Ui.text(this, "小白点显示为圆形，圆框外的部分不会显示。", 12, 0xFF7B8D9F, false),
                Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 8, 0, 0, 0));
        body.addView(tip, Ui.margins(this, Ui.matchWrap(), 2, 0, 2, 0));

        View spacer = new View(this);
        body.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 16)));

        Button use = Ui.primary(this, "用这张图片", R.drawable.ic_check, 54, v -> renderCrop());
        body.addView(use, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));
        Button again = Ui.ghost(this, "重新选择", R.drawable.ic_image, v -> repick());
        body.addView(again, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
    }

    private View zoomButton(int icon, View.OnClickListener l) {
        android.widget.ImageButton b = new android.widget.ImageButton(this);
        b.setImageResource(icon);
        b.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF516478));
        b.setBackground(Ui.round(0xFFF1F6FA, Ui.dp(this, 15)));
        b.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        b.setOnClickListener(l);
        return b;
    }

    private void repick() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png", "image/webp"});
            startActivityForResult(i, REQ_REPICK);
        } catch (Exception e) {
            finishWithError("没有找到可用的相册，请重新选择。");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_REPICK) return;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (loadFromUri(data.getData())) {
                cropView.setBitmap(bitmap);
                zoomBar.setProgress(0);
                zoomLabel.setText("1.0 倍");
            }
        }
    }

    private boolean loadFromUri(Uri uri) {
        String type = getContentResolver().getType(uri);
        if (type == null) {
            String p = uri.getPath() == null ? "" : uri.getPath().toLowerCase();
            if (p.endsWith(".jpg") || p.endsWith(".jpeg")) type = "image/jpeg";
            else if (p.endsWith(".png")) type = "image/png";
            else if (p.endsWith(".webp")) type = "image/webp";
        }
        if (!"image/jpeg".equals(type) && !"image/png".equals(type) && !"image/webp".equals(type)) {
            finishWithError("这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。");
            return false;
        }
        File tmp = new File(getCacheDir(), "picked_dot_src.img");
        long total = 0;
        try (InputStream in = getContentResolver().openInputStream(uri); FileOutputStream out = new FileOutputStream(tmp)) {
            if (in == null) { finishWithError("这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。"); return false; }
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_BYTES) {
                    tmp.delete();
                    finishWithError("这张图片太大了，请换一张不超过 10 MB 的图片。");
                    return false;
                }
                out.write(buf, 0, n);
            }
        } catch (Exception e) {
            tmp.delete();
            finishWithError("这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。");
            return false;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(tmp.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            finishWithError("这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。");
            return false;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        int sample = 1;
        int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
        while (maxDim / sample > 2048) sample *= 2;
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bm = BitmapFactory.decodeFile(tmp.getAbsolutePath(), o);
        if (bm == null) {
            finishWithError("这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。");
            return false;
        }
        if (bitmap != null && bitmap != bm) bitmap.recycle();
        bitmap = bm;
        return true;
    }

    private void finishWithError(String msg) {
        Intent d = new Intent();
        d.putExtra("error", msg);
        setResult(RESULT_CANCELED, d);
        finish();
    }

    private void renderCrop() {
        if (rendering || cropView == null || bitmap == null) return;
        rendering = true;
        try {
            Bitmap out = Bitmap.createBitmap(OUT, OUT, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(out);
            cv.drawColor(Color.WHITE);
            float s = cropView.scale();
            float left = cropView.getWidth() / 2f - bitmap.getWidth() * s / 2f + cropView.offX;
            float top = cropView.getHeight() / 2f - bitmap.getHeight() * s / 2f + cropView.offY;
            float k = (OUT / 2f) / cropView.ringR;
            Matrix m = new Matrix();
            m.postScale(s, s);
            m.postTranslate(left, top);
            m.postTranslate(-cropView.getWidth() / 2f, -cropView.getHeight() / 2f);
            m.postScale(k, k);
            m.postTranslate(OUT / 2f, OUT / 2f);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            Path clip = new Path();
            clip.addCircle(OUT / 2f, OUT / 2f, OUT / 2f, Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            cv.drawBitmap(bitmap, m, p);
            cv.restore();

            File dir = new File(getFilesDir(), "dot");
            if (!dir.exists()) dir.mkdirs();
            File dst = new File(dir, "dot_custom.png");
            File tmp = new File(dir, "dot_custom.tmp");
            try (FileOutputStream fo = new FileOutputStream(tmp)) {
                out.compress(Bitmap.CompressFormat.PNG, 100, fo);
                fo.flush();
            }
            out.recycle();
            if (dst.exists()) dst.delete();
            if (!tmp.renameTo(dst)) {
                // fallback: direct write
                try (FileOutputStream fo = new FileOutputStream(dst)) {
                    Bitmap check = BitmapFactory.decodeFile(tmp.getAbsolutePath());
                    if (check != null) check.compress(Bitmap.CompressFormat.PNG, 100, fo);
                }
                tmp.delete();
            }
            if (!dst.exists() || dst.length() == 0) {
                finishWithError("没有保存成功，请再试一次。");
                return;
            }
            Prefs.setDotImage(this, dst.getAbsolutePath());
            FloatingDotService.reloadIcon(this);
            Intent d = new Intent();
            d.putExtra("path", dst.getAbsolutePath());
            setResult(RESULT_OK, d);
            finish();
        } catch (OutOfMemoryError e) {
            finishWithError("这张图片太大了，请换一张小一点的图片。");
        } catch (Exception e) {
            finishWithError("没有保存成功，请再试一次。");
        } finally {
            rendering = false;
        }
    }

    /** Interactive crop canvas: drag + zoom with a circular cut-out ring. */
    private class CropView extends View {
        private Bitmap bm;
        private float zoom = 1f;
        private float baseScale = 1f;
        private float offX = 0f, offY = 0f;
        private float ringR = 1f;
        private float lastX, lastY;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path roundClip = new Path();

        CropView(Activity a) {
            super(a);
            dim.setColor(0x9407111C);
            dim.setStyle(Paint.Style.FILL);
            ringPaint.setColor(Color.WHITE);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(Ui.dp(a, 2.5f));
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void setBitmap(Bitmap b) {
            bm = b;
            zoom = 1f;
            offX = 0f;
            offY = 0f;
            recompute();
            invalidate();
        }

        float scale() { return baseScale * zoom; }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            roundClip.reset();
            RectF r = new RectF(0, 0, w, h);
            roundClip.addRoundRect(r, Ui.dp(getContext(), 18), Ui.dp(getContext(), 18), Path.Direction.CW);
            ringR = Math.min(w, h) / 2f - Ui.dp(getContext(), 18);
            recompute();
        }

        private void recompute() {
            if (bm == null || getWidth() == 0) return;
            baseScale = Math.max(getWidth() / (float) bm.getWidth(), getHeight() / (float) bm.getHeight());
            clamp();
        }

        private void clamp() {
            if (bm == null || getWidth() == 0) return;
            float s = scale();
            float maxX = Math.max(0, (bm.getWidth() * s - getWidth()) / 2f);
            float maxY = Math.max(0, (bm.getHeight() * s - getHeight()) / 2f);
            offX = Math.max(-maxX, Math.min(maxX, offX));
            offY = Math.max(-maxY, Math.min(maxY, offY));
        }

        void setZoom(float z) {
            float old = zoom;
            zoom = Math.max(1f, Math.min(3f, z));
            if (old != 0) {
                // keep the point at the ring center roughly stable
                float ratio = zoom / old;
                offX *= ratio;
                offY *= ratio;
            }
            clamp();
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getX();
                    lastY = e.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    offX += e.getX() - lastX;
                    offY += e.getY() - lastY;
                    lastX = e.getX();
                    lastY = e.getY();
                    clamp();
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    performClick();
                    return true;
            }
            return super.onTouchEvent(e);
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        @Override
        protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            cv.save();
            cv.clipPath(roundClip);
            cv.drawColor(0xFF0B1826);
            if (bm != null) {
                float s = scale();
                float left = w / 2f - bm.getWidth() * s / 2f + offX;
                float top = h / 2f - bm.getHeight() * s / 2f + offY;
                RectF dst = new RectF(left, top, left + bm.getWidth() * s, top + bm.getHeight() * s);
                cv.drawBitmap(bm, null, dst, paint);
                Path outside = new Path();
                outside.addRect(0, 0, w, h, Path.Direction.CW);
                outside.addCircle(w / 2f, h / 2f, ringR, Path.Direction.CW);
                outside.setFillType(Path.FillType.EVEN_ODD);
                cv.drawPath(outside, dim);
                cv.drawCircle(w / 2f, h / 2f, ringR, ringPaint);
            }
            cv.restore();
        }
    }
}
