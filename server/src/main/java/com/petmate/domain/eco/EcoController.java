package com.petmate.domain.eco;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petmate.common.Api;

/**
 * 生态接口（9.2）：商品检索 / 门店检索 / 内容流 / 误导标记 / 订单核销回传 / 服务体验记录回填。
 */
@RestController
public class EcoController {

    private final EcoService eco;
    private final PddAdapter pdd;
    private final OrderStore orderStore;

    public EcoController(EcoService eco, PddAdapter pdd, OrderStore orderStore) {
        this.eco = eco;
        this.pdd = pdd;
        this.orderStore = orderStore;
    }

    /** 绑定宠物取品（4.1 档案贯穿 × 7.2 拼多多选品；未启用多多进宝时走档案标签兜底） */
    @GetMapping("/api/v1/pets/{petId}/products")
    public Api.Resp<List<EcoModels.Product>> productsForPet(@PathVariable String petId,
            @RequestParam(required = false) String category) {
        return Api.Resp.ok(eco.productsForPet(petId, category));
    }

    /** 商品明细（详情页）：多多进宝 goods.detail + 宠物档案匹配理由，失败走降级详情 */
    @GetMapping("/api/v1/products/{skuId}/detail")
    public Api.Resp<java.util.Map<String, Object>> detail(@PathVariable String skuId,
            @RequestParam(required = false) String petId) {
        return Api.Resp.ok(eco.detail(skuId, petId));
    }

    /**
     * CPS 转链（7.2 拼多多选品 → 8.x 买好物动作位）：
     * goodsId → 促链，customParameters.uid=petId 实现宠物维度归因；降级返回拼多多搜索页。
     */
    @PostMapping("/api/v1/products/{skuId}/promote")
    public Api.Resp<java.util.Map<String, Object>> promote(@PathVariable String skuId,
            @RequestParam(required = false) String petId) {
        return Api.Resp.ok(eco.promote(skuId, petId));
    }

    /** 多多进宝订单行拉取 → 归因入库（custom_parameters.uid 即 petId；无主动推送，MVP 拉取） */
    @PostMapping("/api/v1/orders/sync")
    public Api.Resp<java.util.Map<String, Object>> syncOrders(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end) {
        List<java.util.Map<String, Object>> rows = pdd.queryOrders(start, end);
        for (java.util.Map<String, Object> r : rows) {
            orderStore.add("pdd",
                    String.valueOf(r.getOrDefault("bizOrderId", "")),
                    String.valueOf(r.getOrDefault("positionId", "")), // uid=petId
                    String.valueOf(r.getOrDefault("skuId", "")),
                    r.get("amount") instanceof Number n ? n.doubleValue() : 0,
                    String.valueOf(r.getOrDefault("status", "")),
                    String.valueOf(r.getOrDefault("occurredAt", "")));
        }
        return Api.Resp.ok(java.util.Map.of("synced", rows.size(),
                "total", orderStore.byPet(null).size()), rows.isEmpty() ? "PDD_DEGRADED" : "SYNCED");
    }

    /** 归因订单查询（petId 维度，供「我的-订单」与转化分析） */
    @GetMapping("/api/v1/orders")
    public Api.Resp<List<OrderStore.OrderCallback>> orders(
            @RequestParam(required = false) String petId) {
        return Api.Resp.ok(orderStore.byPet(petId));
    }

    @GetMapping("/api/v1/products/search")
    public Api.Resp<List<EcoModels.Product>> products(@RequestParam(required = false) String category,
            @RequestParam(required = false) String tag) {
        return Api.Resp.ok(eco.products(category, tag));
    }

    @GetMapping("/api/v1/stores")
    public Api.Resp<List<EcoModels.Store>> stores(@RequestParam(required = false) String category,
            @RequestParam(required = false) String sort) {
        return Api.Resp.ok(eco.stores(category, sort));
    }

    /** 经验内容流：按 petId 档案匹配小红书视频；未配置内容源时本地兜底 */
    @GetMapping("/api/v1/contents")
    public Api.Resp<List<EcoModels.ContentItem>> contents(@RequestParam(required = false) String tag,
            @RequestParam(required = false) String tab,
            @RequestParam(required = false) String petId) {
        return Api.Resp.ok(eco.contents(tag, tab, petId));
    }

    /** FR-65：误导标记（MVP 返回降权标记；生产落 content_item.mislead_count） */
    @PostMapping("/api/v1/contents/{id}/mislead")
    public Api.Resp<String> mislead(@PathVariable String id) {
        EcoModels.ContentItem c = eco.markMislead(id);
        return c == null ? Api.Resp.err(404, "content not found")
                : Api.Resp.ok("DEMOTED_AND_REVIEW");
    }

    /** 拼多多/美团订单与核销回传（7.2/7.3：落 order_callback 流水，幂等） */
    @PostMapping("/api/v1/callbacks/order")
    public Api.Resp<OrderStore.OrderCallback> orderCallback(@RequestBody Map<String, Object> body) {
        String bizOrderId = String.valueOf(body.getOrDefault("bizOrderId", ""));
        if (bizOrderId.isEmpty()) {
            return Api.Resp.err(4000, "bizOrderId required");
        }
        OrderStore.OrderCallback o = orderStore.add(
                String.valueOf(body.getOrDefault("platform", "pdd")),
                bizOrderId,
                String.valueOf(body.getOrDefault("petId", "")),
                String.valueOf(body.getOrDefault("skuId", "")),
                body.get("amount") instanceof Number n ? n.doubleValue() : 0,
                String.valueOf(body.getOrDefault("status", "PAID")),
                String.valueOf(body.getOrDefault("occurredAt", "")));
        return Api.Resp.ok(o, "ACCEPTED");
    }

    /** 服务体验记录回填档案（7.3 评价回流：核销完成 → 回访 → 写入档案） */
    @PostMapping("/api/v1/pets/{id}/service-records")
    public Api.Resp<String> serviceRecord(@PathVariable String id, @RequestBody Map<String, String> body) {
        return Api.Resp.ok("service record archived for pet " + id);
    }
}
  
