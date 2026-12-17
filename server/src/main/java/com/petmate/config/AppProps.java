package com.petmate.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 应用配置（application.yml → 免责声明版本化 + 急症关键词） */
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProps {

    private int thirdPartyTimeoutMs;
    private Disclaimer disclaimer = new Disclaimer();
    private List<String> emergencyKeywords = List.of();
    private Pdd pdd = new Pdd();
    private Deepseek deepseek = new Deepseek();
    private Xhs xhs = new Xhs();

    /** 拼多多开放平台配置（7.2 拼多多选品，多多进宝 CPS）：未配置 client-id 时自动走本地兜底选品 */
    public static class Pdd {
        private boolean enabled;
        private String clientId;     // 多多进宝 client_id
        private String clientSecret; // 多多进宝 client_secret
        private String accessToken;  // 自用型应用 access_token（可选）
        private String pid;          // 推广位 ID（CPS 佣金归属）
        private int pageSize = 20;   // 每次拉取商品数
        private int cacheMinutes = 10; // 标准模型缓存（7.1）

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getClientSecret() {
            return clientSecret;
        }

        public void setClientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
        }

        public String getAccessToken() {
            return accessToken;
        }

        public void setAccessToken(String accessToken) {
            this.accessToken = accessToken;
        }

        public String getPid() {
            return pid;
        }

        public void setPid(String pid) {
            this.pid = pid;
        }

        public int getPageSize() {
            return pageSize;
        }

        public void setPageSize(int pageSize) {
            this.pageSize = pageSize;
        }

        public int getCacheMinutes() {
            return cacheMinutes;
        }

        public void setCacheMinutes(int cacheMinutes) {
            this.cacheMinutes = cacheMinutes;
        }
    }

    /** 小红书内容源配置（经验模块视频检索；未配置 api-key 时自动降级为本地种子内容） */
    public static class Xhs {
        private boolean enabled;
        private String apiKey = "";
        private String baseUrl = "";
        private String searchPath = "/search/notes";
        private int pageSize = 20;
        private int cacheMinutes = 10;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getSearchPath() { return searchPath; }
        public void setSearchPath(String searchPath) { this.searchPath = searchPath; }
        public int getPageSize() { return pageSize; }
        public void setPageSize(int pageSize) { this.pageSize = pageSize; }
        public int getCacheMinutes() { return cacheMinutes; }
        public void setCacheMinutes(int cacheMinutes) { this.cacheMinutes = cacheMinutes; }
    }

    /** DeepSeek 大模型配置（问问模块内容生成；未配置 api-key 时自动降级为规则引擎） */
    public static class Deepseek {
        private boolean enabled;
        private String apiKey = "";
        private String baseUrl = "https://api.deepseek.com/v1/chat/completions";
        private String model = "deepseek-chat";
        private int timeoutMs = 8000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public int getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
    }

    public static class Disclaimer {
        private String version;
        private String text;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }
    }

    public int getThirdPartyTimeoutMs() {
        return thirdPartyTimeoutMs;
    }

    public void setThirdPartyTimeoutMs(int v) {
        this.thirdPartyTimeoutMs = v;
    }

    public Disclaimer getDisclaimer() {
        return disclaimer;
    }

    public void setDisclaimer(Disclaimer d) {
        this.disclaimer = d;
    }

    public List<String> getEmergencyKeywords() {
        return emergencyKeywords;
    }

    public void setEmergencyKeywords(List<String> k) {
        this.emergencyKeywords = k;
    }

    public Pdd getPdd() {
        return pdd;
    }

    public void setPdd(Pdd pdd) {
        this.pdd = pdd;
    }

    public Deepseek getDeepseek() {
        return deepseek;
    }

    public void setDeepseek(Deepseek deepseek) {
        this.deepseek = deepseek;
    }

    public Xhs getXhs() {
        return xhs;
    }

    public void setXhs(Xhs xhs) {
        this.xhs = xhs;
    }
}
  
