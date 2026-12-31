package com.tapforme.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Renders the floating dot: either the TapForMe brand logo (default) or the picture the family
 * chose from the gallery. Custom pictures are stored only as a private cropped PNG under
 * files/dot/; they never leave the phone and are never sent to any model.
 */
public final class DotIcon {
    private DotIcon() {}

    /** Decoded custom picture (already cropped to a circle-ready square), or null for the logo. */
    public static Bitmap loadCustom(Context c) {
        String path = Prefs.getDotImage(c);
        if (path == null || path.isEmpty()) return null;
        try {
            java.io.File f = new java.io.File(path);
            if (!f.exists()) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2;
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(path, o);
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap logo(Context c) {
        return BitmapFactory.decodeResource(c.getResources(), R.drawable.tapforme_logo);
    }

    /** True when the user's picture is configured and readable. */
    public static boolean hasCustom(Context c) {
        return loadCustom(c) != null;
    }

    /** Circular avatar of a custom bitmap with a white ring, for the dot and the previews. */
    public static Bitmap circle(Bitmap src, int sizePx) {
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float r = sizePx / 2f;
        p.setColor(Color.WHITE);
        cv.drawCircle(r, r, r, p);
        float ring = Math.max(2f, sizePx * 0.045f);
        float ir = r - ring;
        // center-crop source to square
        int sw = src.getWidth(), sh = src.getHeight();
        int side = Math.min(sw, sh);
        android.graphics.Rect srcRect = new android.graphics.Rect((sw - side) / 2, (sh - side) / 2, (sw + side) / 2, (sh + side) / 2);
        Path clip = new Path();
        clip.addCircle(r, r, ir, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        cv.drawBitmap(src, srcRect, new RectF(r - ir, r - ir, r + ir, r + ir), p);
        cv.restore();
        return out;
    }

    /** Draws the default logo centered in dst (keeps aspect). */
    public static void drawLogo(Canvas cv, Bitmap logo, float cx, float cy, float size, Paint p) {
        if (logo == null) return;
        float s = Math.min(size, size);
        float l = cx - s / 2f, t = cy - s / 2f;
        RectF dst = new RectF(l, t, l + s, t + s);
        cv.drawBitmap(logo, null, dst, p);
    }
}
