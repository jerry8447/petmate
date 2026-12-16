package com.petmate.domain.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petmate.domain.pet.PetRepo;

/**
 * AI 会话引擎（6.1/6.2）：意图分流（急症关键词中断）→ 档案注入 → 多轮槽位状态机（≤6 轮）
 * → 规则引擎分级 + 红线拦截 → 结论卡片组装。
 *
 * DeepSeek 作为内容生成层：负责生成追问与结论文案；
 * 急症中断、分级、红线拦截、免责声明与动作位仍由规则引擎/后端硬编码控制，失败自动降级规则文案。
 */
public final class AiEngine {

    private final Map<String, AiSession> sessions = new ConcurrentHashMap<>();
    private final List<String> emergencyKeywords;
    private final String disclaimerVersion;
    private final String disclaimerText;
    private final DeepSeekClient deepSeek;
    private final ObjectMapper mapper = new ObjectMapper();

    /** 槽位收敛顺序（6.2：症状→时长→伴随→严重度，每轮一个维度；部位由首问抽取） */
    private static final String[] SLOT_ORDER = {"symptom", "duration", "accompany", "severity"};
    private static final Map<String, String> SLOT_NAMES = Map.of(
            "symptom", "症状表现", "duration", "持续时间", "accompany", "伴随症状", "severity", "严重程度");

    private static final String DS_SYSTEM_QUESTION =
            "你是宠博士宠物健康自查助手。只生成一个简短中文追问（不超过30字），帮助用户补充当前槽位信息。"
            + "不要给出诊断、用药、剂量或治疗建议；不要使用Markdown、引号或解释，只输出问题本身。";
    private static final String DS_SYSTEM_CARD =
            "你是宠博士宠物健康前置筛查助手。只输出JSON对象，不要Markdown或解释。"
            + "字段：causes[{name}], evidences[{text}], homeCare[string], redLines[string]。"
            + "每个数组最多3条。禁止确诊、禁止药名/剂量、禁止手术麻醉建议；内容必须提示必要时线下就医。"
            + "这仅是前置筛查参考，不构成诊断或用药建议。";

    public AiEngine(List<String> emergencyKeywords, String disclaimerVersion, String disclaimerText,
            DeepSeekClient deepSeek) {
        this.emergencyKeywords = emergencyKeywords;
        this.disclaimerVersion = disclaimerVersion;
        this.disclaimerText = disclaimerText;
        this.deepSeek = deepSeek;
    }

    /** 首轮输入：识别意图 + 抽取部位槽位 + 急症检测（FR-18） */
    public AiSession start(String petId, String firstInput) {
        String id = "s-" + UUID.randomUUID().toString().substring(0, 8);
        AiSession s = new AiSession(id, petId, "u-001", firstInput);
        if (RuleEngine.matchEmergency(emergencyKeywords, firstInput)) {
            s.slots.put("part", detectPart(firstInput));
            s.slots.put("symptom", firstInput);
            s.card = buildCard(s, true, 0.99);
            s.status = "concluded";
            s.pendingQuestions.clear();
        } else {
            s.slots.put("part", detectPart(firstInput));
            replaceFirstQuestion(s, askDeepSeekQuestion(s, "symptom"));
        }
        sessions.put(id, s);
        return s;
    }

    /** 追问应答：按顺序收敛槽位；齐全或达 6 轮上限时出结论 */
    public AiSession reply(String sessionId, String answer) {
        AiSession s = sessions.get(sessionId);
        if (s == null || s.rounds.size() >= 6) {
            return s;
        }
        s.rounds.add(new AiSession.Turn("user", answer, System.currentTimeMillis()));
        if (RuleEngine.matchEmergency(emergencyKeywords, answer)) {
            s.card = buildCard(s, true, 0.99);
            s.status = "concluded";
            s.pendingQuestions.clear();
            return s;
        }
        String partInAnswer = detectPart(answer);
        if (!partInAnswer.isEmpty()) {
            s.slots.put("part", partInAnswer);
        }
        if (!s.pendingQuestions.isEmpty()) {
            int idx = Math.max(0, SLOT_ORDER.length - s.pendingQuestions.size());
            String slot = idx < SLOT_ORDER.length ? SLOT_ORDER[idx] : "note";
            s.pendingQuestions.poll();
            s.slots.put(slot, answer);
            if (!s.pendingQuestions.isEmpty()) {
                int nextIdx = Math.max(0, SLOT_ORDER.length - s.pendingQuestions.size());
                String nextSlot = nextIdx < SLOT_ORDER.length ? SLOT_ORDER[nextIdx] : "severity";
                replaceFirstQuestion(s, askDeepSeekQuestion(s, nextSlot));
            }
        }
        if (s.readyToConclude()) {
            s.card = buildCard(s, false, confidence(s));
            s.status = "concluded";
        }
        return s;
    }

    public AiSession get(String id) {
        return sessions.get(id);
    }

    /* ---------- 内部 ---------- */

    private static final Map<String, List<String>> PART_WORDS = Map.of(
            "耳", List.of("耳", "甩头", "挠耳朵", "异味"),
            "皮肤", List.of("皮肤", "掉毛", "瘙痒", "红疹"),
            "消化道", List.of("呕吐", "拉稀", "软便", "食欲"),
            "眼", List.of("眼", "流泪", "分泌物"));

