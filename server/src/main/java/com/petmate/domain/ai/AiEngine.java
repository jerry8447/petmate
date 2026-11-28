package com.petmate.domain.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.petmate.domain.pet.PetRepo;

/**
 * AI 会话引擎（6.1/6.2）：意图分流（急症关键词中断）→ 档案注入 → 多轮槽位状态机（≤6 轮）
 * → 规则引擎分级 + 红线拦截 → 结论卡片组装。
 * MVP：规则知识库 + 状态机（对应 6.3 RAG 与 6.6 Prompt 的生产形态预留）。
 */
public final class AiEngine {

    private final Map<String, AiSession> sessions = new ConcurrentHashMap<>();
    private final List<String> emergencyKeywords;
    private final String disclaimerVersion;
    private final String disclaimerText;

    /** 槽位收敛顺序（6.2：部位→症状→时长→伴随→严重度，每轮一个维度） */
    private static final String[] SLOT_ORDER = {"symptom", "duration", "accompany", "severity"};

    public AiEngine(List<String> emergencyKeywords, String disclaimerVersion, String disclaimerText) {
        this.emergencyKeywords = emergencyKeywords;
        this.disclaimerVersion = disclaimerVersion;
        this.disclaimerText = disclaimerText;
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
        if (RuleEngine.matchEmergency(emergencyKeywords, answer)) {
            s.rounds.add(new AiSession.Turn("user", answer, System.currentTimeMillis()));
            s.card = buildCard(s, true, 0.99);
            s.status = "concluded";
            s.pendingQuestions.clear();
            return s;
        }
        s.rounds.add(new AiSession.Turn("user", answer, System.currentTimeMillis()));
        if (RuleEngine.matchEmergency(emergencyKeywords, answer)) {
            return s;
        }
        String partInAnswer = detectPart(answer);
        if (partInAnswer != null && !partInAnswer.isEmpty()) {
            s.slots.put("part", partInAnswer);
        }
        if (!s.pendingQuestions.isEmpty()) {
            String slot = s.pendingQuestions.poll();
            s.slots.put(slot, answer);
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
            causes.add(Map.of("name", "疑似急症", "ref", "kb-emergency-001"));
            homeCare.add("保持平躺与保暖，转运途中避免自行喂水喂药");
            homeCare.add("联系最近 24h 宠物医院并提前告知症状");
            homeCare.add("携带疫苗本与近期用药记录");
            redLines.add("呼吸骤停 / 持续抽搐超过 2 分钟，立即就近急诊");
            redLines.add("不要自行催吐或灌服任何药物");
        } else if (s.slots.getOrDefault("part", "").contains("耳")) {
            causes.add(Map.of("name", "外耳炎", "ref", "kb-ear-001"));
            causes.add(Map.of("name", "耳螨", "ref", "kb-ear-002"));
            evidences.add(Map.of("text", "频繁甩头 + 耳道异味 + 抓挠，结合" + breed + "特征", "ref", "kb-ear-001"));
            homeCare.add("保持耳道干燥；避免自行掏耳");
            homeCare.add("佩戴伊丽莎白圈避免抓伤");
            homeCare.add("记录甩头频率与分泌物颜色");
            redLines.add("耳道出血、剧烈疼痛、头倾斜、精神萎靡时立即就医");
        } else {
            causes.add(Map.of("name", "轻度不适", "ref", "kb-general-001"));
            evidences.add(Map.of("text", "症状单一、持续时间短，暂无红线信号命中", "ref", "kb-general-001"));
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
        return new ConclusionModels.ConclusionCard("cc-" + s.id, level, causes, evidences,
                homeCare, redLines, insufficient ? confidence : Math.max(confidence, 0.6),
                emergency ? "emergency" : "normal", insufficient, missing, actions,
                new ConclusionModels.Disclaimer(disclaimerVersion, disclaimerText));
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
 
