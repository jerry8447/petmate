package com.petmate.domain.ai;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petmate.common.Api;
import com.petmate.config.AppProps;

/**
 * AI 对话接口（9.2）：发起会话 / 追问应答 / 结论页三动作位聚合。
 * 客户端只按服务端返回的"追问问题/结论"渲染（4.3），返回 Turn 结构。
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiSessionController {

    /** 展示用会话概要（轮次/槽位） */
    public record SessionProgress(int rounds, Map<String, String> slots) {
    }

    /** 单轮返回：追问文本或结论卡片（6.5），status: collecting/concluded */
    public record Turn(String sessionId, String status, String question, int round,
            SessionProgress progress, ConclusionModels.ConclusionCard card) {
    }

    private final AiEngine engine;

    public AiSessionController(AppProps props, DeepSeekClient deepSeek) {
        this.engine = new AiEngine(props.getEmergencyKeywords(),
                props.getDisclaimer().getVersion(), props.getDisclaimer().getText(), deepSeek);
    }

    public record StartReq(String petId, String text) {
    }

    @PostMapping("/sessions")
    public Api.Resp<Turn> start(@RequestBody StartReq req) {
        AiSession s = engine.start(req.petId(), req.text());
        return Api.Resp.ok(toTurn(s), s.card != null ? "EMERGENCY_INTERRUPT" : null);
    }

    public record ReplyReq(String text) {
    }

    @PostMapping("/sessions/{id}/reply")
    public Api.Resp<Turn> reply(@PathVariable String id, @RequestBody ReplyReq req) {
        AiSession s = engine.reply(id, req.text());
        if (s == null) {
            return Api.Resp.err(404, "session not found");
        }
        return Api.Resp.ok(toTurn(s), s.card != null && "emergency".equals(s.card.interrupt())
                ? "EMERGENCY_INTERRUPT" : null);
    }

    /** 结论页三动作位：一次并行聚合（8.1 步骤4），内容引用由 Eco 域缓存提供 */
    @GetMapping("/conclusions/{id}/actions")
    public Api.Resp<ConclusionModels.Actions> actions(@PathVariable String id) {
        AiSession s = engine.get(id);
        if (s == null || s.card == null) {
            return Api.Resp.err(404, "conclusion not found");
        }
        return Api.Resp.ok(s.card.actions());
    }

    private Turn toTurn(AiSession s) {
        String q = s.status.equals("collecting") && !s.pendingQuestions.isEmpty()
                ? s.pendingQuestions.peek() : null;
        return new Turn(s.id, s.status, q, s.rounds.size(),
                new SessionProgress(s.rounds.size(), s.slots), s.card);
    }
}
 