    private String detectPart(String text) {
        if (text == null) {
            return "";
        }
        for (var e : PART_WORDS.entrySet()) {
            for (String w : e.getValue()) {
                if (text.contains(w)) {
                    return e.getKey();
                }
            }
        }
        return "";
    }

    /** 置信度（MVP 规则）：槽位越全越高；<0.6 强制 insufficient（FR-14） */
    private double confidence(AiSession s) {
        double base = 0.4 + s.slotCount() * 0.1;
        return s.readyToConclude() ? Math.max(base, 0.6) : base;
    }

    /** 结论组装（6.5）：分级 + 红线改写 + 免责声明版本化 + 三动作位内容引用 */
    private ConclusionModels.ConclusionCard buildCard(AiSession s, boolean emergency, double confidence) {
        int level = emergency ? 3 : RuleEngine.grade(s.slots, false, ageText(s.petId));
        List<Map<String, Object>> causes = new ArrayList<>();
        List<Map<String, Object>> evidences = new ArrayList<>();
        List<String> homeCare = new ArrayList<>();
        List<String> redLines = new ArrayList<>();
        String breed = breedOf(s.petId);

        if (emergency) {
            causes.add(ref("疑似急症", "kb-emergency-001"));
            homeCare.add("保持平躺与保暖，转运途中避免自行喂水喂药");
            homeCare.add("联系最近 24h 宠物医院并提前告知症状");
            homeCare.add("携带疫苗本与近期用药记录");
            redLines.add("呼吸骤停 / 持续抽搐超过 2 分钟，立即就近急诊");
            redLines.add("不要自行催吐或灌服任何药物");
        } else if (s.slots.getOrDefault("part", "").contains("耳")) {
            causes.add(ref("外耳炎", "kb-ear-001"));
            causes.add(ref("耳螨", "kb-ear-002"));
            evidences.add(evidenceRef("频繁甩头 + 耳道异味 + 抓挠，结合" + breed + "特征", "kb-ear-001"));
            homeCare.add("保持耳道干燥；避免自行掏耳");
            homeCare.add("佩戴伊丽莎白圈避免抓伤");
            homeCare.add("记录甩头频率与分泌物颜色");
            redLines.add("耳道出血、剧烈疼痛、头倾斜、精神萎靡时立即就医");
        } else {
            causes.add(ref("轻度不适", "kb-general-001"));
            evidences.add(evidenceRef("症状单一、持续时间短，暂无红线信号命中", "kb-general-001"));
            homeCare.add("观察 24-48 小时，保证充足饮水");
            redLines.add("症状加重、拒食超过 24 小时、精神萎靡时立即就医");
        }

        homeCare = homeCare.stream().map(RuleEngine::sanitize).toList();
        boolean insufficient = confidence < 0.6 && !emergency;
        var actions = new ConclusionModels.Actions(
                List.of(new ConclusionModels.ContentRef("c-1", "布偶猫耳螨护理实录，7天好转全过程",
                        "糖妈日记 · 1.2k 赞", "petmate://content/c-1", "同品种同症状经验")),
                List.of(new ConclusionModels.ContentRef("g-2", "宠物专用洗耳液 120ml",
                        "温和清洁 · 除味止痒", "petmate://goods/g-2", "匹配耳道症状")),
                List.of(new ConclusionModels.ContentRef("s-1", "安安宠物医院",
                        "耳道检查套餐 ¥128 起 · 2.5km", "petmate://store/s-1", "资质已验 · 可约今日")));
        List<String> missing = insufficient
                ? List.of("症状持续时间", "是否伴随食欲/精神变化", "严重程度") : List.of();
        ConclusionModels.ConclusionCard base = new ConclusionModels.ConclusionCard(
                "cc-" + s.id, level, causes, evidences, homeCare, redLines,
                insufficient ? confidence : Math.max(confidence, 0.6),
                emergency ? "emergency" : "normal", insufficient, missing, actions,
                new ConclusionModels.Disclaimer(disclaimerVersion, disclaimerText));
        return enrichWithDeepSeek(s, base, emergency);
    }

    /** DeepSeek 只改写文案层；结构、分级、红线与免责声明仍以规则引擎为准 */
    private ConclusionModels.ConclusionCard enrichWithDeepSeek(AiSession s,
            ConclusionModels.ConclusionCard base, boolean emergency) {
        if (deepSeek == null || !deepSeek.available() || emergency) {
            return base;
        }
        String raw = deepSeek.chat(DS_SYSTEM_CARD, cardPrompt(s, base), true);
        JsonNode node = parseJson(raw);
        if (node == null) {
            return base;
        }
        List<Map<String, Object>> causes = mergeRefs(base.causes(), refs(node.path("causes"), "name"));
        List<Map<String, Object>> evidences = mergeRefs(base.evidences(), refs(node.path("evidences"), "text"));
        List<String> homeCare = mergeStrings(base.homeCare(), strings(node.path("homeCare")));
        List<String> redLines = mergeStrings(base.redLines(), strings(node.path("redLines")));
        return new ConclusionModels.ConclusionCard(base.id(), base.level(), causes, evidences,
                homeCare, redLines, base.confidence(), base.interrupt(), base.insufficient(),
                base.missingInfo(), base.actions(), base.disclaimer());
    }

