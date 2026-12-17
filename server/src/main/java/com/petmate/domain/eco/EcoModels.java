package com.petmate.domain.eco;

import java.util.List;

/** 三端统一适配层标准模型（7.1）：商品侧/服务侧/内容侧，上层 AI 逻辑不感知具体平台。 */
public final class EcoModels {

    private EcoModels() {
    }

    /** 商品（京东联盟标准模型：品类—成分—适用对象—价格带）；imageUrl 为线上 SKU 实拍图，本地兜底用 imageAsset */
    public record Product(String id, String title, String spec, String subtitle, double priceLow,
            double priceHigh, String badge, String imageAsset, String imageUrl, String reason,
            boolean isRx, List<String> tags, String platform) {
    }

    /** 门店（美团标准模型：类目—门店—套餐—距离） */
    public record Store(String id, String name, String category, double rating, double distanceKm,
            String packageName, double priceFrom, boolean licenseVerified, String imageAsset,
            List<String> tags, String platform) {
    }

    /** 内容（小红书标准模型：品种—症状—阶段—同城；作者去标识） */
    public record ContentItem(String id, String title, String badge, String author, int likes,
            List<String> tags, String imageAsset, String platform, String coverUrl,
            String videoUrl, String noteUrl, String reason, int durationSec) {

        /** 本地种子内容兼容构造器 */
        public ContentItem(String id, String title, String badge, String author, int likes,
                List<String> tags, String imageAsset, String platform) {
            this(id, title, badge, author, likes, tags, imageAsset, platform,
                    "", "", "", "", 0);
        }
    }
}
  
