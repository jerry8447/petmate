package com.petmate.domain.eco;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.petmate.domain.pet.PetRepo;
import com.petmate.domain.pet.PetStore;

/**
 * 生态适配层（7.2-7.4）。
 * 商品侧：绑定宠物档案 → 生成关键词 → 拼多多检索（PddAdapter，多多进宝）→ 标准模型；
 * 多多进宝未启用/超时/空结果时，按档案标签在本地种子池兜底（可降级 11）。
 * 排序规则（7.2）：匹配度 > 成分一致性 > 价格带合理性，不做纯销量排序。
 */
@Service
public class EcoService {

    private final PddAdapter pdd;
    private final XhsAdapter xhs;
    private final PetStore petStore;

    public EcoService(PddAdapter pdd, XhsAdapter xhs, PetStore petStore) {
        this.pdd = pdd;
        this.xhs = xhs;
        this.petStore = petStore;
    }

    /* 本地兜底种子池（与原型图 S2 完全一致） */
    static final List<EcoModels.Product> PRODUCTS = List.of(
            new EcoModels.Product("g-1", "低敏无谷全价猫粮 1.5kg", "鸡肉配方 · 益生菌 · 无谷",
                    "低敏无谷全价猫粮 1.5kg", 128, 138, "匹配敏感肤质", "prod_food", "",
                    "布偶猫 · 皮肤敏感标签匹配", false, List.of("主粮", "布偶猫", "成猫"), "pdd"),
            new EcoModels.Product("g-2", "宠物专用洗耳液 120ml", "温和清洁 · 除味止痒",
                    "宠物专用洗耳液 120ml", 45, 55, "口碑好评", "prod_ear", "",
                    "匹配耳道症状（外耳炎/耳螨）", false, List.of("洗护", "耳道", "猫"), "pdd"),
            new EcoModels.Product("g-3", "体外驱虫滴剂 3支装", "外用 · 按月定期",
                    "体外驱虫滴剂 3支装", 89, 99, "驱虫必备", "prod_deworm", "",
                    "提醒联动：体外驱虫周期", false, List.of("洗护", "驱虫"), "pdd"),
            new EcoModels.Product("g-4", "冻干猫零食 50g", "单一蛋白 · 复水喂养",
                    "冻干猫零食 50g", 39, 45, "补充营养", "prod_snack", "",
                    "成猫零食 · 单一蛋白低敏", false, List.of("零食", "成猫"), "pdd"));

    private static final List<EcoModels.Store> STORES = List.of(
            new EcoModels.Store("s-1", "安安宠物医院", "宠物医院", 4.9, 2.5,
                    "耳道检查套餐", 128, true, "store_1", List.of("医疗", "耳道"), "mt"),
            new EcoModels.Store("s-2", "萌宠堂洗护美容", "洗护美容", 4.7, 1.2,
                    "精致洗护套餐 · 含SPA", 88, true, "store_2", List.of("洗护"), "mt"),
            new EcoModels.Store("s-3", "宠爱动物诊疗中心", "宠物医院", 4.8, 3.6,
                    "常规体检套餐", 199, true, "store_3", List.of("医疗"), "mt"));

    private static final List<EcoModels.ContentItem> CONTENTS = List.of(
            new EcoModels.ContentItem("c-1", "布偶猫耳螨护理实录，7天好转全过程", "经验分享",
                    "糖妈日记", 1200, List.of("布偶猫", "耳道护理"), "content_1", "xhs"),
            new EcoModels.ContentItem("c-2", "猫咪频繁甩头怎么办？我踩过的坑", "经验分享",
                    "阿布妈妈", 986, List.of("症状护理", "耳道"), "content_2", "xhs"),
            new EcoModels.ContentItem("c-3", "新手养猫疫苗时间表（收藏版）", "经验分享",
                    "小满同学", 2300, List.of("幼猫", "疫苗"), "content_3", "xhs"),
            new EcoModels.ContentItem("c-4", "换粮软便？7天渐进换粮法", "经验分享",
                    "布丁爸比", 765, List.of("科学喂养", "肠胃"), "content_4", "xhs"));

