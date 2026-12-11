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
 * - pdd.ddk.goods.promotion.url.generate：CPS 转链（pid 佣金归属 + customParameters.uid=petId 归因）
 * - pdd.ddk.order.list.range.get：CPS 订单流水拉取（下单回传闭环）
 *
 * 网关 https://gw-api.pinduoduo.com/api/router；
 * 签名：MD5(client_secret + 按 key 排序 k=v 拼接 + client_secret) 大写（空值不参与）；
 * 金额单位为「分」；处方/药品关键词过滤（6.4 红线）；标准模型 10 分钟缓存（7.1）；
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

    /** CPS 转链结果（8.x 三动作位「买好物」跳转用） */
    public record PromoLink(String url, String shortUrl, String coupon,
            double commissionRate, String positionId) {
    }

    private final AppProps props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    /** 标准模型缓存：keyword → (过期时间, 商品列表) */
    private record Cached(LocalDateTime expireAt, List<EcoModels.Product> items) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public PddAdapter(AppProps props) {
        this.props = props;
    }

    /* ================= 商品检索 ================= */

    /** 按关键词检索商品；返回空列表表示降级（调用方回落本地兜底） */
    public List<EcoModels.Product> search(String keyword) {
        AppProps.Pdd pdd = props.getPdd();
        if (!pdd.isEnabled() || isBlank(pdd.getClientId()) || isBlank(pdd.getClientSecret()) || isBlank(keyword)) {
            return List.of();
        }
        Cached cached = cache.get(keyword);
        if (cached != null && LocalDateTime.now().isBefore(cached.expireAt())) {
            return cached.items();
        }
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("goodsSearchReq", mapper.writeValueAsString(Map.of(
                    "keyword", keyword,
                    "pageNumber", 1,
                    "pageSize", pdd.getPageSize())));
            JsonNode resp = callApi(METHOD_GOODS_SEARCH, biz);
            List<EcoModels.Product> items = mapGoods(resp.path("goods_list"));
            if (!items.isEmpty()) {
                cache.put(keyword, new Cached(
                        LocalDateTime.now().plusMinutes(pdd.getCacheMinutes()), items));
            }
            return items;
        } catch (Exception e) {
            return List.of(); // 超时/签名失败/接口异常 → 熔断降级
        }
    }

    /* ================= 商品详情 ================= */

    /**
     * 商品明细：pdd.ddk.goods.detail，返回归一化 Map（标题/价格/券/销量/店铺/图集/详情）。
     * 未启用/异常返回 null，上层用搜索结果构造降级详情。
     */
    public Map<String, Object> detail(String goodsId) {
        AppProps.Pdd pdd = props.getPdd();
        if (!pdd.isEnabled() || isBlank(pdd.getClientId()) || isBlank(goodsId)) {
            return null;
        }
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("goodsIdList", mapper.writeValueAsString(List.of(Long.parseLong(goodsId))));
            JsonNode resp = callApi(METHOD_GOODS_DETAIL, biz);
            JsonNode g = resp.path("goods_details").path(0);
            if (g.isMissingNode() || g.isNull()) {
                return null;
            }

            Map<String, Object> m = new HashMap<>();
            m.put("id", "pdd-" + goodsId);
            m.put("goodsId", goodsId);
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
     * goodsId → CPS 促链：pid 归佣金、customParameters.uid 传 petId 实现「宠物维度归因」（7.2）。
     * 未启用/失败返回 null，上层走搜索页兜底。
     */
    public PromoLink promote(String goodsId, String positionId) {
        AppProps.Pdd pdd = props.getPdd();
        if (!pdd.isEnabled() || isBlank(pdd.getPid()) || isBlank(goodsId)) {
            return null;
        }
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("goodsIdList", mapper.writeValueAsString(List.of(Long.parseLong(goodsId))));
            biz.put("p_id", pdd.getPid());
            if (!isBlank(positionId)) {
                biz.put("customParameters", mapper.writeValueAsString(Map.of("uid", positionId)));
            }
            biz.put("generateShortUrl", "true");
            biz.put("generateMobileUrl", "true");

            JsonNode resp = callApi(METHOD_PROMOTION, biz);
            JsonNode first = resp.path("url_list").path(0);
            String url = first.path("short_url").asText(first.path("url").asText(""));
            if (url.isEmpty()) {
                return null;
            }
            return new PromoLink(url, first.path("short_url").asText(url),
                    "", 0, positionId); // 佣金率由 order.list 回传侧计算
        } catch (NumberFormatException e) {
            return null; // 非 pdd-<goodsId> 形态（本地兜底 id）不转链
        } catch (Exception e) {
            return null;
        }
    }

    /* ================= CPS 订单流水拉取（下单回传闭环） ================= */

    /**
     * 拉取订单（按更新时间窗）：多多进宝订单 API 无主动推送，MVP 定时/手动拉取。
     * 返回归一化订单 Map 列表；未启用/失败返回空列表。
     */
    public List<Map<String, Object>> queryOrders(String startTimeSec, String endTimeSec) {
        AppProps.Pdd pdd = props.getPdd();
        if (!pdd.isEnabled() || isBlank(pdd.getClientId())) {
            return List.of();
        }
        long now = Instant.now().getEpochSecond();
        String end = isBlank(endTimeSec) ? String.valueOf(now) : endTimeSec;
        String start = isBlank(startTimeSec) ? String.valueOf(now - 24 * 3600) : startTimeSec;
        try {
            Map<String, String> biz = new TreeMap<>();
            biz.put("start_update_time", start);
            biz.put("end_update_time", end);
            biz.put("page", "1");
            biz.put("size", String.valueOf(Math.min(pdd.getPageSize(), 100)));

            JsonNode resp = callApi(METHOD_ORDER_RANGE, biz);
            List<Map<String, Object>> out = new ArrayList<>();
            for (JsonNode row : resp.path("order_list")) {
                Map<String, Object> m = new HashMap<>();
                m.put("bizOrderId", row.path("order_id").asText(""));
                m.put("skuId", String.valueOf(row.path("goods_id").asLong(0)));
                m.put("amount", row.path("pay_fee").asLong(0) / 100.0); // 分 → 元
                m.put("status", row.path("order_status").asText(""));   // 1=已支付 5=已完成
                m.put("positionId", row.path("custom_parameters").path("uid").asText("")); // uid=petId
                m.put("occurredAt", Instant.ofEpochSecond(row.path("order_create_time").asLong(0)).toString());
                out.add(m);
            }
            return out;
        } catch (Exception e) {
            return List.of();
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
            return mapper.createObjectNode(); // 联盟业务错误（如未授权/限流）→ 空结果降级
        }
        // 响应 key：method 的点转下划线 + "_response"，如 pdd.ddk.goods.search → pdd_ddk_goods_search_response
        return root.path(method.replace('.', '_') + "_response");
    }

    /** 拼多多 MD5 签名：client_secret + 排序后 k=v 拼接 + client_secret → 大写（空值剔除） */
    private String sign(Map<String, String> params, String secret) throws Exception {
        StringBuilder sb = new StringBuilder(secret);
        params.forEach((k, v) -> {
            if (v != null && !v.isEmpty()) {
                sb.append(k).append("=").append(v);
            }
        });
        sb.append(secret);
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
        return String.format("%032X", new BigInteger(1, digest));
    }

    /** 多多进宝商品 → 三端标准模型（7.1） */
    private List<EcoModels.Product> mapGoods(JsonNode goodsList) {
        List<EcoModels.Product> list = new ArrayList<>();
        for (JsonNode g : goodsList) {
            long goodsId = g.path("goods_id").asLong(0);
            String name = g.path("goods_name").asText();
            if (FORBIDDEN.stream().anyMatch(name::contains)) {
                continue; // 处方/药品红线过滤
            }
            double price = g.path("min_normal_price").asLong(0) / 100.0; // 分 → 元
            if (price <= 0) {
                price = g.path("min_group_price").asLong(0) / 100.0;
            }
            if (price <= 0) {
                continue;
            }
            String image = g.path("goods_thumbnail_url").asText(
                    g.path("thumb_url").asText(""));
            if (image.startsWith("http://")) {
                image = "https://" + image.substring(7); // Flutter Web 混合内容限制
            }
            String mallName = g.path("mall_name").asText("拼多多好店");
            list.add(new EcoModels.Product(
                    "pdd-" + goodsId,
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

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
  
