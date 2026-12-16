package com.petmate.domain.eco;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petmate.config.AppProps;

/**
 * 拼多多适配器（7.2 拼多多选品，多多进宝 CPS）：
 *
 * - pdd.ddk.goods.search：按宠物档案关键词检索商品 → 三端标准模型（7.1）
 * - pdd.ddk.goods.detail：商品详情（goods_sign）→ 归一化明细
 * - pdd.ddk.goods.promotion.url.generate：CPS 转链（p_id 佣金归属 + custom_parameters.uid=petId 归因）
 * - pdd.ddk.order.list.range.get：CPS 订单流水拉取（下单回传闭环）
 *
 * 网关 https://gw-api.pinduoduo.com/api/router；
 * 签名：MD5(client_secret + 排序后 key+value 拼接 + client_secret) 大写（空值不参与）；
 * 金额单位为「分」；处方/药品关键词过滤（6.4 红线）；标准模型缓存（7.1）；
 * 超时/异常静默降级（11），由上层走本地兜底。
 */
@Component
public class PddAdapter {

    private static final String API_URL = "https://gw-api.pinduoduo.com/api/router";
    private static final String METHOD_GOODS_SEARCH = "pdd.ddk.goods.search";
    private static final String METHOD_GOODS_DETAIL = "pdd.ddk.goods.detail";
    private static final String METHOD_PROMOTION = "pdd.ddk.goods.promotion.url.generate";
    private static final String METHOD_ORDER_RANGE = "pdd.ddk.order.list.range.get";
    /** 处方/医疗红线关键词：命中即剔除（7.2 + 6.4 红线一致性） */
    private static final List<String> FORBIDDEN = List.of("处方", "药品", "兽药", "处方粮", "抑菌液药品");
    private static final DateTimeFormatter ORDER_TIME = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    /** CPS 转链结果（8.x 三动作位「买好物」跳转用） */
    public record PromoLink(String url, String shortUrl, String coupon,
            double commissionRate, String positionId) {
    }

    private final AppProps props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    /** 标准模型缓存：keyword|petId → (过期时间, 商品列表) */
    private record Cached(LocalDateTime expireAt, List<EcoModels.Product> items) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public PddAdapter(AppProps props) {
        this.props = props;
    }

    /* ================= 商品检索 ================= */