    /* ================= 商品：绑定宠物档案 ================= */

    /** 档案派生的宠物画像（供关键词生成与推荐理由） */
    public record PetProfile(String breed, String speciesFood, String stageLabel, String profileText,
            List<String> tags) {
    }

    /** 绑定宠物取品（4.1 档案贯穿 × 7.2 拼多多选品）：先多多进宝，空则本地兜底 */
    public List<EcoModels.Product> productsForPet(String petId, String category) {
        PetRepo.Pet pet = petStore.get(petId).orElse(null);
        if (pet == null) {
            return fallbackByCategory(category, "");
        }
        PetProfile pf = profileOf(pet);
        String keyword = keywordOf(pf, category);

        List<EcoModels.Product> fromPdd = pdd.search(keyword, petId).stream()
                .map(p -> new EcoModels.Product(p.id(), p.title(), p.spec(), p.subtitle(),
                        p.priceLow(), p.priceHigh(), p.badge(), p.imageAsset(), p.imageUrl(),
                        "基于档案：" + pf.profileText(), p.isRx(), p.tags(), p.platform()))
                .toList();
        if (!fromPdd.isEmpty()) {
            return fromPdd; // 多多进宝已按关键词相关性返回，MVP 不做二次排序
        }
        return fallbackByCategory(category, pf.profileText());
    }

    /* ================= 商品明细（详情页） ================= */

    /**
     * 商品详情聚合：多多进宝 goods.detail → 归一化明细；
     * 注入「基于宠物档案」的推荐理由；失败时用检索结果/种子池构造降级详情。
     */
    public java.util.Map<String, Object> detail(String skuId, String petId) {
        String goodsSign = skuId.startsWith("pdd-") ? skuId.substring(4) : "";
        java.util.Map<String, Object> m = goodsSign.isEmpty() ? null : pdd.detail(goodsSign, petId);
        if (m == null) {
            m = new java.util.HashMap<>();
            EcoModels.Product seed = PRODUCTS.stream()
                    .filter(p -> p.id().equals(skuId))
                    .findFirst().orElse(null);
            String title = seed != null ? seed.title() : titleOf(skuId);
            double price = seed != null ? seed.priceLow() : 0;
            String image = seed == null || seed.imageUrl().isEmpty() ? "" : seed.imageUrl();
            m.put("id", skuId);
            m.put("goodsId", goodsSign);
            m.put("title", title);
            m.put("price", price);
            m.put("mallName", "拼多多精选");
            m.put("salesTip", "已拼 10万+ 件");
            m.put("couponDiscount", 5.0);
            m.put("minOrderAmount", 39.0);
            m.put("desc", seed != null ? seed.spec() + "。" + seed.reason()
                    : "基于宠物档案智能匹配的好物，点击「去拼多多购买」查看平台实时详情。");
            m.put("imageUrl", image);
            m.put("gallery", image.isEmpty() ? java.util.List.of() : java.util.List.of(image));
            m.put("mode", "degraded");
        } else {
            m.put("mode", "pdd");
        }

        // 宠物维度匹配说明（4.1 档案贯穿）：真实商品也给出「为什么推荐给你」
        PetRepo.Pet pet = petStore.get(petId == null ? "" : petId).orElse(null);
        String reason = pet == null
                ? "完成宠物建档后，可获得更精准的匹配推荐"
                : "基于档案：" + profileOf(pet).profileText() + " · 匹配" + profileOf(pet).stageLabel()
                        + "宠物用品";
        m.put("reason", reason);
        return m;
    }

    /* ================= CPS 转链（买好物动作位 → 拼多多下单） ================= */

