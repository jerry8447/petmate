package com.petmate.domain.tracking;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petmate.common.Api;

/**
 * 埋点接收（10）：入口—交互—动作—转化四段事件，全部携带 pet_id；
 * MVP 内存队列，生产经 MQ 异步落 event_log 分区表。
 * 事件码：ai_session_start / ai_followup_round / ai_conclusion_view / content_click /
 * product_click / service_click / booking_submit / order_paid / verify_done / content_fav
 */
@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingController {

    public record Event(String eventCode, String userId, String petId, String page, Map<String, Object> params) {
    }

    private final ConcurrentLinkedQueue<Event> buffer = new ConcurrentLinkedQueue<>();

    @PostMapping("/events")
    public Api.Resp<String> accept(@RequestBody Event e) {
        buffer.add(new Event(e.eventCode(), e.userId(), e.petId(),
                e.page() == null ? "" : e.page(), e.params() == null ? Map.of() : e.params()));
        return Api.Resp.ok("accepted-" + UUID.randomUUID().toString().substring(0, 8));
    }
}
  
