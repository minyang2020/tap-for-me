package com.tapforme.assistant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Built-in model provider presets (v0.4). Only the Ark Agent Plan preset has been tested on a
 * real phone; the others are OpenAI-compatible presets taken from each vendor's public docs and
 * are marked accordingly in the UI. Model names are editable.
 */
public final class ModelProvider {
    public final String id;
    public final String name;
    public final String meta;            // small line under the name on the provider card
    public final String defaultEndpoint; // base URL, without /chat/completions
    public final String defaultModel;
    public final String[] suggestions;   // quick-pick model names
    public final String badge;           // one glyph shown in the brand square
    public final int[] gradient;         // two colours, null for the custom entry
    public final String tag;             // "推荐" / "已实测" / null
    public final String sheetSub;        // subtitle inside the provider sheet

    private ModelProvider(String id, String name, String meta, String defaultEndpoint, String defaultModel,
                          String[] suggestions, String badge, int[] gradient, String tag, String sheetSub) {
        this.id = id;
        this.name = name;
        this.meta = meta;
        this.defaultEndpoint = defaultEndpoint;
        this.defaultModel = defaultModel;
        this.suggestions = suggestions == null ? new String[0] : suggestions;
        this.badge = badge;
        this.gradient = gradient;
        this.tag = tag;
        this.sheetSub = sheetSub;
    }

    private static final List<ModelProvider> ALL = Arrays.asList(
            new ModelProvider("deepseek", "DeepSeek 官方", "deepseek.com · 官方接口",
                    "https://api.deepseek.com", "deepseek-flash",
                    new String[]{"deepseek-flash", "deepseek-v4-pro"}, "D",
                    new int[]{0xFF6680FF, 0xFF4057F5}, "推荐", "deepseek-flash"),
            new ModelProvider("ark", "火山方舟 Agent Plan", "volcengine.com · 方舟 Agent Plan",
                    "https://ark.cn-beijing.volces.com/api/plan/v3", "glm-5.3-flash",
                    new String[]{"glm-5.3-flash"}, "火",
                    new int[]{0xFF3A7BFF, 0xFF14B4F8}, "已实测", "glm-5.3-flash"),
            new ModelProvider("qwen", "通义千问", "dashscope.aliyuncs.com · 阿里云百炼",
                    "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen3-vl-plus",
                    new String[]{"qwen3-vl-plus"}, "通",
                    new int[]{0xFF7F68FF, 0xFF5B48E8}, null, "qwen3-vl-plus · 阿里云百炼"),
            new ModelProvider("zhipu", "智谱 BigModel", "open.bigmodel.cn · 智谱开放平台",
                    "https://open.bigmodel.cn/api/paas/v4", "glm-4.6v-flash",
                    new String[]{"glm-4.6v-flash"}, "智",
                    new int[]{0xFF4D8BFF, 0xFF2463EB}, null, "glm-4.6v-flash"),
            new ModelProvider("kimi", "Kimi 月之暗面", "moonshot.cn · 月之暗面开放平台",
                    "https://api.moonshot.cn/v1", "kimi-k3",
                    new String[]{"kimi-k3"}, "K",
                    new int[]{0xFF30343B, 0xFF0F172A}, null, "kimi-k3"),
            new ModelProvider("siliconflow", "硅基流动", "siliconflow.cn · 硅基流动",
                    "https://api.siliconflow.cn/v1", "zai-org/GLM-5.3-Flash",
                    new String[]{"zai-org/GLM-5.3-Flash"}, "S",
                    new int[]{0xFFA074FF, 0xFF6D3FE8}, null, "zai-org/GLM-5.3-Flash"),
            new ModelProvider("openai", "OpenAI", "openai.com · 官方接口",
                    "https://api.openai.com/v1", "gpt-6.3-astra",
                    new String[]{"gpt-6.3-astra"}, "O",
                    new int[]{0xFF252F3D, 0xFF0B1220}, null, "gpt-6.3-astra"),
            new ModelProvider("gemini", "Google Gemini", "googleapis.com · OpenAI 兼容接口",
                    "https://generativelanguage.googleapis.com/v1beta/openai/", "gemini-3.8-flash",
                    new String[]{"gemini-3.8-flash"}, "G",
                    new int[]{0xFF5B8CFF, 0xFF9B6BFF}, null, "gemini-3.8-flash"),
            new ModelProvider("custom", "自定义接口", "自己的 OpenAI 兼容地址",
                    "", "",
                    new String[0], "＋",
                    null, null, "自己的 OpenAI 兼容地址")
    );

    public static final String DEFAULT_ID = "deepseek";
    public static final String ARK_ID = "ark";
    public static final String CUSTOM_ID = "custom";

    public static List<ModelProvider> all() {
        return new ArrayList<>(ALL);
    }

    public static ModelProvider byId(String id) {
        for (ModelProvider p : ALL) if (p.id.equals(id)) return p;
        return byId(DEFAULT_ID);
    }

    public boolean isCustom() {
        return CUSTOM_ID.equals(id);
    }
}