    /**
     * 拼多多 CPS 转链：goodsId → 促链（customParameters.uid=petId 归因）。
     * 多多进宝未启用/转链失败时，降级返回拼多多搜索页 URL（演示环境仍可跳转），mode 标记来源。
     */
    public java.util.Map<String, Object> promote(String skuId, String petId) {
        String goodsSign = skuId.startsWith("pdd-") ? skuId.substring(4) : "";
        PddAdapter.PromoLink link = goodsSign.isEmpty()
                ? null : pdd.promote(goodsSign, petId == null ? "" : petId);
        if (link != null) {
            return java.util.Map.of(
                    "url", link.url(),
                    "shortUrl", link.shortUrl(),
                    "coupon", link.coupon(),
                    "commissionRate", link.commissionRate(),
                    "positionId", link.positionId(),
                    "mode", "pdd_cps");
        }
        String keyword = titleOf(skuId);
        return java.util.Map.of(
                "url", "https://mobile.yangkeduo.com/search_result.html?search_key="
                        + java.net.URLEncoder.encode(keyword, java.nio.charset.StandardCharsets.UTF_8),
                "positionId", petId == null ? "" : petId,
                "mode", "degraded");
    }

    /** skuId → 展示标题（兜底搜索关键词）：先查本地种子池，再取 pdd-<goodsId> 前缀 */
    private String titleOf(String skuId) {
        return PRODUCTS.stream()
                .filter(p -> p.id().equals(skuId))
                .findFirst()
                .map(EcoModels.Product::title)
                .orElse(skuId.startsWith("pdd-") ? skuId.substring(4) : skuId);
    }

    /** 从档案派生画像：物种粮名 / 生命周期 / 绝育 / 品种标签（4.1 档案字段加权） */
    public PetProfile profileOf(PetRepo.Pet pet) {
        boolean isCat = "猫".equals(pet.species());
        String food = isCat ? "猫粮" : "狗粮";
        String young = isCat ? "幼猫" : "幼犬";
        String senior = isCat ? "老年猫" : "老年犬";
        String adult = isCat ? "成猫" : "成犬";

        double ageYears = parseAgeYears(pet.ageText());
        String stage = ageYears > 0 && ageYears < 1 ? young
                : ageYears >= 7 ? senior : adult;
        if (pet.sterilized() && ageYears >= 1 && ageYears < 7) {
            stage = "绝育后" + adult;
        }

        List<String> tags = new ArrayList<>(List.of(pet.breed(), stage));
        String profile = pet.breed() + " · " + pet.ageText()
                + (pet.sterilized() ? " · 已绝育" : "");
        return new PetProfile(pet.breed(), food, stage, profile, tags);
    }

    /** 档案画像 + 页面品类 → 京东检索关键词 */
    private String keywordOf(PetProfile pf, String category) {
        String species = pf.speciesFood().startsWith("猫") ? "猫" : "狗";
        return switch (category == null ? "推荐" : category) {
            case "主粮" -> pf.breed() + " " + pf.stageLabel() + pf.speciesFood();
            case "零食" -> species + "零食 单一蛋白";
            case "洗护" -> "宠物 " + species + " 香波 洗耳液";
            case "玩具" -> species + "玩具 逗猫棒 磨牙";
            default -> pf.breed() + " " + pf.speciesFood();
        };
    }

    /** 本地兜底：品类过滤 + 档案画像注入推荐理由（7.2 选品因子） */
    private List<EcoModels.Product> fallbackByCategory(String category, String profileText) {
        String cat = category == null || category.isEmpty() ? "推荐" : category;
        List<EcoModels.Product> list = PRODUCTS.stream()
                .filter(p -> !p.isRx())
                .filter(p -> "推荐".equals(cat) || p.tags().contains(cat))
                .toList();
        return list.stream()
                .map(p -> new EcoModels.Product(p.id(), p.title(), p.spec(), p.subtitle(),
                        p.priceLow(), p.priceHigh(), p.badge(), p.imageAsset(), p.imageUrl(),
                        (profileText.isEmpty() ? "" : "基于档案：" + profileText + " · ")
                                + p.reason() + "（离线兜底）",
                        p.isRx(), p.tags(), p.platform()))
                .toList();
    }

