package com.petmate.domain.pet;

import com.petmate.common.Api;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 档案模块（4.1）：建档/列表/更新、疫苗本 OCR、体重录入、导出 PDF（二次确认）。
 */
@RestController
@RequestMapping("/api/v1/pets")
public class PetController {

    private final PetStore store;
    /** 导出二次确认令牌（11 安全：导出二次确认 + 审计日志） */
    private final Map<String, String> exportTokens = new ConcurrentHashMap<>();

    public PetController(PetStore store) {
        this.store = store;
    }

    public record PetUpsert(String species, String breed, String nickname, String gender,
                            String ageText, Double weight, Boolean sterilized) {
    }

    @PostMapping
    public Api.Resp<PetRepo.Pet> create(@RequestBody PetUpsert req) {
        String id = "p-" + UUID.randomUUID().toString().substring(0, 8);
        PetRepo.Pet p = new PetRepo.Pet(id, req.species(), req.breed(), req.nickname(), req.gender(),
                req.ageText(), req.weight() == null ? 0 : req.weight(),
                Boolean.TRUE.equals(req.sterilized()), 0.5,
                "猫".equals(req.species()) ? "avatar_cat" : "pet_2", List.of(), List.of());
        store.save(p);
        return Api.Resp.ok(p);
    }

    @GetMapping
    public Api.Resp<List<PetRepo.Pet>> list() {
        return Api.Resp.ok(store.all());
    }

    @GetMapping("/{id}")
    public Api.Resp<PetRepo.Pet> detail(@PathVariable String id) {
        PetRepo.Pet p = store.get(id).orElse(null);
        return p == null ? Api.Resp.err(404, "pet not found") : Api.Resp.ok(p);
    }

    @PutMapping("/{id}")
    public Api.Resp<PetRepo.Pet> update(@PathVariable String id, @RequestBody PetUpsert req) {
        PetRepo.Pet old = store.get(id).orElse(null);
        if (old == null) {
            return Api.Resp.err(404, "pet not found");
        }
        PetRepo.Pet upd = new PetRepo.Pet(old.id(),
                req.species() != null ? req.species() : old.species(),
                req.breed() != null ? req.breed() : old.breed(),
                req.nickname() != null ? req.nickname() : old.nickname(),
                req.gender() != null ? req.gender() : old.gender(),
                req.ageText() != null ? req.ageText() : old.ageText(),
                req.weight() != null ? req.weight() : old.weight(),
                req.sterilized() != null ? req.sterilized() : old.sterilized(),
                Math.min(1.0, old.completenessScore() + 0.1),
                old.avatarAsset(), old.vaccines(), old.weights());
        store.save(upd);
        return Api.Resp.ok(upd);
    }

    /** 疫苗本 OCR（4.1：MVP 模拟抽取，客户端确认页校正后入库） */
    @PostMapping("/{id}/vaccine-ocr")
    public Api.Resp<List<PetRepo.VaccineRecord>> vaccineOcr(@PathVariable String id,
                                                            @RequestBody Map<String, String> body) {
        if (store.get(id).isEmpty()) {
            return Api.Resp.err(404, "pet not found");
        }
        List<PetRepo.VaccineRecord> extracted = List.of(
                new PetRepo.VaccineRecord("ocr-" + UUID.randomUUID().toString().substring(0, 6),
                        id, "猫三联（妙三多）", "2026-12-01", "安安宠物医院", false));
        return Api.Resp.ok(extracted, "OCR_MOCK");
    }

    @PostMapping("/{id}/weights")
    public Api.Resp<PetRepo.Pet> addWeight(@PathVariable String id, @RequestBody Map<String, Object> body) {
        PetRepo.Pet old = store.get(id).orElse(null);
        if (old == null) {
            return Api.Resp.err(404, "pet not found");
        }
        double w = ((Number) body.getOrDefault("weight", 0)).doubleValue();
        String date = String.valueOf(body.getOrDefault("loggedAt", "2026-11-26"));
        List<PetRepo.WeightLog> ws = new ArrayList<>(old.weights());
        ws.add(new PetRepo.WeightLog("w-" + UUID.randomUUID().toString().substring(0, 6), id, w, date));
        PetRepo.Pet upd = new PetRepo.Pet(old.id(), old.species(), old.breed(), old.nickname(), old.gender(),
                old.ageText(), w, old.sterilized(), old.completenessScore(), old.avatarAsset(),
                old.vaccines(), List.copyOf(ws));
        store.save(upd);
        return Api.Resp.ok(upd);
    }

    /** 导出 PDF：第一次返回确认令牌（detail=EXPORT_CONFIRM_REQUIRED），携带令牌重发才真正导出 */
    @PostMapping("/{id}/export")
    public Api.Resp<Map<String, Object>> export(@PathVariable String id,
                                                @RequestBody(required = false) Map<String, String> body) {
        PetRepo.Pet p = store.get(id).orElse(null);
        if (p == null) {
            return Api.Resp.err(404, "pet not found");
        }
        if (body == null || body.get("confirmToken") == null) {
            String token = "exp-" + UUID.randomUUID().toString().substring(0, 8);
            exportTokens.put(id, token);
            return Api.Resp.ok(Map.of("requireConfirm", true, "confirmToken", token), "EXPORT_CONFIRM_REQUIRED");
        }
        String expected = exportTokens.remove(id);
        if (expected == null || !expected.equals(body.get("confirmToken"))) {
            return Api.Resp.err(4100, "confirm token invalid");
        }
        return Api.Resp.ok(Map.of(
                "requireConfirm", false,
                "url", "https://oss.petmate.demo/exports/" + id + ".pdf"));
    }
}
