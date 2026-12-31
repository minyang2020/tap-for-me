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
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * App-private settings. Each model provider keeps its own encrypted API key, model name and
 * (for the custom entry only) base URL. Keys are encrypted with an AES-GCM key that lives in
 * Android Keystore and never leave the app process. Nothing here is ever logged.
 *
 * Upgrade rule: an install that already had a single legacy configuration (endpoint / model /
 * api_key_enc) is migrated to the "火山方舟 Agent Plan" preset without touching the network; a
 * fresh install starts on "DeepSeek 官方".
 */
public final class Prefs {
    private static final String TAG = "TapForMe";
    public static final String NAME = "mom_prefs";
    /** Legacy defaults, kept for migration and for the Ark preset. */
    public static final String DEFAULT_ENDPOINT = "https://ark.cn-beijing.volces.com/api/plan/v3";
    public static final String DEFAULT_MODEL = "glm-5.3-flash";

    // Legacy single-provider keys (pre-v0.4). Read once during migration, never written again.
    private static final String K_ENDPOINT = "endpoint";
    private static final String K_MODEL = "model";
    private static final String K_KEY = "api_key_enc";

    private static final String K_PROVIDER = "provider_id";
    private static final String K_MIGRATED = "provider_migrated_v1";
    private static final String K_CONTACTS = "contacts_json";
    private static final String K_DOT_X = "dot_x";
    private static final String K_DOT_Y = "dot_y";
    private static final String K_DOT_IMAGE = "dot_image_path";
    private static final String K_DOT_SIZE = "dot_size_dp";
    private static final String K_DIAL_GATE = "dial_gate_open";
    private static final String K_REACT_GATE = "react_gate_open";
    public static final int DEFAULT_DOT_SIZE_DP = 60;
    public static final int MIN_DOT_SIZE_DP = 44;
    public static final int MAX_DOT_SIZE_DP = 88;
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "mom_helper_llm_key_v1";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    private static String keyPref(String providerId) { return "p_" + providerId + "_key"; }
    private static String modelPref(String providerId) { return "p_" + providerId + "_model"; }
    private static String endpointPref(String providerId) { return "p_" + providerId + "_endpoint"; }

    /** One-time, offline migration of the legacy single-provider settings. Idempotent. */
    private static synchronized void ensureMigrated(Context c) {
        SharedPreferences s = sp(c);
        if (s.getBoolean(K_MIGRATED, false)) return;
        SharedPreferences.Editor e = s.edit();
        String legacyKey = s.getString(K_KEY, "");
        if (!legacyKey.isEmpty()) {
            // Existing user: keep the working configuration under the Ark preset, verbatim.
            String ark = ModelProvider.ARK_ID;
            if (!s.contains(modelPref(ark))) {
                e.putString(modelPref(ark), s.getString(K_MODEL, DEFAULT_MODEL));
            }
            if (!s.contains(endpointPref(ark))) {
                e.putString(endpointPref(ark), s.getString(K_ENDPOINT, DEFAULT_ENDPOINT));
            }
            if (!s.contains(keyPref(ark))) {
                e.putString(keyPref(ark), legacyKey);
            }
            e.putString(K_PROVIDER, ark);
        } else if (!s.contains(K_PROVIDER)) {
            e.putString(K_PROVIDER, ModelProvider.DEFAULT_ID);
        }
        e.putBoolean(K_MIGRATED, true);
        e.apply();
        Log.i(TAG, "provider prefs migrated, active=" + s.getString(K_PROVIDER, ModelProvider.DEFAULT_ID));
    }

    public static String getProvider(Context c) {
        ensureMigrated(c);
        String id = sp(c).getString(K_PROVIDER, ModelProvider.DEFAULT_ID);
        // Unknown ids (e.g. a removed preset) fall back to the default without losing anything.
        for (ModelProvider p : ModelProvider.all()) if (p.id.equals(id)) return id;
        return ModelProvider.DEFAULT_ID;
    }

    public static void setProvider(Context c, String id) {
        ensureMigrated(c);
        sp(c).edit().putString(K_PROVIDER, ModelProvider.byId(id).id).apply();
    }

    // ---- per-provider accessors -------------------------------------------------------------

    public static String getEndpoint(Context c, String providerId) {
        ensureMigrated(c);
        ModelProvider p = ModelProvider.byId(providerId);
        if (p.isCustom()) return sp(c).getString(endpointPref(p.id), "");
        return sp(c).getString(endpointPref(p.id), p.defaultEndpoint);
    }

    public static void setEndpoint(Context c, String providerId, String v) {
        ensureMigrated(c);
        ModelProvider p = ModelProvider.byId(providerId);
        SharedPreferences.Editor e = sp(c).edit();
        if (p.isCustom()) e.putString(endpointPref(p.id), v == null ? "" : v.trim());
        else e.remove(endpointPref(p.id));
        e.apply();
    }

    public static String getModel(Context c, String providerId) {
        ensureMigrated(c);
        ModelProvider p = ModelProvider.byId(providerId);
        String v = sp(c).getString(modelPref(p.id), p.defaultModel);
        return v == null ? p.defaultModel : v;
    }