    /** 按关键词检索商品；返回空列表表示降级（调用方回落本地兜底） */
    public List<EcoModels.Product> search(String keyword, String petId) {
        AppProps.Pdd pdd = props.getPdd();
        if (!ready() || isBlank(keyword)) {
            return List.of();
        }
        String cacheKey = keyword + "|" + (petId == null ? "" : petId);
        Cached cached = cache.get(cacheKey);
        if (cached != null && LocalDateTime.now().isBefore(cached.expireAt())) {
            return cached.items();
        }
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("keyword", keyword);
            biz.put("page", "1");
            biz.put("page_size", String.valueOf(pdd.getPageSize()));
            biz.put("pid", pdd.getPid());
            biz.put("custom_parameters", customParameters(petId));
            biz.put("with_coupon", "false");
            biz.put("sort_type", "0");

            JsonNode resp = callApi(METHOD_GOODS_SEARCH, biz);
            List<EcoModels.Product> items = mapGoods(resp.path("goods_list"));
            if (!items.isEmpty()) {
                cache.put(cacheKey, new Cached(
                        LocalDateTime.now().plusMinutes(pdd.getCacheMinutes()), items));
            }
            return items;
        } catch (Exception e) {
            return List.of(); // 超时/签名失败/接口异常 → 熔断降级
        }
    }

    /* ================= 商品详情 ================= */

    /**
     * 商品明细：pdd.ddk.goods.detail（goods_sign），返回归一化 Map。
     * 未启用/异常返回 null，上层用搜索结果构造降级详情。
     */
    public Map<String, Object> detail(String goodsSign, String petId) {
        if (!ready() || isBlank(goodsSign)) {
            return null;
        }
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("goods_sign", goodsSign);
            biz.put("pid", props.getPdd().getPid());
            biz.put("custom_parameters", customParameters(petId));

            JsonNode resp = callApi(METHOD_GOODS_DETAIL, biz);
            JsonNode g = resp.path("goods_details").path(0);
            if (g.isMissingNode() || g.isNull()) {
                return null;
            }

            Map<String, Object> m = new HashMap<>();
            m.put("id", "pdd-" + goodsSign);
            m.put("goodsId", goodsSign);
            m.put("title", g.path("goods_name").asText("拼多多商品"));
            double price = g.path("min_normal_price").asLong(0) / 100.0;
            if (price <= 0) {
                price = g.path("min_group_price").asLong(0) / 100.0;
            }
            m.put("price", price);
            m.put("mallName", g.path("mall_name").asText("拼多多好店"));
            m.put("salesTip", g.path("sales_tip").asText(""));
            m.put("couponDiscount", g.path("coupon_discount").asLong(0) / 100.0);
            m.put("minOrderAmount", g.path("coupon_min_order_amount").asLong(0) / 100.0);
            m.put("desc", stripHtml(g.path("goods_desc").asText("")));

            String thumb = g.path("goods_thumbnail_url").asText("");
            List<String> gallery = new ArrayList<>();
            for (JsonNode u : g.path("goods_gallery_urls")) {
                String s = https(u.asText(""));
                if (!s.isEmpty()) {
                    gallery.add(s);
                }
            }
            if (!https(thumb).isEmpty()) {
                gallery.add(0, https(thumb));
            }
            m.put("gallery", gallery);
            m.put("imageUrl", gallery.isEmpty() ? "" : gallery.get(0));
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    private static String stripHtml(String s) {
        return s == null ? "" : s.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    }

    private static String https(String s) {
        if (s == null) {
            return "";
        }
        return s.startsWith("http://") ? "https://" + s.substring(7) : s;
    }

    /* ================= CPS 转链 ================= */

    /**
     * goods_sign → CPS 促链：p_id 归佣金、custom_parameters.uid 传 petId 实现宠物维度归因。
     * 未启用/失败返回 null，上层走搜索页兜底。
     */
    public PromoLink promote(String goodsSign, String positionId) {
        if (!ready() || isBlank(goodsSign)) {
            return null;
        }
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("goods_sign_list", mapper.writeValueAsString(List.of(goodsSign)));
            biz.put("p_id", props.getPdd().getPid());
            biz.put("custom_parameters", customParameters(positionId));
            biz.put("generate_short_url", "true");
            biz.put("generate_schema_url", "true");

            JsonNode resp = callApi(METHOD_PROMOTION, biz);
            JsonNode first = resp.path("goods_promotion_url_list").path(0);
            String url = first.path("mobile_url").asText(
                    first.path("url").asText(first.path("mobile_short_url").asText("")));
            if (url.isEmpty()) {
                url = first.path("short_url").asText("");
            }
            if (url.isEmpty()) {
                return null;
            }
            return new PromoLink(url, first.path("short_url").asText(url),
                    "", 0, positionId); // 佣金率由 order.list 回传侧计算
        } catch (Exception e) {
            return null;
        }
    }

    /* ================= CPS 订单流水拉取（下单回传闭环） ================= */

    /** 拉取订单（按更新时间窗）：多多进宝订单 API 无主动推送，MVP 定时/手动拉取。 */
    public List<Map<String, Object>> queryOrders(String startTimeSec, String endTimeSec) {
        AppProps.Pdd pdd = props.getPdd();
        if (!pdd.isEnabled() || isBlank(pdd.getClientId())) {
            return List.of();
        }
        long now = Instant.now().getEpochSecond();
        long endSec = isBlank(endTimeSec) ? now : parseLong(endTimeSec, now);
        long startSec = isBlank(startTimeSec) ? now - 24 * 3600 : parseLong(startTimeSec, now - 24 * 3600);
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("start_time", ORDER_TIME.format(Instant.ofEpochSecond(startSec)));
            biz.put("end_time", ORDER_TIME.format(Instant.ofEpochSecond(endSec)));
            biz.put("page_size", String.valueOf(Math.min(pdd.getPageSize(), 100)));

            JsonNode resp = callApi(METHOD_ORDER_RANGE, biz);
            List<Map<String, Object>> out = new ArrayList<>();
            for (JsonNode row : resp.path("order_list")) {
                Map<String, Object> m = new HashMap<>();
                m.put("bizOrderId", row.path("order_id").asText(""));
                m.put("skuId", row.path("goods_sign").asText(row.path("goods_id").asText("")));
                m.put("amount", row.path("order_amount").asLong(row.path("pay_fee").asLong(0)) / 100.0);
                m.put("status", row.path("order_status").asText(""));
                m.put("positionId", row.path("custom_parameters").path("uid").asText(""));
                m.put("occurredAt", row.path("order_create_time").asText(""));
                out.add(m);
            }
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    private static long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /* ================= 通用 router 网关 ================= */

    /** 组装请求（签名/编码/超时）并返回对应 method 的 response 节点 */
    private JsonNode callApi(String method, Map<String, String> biz) throws Exception {
        AppProps.Pdd pdd = props.getPdd();

        Map<String, String> p = new TreeMap<>();
        p.put("type", method);
        p.put("client_id", pdd.getClientId());
        if (!isBlank(pdd.getAccessToken())) {
            p.put("access_token", pdd.getAccessToken());
        }
        p.put("timestamp", String.valueOf(Instant.now().getEpochSecond()));
        p.putAll(biz);
        p.put("sign", sign(p, pdd.getClientSecret()));

        StringBuilder body = new StringBuilder();
        p.forEach((k, v) -> body.append(k).append("=").append(urlEncode(v)).append("&"));
        body.setLength(body.length() - 1);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .timeout(Duration.ofMillis(Math.max(props.getThirdPartyTimeoutMs(), 1000)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HttpResponse<String> resp = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode root = mapper.readTree(resp.body());
        if (!root.path("error_response").isMissingNode()) {
            return mapper.createObjectNode(); // 联盟业务错误 → 空结果降级
        }
        return root.path(responseKey(method));
    }

    /** 官方响应节点名与 method 名不同，按 SDK response_name 映射 */
    private static String responseKey(String method) {
        return switch (method) {
            case METHOD_GOODS_SEARCH -> "goods_search_response";
            case METHOD_GOODS_DETAIL -> "goods_detail_response";
            case METHOD_PROMOTION -> "goods_promotion_url_generate_response";
            case METHOD_ORDER_RANGE -> "order_list_get_response";
            default -> method.replace('.', '_') + "_response";
        };
    }

    /** 拼多多 MD5 签名：client_secret + 排序后 key+value 拼接 + client_secret → 大写 */
    private String sign(Map<String, String> params, String secret) throws Exception {
        StringBuilder sb = new StringBuilder(secret == null ? "" : secret);
        params.forEach((k, v) -> {
            if (v != null && !v.isEmpty()) {
                sb.append(k).append(v);
            }
        });
        sb.append(secret == null ? "" : secret);
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
        return String.format("%032X", new BigInteger(1, digest));
    }

    /** 宠物维度归因：custom_parameters.uid=petId */
    private String customParameters(String petId) throws Exception {
        String uid = isBlank(petId) ? "petmate" : petId;
        return mapper.writeValueAsString(Map.of("uid", uid));
    }

    /** 多多进宝商品 → 三端标准模型（7.1）；goodsId 已下线，使用 goods_sign */
    private List<EcoModels.Product> mapGoods(JsonNode goodsList) {
        List<EcoModels.Product> list = new ArrayList<>();
        for (JsonNode g : goodsList) {
            String goodsSign = g.path("goods_sign").asText(
                    g.path("goods_id").asText(""));
            String name = g.path("goods_name").asText();
            if (isBlank(goodsSign) || FORBIDDEN.stream().anyMatch(name::contains)) {
                continue;
            }
            double price = g.path("min_normal_price").asLong(0) / 100.0;
            if (price <= 0) {
                price = g.path("min_group_price").asLong(0) / 100.0;
            }
            if (price <= 0) {
                continue;
            }
            String image = g.path("goods_thumbnail_url").asText(
                    g.path("goods_image_url").asText(""));
            if (image.startsWith("http://")) {
                image = "https://" + image.substring(7); // Flutter Web 混合内容限制
            }
            String mallName = g.path("mall_name").asText("拼多多好店");
            list.add(new EcoModels.Product(
                    "pdd-" + goodsSign,
                    name,
                    mallName + " · " + g.path("sales_tip").asText("爆款"),
                    name,
                    price, price,
                    g.path("coupon_discount").asLong(0) > 0 ? "拼多多券后价" : "拼多多好物",
                    "",
                    image,
                    "多多进宝检索（CPS）",
                    false,
                    List.of("拼多多", "pdd"),
                    "pdd"));
        }
        return list;
    }

    private boolean ready() {
        AppProps.Pdd pdd = props.getPdd();
        return pdd.isEnabled() && !isBlank(pdd.getClientId())
                && !isBlank(pdd.getClientSecret()) && !isBlank(pdd.getPid());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
