package com.tapforme.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * App-private settings. The API key is encrypted with an AES-GCM key that lives in
 * Android Keystore and never leaves the app process. Nothing here is ever logged.
 */
public final class Prefs {
    private static final String TAG = "TapForMe";
    public static final String NAME = "mom_prefs";
    public static final String DEFAULT_ENDPOINT = "https://ark.cn-beijing.volces.com/api/plan/v3";
    public static final String DEFAULT_MODEL = "glm-5.3-flash";

    private static final String K_ENDPOINT = "endpoint";
    private static final String K_MODEL = "model";
    private static final String K_KEY = "api_key_enc";
    private static final String K_CONTACTS = "contacts_json";
    private static final String K_DOT_X = "dot_x";
    private static final String K_DOT_Y = "dot_y";
    private static final String K_DIAL_GATE = "dial_gate_open";
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "mom_helper_llm_key_v1";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static String getEndpoint(Context c) {
        return sp(c).getString(K_ENDPOINT, DEFAULT_ENDPOINT);
    }

    public static void setEndpoint(Context c, String v) {
        sp(c).edit().putString(K_ENDPOINT, v).apply();
    }

    public static String getModel(Context c) {
        return sp(c).getString(K_MODEL, DEFAULT_MODEL);
    }

    public static void setModel(Context c, String v) {
        sp(c).edit().putString(K_MODEL, v).apply();
    }

    public static boolean hasApiKey(Context c) {
        return !sp(c).getString(K_KEY, "").isEmpty();
    }

    public static void setApiKey(Context c, String plain) {
        try {
            if (plain.isEmpty()) {
                sp(c).edit().remove(K_KEY).apply();
                return;
            }
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            String packed = Base64.encodeToString(iv, Base64.NO_WRAP) + ":"
                    + Base64.encodeToString(ct, Base64.NO_WRAP);
            sp(c).edit().putString(K_KEY, packed).apply();
        } catch (Exception e) {
            Log.e(TAG, "setApiKey failed: " + e.getClass().getSimpleName());
            throw new IllegalStateException("无法加密保存 API Key");
        }
    }

    public static String getApiKey(Context c) {
        String packed = sp(c).getString(K_KEY, "");
        if (packed.isEmpty()) return "";
        try {
            String[] parts = packed.split(":");
            if (parts.length != 2) return "";
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] ct = Base64.decode(parts[1], Base64.NO_WRAP);
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.w(TAG, "API key decrypt failed: " + e.getClass().getSimpleName());
            return "";
        }
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        java.security.Key existing = ks.getKey(ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    public static int getDotX(Context c) { return sp(c).getInt(K_DOT_X, -1); }
    public static int getDotY(Context c) { return sp(c).getInt(K_DOT_Y, -1); }

    public static void setDotPos(Context c, int x, int y) {
        sp(c).edit().putInt(K_DOT_X, x).putInt(K_DOT_Y, y).apply();
    }

    /**
     * Real-dial safety gate. It is OFF by default, so the prototype only locates the
     * "视频通话" button and reports dry_run_ready until the owner explicitly opens the gate
     * (settings toggle or, in debug builds, the setdial probe). The user's in-app confirmation
     * is still required on every call on top of this gate.
     */
    public static boolean isDialGateOpen(Context c) {
        return sp(c).getBoolean(K_DIAL_GATE, false);
    }

    public static void setDialGateOpen(Context c, boolean open) {
        sp(c).edit().putBoolean(K_DIAL_GATE, open).apply();
    }

    public static List<Contact> getContacts(Context c) {
        List<Contact> out = new ArrayList<>();
        String raw = sp(c).getString(K_CONTACTS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Contact(o.optString("id"), o.optString("nickname"),
                        o.optString("wechatName"), o.optString("photoUri")));
            }
        } catch (Exception e) {
            Log.w(TAG, "contacts parse failed");
        }
        return out;
    }

    public static void setContacts(Context c, List<Contact> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Contact x : list) {
                JSONObject o = new JSONObject();
                o.put("id", x.id);
                o.put("nickname", x.nickname);
                o.put("wechatName", x.wechatName);
                o.put("photoUri", x.photoUri == null ? "" : x.photoUri);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString(K_CONTACTS, arr.toString()).apply();
    }
}