    public static void setModel(Context c, String providerId, String v) {
        ensureMigrated(c);
        ModelProvider p = ModelProvider.byId(providerId);
        sp(c).edit().putString(modelPref(p.id), v == null ? "" : v.trim()).apply();
    }

    public static boolean hasApiKey(Context c, String providerId) {
        ensureMigrated(c);
        return !sp(c).getString(keyPref(ModelProvider.byId(providerId).id), "").isEmpty();
    }

    public static void setApiKey(Context c, String providerId, String plain) {
        ensureMigrated(c);
        String k = keyPref(ModelProvider.byId(providerId).id);
        try {
            if (plain == null || plain.isEmpty()) {
                sp(c).edit().remove(k).apply();
                return;
            }
            String packed = encrypt(plain);
            sp(c).edit().putString(k, packed).apply();
        } catch (Exception e) {
            Log.e(TAG, "setApiKey failed: " + e.getClass().getSimpleName());
            throw new IllegalStateException("无法加密保存 API Key");
        }
    }

    public static String getApiKey(Context c, String providerId) {
        ensureMigrated(c);
        String packed = sp(c).getString(keyPref(ModelProvider.byId(providerId).id), "");
        if (packed.isEmpty()) return "";
        try {
            return decrypt(packed);
        } catch (Exception e) {
            Log.w(TAG, "API key decrypt failed: " + e.getClass().getSimpleName());
            return "";
        }
    }

    // ---- active-provider accessors (used by ArkClient / the agent) -------------------------

    public static String getEndpoint(Context c) {
        return getEndpoint(c, getProvider(c));
    }

    public static void setEndpoint(Context c, String v) {
        setEndpoint(c, getProvider(c), v);
    }

    public static String getModel(Context c) {
        return getModel(c, getProvider(c));
    }

    public static void setModel(Context c, String v) {
        setModel(c, getProvider(c), v);
    }

    public static boolean hasApiKey(Context c) {
        return hasApiKey(c, getProvider(c));
    }

    public static void setApiKey(Context c, String plain) {
        setApiKey(c, getProvider(c), plain);
    }

    public static String getApiKey(Context c) {
        return getApiKey(c, getProvider(c));
    }

    // ---- encryption -------------------------------------------------------------------------

    private static String encrypt(String plain) throws Exception {
        SecretKey key = getOrCreateKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = cipher.getIV();
        byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
    }

    private static String decrypt(String packed) throws Exception {
        String[] parts = packed.split(":");
        if (parts.length != 2) return "";
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
        byte[] ct = Base64.decode(parts[1], Base64.NO_WRAP);
        SecretKey key = getOrCreateKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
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

    // ---- dot position & appearance ----------------------------------------------------------

    public static int getDotX(Context c) { return sp(c).getInt(K_DOT_X, -1); }
    public static int getDotY(Context c) { return sp(c).getInt(K_DOT_Y, -1); }

    public static void setDotPos(Context c, int x, int y) {
        sp(c).edit().putInt(K_DOT_X, x).putInt(K_DOT_Y, y).apply();
    }

    /** Absolute path of the user's cropped dot image, or "" when the default logo is used. */
    public static String getDotImage(Context c) {
        return sp(c).getString(K_DOT_IMAGE, "");
    }

    public static void setDotImage(Context c, String path) {
        if (path == null || path.isEmpty()) sp(c).edit().remove(K_DOT_IMAGE).apply();
        else sp(c).edit().putString(K_DOT_IMAGE, path).apply();
    }

    /** Floating dot size in dp. Smaller by default than the first prototype's 92dp tile. */
    public static int getDotSize(Context c) {
        int v = sp(c).getInt(K_DOT_SIZE, DEFAULT_DOT_SIZE_DP);
        return Math.max(MIN_DOT_SIZE_DP, Math.min(MAX_DOT_SIZE_DP, v));
    }

    public static void setDotSize(Context c, int dp) {
        int v = Math.max(MIN_DOT_SIZE_DP, Math.min(MAX_DOT_SIZE_DP, dp));
        sp(c).edit().putInt(K_DOT_SIZE, v).apply();
    }

    /**
     * Live-dial safety gate. Real calls are ON by default now: every call still needs the
     * explicit in-app confirmation card (and the model itself can never dial). Debug builds can
     * still close the gate with the setdial probe to rehearse without dialling.
     */
    public static boolean isDialGateOpen(Context c) {
        return sp(c).getBoolean(K_DIAL_GATE, true);
    }

    public static void setDialGateOpen(Context c, boolean open) {
        sp(c).edit().putBoolean(K_DIAL_GATE, open).apply();
    }

    /**
     * Gate for irreversible actions proposed by the goal-driven agent (tap_confirmed only).
     * Default OFF: runs rehearse up to the confirmation point and stop (dry_run_ready).
     * Even when ON, every such tap still needs a fresh in-app confirmation card.
     */
    public static boolean isPhoneAgentGateOpen(Context c) {
        return sp(c).getBoolean(K_REACT_GATE, false);
    }

    public static void setPhoneAgentGateOpen(Context c, boolean open) {
        sp(c).edit().putBoolean(K_REACT_GATE, open).apply();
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
