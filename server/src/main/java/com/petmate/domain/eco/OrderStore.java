package com.petmate.domain.eco;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Service;

/**
 * CPS 订单回传流水（7.2：订单核销回传 / 归因）。
 * MVP 内存存储；生产为 order_callback 流水表（唯一键 bizOrderId+skuId 幂等）。
 */
@Service
public class OrderStore {

    public record OrderCallback(String id, String platform, String bizOrderId, String petId,
            String skuId, double amount, String status, String occurredAt) {
    }

    private final List<OrderCallback> orders = new CopyOnWriteArrayList<>();

    /** 回传入库（幂等：bizOrderId+skuId 已存在则更新状态） */
    public synchronized OrderCallback add(String platform, String bizOrderId, String petId,
            String skuId, double amount, String status, String occurredAt) {
        OrderCallback exist = orders.stream()
                .filter(o -> o.bizOrderId().equals(bizOrderId) && o.skuId().equals(skuId))
                .findFirst().orElse(null);
        if (exist != null) {
            OrderCallback upd = new OrderCallback(exist.id(), exist.platform(), exist.bizOrderId(),
                    petId.isEmpty() ? exist.petId() : petId, exist.skuId(), amount,
                    status.isEmpty() ? exist.status() : status,
                    occurredAt.isEmpty() ? exist.occurredAt() : occurredAt);
            orders.set(orders.indexOf(exist), upd);
            return upd;
        }
        OrderCallback o = new OrderCallback(
                "oc-" + UUID.randomUUID().toString().substring(0, 8),
                platform, bizOrderId, petId, skuId, amount, status,
                occurredAt.isEmpty()
                        ? LocalDateTime.now().toString().substring(0, 19)
                        : occurredAt);
        orders.add(o);
        return o;
    }

    /** 按宠物查归因订单；petId 为空返回全部 */
    public List<OrderCallback> byPet(String petId) {
        return orders.stream()
                .filter(o -> petId == null || petId.isEmpty() || o.petId().equals(petId))
                .toList();
    }
}
  
