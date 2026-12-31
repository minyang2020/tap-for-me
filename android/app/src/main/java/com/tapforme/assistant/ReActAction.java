package com.tapforme.assistant;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One tool call proposed by the goal-driven phone agent. This class only checks shape and
 * bounds; {@link ReActPolicy} decides whether the action is allowed on the current screen.
 *
 * All xy / from / to coordinates are pixels in the downscaled annotated screenshot the model
 * actually saw (0..4000), never raw screen pixels.
 */
public final class ReActAction {
    public static final String TAP = "tap";
    public static final String TAP_CONFIRMED = "tap_confirmed";
    public static final String LONG_PRESS = "long_press";
    public static final String TYPE = "type";
    public static final String SWIPE = "swipe";
    public static final String BACK = "back";
    public static final String WAIT = "wait";
    public static final String OPEN_APP = "open_app";
    public static final String NOTE = "note";
    public static final String ASK_USER = "ask_user";
    public static final String FINISH = "finish";
    public static final String ABORT = "abort";

    private static final String[] ACTIONS = {TAP, TAP_CONFIRMED, LONG_PRESS, TYPE, SWIPE, BACK,
            WAIT, OPEN_APP, NOTE, ASK_USER, FINISH, ABORT};

    public String action = "";
    public Integer target;          // accessibility node id, optional
    public Integer x, y;            // image pixel point, optional when target is set
    public String targetText = "";  // visible label of what is being touched
    public String text = "";        // type: text to paste
    public String swipe = "";       // up/down/left/right
    public Integer fromX, fromY, toX, toY;
    public int durationMs = 320;
    public String packageName = ""; // open_app
    public String note = "";        // note
    public String question = "";    // ask_user
    public String summary = "";     // tap_confirmed: what the user is approving
    public String message = "";     // finish/abort
    public String why = "";
    public String observed = "";
    public double confidence = 0;

    public String error = "";

    public boolean ok() {
        return error == null || error.isEmpty();
    }

    public boolean hasPoint() {
        return (x != null && y != null) || target != null;
    }

    public static boolean isKnownAction(String a) {
        for (String s : ACTIONS) if (s.equals(a)) return true;
        return false;
    }

    public static ReActAction parse(String raw) {
        ReActAction d = new ReActAction();
        String text = raw == null ? "" : raw.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            d.error = "模型输出不是 JSON 对象";
            return d;
        }
        JSONObject o;
        try {
            o = new JSONObject(text.substring(start, end + 1));
        } catch (Exception e) {
            d.error = "模型输出不是合法 JSON: " + e.getMessage();
            return d;
        }
        d.action = o.optString("action", "").trim();
        d.targetText = clean(o.optString("target_text", o.optString("targetText", "")), 80);
        d.text = o.optString("text", "").trim();
        d.swipe = o.optString("swipe", "").trim().toLowerCase();
        d.packageName = o.optString("package", o.optString("package_name", "")).trim();
        d.note = clean(o.optString("note", ""), 400);
        d.question = clean(o.optString("question", ""), 160);
        d.summary = clean(o.optString("summary", ""), 180);
        d.message = clean(o.optString("message", ""), 160);
        d.why = clean(o.optString("why", ""), 260);
        d.observed = clean(o.optString("observed", ""), 260);
        d.confidence = o.optDouble("confidence", 0);

