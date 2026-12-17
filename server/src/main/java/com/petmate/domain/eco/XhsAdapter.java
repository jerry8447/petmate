package com.petmate.domain.eco;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petmate.config.AppProps;

/**
 * 小红书内容适配器（7.4 经验）：按宠物档案关键词检索视频笔记 → 三端标准 ContentItem。
 *
 * 说明：小红书官方开放平台主要覆盖商家经营能力，公开笔记检索通常使用第三方数据接口；
 * 本适配器只依赖 OpenAI 风格的 Bearer API Key + HTTP GET，具体接口地址由 app.xhs 配置提供。
 * 未启用/失败/空结果返回空列表，由 EcoService 回落本地种子内容（11 可降级）。
 */
@Component
public class XhsAdapter {

    private final AppProps props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private record Cached(LocalDateTime expireAt, List<EcoModels.ContentItem> items) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public XhsAdapter(AppProps props) {
        this.props = props;
    }

    /** 按宠物档案关键词检索视频；空列表表示降级 */
    public List<EcoModels.ContentItem> search(String keyword, String petId) {
        AppProps.Xhs cfg = props.getXhs();
        if (!ready() || keyword == null || keyword.isBlank()) {
            return List.of();
        }
        String cacheKey = keyword + "|" + (petId == null ? "" : petId);
        Cached cached = cache.get(cacheKey);
        if (cached != null && LocalDateTime.now().isBefore(cached.expireAt())) {
            return cached.items();
        }
        try {
            String q = enc(keyword);
            String uid = enc(petId == null ? "" : petId);
            String base = cfg.getBaseUrl().replaceAll("/+$", "");
            String path = cfg.getSearchPath().startsWith("/") ? cfg.getSearchPath() : "/" + cfg.getSearchPath();
            URI uri = URI.create(base + path
                    + "?keyword=" + q + "&q=" + q
                    + "&page=1&page_size=" + cfg.getPageSize()
                    + "&note_type=video&uid=" + uid);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofMillis(Math.max(props.getThirdPartyTimeoutMs(), 1000)))
                    .header("Authorization", "Bearer " + cfg.getApiKey())
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return List.of();
            }
            JsonNode root = mapper.readTree(resp.body());
            if (root.path("code").asInt(0) >= 1000) {
                return List.of();
            }
            JsonNode arr = firstArray(root);
            List<EcoModels.ContentItem> items = mapItems(arr, keyword);
            if (!items.isEmpty()) {
                cache.put(cacheKey, new Cached(
                        LocalDateTime.now().plusMinutes(cfg.getCacheMinutes()), items));
            }
            return items;
        } catch (Exception e) {
            return List.of(); // 超时/鉴权/格式异常 → 降级
        }
    }

    private boolean ready() {
        AppProps.Xhs cfg = props.getXhs();
        return cfg != null && cfg.isEnabled()
                && cfg.getApiKey() != null && !cfg.getApiKey().isBlank()
                && cfg.getBaseUrl() != null && !cfg.getBaseUrl().isBlank();
    }

    private JsonNode firstArray(JsonNode root) {
        for (String p : new String[]{"data.items", "data.notes", "data.list", "items", "notes", "list"}) {
            JsonNode n = at(root, p);
            if (n != null && n.isArray()) {
                return n;
            }
        }
        return mapper.createArrayNode();
    }

    private List<EcoModels.ContentItem> mapItems(JsonNode arr, String keyword) {
        List<EcoModels.ContentItem> out = new ArrayList<>();
        for (JsonNode n : arr) {
            String id = firstText(n, "note_id", "id", "noteId");
            if (id.isBlank()) {
                continue;
            }
            String videoUrl = https(firstText(n, "video_url", "video.url", "media.video.url", "video"));
            boolean videoNote = looksVideo(n) || !videoUrl.isEmpty();
            if (!videoNote) {
                continue; // 经验模块只取视频笔记
            }
            String title = clip(firstText(n, "title", "name", "desc", "content"), 80);
            if (title.isBlank()) {
                title = "小红书养宠视频";
            }
            String noteUrl = firstText(n, "note_url", "share_url", "url", "link");
            if (noteUrl.isBlank()) {
                noteUrl = "https://www.xiaohongshu.com/explore/" + id;
            }
            String cover = https(firstText(n, "cover_url", "cover.url", "cover", "image",
                    "images.0", "image_list.0", "thumbnail"));
            String author = firstText(n, "author.nickname", "user.nickname", "nickname",
                    "author.name", "author");
            if (author.isBlank()) {
                author = "小红书用户";
            }
            int likes = firstInt(n, 0, "liked_count", "likes", "like_count",
                    "interact_info.liked_count", "interactInfo.liked_count");
            int duration = firstInt(n, 0, "duration", "duration_sec", "video.duration");
            List<String> tags = tags(n);
            out.add(new EcoModels.ContentItem(
                    "xhs-" + id,
                    title,
                    "小红书视频",
                    author,
                    likes,
                    tags,
                    "content_1",
                    "xhs_video",
                    cover,
                    videoUrl,
                    https(noteUrl),
                    "基于宠物档案关键词：" + keyword,
                    duration));
            if (out.size() >= props.getXhs().getPageSize()) {
                break;
            }
        }
        return out;
    }

    private boolean looksVideo(JsonNode n) {
        String type = firstText(n, "type", "note_type", "media_type").toLowerCase();
        return type.contains("video") || !n.path("video").isMissingNode()
                || !n.path("media").path("video").isMissingNode();
    }

    private List<String> tags(JsonNode n) {
        List<String> out = new ArrayList<>();
        JsonNode arr = at(n, "tags");
        if (arr == null || !arr.isArray()) {
            arr = at(n, "tag_list");
        }
        if (arr != null && arr.isArray()) {
            for (JsonNode t : arr) {
                String s = t.isTextual() ? t.asText()
                        : t.path("name").asText(t.path("tag").asText(""));
                if (!s.isBlank()) {
                    out.add(s.replace("#", "").trim());
                }
                if (out.size() >= 3) {
                    break;
                }
            }
        }
        if (out.isEmpty()) {
            String desc = firstText(n, "desc", "content", "title");
            for (String part : desc.split("[#\\s]+")) {
                if (!part.isBlank()) {
                    out.add(part);
                }
                if (out.size() >= 3) {
                    break;
                }
            }
        }
        return out;
    }

    private static JsonNode at(JsonNode node, String path) {
        JsonNode cur = node;
        for (String part : path.split("\\.")) {
            if (cur == null) {
                return null;
            }
            if (part.matches("\\d+")) {
                cur = cur.path(Integer.parseInt(part));
            } else {
                cur = cur.path(part);
            }
        }
        return cur.isMissingNode() ? null : cur;
    }

    private static String firstText(JsonNode node, String... paths) {
        for (String p : paths) {
            JsonNode n = at(node, p);
            if (n != null && !n.isNull() && !n.asText("").isBlank()) {
                return n.asText("").trim();
            }
        }
        return "";
    }

    private static int firstInt(JsonNode node, int fallback, String... paths) {
        for (String p : paths) {
            JsonNode n = at(node, p);
            if (n != null && n.isNumber()) {
                return n.asInt();
            }
        }
        return fallback;
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String https(String s) {
        if (s == null || s.isBlank()) {
            return "";
        }
        return s.startsWith("http://") ? "https://" + s.substring(7) : s;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
