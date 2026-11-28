package com.petmate.domain.pet;

import java.util.List;

/** 宠物档案（5：pet 表关键字段；MVP 内存存储，生产为 MySQL + 字段级 AES） */
public final class PetRepo {

    public record VaccineRecord(String id, String petId, String vaccineName, String vaccinateDate,
                                String org, boolean verified) {
    }

    public record WeightLog(String id, String petId, double weight, String loggedAt) {
    }

    public record Pet(
            String id,
            String species,      // 犬/猫
            String breed,        // 品种名（对接品种字典）
            String nickname,
            String gender,
            String ageText,      // 生日/估算年龄
            double weight,
            boolean sterilized,
            double completenessScore, // 档案完整度（4.1：8 字段加权）
            String avatarAsset,  // 客户端本地素材名（与原型一致）
            List<VaccineRecord> vaccines,
            List<WeightLog> weights) {

        public Pet withWeights(List<WeightLog> ws) {
            return new Pet(id, species, breed, nickname, gender, ageText, weight,
                    sterilized, completenessScore, avatarAsset, vaccines, ws);
        }
    }

    public static final List<Pet> SEED = List.of(
            new Pet("p-001", "猫", "布偶猫", "糖糖", "母", "2岁", 4.1, true, 0.85, "avatar_cat",
                    List.of(new VaccineRecord("v-1", "p-001", "猫三联（年度加强）", "2026-12-01", "安安宠物医院", true),
                            new VaccineRecord("v-2", "p-001", "体外驱虫", "2026-11-20", "家", true)),
                    List.of(new WeightLog("w-1", "p-001", 3.9, "2026-09-01"),
                            new WeightLog("w-2", "p-001", 4.0, "2026-10-01"),
                            new WeightLog("w-3", "p-001", 4.1, "2026-11-01"))),
            new Pet("p-002", "犬", "金毛寻回犬", "豆豆", "公", "3岁", 28.5, true, 0.60, "pet_2",
                    List.of(), List.of(new WeightLog("w-4", "p-002", 28.5, "2026-11-01"))));

    private PetRepo() {
    }
}
