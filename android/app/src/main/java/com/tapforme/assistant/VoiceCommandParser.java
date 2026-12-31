package com.tapforme.assistant;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

/**
 * Voice command understanding (plan A: free system ASR + one small LLM call).
 *
 * The phone's built-in SpeechRecognizer turns accented speech into possibly-wrong text. This
 * class asks the configured chat model to correct homophones and map the sentence onto ONE of
 * four allowed intents (video call / voice call / taxi / unknown), resolving the person against
 * the saved contact list. The model only
 * produces a suggestion: the result is re-validated locally (intent whitelist, contact must be
 * in the list, confidence floor) and nothing is dialled or booked without the existing
 * confirmation card and the dial gate.
 */
public final class VoiceCommandParser {
    private static final String TAG = "TapForMe";
    public static final double MIN_CONFIDENCE = 0.55;
    public static final String INTENT_VIDEO = "video_call";
    public static final String INTENT_VOICE = "voice_call";
    public static final String INTENT_TAXI = "taxi";
    public static final String INTENT_UNKNOWN = "unknown";

    private VoiceCommandParser() {}

    public static final class Result {
        public String intent = INTENT_UNKNOWN;
        public String contactId = "";
        public String corrected = "";
        public double confidence = 0;
        public String reply = "";
        public String error = "";
        public Contact contact;

