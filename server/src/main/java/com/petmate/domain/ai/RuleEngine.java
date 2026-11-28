package com.petmate.domain.ai;

import java.util.List;
import java.util.Map;

/** 规则引擎（6.4）：三级分级判定 + 合规红线拦截（代码层硬校验，输出前最后一道）。 */
public final class RuleEngine {

    private RuleEngine() {
    }

    /** 红线拦截：确定性诊断改写、剂量/人用药整句移除、侵入性操作移除 */
    public static String sanitize(String text) {
        if (text == null) {
            return "";
        }
        String t = text;
        if (t.contains("确诊")) {
            t = t.replace("确诊为", "可能的原因考虑为").replace("确诊", "考虑为");
        }
        if (t.matches(".*(剂量|每日两次|口服[0-9]|人用药|阿莫西林|布洛芬).*")) {
            return "请遵执业兽医医嘱";
        }
        if (t.contains("手术") || t.contains("麻醉")) {
            return "相关操作请线下就医评估";
        }
        return t;
    }

    /** 急症关键词（6.2；FR-18 MVP 关键词中断） */
    public static boolean matchEmergency(List<String> keywords, String text) {
        return text != null && keywords.stream().anyMatch(text::contains);
    }

    /** 分级判定：急症→L3；耳道/皮肤/消化道或持续→L2；单一短时→L1；幼龄升级 */
    public static int grade(Map<String, String> slots, boolean emergency, String ageText) {
        if (emergency) {
            return 3;
        }
        String part = slots.getOrDefault("part", "");
        if (part.contains("耳") || part.contains("皮肤") || part.contains("呕吐") || part.contains("拉稀")) {
            return 2;
        }
        String duration = slots.getOrDefault("duration", "");
        if (duration.contains("2") || duration.contains("3") || duration.contains("周")) {
            return 2;
        }
        if (ageText != null && ageText.contains("月") && !ageText.contains("3")) {
            return 3;
        }
        return 1;
    }
}
 