    private String cardPrompt(AiSession s, ConclusionModels.ConclusionCard base) {
        return "宠物档案：" + breedOf(s.petId) + "，" + ageText(s.petId) + "。"
                + "已采集槽位：" + safeSlots(s.slots) + "。"
                + "规则引擎分级：L" + base.level() + "。"
                + "请基于以上信息生成更自然的中文前置筛查文案；不得输出药名、剂量、确诊或手术建议。";
    }

    /** 生成一个简短追问；失败/空值时保留原问题 */
    private String askDeepSeekQuestion(AiSession s, String slot) {
        if (deepSeek == null || !deepSeek.available()) {
            return null;
        }
        String user = "当前要补充的槽位：" + SLOT_NAMES.getOrDefault(slot, slot) + "。"
                + "已采集信息：" + safeSlots(s.slots) + "。"
                + "宠物：" + breedOf(s.petId) + "，" + ageText(s.petId) + "。";
        String q = clean(deepSeek.chat(DS_SYSTEM_QUESTION, user));
        return q.isEmpty() ? null : RuleEngine.sanitize(q);
    }

    private void replaceFirstQuestion(AiSession s, String question) {
        if (question == null || question.isBlank()) {
            return;
        }
        if (!s.pendingQuestions.isEmpty()) {
            s.pendingQuestions.poll();
        }
        s.pendingQuestions.addFirst(question);
    }

    private String safeSlots(Map<String, String> slots) {
        if (slots == null || slots.isEmpty()) {
            return "暂无";
        }
        StringBuilder sb = new StringBuilder();
        slots.forEach((k, v) -> sb.append(SLOT_NAMES.getOrDefault(k, k)).append("=").append(v).append("；"));
        return sb.toString();
    }

    private JsonNode parseJson(String raw) {
        if (raw == null) {
            return null;
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            return mapper.readTree(raw.substring(start, end + 1));
        } catch (Exception e) {
            return null;
        }
    }

    private List<Map<String, Object>> refs(JsonNode arr, String textKey) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (arr == null || !arr.isArray()) {
            return out;
        }
        int i = 0;
        for (JsonNode n : arr) {
            String text = RuleEngine.sanitize(clean(n.isTextual() ? n.asText() : n.path(textKey).asText("")));
            if (!text.isEmpty() && !"请遵执业兽医医嘱".equals(text)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put(textKey.equals("name") ? "name" : "text", text);
                m.put("ref", "deepseek-" + (++i));
                out.add(m);
            }
            if (out.size() >= 3) {
                break;
            }
        }
        return out;
    }

    private List<String> strings(JsonNode arr) {
        List<String> out = new ArrayList<>();
        if (arr == null || !arr.isArray()) {
            return out;
        }
        for (JsonNode n : arr) {
            String text = RuleEngine.sanitize(clean(n.isTextual() ? n.asText() : n.path("text").asText("")));
            if (!text.isEmpty() && !"请遵执业兽医医嘱".equals(text)) {
                out.add(text);
            }
            if (out.size() >= 3) {
                break;
            }
        }
        return out;
    }

    private List<Map<String, Object>> mergeRefs(List<Map<String, Object>> base,
            List<Map<String, Object>> enriched) {
        if (enriched.isEmpty()) {
            return base;
        }
        List<Map<String, Object>> out = new ArrayList<>(enriched);
        Set<String> seen = new LinkedHashSet<>();
        enriched.forEach(m -> seen.add(String.valueOf(m.values().iterator().next())));
        for (Map<String, Object> m : base) {
            String key = String.valueOf(m.values().iterator().next());
            if (seen.add(key)) {
                out.add(m);
            }
        }
        return out;
    }

    private List<String> mergeStrings(List<String> base, List<String> enriched) {
        if (enriched.isEmpty()) {
            return base;
        }
        List<String> out = new ArrayList<>(enriched);
        Set<String> seen = new LinkedHashSet<>(enriched);
        for (String s : base) {
            if (seen.add(s)) {
                out.add(s);
            }
        }
        return out;
    }

    private static Map<String, Object> ref(String text, String id) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", text);
        m.put("ref", id);
        return m;
    }

    private static Map<String, Object> evidenceRef(String text, String id) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("text", text);
        m.put("ref", id);
        return m;
    }

    private static String clean(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim().replaceAll("^[\"'`]+|[\"'`]+$", "");
        return t.length() > 120 ? t.substring(0, 120) : t;
    }

    private String breedOf(String petId) {
        return PetRepo.SEED.stream().filter(p -> p.id().equals(petId)).findFirst()
                .map(PetRepo.Pet::breed).orElse("该品种");
    }

    private String ageText(String petId) {
        return PetRepo.SEED.stream().filter(p -> p.id().equals(petId)).findFirst()
                .map(PetRepo.Pet::ageText).orElse("");
    }
}
