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
    private Jd jd = new Jd();

    /** 京东联盟开放平台配置（7.2 京东选品）：未配置 app-key 时自动走本地兜底选品 */
    public static class Jd {
        private boolean enabled;
        private String appKey;
        private String appSecret;
        private String unionId;      // 联盟 ID（CPS 佣金归属）
        private String subUnionId;   // 子联盟 ID（渠道归因，可选）
        private int pageSize = 20;   // 每次拉取 SKU 数
        private int cacheMinutes = 10; // 标准模型缓存（7.1）

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getAppKey() {
            return appKey;
        }

        public void setAppKey(String appKey) {
            this.appKey = appKey;
        }

        public String getAppSecret() {
            return appSecret;
        }

        public void setAppSecret(String appSecret) {
            this.appSecret = appSecret;
        }

        public String getUnionId() {
            return unionId;
        }

        public void setUnionId(String unionId) {
            this.unionId = unionId;
        }

        public String getSubUnionId() {
            return subUnionId;
        }

        public void setSubUnionId(String subUnionId) {
            this.subUnionId = subUnionId;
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

    public Jd getJd() {
        return jd;
    }

    public void setJd(Jd jd) {
        this.jd = jd;
    }
}
  
