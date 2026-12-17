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

import com.campus.trade.common.BizException;
import com.campus.trade.entity.Item;
import com.campus.trade.mapper.ItemMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 信用分：加减、流水、签到与交易准入。
 * 规则：信用分低于 {@link #RESTRICT_SCORE}（60 分，等级「受限」）时，
 * 暂停发布闲置 / 编辑上架 / 发布求购 / 发起换物 / 下单购买与租借，在售物品自动下架；
 * 用户可通过每日签到缓慢恢复信用分（每天 +1 分，连续签到满 7 天当天额外 +1 分，
 * 信用分达到 100 分后签到不再加分、仅保留连续记录），回到 60 分及以上后自动解除限制。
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

    /** 交易受限阈值：信用分低于 60（等级「受限」）限制发布与购买 */
    public static final int RESTRICT_SCORE = 60;
    /** 每日签到加分（一天 1 分，避免一次违约扣分被单日签到抹平） */
    public static final int CHECKIN_DELTA = 1;
    /** 连续签到周期：每满 7 天当天额外奖励 */
    public static final int CHECKIN_BONUS_DAYS = 7;
    /** 连续签到额外奖励分 */
    public static final int CHECKIN_BONUS = 1;
    /** 签到加分封顶：信用分达到该值后签到不再加分（仅保留连续签到记录），防止靠签到刷满信用分 */
    public static final int CHECKIN_CAP = 100;
    /** 签到流水来源类型 */
    public static final String SRC_CHECKIN = "CHECKIN";
    /** 信用分上限 */
    public static final int MAX_SCORE = 150;

    private final UserMapper userMapper;
    private final CreditRecordMapper creditRecordMapper;
    private final ReviewMapper reviewMapper;
    private final OrderMapper orderMapper;
    private final ItemMapper itemMapper;
    private final NotificationService notificationService;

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
        int after = Math.max(0, Math.min(MAX_SCORE, before + delta));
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

        // 跌破 / 回到受限阈值：触发限制或恢复通知
        if (after < RESTRICT_SCORE && before >= RESTRICT_SCORE) {
            onRestricted(userId, after);
        } else if (before < RESTRICT_SCORE && after >= RESTRICT_SCORE) {
            notificationService.send(userId, "SYSTEM", "信用分已恢复",
                    "你的信用分已回升至 " + after + " 分，发布闲置与下单购买已恢复，可重新上架闲置物品；请珍惜信用、按时履约。",
                    "/credit");
        }
    }

    // ------------------------------------------------------------ 交易准入（受限拦截）

    /** 信用分是否处于受限区间 */
    public static boolean restricted(int score) {
        return score < RESTRICT_SCORE;
    }

    /**
     * 受限校验：信用分低于阈值时抛出业务异常，拦截发布 / 下单等交易行为。
     *
     * @param action 被拦截的行为描述，如「发布闲置物品」「下单购买」
     */
    public void assertNotRestricted(User u, String action) {
        if (u == null) {
            return;
        }
        int score = u.getCreditScore() == null ? 100 : u.getCreditScore();
        if (restricted(score)) {
            throw new BizException(40310, "信用分过低（当前 " + score + " 分，低于 " + RESTRICT_SCORE + " 分），已限制" + action
                    + "。每日签到可增加 " + CHECKIN_DELTA + " 分（连续签到满 " + CHECKIN_BONUS_DAYS + " 天当天额外 +"
                    + CHECKIN_BONUS + " 分），恢复到 " + RESTRICT_SCORE + " 分后即可继续交易");
        }
    }

    /** 进入受限状态：自动下架在售物品并通知用户 */
    private void onRestricted(Long userId, int score) {
        int off = itemMapper.update(null, com.baomidou.mybatisplus.core.toolkit.Wrappers.<Item>lambdaUpdate()
                .eq(Item::getSellerId, userId)
                .eq(Item::getStatus, ItemService.ON_SALE)
                .set(Item::getStatus, ItemService.OFF_SHELF)
                .set(Item::getUpdatedAt, LocalDateTime.now()));
        log.info("信用分低于 {}：用户 {} 进入受限状态，下架在售物品 {} 件", RESTRICT_SCORE, userId, off);
        notificationService.send(userId, "SYSTEM", "信用分过低，交易功能已受限",
                "当前信用分 " + score + " 分，低于 " + RESTRICT_SCORE + " 分：已暂停发布闲置与下单购买"
                        + (off > 0 ? "，在售的 " + off + " 件物品已暂时下架" : "")
                        + "。每天签到可恢复 " + CHECKIN_DELTA + " 分，连续签到满 " + CHECKIN_BONUS_DAYS + " 天还有额外奖励，"
                        + "恢复到 " + RESTRICT_SCORE + " 分后可重新上架物品并下单",
                "/credit");
    }

    // ------------------------------------------------------------ 每日签到

    /**
     * 每日签到：每个自然日一次，信用分低于 100 时 +1 分（连续签到满 7 天当天额外 +1）；
     * 达到 100 分后签到不再加分，仅写一条 0 分流水保留连续记录。
     * 用签到流水（source_type=CHECKIN，source_id=yyyyMMdd）做幂等，重复签到直接拒绝。
     */
    @Transactional
    public java.util.Map<String, Object> checkin(Long userId) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        LocalDate today = LocalDate.now();
        long todayKey = dayKey(today);
        Long done = creditRecordMapper.selectCount(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<CreditRecord>lambdaQuery()
                        .eq(CreditRecord::getUserId, userId)
                        .eq(CreditRecord::getSourceType, SRC_CHECKIN)
                        .eq(CreditRecord::getSourceId, todayKey));
        if (done != null && done > 0) {
            throw new BizException(40910, "今天已经签到过了，明天再来吧");
        }
        int before = u.getCreditScore() == null ? 100 : u.getCreditScore();
        int streak = 1 + consecutiveBefore(userId, today);
        int rawBonus = (streak % CHECKIN_BONUS_DAYS == 0) ? CHECKIN_BONUS : 0;
        int bonus = 0;
        int actual;
        if (before >= CHECKIN_CAP) {
            // 已达签到加分上限：仍记录一条 0 分签到流水，保留连续签到并避免当天被重复签到
            CreditRecord r = new CreditRecord();
            r.setUserId(userId);
            r.setSourceType(SRC_CHECKIN);
            r.setSourceId(todayKey);
            r.setDelta(0);
            r.setScoreAfter(before);
            creditRecordMapper.insert(r);
            actual = 0;
        } else {
            // 本次加分不超过签到封顶分（100）
            int want = Math.min(CHECKIN_DELTA + rawBonus, CHECKIN_CAP - before);
            bonus = Math.max(0, want - CHECKIN_DELTA);
            change(userId, want, SRC_CHECKIN, todayKey);
            User after = userMapper.selectById(userId);
            int scoreAfter = after.getCreditScore() == null ? before : after.getCreditScore();
            actual = scoreAfter - before;
        }
        int score = before + actual;
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("delta", actual);
        out.put("bonus", bonus);
        out.put("streak", streak);
        out.put("creditScore", score);
        out.put("creditLevel", levelOf(score));
        out.put("levelText", levelText(levelOf(score)));
        out.put("restricted", restricted(score));
        out.put("needScore", Math.max(0, RESTRICT_SCORE - score));
        out.put("capScore", CHECKIN_CAP);
        out.put("atCap", score >= CHECKIN_CAP);
        return out;
    }

    /** 今天之前连续签到的天数（不含今天） */
    private int consecutiveBefore(Long userId, LocalDate today) {
        long fromKey = dayKey(today.minusDays(90));
        java.util.List<CreditRecord> rows = creditRecordMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<CreditRecord>lambdaQuery()
                        .eq(CreditRecord::getUserId, userId)
                        .eq(CreditRecord::getSourceType, SRC_CHECKIN)
                        .ge(CreditRecord::getSourceId, fromKey));
        java.util.Set<Long> days = new java.util.HashSet<>();
        for (CreditRecord r : rows) {
            if (r.getSourceId() != null) {
                days.add(r.getSourceId());
            }
        }
        int n = 0;
        LocalDate d = today.minusDays(1);
        while (days.contains(dayKey(d))) {
            n++;
            d = d.minusDays(1);
        }
        return n;
    }

    private static long dayKey(LocalDate d) {
        return Long.parseLong(d.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE));
    }

    /** 信用页「每日签到」卡片所需的展示数据（不改分） */
    private java.util.Map<String, Object> checkinInfo(Long userId, int score) {
        LocalDate today = LocalDate.now();
        boolean checkedToday = creditRecordMapper.selectCount(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<CreditRecord>lambdaQuery()
                        .eq(CreditRecord::getUserId, userId)
                        .eq(CreditRecord::getSourceType, SRC_CHECKIN)
                        .eq(CreditRecord::getSourceId, dayKey(today))) > 0;
        int streak = (checkedToday ? 1 : 0) + consecutiveBefore(userId, today);
        int need = Math.max(0, RESTRICT_SCORE - score);
        int daysToRecover = (int) Math.ceil(need / (double) CHECKIN_DELTA);
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("checkedToday", checkedToday);
        m.put("streak", streak);
        m.put("dailyDelta", CHECKIN_DELTA);
        m.put("bonusDays", CHECKIN_BONUS_DAYS);
        m.put("bonus", CHECKIN_BONUS);
        m.put("restrictScore", RESTRICT_SCORE);
        m.put("needScore", need);
        m.put("daysToRecover", daysToRecover);
        m.put("capScore", CHECKIN_CAP);
        m.put("atCap", score >= CHECKIN_CAP);
        return m;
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
        r.put("restricted", restricted(score));
        r.put("restrictScore", RESTRICT_SCORE);
        r.put("checkin", checkinInfo(userId, score));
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
            case "CHECKIN" -> delta != null && delta == 0
                    ? "每日签到（已达签到加分上限）"
                    : (delta != null && delta > CHECKIN_DELTA
                            ? "每日签到（连续签到 " + CHECKIN_BONUS_DAYS + " 天奖励）" : "每日签到");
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
