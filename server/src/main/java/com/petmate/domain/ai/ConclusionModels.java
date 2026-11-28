package com.petmate.domain.ai;

import java.util.List;
import java.util.Map;

/** 结论卡片结构化 JSON（6.5）。客户端只渲染该结构，禁止本地拼接医疗文案。 */
public final class ConclusionModels {

    private ConclusionModels() {
    }

    public record ContentRef(String id, String title, String sub, String link, String reason) {
    }

    public record Actions(List<ContentRef> experience, List<ContentRef> goods, List<ContentRef> service) {
    }

    public record Disclaimer(String version, String text) {
    }

    public record ConclusionCard(String id, int level, List<Map<String, Object>> causes,
            List<Map<String, Object>> evidences, List<String> homeCare, List<String> redLines,
            double confidence, String interrupt, boolean insufficient, List<String> missingInfo,
            Actions actions, Disclaimer disclaimer) {
    }
}
