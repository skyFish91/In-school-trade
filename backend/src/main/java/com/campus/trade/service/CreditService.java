package com.campus.trade.service;

import com.campus.trade.entity.CreditRecord;
import com.campus.trade.entity.Order;
import com.campus.trade.entity.Review;
import com.campus.trade.entity.User;
import com.campus.trade.mapper.CreditRecordMapper;
import com.campus.trade.mapper.OrderMapper;
import com.campus.trade.mapper.ReviewMapper;
import com.campus.trade.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 信用分：只做加减与流水，规则常量集中在此。
 * 注意：信用分只做展示与排序，不参与下单门槛（与报告 3.7 一致）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CreditService {

    public static final int ORDER_FINISH = 3;
    public static final int REVIEW_FIVE_STAR = 5;
    public static final int REVIEW_FOUR_STAR = 2;
    public static final int ORDER_CANCEL = -2;
    public static final int PICKUP_TIMEOUT = -5;

    private final UserMapper userMapper;
    private final CreditRecordMapper creditRecordMapper;
    private final ReviewMapper reviewMapper;
    private final OrderMapper orderMapper;

    @Transactional(propagation = Propagation.REQUIRED)
    public void change(Long userId, int delta, String sourceType, Long sourceId) {
        if (delta == 0 || userId == null) {
            return;
        }
        User u = userMapper.selectById(userId);
        if (u == null) {
            return;
        }
        int before = u.getCreditScore() == null ? 100 : u.getCreditScore();
        int after = Math.max(0, Math.min(150, before + delta));
        u.setCreditScore(after);
        u.setCreditLevel(levelOf(after));
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);

        CreditRecord r = new CreditRecord();
        r.setUserId(userId);
        r.setSourceType(sourceType);
        r.setSourceId(sourceId == null ? 0L : sourceId);
        r.setDelta(after - before);
        r.setScoreAfter(after);
        creditRecordMapper.insert(r);

        log.info("信用分变动 user={} {} -> {} ({}{})", userId, before, after, delta > 0 ? "+" : "", delta);
    }

    public static int levelOf(int score) {
        if (score >= 90) return 1;
        if (score >= 75) return 2;
        if (score >= 60) return 3;
        return 4;
    }

    // ------------------------------------------------------------ 信用档案（B17 / S12）

    /**
     * 信用档案：分值 + 等级 + 变动流水 + 收到的评价 + 交易统计。
     * 只读聚合，不改分。
     */
    public java.util.Map<String, Object> profile(Long userId) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw com.campus.trade.common.BizException.notFound("用户不存在");
        }
        int score = u.getCreditScore() == null ? 100 : u.getCreditScore();
        int level = u.getCreditLevel() == null ? levelOf(score) : u.getCreditLevel();

        java.util.List<java.util.Map<String, Object>> records = creditRecordMapper
                .selectList(com.baomidou.mybatisplus.core.toolkit.Wrappers.<CreditRecord>lambdaQuery()
                        .eq(CreditRecord::getUserId, userId)
                        .orderByDesc(CreditRecord::getCreatedAt)
                        .last("limit 30"))
                .stream().map(r -> {
                    java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("recordId", r.getRecordId());
                    m.put("sourceType", r.getSourceType());
                    m.put("sourceId", r.getSourceId());
                    m.put("delta", r.getDelta());
                    m.put("scoreAfter", r.getScoreAfter());
                    m.put("reason", reasonText(r.getSourceType(), r.getDelta()));
                    m.put("createdAt", r.getCreatedAt());
                    return m;
                }).collect(java.util.stream.Collectors.toList());

        java.util.List<Review> reviews = reviewMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<Review>lambdaQuery()
                        .eq(Review::getToUserId, userId)
                        .eq(Review::getVisible, 1)
                        .orderByDesc(Review::getCreatedAt)
                        .last("limit 20"));

        long total = reviews.size();
        long good = reviews.stream().filter(r -> r.getScore() != null && r.getScore() >= 4).count();
        double avg = reviews.stream().filter(r -> r.getScore() != null)
                .mapToInt(Review::getScore).average().orElse(0);

        java.util.List<java.util.Map<String, Object>> reviewList = reviews.stream().map(r -> {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("reviewId", r.getReviewId());
            m.put("orderId", r.getOrderId());
            m.put("score", r.getScore());
            m.put("content", r.getContent());
            m.put("createdAt", r.getCreatedAt());
            User from = userMapper.selectById(r.getFromUserId());
            m.put("fromNickname", from == null ? "匿名同学" : mask(from.getNickname()));
            return m;
        }).collect(java.util.stream.Collectors.toList());

        long finishedAsBuyer = orderMapper.selectCount(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<Order>lambdaQuery()
                        .eq(Order::getBuyerId, userId).eq(Order::getStatus, 3));
        long finishedAsSeller = orderMapper.selectCount(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<Order>lambdaQuery()
                        .eq(Order::getSellerId, userId).eq(Order::getStatus, 3));

        java.util.Map<String, Object> stats = new java.util.LinkedHashMap<>();
        stats.put("finishedAsBuyer", finishedAsBuyer);
        stats.put("finishedAsSeller", finishedAsSeller);
        stats.put("reviewCount", total);
        stats.put("avgScore", Math.round(avg * 10) / 10.0);
        stats.put("goodRate", total == 0 ? null : Math.round(good * 1000.0 / total) / 10.0);

        java.util.Map<String, Object> r = new java.util.LinkedHashMap<>();
        r.put("userId", userId);
        r.put("nickname", u.getNickname());
        r.put("avatarUrl", u.getAvatarUrl());
        r.put("creditScore", score);
        r.put("creditLevel", level);
        r.put("levelText", levelText(level));
        r.put("nextLevelScore", nextThreshold(level));
        r.put("records", records);
        r.put("reviews", reviewList);
        r.put("stats", stats);
        return r;
    }

    private static Integer nextThreshold(int level) {
        return switch (level) {
            case 1 -> null;
            case 2 -> 90;
            case 3 -> 75;
            default -> 60;
        };
    }

    private static String reasonText(String sourceType, Integer delta) {
        String base = switch (sourceType == null ? "" : sourceType) {
            case "ORDER" -> delta != null && delta > 0 ? "交易完成" : "订单取消";
            case "REVIEW" -> delta != null && delta > 0 ? "收到好评" : "收到差评";
            case "TICKET" -> delta != null && delta > 0 ? "工单补偿" : "纠纷责任";
            case "ADMIN" -> "管理员调整";
            default -> "系统调整";
        };
        return base;
    }

    private static String mask(String nickname) {
        if (nickname == null || nickname.isEmpty()) return "匿名同学";
        return nickname.charAt(0) + "**";
    }

    public static String levelText(int level) {
        return switch (level) {
            case 1 -> "优秀";
            case 2 -> "良好";
            case 3 -> "一般";
            default -> "受限";
        };
    }
}
