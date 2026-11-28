package com.petmate.domain.reminder;

import com.petmate.common.Api;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 提醒与打卡模块（4.2）：提醒计划管理、每日打卡、
 * 趋势预警触发器：连续 3 天食欲下降 → 轻量自查引导（detail=APPETITE_TREND_ALERT）。
 */
@RestController
public class ReminderController {

    public record Reminder(String id, String petId, String type, String title, String planDate, String status) {
    }

    public record Checkin(String id, String petId, String date, String appetite,
                          String spirit, String stool, boolean walkDone) {
    }

    private final Map<String, List<Reminder>> reminders = new ConcurrentHashMap<>();
    private final Map<String, List<Checkin>> checkins = new ConcurrentHashMap<>();

    public ReminderController() {
        List<Reminder> seed = new ArrayList<>();
        seed.add(new Reminder("r-1", "p-001", "vaccine", "猫三联年度加强", "2026-12-01", "pending"));
        seed.add(new Reminder("r-2", "p-001", "deworm", "体外驱虫（大宠爱）", "2026-11-20", "pending"));
        seed.add(new Reminder("r-3", "p-001", "checkup", "常规体检", "2027-01-15", "pending"));
        seed.add(new Reminder("r-4", "p-001", "groom", "洗护美容", "2026-12-10", "pending"));
        seed.add(new Reminder("r-5", "p-002", "vaccine", "犬四联加强", "2026-12-15", "pending"));
        reminders.put("p-001", seed);
        List<Checkin> cs = new ArrayList<>();
        cs.add(new Checkin("c-1", "p-001", "2026-11-24", "正常", "活泼", "正常", true));
        cs.add(new Checkin("c-2", "p-001", "2026-11-25", "下降", "一般", "偏软", false));
        cs.add(new Checkin("c-3", "p-001", "2026-11-26", "下降", "萎靡", "偏软", false));
        checkins.put("p-001", cs);
    }

    @GetMapping("/api/v1/reminders")
    public Api.Resp<List<Reminder>> list(@RequestParam String petId) {
        return Api.Resp.ok(reminders.getOrDefault(petId, List.of()));
    }

    public record ReminderUpsert(String type, String title, String planDate) {
    }

    @PostMapping("/api/v1/reminders")
    public Api.Resp<Reminder> create(@RequestParam String petId, @RequestBody ReminderUpsert req) {
        Reminder r = new Reminder("r-" + UUID.randomUUID().toString().substring(0, 6),
                petId, req.type(), req.title(), req.planDate(), "pending");
        reminders.computeIfAbsent(petId, k -> new ArrayList<>()).add(r);
        return Api.Resp.ok(r);
    }

    @PutMapping("/api/v1/reminders/{id}")
    public Api.Resp<String> done(@PathVariable String id, @RequestParam String petId) {
        List<Reminder> list = reminders.get(petId);
        if (list == null) {
            return Api.Resp.err(404, "pet not found");
        }
        for (int i = 0; i < list.size(); i++) {
            Reminder r = list.get(i);
            if (r.id().equals(id)) {
                list.set(i, new Reminder(r.id(), r.petId(), r.type(), r.title(), r.planDate(), "done"));
            }
        }
        return Api.Resp.ok("done");
    }

    public record CheckinReq(String date, String appetite, String spirit, String stool, Boolean walkDone) {
    }

    @PostMapping("/api/v1/checkins")
    public Api.Resp<String> checkin(@RequestParam String petId, @RequestBody CheckinReq req) {
        Checkin c = new Checkin("c-" + UUID.randomUUID().toString().substring(0, 6), petId,
                req.date() == null ? "2026-11-26" : req.date(),
                req.appetite() == null ? "正常" : req.appetite(),
                req.spirit() == null ? "活泼" : req.spirit(),
                req.stool() == null ? "正常" : req.stool(),
                Boolean.TRUE.equals(req.walkDone()));
        checkins.computeIfAbsent(petId, k -> new ArrayList<>()).add(c);
        boolean alert = appetiteTrendAlert(petId);
        return alert ? Api.Resp.ok("ok", "APPETITE_TREND_ALERT") : Api.Resp.ok("ok");
    }

    @GetMapping("/api/v1/checkins")
    public Api.Resp<List<Checkin>> history(@RequestParam String petId) {
        return Api.Resp.ok(checkins.getOrDefault(petId, List.of()));
    }

    /** 趋势预警：最近 3 条打卡食欲均为下降/不吃（4.2 关键链路） */
    private boolean appetiteTrendAlert(String petId) {
        List<Checkin> recent = checkins.get(petId);
        if (recent == null || recent.size() < 3) {
            return false;
        }
        List<Checkin> last3 = recent.subList(recent.size() - 3, recent.size());
        return last3.stream().allMatch(c -> c.appetite().contains("下降") || c.appetite().contains("不吃"));
    }
}
