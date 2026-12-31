package com.tapforme.assistant;

import org.json.JSONObject;
import org.json.JSONArray;

import java.util.Locale;

/**
 * One structured step proposed by the model. Parsing is deliberately strict: an unknown action,
 * a missing target/xy for tap/type, or a wrong type becomes action=invalid and must never execute.
 *
 * Two addressing modes exist:
 *  - accessibility mode (nodes present): {@code target} = element id from the snapshot;
 *  - vision mode (no nodes, e.g. WeChat): {@code xy} = [x,y] integers in 0..1000 over the whole
 *    phone screen, plus {@code target_text} = the canonical label of what is being tapped.
 */
public class AgentDecision {
    public static final String[] ACTIONS = {"tap", "type", "swipe", "back", "wait", "finish", "abort"};

    public String action = "invalid";
    public Integer target;
    /** Vision-mode coordinates, normalised 0..1000 (origin top-left, x right, y down). */
    public Integer x, y;
    /** Canonical label of the tapped control (required in vision mode; used by the policy). */
    public String targetText = "";
    /** Model's classification of the current screen, e.g. search_page / chat / more_panel. */
    public String observed = "";
    /** Exact text of the chat title when observed=chat, else empty. */
    public String chatTitle = "";
    public String text = "";
    public String swipe = "";
    public String screen = "";
    public String why = "";
    public Double price;
    public String rideType = "";
    public double confidence;
    public String parseError = "";
    public String rawContent = "";

    public boolean isValid() {
        return parseError.isEmpty() && !"invalid".equals(action);
    }

    public static AgentDecision parse(String content) {
        AgentDecision d = new AgentDecision();
        d.rawContent = content == null ? "" : content;
        if (content == null || content.trim().isEmpty()) {
            d.parseError = "空回复";
            return d;
        }
        try {
            String s = content.trim();
            if (s.startsWith("```")) {
                int nl = s.indexOf('\n');
                if (nl >= 0) s = s.substring(nl + 1);
                if (s.endsWith("```")) s = s.substring(0, s.length() - 3);
                s = s.trim();
            }
            int a = s.indexOf('{'), b = s.lastIndexOf('}');
            if (a < 0 || b <= a) {
                d.parseError = "没有 JSON 对象";
                return d;
            }
            JSONObject o = new JSONObject(s.substring(a, b + 1));
            String action = o.optString("action", "").trim().toLowerCase();
            boolean allowed = false;
            for (String x : ACTIONS) if (x.equals(action)) allowed = true;
            if (!allowed) {
                d.action = "invalid";
                d.parseError = "动作不在白名单: " + action;
                return d;
            }
            d.action = action;
            if (o.has("target") && !o.isNull("target")) {
                Object t = o.opt("target");
                if (t instanceof Number) d.target = ((Number) t).intValue();
                else if (t instanceof String && ((String) t).matches("\\d+")) d.target = Integer.parseInt((String) t);
                else d.parseError = "target 不是整数编号";
            }
            d.text = o.optString("text", "");
            d.swipe = o.optString("swipe", "").toLowerCase();
            d.screen = o.optString("screen", "");
            d.why = o.optString("why", "");
            d.targetText = o.isNull("target_text") ? "" : o.optString("target_text", "").trim();
            d.observed = o.isNull("observed") ? "" : o.optString("observed", "").trim().toLowerCase(Locale.ROOT);
            d.chatTitle = o.isNull("chat_title") ? "" : o.optString("chat_title", "").trim();
            if (d.targetText.length() > 80) {
                d.targetText = d.targetText.substring(0, 80);
            }
            if (o.has("xy") && !o.isNull("xy")) {
                Object v = o.opt("xy");
                if (v instanceof JSONArray && ((JSONArray) v).length() == 2) {
                    JSONArray arr = (JSONArray) v;
                    Object ox = arr.opt(0), oy = arr.opt(1);
                    if (ox instanceof Number && oy instanceof Number) {
                        double dx = ((Number) ox).doubleValue(), dy = ((Number) oy).doubleValue();
                        // Coordinates are pixels in the image the model actually saw (usually 720x1560).
                        // The exact image bounds are validated against the snapshot by ActionExecutor.
                        if (dx >= 0 && dx <= 4000 && dy >= 0 && dy <= 4000) {
                            d.x = (int) Math.round(dx);
                            d.y = (int) Math.round(dy);
                        } else if (d.parseError.isEmpty()) {
                            d.parseError = "xy 超出合理范围";
                        }
                    } else if (d.parseError.isEmpty()) {
                        d.parseError = "xy 必须是两个整数";
                    }
                } else if (d.parseError.isEmpty()) {
                    d.parseError = "xy 必须是 [x,y]";
                }
            }
            if (o.has("price") && !o.isNull("price")) {
                Object p = o.opt("price");
                if (p instanceof Number) d.price = ((Number) p).doubleValue();
            }
            d.rideType = o.isNull("ride_type") ? "" : o.optString("ride_type", "");
            if (o.has("confidence") && !o.isNull("confidence")) {
                Object c = o.opt("confidence");
                if (c instanceof Number) d.confidence = ((Number) c).doubleValue();
            }
            if ("tap".equals(action) || "type".equals(action)) {
                if (d.target == null && d.x == null && d.parseError.isEmpty()) {
                    d.parseError = action + " 缺少 target 或 xy";
                } else if (d.target != null && d.x != null && d.parseError.isEmpty()) {
                    d.parseError = "target 与 xy 只能填写一个";
                } else if (d.x != null && d.targetText.isEmpty() && d.parseError.isEmpty()) {
                    d.parseError = action + " 用 xy 时必须填写 target_text";
                }
            }
            if ("type".equals(action) && d.text.isEmpty() && d.parseError.isEmpty()) {
                d.parseError = "type 缺少 text";
            }
            if ("swipe".equals(action) && !("up".equals(d.swipe) || "down".equals(d.swipe)
                    || "left".equals(d.swipe) || "right".equals(d.swipe)) && d.parseError.isEmpty()) {
                d.parseError = "swipe 方向无效";
            }
        } catch (Exception e) {
            d.action = "invalid";
            d.parseError = "JSON 解析失败: " + e.getClass().getSimpleName();
        }
        return d;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("action", action);
            o.put("target", target == null ? JSONObject.NULL : target);
            if (x == null || y == null) {
                o.put("xy", JSONObject.NULL);
            } else {
                o.put("xy", new JSONArray().put(x).put(y));
            }
            o.put("target_text", targetText);
            o.put("observed", observed);
            o.put("chat_title", chatTitle);
            o.put("text", text);
            o.put("swipe", swipe);
            o.put("screen", screen);
            o.put("why", why);
            o.put("price", price == null ? JSONObject.NULL : price);
            o.put("ride_type", rideType);
            o.put("confidence", confidence);
            o.put("valid", isValid());
            o.put("parse_error", parseError);
        } catch (Exception ignored) {}
        return o;
    }
}
