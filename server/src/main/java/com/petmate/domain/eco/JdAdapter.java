package com.petmate.domain.eco;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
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
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.petmate.config.AppProps;

/**
 * 京东联盟适配器（7.2 京东选品 + CPS 归因）：
 *
 * - jd.union.open.goods.query：按宠物档案关键词检索 SKU → 三端标准模型（7.1）
 * - jd.union.open.promotion.common.get：CPS 转链（unionId 佣金归属 + positionId=petId 归因）
 * - jd.union.open.order.row.query：CPS 订单流水拉取（下单回传闭环）
 *
 * 签名：MD5(secret + 按 key 排序 k=v + secret) 大写；超时/异常静默降级（11）；
 * 处方/药品关键词过滤（6.4 红线）；标准模型 10 分钟缓存（7.1）。
 */
@Component
public class JdAdapter {

    private static final String API_URL = "https://api.jd.com/routerjson";
    private static final String METHOD_GOODS_QUERY = "jd.union.open.goods.query";
    private static final String METHOD_PROMOTION = "jd.union.open.promotion.common.get";
    private static final String METHOD_ORDER_ROW = "jd.union.open.order.row.query";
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

    public JdAdapter(AppProps props) {
        this.props = props;
    }

    /* ================= 商品检索 ================= */

    /** 按关键词检索商品；返回空列表表示降级（调用方回落本地兜底） */
    public List<EcoModels.Product> search(String keyword) {
        AppProps.Jd jd = props.getJd();
        if (!jd.isEnabled() || isBlank(jd.getAppKey()) || isBlank(jd.getAppSecret()) || isBlank(keyword)) {
            return List.of();
        }
        Cached cached = cache.get(keyword);
        if (cached != null && LocalDateTime.now().isBefore(cached.expireAt())) {
            return cached.items();
        }
        try {
            ObjectNode req = mapper.createObjectNode();
            ObjectNode goodsReq = req.putObject("goodsReqDTO");
            goodsReq.put("keyword", keyword);
            goodsReq.put("pageIndex", 1);
            goodsReq.put("pageSize", jd.getPageSize());

            JsonNode result = callApi(METHOD_GOODS_QUERY, req);
            List<EcoModels.Product> items = mapGoods(result.path("data"));
            if (!items.isEmpty()) {
                cache.put(keyword, new Cached(
                        LocalDateTime.now().plusMinutes(jd.getCacheMinutes()), items));
            }
            return items;
        } catch (Exception e) {
            return List.of(); // 超时/签名失败/接口异常 → 熔断降级
        }
    }

    /* ================= CPS 转链 ================= */

    /**
     * SKU → CPS 促链：unionId 归佣金、positionId 传 petId 实现「宠物维度归因」（7.2）。
     * 未启用/失败返回 null，上层走搜索页兜底。
     */
    public PromoLink promote(String skuId, String positionId) {
        AppProps.Jd jd = props.getJd();
        if (!jd.isEnabled() || isBlank(jd.getUnionId()) || isBlank(skuId)) {
            return null;
        }
        try {
            ObjectNode req = mapper.createObjectNode();
            ObjectNode pc = req.putObject("promotionCodeReq");
            pc.put("materialId", "https://item.jd.com/" + skuId + ".html");
            pc.put("unionId", jd.getUnionId());
            if (!isBlank(jd.getSubUnionId())) {
                pc.put("subUnionId", jd.getSubUnionId());
            }
            if (!isBlank(positionId)) {
                pc.put("positionId", positionId); // 宠物档案维度归因
            }
            pc.put("chainType", 3); // 长链+短链

            JsonNode result = callApi(METHOD_PROMOTION, req);
            JsonNode data = result.path("data").path(0);
            String url = data.path("shortUrl").asText(data.path("url").asText(""));
            if (url.isEmpty()) {
                return null;
            }
            return new PromoLink(url,
                    data.path("shortUrl").asText(url),
                    data.path("couponInfo").path("couponList").path(0).path("link").asText(""),
                    data.path("commissionInfo").path("commissionRate").asDouble(0),
                    positionId);
        } catch (Exception e) {
            return null;
        }
    }

