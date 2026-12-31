package com.tapforme.assistant;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Minimal OpenAI-compatible client for Volcengine Ark Agent Plan (and compatible gateways).
 * Runs directly on the phone; there is no backend.
 */
public final class ArkClient {
    private static final String TAG = "TapForMe";

    public static class Result {
        public boolean ok;
        public int httpCode;
        public long ms;
        public String content = "";
        public String error = "";
        public String finishReason = "";
        public String model = "";
        public int promptTokens, completionTokens, totalTokens, reasoningTokens;
        public String requestId = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("ok", ok);
                o.put("http", httpCode);
                o.put("ms", ms);
                o.put("content", content);
                o.put("error", error);
                o.put("finish", finishReason);
                o.put("model", model);
                o.put("prompt_tokens", promptTokens);
                o.put("completion_tokens", completionTokens);
                o.put("total_tokens", totalTokens);
                o.put("reasoning_tokens", reasoningTokens);
                o.put("request_id", requestId);
            } catch (Exception ignored) {}
            return o;
        }
    }

    private ArkClient() {}

    /**
     * @param jpeg JPEG bytes of the (annotated, downscaled) screenshot, or null for text only.
     */
    public static Result complete(Context ctx, String system, String userText, byte[] jpeg,
                                  boolean jsonMode, int maxTokens) {
        Result r = new Result();
        long t0 = System.currentTimeMillis();
        try {
            String endpoint = Prefs.getEndpoint(ctx).trim();
            while (endpoint.endsWith("/")) endpoint = endpoint.substring(0, endpoint.length() - 1);
            if (!endpoint.startsWith("https://")) {
                r.error = "接口地址必须以 https:// 开头";
                return r;
            }
            String key = Prefs.getApiKey(ctx);
            if (key.isEmpty()) {
                r.error = "还没有填写 API Key";
                return r;
            }
            String model = Prefs.getModel(ctx).trim();
            if (model.isEmpty()) model = ModelProvider.byId(Prefs.getProvider(ctx)).defaultModel;

            JSONObject body = new JSONObject();
            body.put("model", model);
            JSONArray messages = new JSONArray();
            if (system != null && !system.isEmpty()) {
                messages.put(new JSONObject().put("role", "system").put("content", system));
            }
            JSONObject user = new JSONObject().put("role", "user");
            if (jpeg != null && jpeg.length > 0) {
                JSONArray parts = new JSONArray();
                parts.put(new JSONObject().put("type", "text").put("text", userText));
                String dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP);
                parts.put(new JSONObject().put("type", "image_url")
                        .put("image_url", new JSONObject().put("url", dataUrl)));
                user.put("content", parts);
            } else {
                user.put("content", userText);
            }
            messages.put(user);
            body.put("messages", messages);
            body.put("max_tokens", maxTokens);
            body.put("temperature", 0);
            // GLM-5.3 on Ark is a reasoning model by default. Minimal keeps latency sane for
            // one-step UI decisions; the full reasoning text is never shown to the user.
            // Other OpenAI-compatible providers may reject unknown fields, so only Ark gets it.
            if (endpoint.contains("volces.com")) body.put("reasoning_effort", "minimal");
            if (jsonMode) body.put("response_format", new JSONObject().put("type", "json_object"));

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            HttpURLConnection conn = (HttpURLConnection) new URL(endpoint + "/chat/completions").openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(90000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization", "Bearer " + key);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setFixedLengthStreamingMode(payload.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }
            r.httpCode = conn.getResponseCode();
            InputStream is = r.httpCode >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String text = readAll(is);
            r.ms = System.currentTimeMillis() - t0;

            JSONObject json;
            try {
                json = new JSONObject(text);
            } catch (Exception e) {
                r.error = "返回不是 JSON（HTTP " + r.httpCode + "）";
                return r;
            }
            if (r.httpCode < 200 || r.httpCode >= 300) {
                JSONObject err = json.optJSONObject("error");
                r.error = err == null ? ("HTTP " + r.httpCode) : err.optString("message", "HTTP " + r.httpCode);
                return r;
            }
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                r.error = "模型返回里没有 choices";
                return r;
            }
            JSONObject choice = choices.getJSONObject(0);
            r.finishReason = choice.optString("finish_reason", "");
            JSONObject message = choice.optJSONObject("message");
            r.content = message == null ? "" : message.optString("content", "");
            r.model = json.optString("model", "");
            r.requestId = json.optString("id", "");
            JSONObject usage = json.optJSONObject("usage");
            if (usage != null) {
                r.promptTokens = usage.optInt("prompt_tokens");
                r.completionTokens = usage.optInt("completion_tokens");
                r.totalTokens = usage.optInt("total_tokens");
                JSONObject det = usage.optJSONObject("completion_tokens_details");
                if (det != null) r.reasoningTokens = det.optInt("reasoning_tokens");
            }
            if (r.content.trim().isEmpty()) {
                r.error = "模型没有返回正文（finish=" + r.finishReason + "，reasoning_tokens=" + r.reasoningTokens + "）";
                return r;
            }
            r.ok = true;
            Log.i(TAG, "Ark ok http=" + r.httpCode + " ms=" + r.ms + " model=" + r.model
                    + " finish=" + r.finishReason + " prompt=" + r.promptTokens
                    + " completion=" + r.completionTokens + " reasoning=" + r.reasoningTokens);
            return r;
        } catch (Exception e) {
            r.ms = System.currentTimeMillis() - t0;
            r.error = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "" : e.getMessage());
            Log.w(TAG, "Ark failed after " + r.ms + "ms: " + r.error);
            return r;
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
