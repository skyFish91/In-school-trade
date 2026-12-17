package com.campus.trade.moderation;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次 AI 审核的结果（物品合规 / 实名审核共用）。
 * result: 1 通过 2 驳回 3 转人工复核
 */
@Data
public class ModerationResult {

    public static final int PASS = 1;
    public static final int REJECT = 2;
    public static final int REVIEW = 3;

    private int result = PASS;
    private int riskScore = 0;
    private String riskLevel = "LOW";
    private String engine = "local-rule-v1";
    private List<Hit> hits = new ArrayList<>();
    private String summary = "";
    private String snapshot = "";
    private long costMs = 0;

    public boolean isPass() {
        return result == PASS;
    }

    public boolean isReject() {
        return result == REJECT;
    }

    public boolean isReview() {
        return result == REVIEW;
    }

    /** 命中规则条目：level = HIGH 直接驳回 / MID 转人工复核 / LOW 仅记风险分 */
    @Data
    public static class Hit {
        private String code;
        private String name;
        private String level;
        private String detail;

        public Hit() {}

        public Hit(String code, String name, String level, String detail) {
            this.code = code;
            this.name = name;
            this.level = level;
            this.detail = detail;
        }
    }

    public void addHit(String code, String name, String level, String detail) {
        if (hits.stream().anyMatch(h -> h.getCode().equals(code))) {
            return;
        }
        hits.add(new Hit(code, name, level, detail));
    }

    /** 按命中等级与风险分收敛最终结论，并生成摘要 */
    public void finalizeDecision() {
        boolean high = hits.stream().anyMatch(h -> "HIGH".equals(h.getLevel()));
        boolean mid = hits.stream().anyMatch(h -> "MID".equals(h.getLevel()));
        if (high) {
            result = REJECT;
        } else if (mid) {
            result = REVIEW;
        } else {
            result = PASS;
        }
        int score = hits.stream().mapToInt(h -> switch (h.getLevel()) {
            case "HIGH" -> 100;
            case "MID" -> 45;
            default -> 15;
        }).sum();
        riskScore = Math.min(100, score);
        riskLevel = riskScore >= 80 ? "HIGH" : (riskScore >= 40 ? "MID" : "LOW");

        StringBuilder sb = new StringBuilder();
        if (result == PASS) {
            if (hits.isEmpty()) {
                sb.append("AI 审核通过，未发现违规风险");
            } else {
                sb.append("AI 审核通过，存在轻微提示：");
                sb.append(joinNames());
            }
        } else if (result == REJECT) {
            sb.append("AI 审核不通过：");
            sb.append(joinNames());
        } else {
            sb.append("AI 初筛发现疑点，转人工复核：");
            sb.append(joinNames());
        }
        summary = sb.toString();
    }

    private String joinNames() {
        return String.join("；", hits.stream().map(Hit::getName).limit(4).toList());
    }
}