        public boolean ok() { return error == null || error.isEmpty(); }

        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("intent", intent);
                o.put("contactId", contactId);
                o.put("corrected", corrected == null ? "" : corrected);
                o.put("confidence", confidence);
                o.put("reply", reply == null ? "" : reply);
                o.put("error", error == null ? "" : error);
                o.put("nickname", contact == null ? "" : contact.nickname);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }
    }

    public static String systemPrompt(List<Contact> contacts) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一位中国老人的语音指令纠错与解析器。老人不识字，说带口音的普通话；输入是手机语音识别出的文字，可能有同音错字、漏字或方言词。\n");
        sb.append("请结合下面已保存的常用联系人名单，判断老人想做什么。\n");
        sb.append("只允许四种意图：\n");
        sb.append("- video_call：给名单里的某一位联系人打微信视频（“打视频”“视频电话”“开视频”“视频一下”等）；\n");
        sb.append("- voice_call：给名单里的某一位联系人打微信语音通话（“打语音”“语音通话”“打个电话”“打电话”“语音一下”等，只要是对着某位联系人说的）；\n");
        sb.append("- taxi：打车、叫车、滴滴、去某个地方；\n");
        sb.append("- unknown：听不清、不确定，或想做别的事。\n");
        sb.append("联系人名单（id | 昵称 | 微信显示名）：\n");
        if (contacts == null || contacts.isEmpty()) {
            sb.append("（名单为空）\n");
        } else {
            for (Contact c : contacts) {
                sb.append(c.id).append(" | ").append(c.nickname).append(" | ").append(c.wechatName).append("\n");
            }
        }
        sb.append("规则：\n");
        sb.append("1. 只有在能明确对应名单中某一位联系人时才输出 video_call 或 voice_call，contactId 必须原样取自名单的 id。名字读音相近时按读音和上下文纠正，例如“打给大姐”而名单里有“大姐”或读音相近的人，就选那一位。视频还是语音要看清楚：说的是“视频”才是 video_call；说的是“语音”“电话”就是 voice_call。没说清视频还是语音时，输出 unknown 并追问“是打视频还是打语音呀？”。\n");
        sb.append("2. 不能确定是哪位联系人、或者名单里没有，就输出 unknown，并在 reply 里写一句简短口语化的追问，例如“您是想打给姐姐吗？”；不要编造联系人。\n");
        sb.append("3. 用户说打车、叫车、滴滴、去某地，输出 taxi；此时 reply 固定写“打车还在准备中，这次先不叫车。”\n");
        sb.append("4. 只输出一个 JSON 对象，不要解释，不要 Markdown：\n");
        sb.append("{\"intent\":\"video_call|voice_call|taxi|unknown\",\"contactId\":\"\",\"corrected\":\"纠正后的整句\",\"confidence\":0.0到1.0,\"reply\":\"要对老人说的简短一句话\"}\n");
        sb.append("confidence 表示你对意图和联系人判断的把握；reply 必须简短、口语化、不超过 24 个字。\n");
        return sb.toString();
    }

    /** Network call: transcript + saved contacts -> validated suggestion. Blocking; call off the main thread. */
    public static Result resolve(Context ctx, String transcript, List<Contact> contacts) {
        Result r = new Result();
        r.corrected = transcript == null ? "" : transcript.trim();
        if (r.corrected.isEmpty()) {
            r.error = "没有听清，请再说一次";
            r.reply = "没听清，您再说一次好吗？";
            return r;
        }
        ArkClient.Result raw = ArkClient.complete(ctx.getApplicationContext(),
                systemPrompt(contacts), "语音识别结果：" + r.corrected, null, true, 300);
        if (!raw.ok) {
            r.error = raw.error == null || raw.error.isEmpty() ? "模型调用失败" : raw.error;
            Log.w(TAG, "voice_parse model failed: " + r.error);
            r.reply = "没太听清，您再说一次好吗？";
            return r;
        }
        return validate(ctx, raw.content, r.corrected, contacts);
    }

    /** Local validation of a raw model reply. Also used directly by the debug probe. */
    public static Result validate(Context ctx, String rawContent, String transcript, List<Contact> contacts) {
        Result r = new Result();
        r.corrected = transcript == null ? "" : transcript.trim();
        try {
            String s = rawContent == null ? "" : rawContent.trim();
            int a = s.indexOf('{'), b = s.lastIndexOf('}');
            if (a < 0 || b <= a) throw new IllegalArgumentException("no json object");
            JSONObject o = new JSONObject(s.substring(a, b + 1));
            r.intent = o.optString("intent", INTENT_UNKNOWN).trim();
            r.contactId = o.optString("contactId", "").trim();
            r.corrected = o.optString("corrected", r.corrected).trim();
            r.confidence = o.optDouble("confidence", 0);
            r.reply = o.optString("reply", "").trim();
        } catch (Exception e) {
            r.error = "模型返回的格式无法识别";
            r.intent = INTENT_UNKNOWN;
            r.reply = "没太听清，您再说一次好吗？";
            return r;
        }
        if (!(r.confidence >= 0 && r.confidence <= 1)) r.confidence = 0;
        boolean allowed = INTENT_VIDEO.equals(r.intent) || INTENT_VOICE.equals(r.intent) || INTENT_TAXI.equals(r.intent);
        if (!allowed) r.intent = INTENT_UNKNOWN;

        if (INTENT_VIDEO.equals(r.intent) || INTENT_VOICE.equals(r.intent)) {
            boolean voice = INTENT_VOICE.equals(r.intent);
            Contact hit = findById(contacts, r.contactId);
            if (hit == null) hit = findByName(contacts, r.corrected);
            if (hit == null || r.confidence < MIN_CONFIDENCE) {
                // The model was not sure, or pointed at someone who is not in the saved list.
                r.intent = INTENT_UNKNOWN;
                r.contact = null;
                r.contactId = "";
                if (r.reply.isEmpty()) r.reply = voice ? "您想给谁打语音呀？再说一次名字好吗？" : "您想给谁打视频呀？再说一次名字好吗？";
                if (r.confidence >= MIN_CONFIDENCE) r.confidence = 0;
            } else {
                r.contact = hit;
                r.contactId = hit.id;
                if (r.reply.isEmpty()) r.reply = "给" + hit.nickname + (voice ? "打语音，对吗？" : "打视频，对吗？");
            }
        } else if (INTENT_TAXI.equals(r.intent)) {
            // Taxi is still a placeholder in this build: never promise a ride from the model reply.
            r.reply = "打车还在准备中，这次先不叫车。";
        } else {
            if (r.reply.isEmpty()) r.reply = "没太听清，您想给谁打视频或语音呀？";
        }
        return r;
    }

    private static Contact findById(List<Contact> list, String id) {
        if (list == null || id == null) return null;
        for (Contact c : list) if (id.equals(c.id)) return c;
        return null;
    }

    private static Contact findByName(List<Contact> list, String text) {
        if (list == null || text == null) return null;
        String t = text.toLowerCase(Locale.ROOT);
        Contact best = null;
        int bestLen = 0;
        for (Contact c : list) {
            for (String n : new String[]{c.nickname, c.wechatName}) {
                if (n == null || n.isEmpty()) continue;
                String nn = n.toLowerCase(Locale.ROOT);
                if (t.contains(nn) && nn.length() > bestLen) { best = c; bestLen = nn.length(); }
            }
        }
        return best;
    }
}
