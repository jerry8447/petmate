package com.petmate.domain.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 自查会话（4.3）：session_id + pet_id + 轮次 + 槽位；状态机由服务端管理（6.2）。
 * 槽位模型：部位 → 症状表现 → 持续时间 → 伴随症状 → 严重程度，每轮收敛一个维度。
 */
public final class AiSession {

    public record Turn(String role, String text, long ts) {
    }

    public final String id;
    public final String petId;
    public final String userId;
    public final Map<String, String> slots = new LinkedHashMap<>(); // part/symptom/duration/accompany/severity
    public final List<Turn> rounds = new ArrayList<>();
    public final Deque<String> pendingQuestions = new ArrayDeque<>();
    public String status = "collecting"; // collecting / concluded
    public long startedAt = System.currentTimeMillis();

    /** 结论（会话收敛后填充） */
    public ConclusionModels.ConclusionCard card;

    public AiSession(String id, String petId, String userId, String firstInput) {
        this.id = id;
        this.petId = petId;
        this.userId = userId;
        pendingQuestions.add("症状表现是什么？");
        pendingQuestions.add("这个情况持续多久了？");
        pendingQuestions.add("有没有伴随症状（如食欲下降、挠痒、发烧）？");
        pendingQuestions.add("你觉得严重程度如何（轻/中/重）？");
        rounds.add(new Turn("user", firstInput, System.currentTimeMillis()));
    }

    /** 已收敛槽位数 */
    public int slotCount() {
        return slots.size();
    }

    /** 是否信息齐全（5 槽位含首问）或达到 6 轮上限（6.2 停止条件） */
    public boolean readyToConclude() {
        return pendingQuestions.isEmpty() || rounds.size() >= 6;
    }
}
