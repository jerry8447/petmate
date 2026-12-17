package com.petmate.domain.ai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petmate.config.AppProps;

/**
 * DeepSeek 内容生成客户端（问问模块）：
 * OpenAI 兼容的 /chat/completions 接口；未启用或未配置 api-key 时静默返回 null，
 * 由 AiEngine 回落规则引擎。密钥只保留在服务端配置，绝不下发前端。
 */
@Component
public class DeepSeekClient {

    private final AppProps props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public DeepSeekClient(AppProps props) {
        this.props = props;
    }

    public boolean available() {
        AppProps.Deepseek cfg = props.getDeepseek();
        return cfg != null && cfg.isEnabled()
                && cfg.getApiKey() != null && !cfg.getApiKey().isBlank();
    }

    /** 普通文本生成；失败返回 null */
    public String chat(String system, String user) {
        return chat(system, user, false);
    }

    /** jsonMode=true 时要求模型输出 JSON object，便于结论卡片结构化解析 */
    public String chat(String system, String user, boolean jsonMode) {
        if (!available()) {
            return null;
        }
        AppProps.Deepseek cfg = props.getDeepseek();
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("model", cfg.getModel());
            body.put("messages", List.of(
                    Map.of("role", "system", "content", system),
                    Map.of("role", "user", "content", user)));
            body.put("temperature", 0.3);
            body.put("max_tokens", 900);
            body.put("stream", false);
            if (jsonMode) {
                body.put("response_format", Map.of("type", "json_object"));
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint(cfg.getBaseUrl())))
                    .timeout(Duration.ofMillis(Math.max(cfg.getTimeoutMs(), 1000)))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + cfg.getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(
                            mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return null;
            }
            JsonNode root = mapper.readTree(resp.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            return content.isMissingNode() || content.isNull() ? null : content.asText();
        } catch (Exception e) {
            return null; // 超时/限流/鉴权失败 → 规则引擎兜底
        }
    }

    /** 兼容 https://api.deepseek.com、.../v1 与完整 chat/completions 三种写法 */
    private static String endpoint(String baseUrl) {
        String url = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        if (url.endsWith("/chat/completions")) {
            return url;
        }
        if (url.endsWith("/v1")) {
            return url + "/chat/completions";
        }
        return url + "/v1/chat/completions";
    }
}