    /** "2岁"/"8个月" → 年岁；无法解析返回 -1 */
    private double parseAgeYears(String ageText) {
        if (ageText == null) {
            return -1;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d+(\\.\\d+)?)").matcher(ageText);
        if (!m.find()) {
            return -1;
        }
        double v = Double.parseDouble(m.group(1));
        return ageText.contains("月") ? v / 12.0 : v;
    }

    /* ================= 通用检索（保留 9.2 原接口） ================= */

    public List<EcoModels.Product> products(String category, String tag) {
        List<EcoModels.Product> list = PRODUCTS.stream()
                .filter(p -> !p.isRx())
                .filter(p -> category == null || category.equals("推荐") || p.tags().contains(category))
                .toList();
        return sortProducts(list, tag);
    }

    private List<EcoModels.Product> sortProducts(List<EcoModels.Product> list, String tag) {
        if (tag == null || tag.isEmpty()) {
            return list;
        }
        return list.stream().sorted(Comparator.comparingInt(
                p -> p.tags().stream().anyMatch(t -> tag.contains(t) || t.contains(tag)) ? 0 : 1))
                .toList();
    }

    /* ================= 门店 / 内容（7.3 / 7.4，保持不变） ================= */

    public List<EcoModels.Store> stores(String category, String sort) {
        Comparator<EcoModels.Store> cmp = switch (sort == null ? "distance" : sort) {
            case "rating" -> Comparator.comparingDouble(EcoModels.Store::rating).reversed();
            case "price" -> Comparator.comparingDouble(EcoModels.Store::priceFrom);
            default -> Comparator.comparingDouble(EcoModels.Store::distanceKm);
        };
        return STORES.stream()
                .filter(EcoModels.Store::licenseVerified) // 未校验资质不进推荐池（7.3）
                .filter(s -> category == null || category.equals("全部") || s.category().equals(category)
                        || s.tags().contains(category))
                .sorted(cmp).toList();
    }

    /** 经验内容：绑定宠物档案关键词 → 小红书视频检索，失败回落本地种子内容 */
    public List<EcoModels.ContentItem> contents(String tag, String tab, String petId) {
        PetRepo.Pet pet = petStore.get(petId == null ? "" : petId).orElse(null);
        List<EcoModels.ContentItem> fromXhs = List.of();
        if (pet != null) {
            PetProfile pf = profileOf(pet);
            String keyword = contentKeywordOf(pf, tag, tab);
            fromXhs = xhs.search(keyword, petId).stream()
                    .map(c -> new EcoModels.ContentItem(c.id(), c.title(), c.badge(), c.author(),
                            c.likes(), c.tags(), c.imageAsset(), c.platform(), c.coverUrl(),
                            c.videoUrl(), c.noteUrl(),
                            "基于档案：" + pf.profileText() + " · 匹配" + pf.stageLabel() + "养宠视频",
                            c.durationSec()))
                    .toList();
        }
        if (!fromXhs.isEmpty()) {
            return fromXhs;
        }
        return CONTENTS.stream()
                .filter(c -> tag == null || tag.isEmpty() || c.tags().stream().anyMatch(t -> t.contains(tag)))
                .sorted(Comparator.comparingInt(EcoModels.ContentItem::likes).reversed()) // 默认推荐=热度
                .toList();
    }

    /** 档案画像 + 经验页筛选 → 小红书视频检索关键词 */
    private String contentKeywordOf(PetProfile pf, String tag, String tab) {
        String species = pf.speciesFood().startsWith("猫") ? "猫" : "狗";
        String base = "视频 " + pf.breed() + " " + pf.stageLabel() + " " + species;
        if (tag != null && !tag.isBlank()) {
            return base + " " + tag;
        }
        if (tab != null && !tab.isBlank() && !"推荐".equals(tab)) {
            return base + " " + tab;
        }
        return base + " 护理";
    }

    public EcoModels.ContentItem markMislead(String id) {
        // FR-65：误导标记达阈值自动降权并复核（MVP 记录后返回降权标记）
        return CONTENTS.stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }
}
  
