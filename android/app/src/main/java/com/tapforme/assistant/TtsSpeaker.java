package com.tapforme.assistant;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import java.util.Locale;

/** Thin wrapper over the system TTS engine: Chinese, slightly slower, never throws at callers. */
public final class TtsSpeaker implements TextToSpeech.OnInitListener {
    private static final String TAG = "TapForMe";
    private static TtsSpeaker instance;

    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile boolean failed = false;
    private String pending;
    private int seq = 0;

    private TtsSpeaker(Context c) {
        tts = new TextToSpeech(c.getApplicationContext(), this);
    }

    public static synchronized TtsSpeaker get(Context c) {
        if (instance == null) instance = new TtsSpeaker(c);
        return instance;
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int lang = tts.setLanguage(Locale.SIMPLIFIED_CHINESE);
            tts.setSpeechRate(0.88f);
            tts.setPitch(1.0f);
            failed = (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED);
            ready = true;
            Log.i(TAG, "TTS ready, langResult=" + lang + " engine=" + (tts.getDefaultEngine() == null ? "?" : tts.getDefaultEngine()));
            if (failed) {
                Log.w(TAG, "TTS Chinese unavailable; speech will be silent");
            } else if (pending != null) {
                String p = pending;
                pending = null;
                speak(p);
            }
        } else {
            ready = false;
            Log.w(TAG, "TTS init failed status=" + status);
        }
    }

    public void speak(String text) {
        if (text == null || text.isEmpty()) return;
        Log.i(TAG, "TTS speak: " + text);
        if (!ready) {
            pending = text;
            return;
        }
        if (failed) return;
        try {
            int r = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mom-" + (++seq));
            if (r != TextToSpeech.SUCCESS) Log.w(TAG, "TTS speak returned " + r);
        } catch (Exception e) {
            Log.w(TAG, "TTS speak threw " + e.getClass().getSimpleName());
        }
    }

    public void stop() {
        try { if (tts != null) tts.stop(); } catch (Exception ignored) {}
    }
}