    /* ================= CPS 订单流水拉取（下单回传闭环） ================= */

    /**
     * 拉取订单行：联盟订单 API 无主动推送，MVP 用定时/手动拉取。
     * time 格式 yyyy-MM-dd HH:mm:ss（联盟按查询时间窗）。
     * 返回原始订单行 Map 列表；未启用/失败返回空列表。
     */
    public List<Map<String, Object>> queryOrders(String time) {
        AppProps.Jd jd = props.getJd();
        if (!jd.isEnabled() || isBlank(jd.getUnionId())) {
            return List.of();
        }
        try {
            ObjectNode req = mapper.createObjectNode();
            ObjectNode orderReq = req.putObject("orderReq");
            orderReq.put("pageIndex", 1);
            orderReq.put("pageSize", Math.min(jd.getPageSize(), 100));
            orderReq.put("time", isBlank(time)
                    ? LocalDateTime.now().minusHours(24)
                            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    : time);

            JsonNode result = callApi(METHOD_ORDER_ROW, req);
            List<Map<String, Object>> out = new ArrayList<>();
            for (JsonNode row : result.path("data").path("data")) {
                Map<String, Object> m = new HashMap<>();
                m.put("bizOrderId", row.path("orderId").asText(""));
                m.put("skuId", row.path("skuId").asText(""));
                m.put("amount", row.path("estimateCosPrice").asDouble(0)); // 预估佣金基数
                m.put("status", row.path("validCode").asText(""));         // 15=有效 16=无效
                m.put("positionId", row.path("positionId").asText(""));
                m.put("occurredAt", row.path("finishTime").asText(""));
                out.add(m);
            }
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    /* ================= 通用 routerjson 网关 ================= */

    /** 组装请求（签名/编码/超时）并返回对应 method 的 result 节点 */
    private JsonNode callApi(String method, ObjectNode bizNode) throws Exception {
        AppProps.Jd jd = props.getJd();

        Map<String, String> p = new TreeMap<>();
        p.put("method", method);
        p.put("app_key", jd.getAppKey());
        p.put("format", "json");
        p.put("v", "1.0");
        p.put("sign_method", "md5");
        p.put("360buy_param_json", mapper.writeValueAsString(bizNode));
        p.put("timestamp", LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        if (!isBlank(jd.getUnionId())) {
            p.put("unionId", jd.getUnionId());
        }
        p.put("sign", sign(p, jd.getAppSecret()));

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
        // 响应 key：method 的点转下划线 + "_responce"（京东官方拼写如此）
        return root.path(method.replace(".", "_") + "_responce").path("result");
    }

    /** 京东联盟 MD5 签名：secret + 排序后 k=v 拼接 + secret → 大写 */
    private String sign(Map<String, String> params, String secret) throws Exception {
        StringBuilder sb = new StringBuilder(secret);
        params.forEach((k, v) -> sb.append(k).append("=").append(v));
        sb.append(secret);
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
        return String.format("%032X", new BigInteger(1, digest));
    }

    /** 联盟返回 SKU → 三端标准模型（7.1） */
    private List<EcoModels.Product> mapGoods(JsonNode data) {
        List<EcoModels.Product> list = new ArrayList<>();
        for (JsonNode g : data) {
            String skuId = g.path("skuId").asText();
            String name = g.path("skuName").asText();
            if (FORBIDDEN.stream().anyMatch(name::contains)) {
                continue; // 处方/药品红线过滤
            }
            double price = g.path("priceInfo").path("price").asDouble(0);
            String image = g.path("imageInfoList").path(0).path("url").asText("");
            if (image.startsWith("http://")) {
                image = "https://" + image.substring(7); // Flutter Web 混合内容限制
            }
            String shopName = g.path("shopInfo").path("shopName").asText("京东自营");
            String category = g.path("categoryInfo").path("catLevel1Name").asText("宠物生活");
            list.add(new EcoModels.Product(
                    "jd-" + skuId,
                    name,
                    category + " · " + shopName,
                    name,
                    price, price,
                    "京东好物",
                    "",
                    image,
                    "京东联盟检索（CPS）",
                    false,
                    List.of(category, "jd"),
                    "jd"));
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
  