        if (!isKnownAction(d.action)) {
            d.error = "不支持的动作: " + d.action;
            return d;
        }
        if (o.has("target") && !o.isNull("target")) {
            int t = o.optInt("target", -1);
            if (t >= 0) d.target = t;
        }
        if (o.has("xy") || o.has("x")) {
            JSONArray xy = o.optJSONArray("xy");
            if (xy != null && xy.length() == 2) {
                d.x = xy.optInt(0, -1);
                d.y = xy.optInt(1, -1);
            } else if (o.has("x") && o.has("y")) {
                d.x = o.optInt("x", -1);
                d.y = o.optInt("y", -1);
            }
        }
        if ((d.x != null && (d.x < 0 || d.x > 4000)) || (d.y != null && (d.y < 0 || d.y > 4000))
                || (d.x == null) != (d.y == null)) {
            d.x = null;
            d.y = null;
        }
        d.durationMs = o.optInt("duration_ms", 320);
        if (d.durationMs < 50) d.durationMs = 50;
        if (d.durationMs > 1500) d.durationMs = 1500;
        JSONArray from = o.optJSONArray("from");
        JSONArray to = o.optJSONArray("to");
        if (from != null && from.length() == 2 && to != null && to.length() == 2) {
            d.fromX = from.optInt(0, -1);
            d.fromY = from.optInt(1, -1);
            d.toX = to.optInt(0, -1);
            d.toY = to.optInt(1, -1);
        }
        d.validate();
        return d;
    }

    private void validate() {
        if (Double.isNaN(confidence) || confidence < 0 || confidence > 1) {
            error = "confidence 必须是 0 到 1 之间的数字";
            return;
        }
        if (TAP.equals(action) || TAP_CONFIRMED.equals(action) || LONG_PRESS.equals(action)
                || TYPE.equals(action)) {
            if (!hasPoint()) {
                error = action + " 需要 xy:[x,y] 或 target:节点编号";
                return;
            }
            if (target == null && targetText.isEmpty()) {
                error = action + " 用 xy 时必须同时填写 target_text（所点按钮上的文字）";
                return;
            }
        }
        if (TYPE.equals(action)) {
            if (text.isEmpty()) { error = "type 需要 text"; return; }
            if (text.length() > 300) { error = "type 的文字太长（最多 300 字）"; return; }
        }
        if (TAP_CONFIRMED.equals(action) && summary.isEmpty()) {
            error = "tap_confirmed 必须填写给用户看的 summary";
            return;
        }
        if (SWIPE.equals(action)) {
            boolean dir = "up".equals(swipe) || "down".equals(swipe) || "left".equals(swipe) || "right".equals(swipe);
            boolean exact = fromX != null && fromY != null && toX != null && toY != null
                    && fromX >= 0 && fromY >= 0 && toX >= 0 && toY >= 0
                    && fromX <= 4000 && fromY <= 4000 && toX <= 4000 && toY <= 4000;
            if (!dir && !exact) {
                error = "swipe 需要 up/down/left/right，或 from:[x,y] 和 to:[x,y]";
                return;
            }
        }
        if (OPEN_APP.equals(action) && packageName.isEmpty()) {
            error = "open_app 需要 package";
            return;
        }
        if (NOTE.equals(action) && note.isEmpty()) { error = "note 需要 note 内容"; return; }
        if (ASK_USER.equals(action) && question.isEmpty()) { error = "ask_user 需要 question"; return; }
    }

    /** Short human/trace representation, never includes sensitive screen content beyond text. */
    public String describe() {
        StringBuilder sb = new StringBuilder(action);
        if (hasPoint()) {
            sb.append(" @").append(target != null ? ("node#" + target) : (x + "," + y));
        }
        if (!targetText.isEmpty()) sb.append(" 「").append(targetText).append("」");
        if (LONG_PRESS.equals(action)) sb.append(" 长按");
        if (TYPE.equals(action)) sb.append(" text=").append(text.length() > 40 ? text.substring(0, 40) + "…" : text);
        if (SWIPE.equals(action)) {
            if (!swipe.isEmpty()) sb.append(" ").append(swipe);
            else sb.append(" (").append(fromX).append(",").append(fromY).append(")->(")
                    .append(toX).append(",").append(toY).append(") ").append(durationMs).append("ms");
        }
        if (OPEN_APP.equals(action)) sb.append(" ").append(packageName);
        if (!packageName.isEmpty() && !OPEN_APP.equals(action)) sb.append(" pkg=").append(packageName);
        return sb.toString();
    }

    private static String clean(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
