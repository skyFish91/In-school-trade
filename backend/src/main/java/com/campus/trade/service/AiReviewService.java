package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.entity.Category;
import com.campus.trade.entity.Item;
import com.campus.trade.entity.RealnameAuth;
import com.campus.trade.entity.User;
import com.campus.trade.mapper.CategoryMapper;
import com.campus.trade.mapper.ItemMapper;
import com.campus.trade.mapper.RealnameAuthMapper;
import com.campus.trade.mapper.UserMapper;
import com.campus.trade.moderation.AiModerationEngine;
import com.campus.trade.moderation.ModerationResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 审核业务编排：调用审核引擎，落库审核结论，更新业务状态（物品/实名），发通知。
 */
@Service
@RequiredArgsConstructor
public class AiReviewService {

    private final AiModerationEngine engine;
    private final AiAuditLogService auditLog;
    private final ItemMapper itemMapper;
    private final CategoryMapper categoryMapper;
    private final UserMapper userMapper;
    private final RealnameAuthMapper realnameAuthMapper;
    private final NotificationService notificationService;

    // ------------------------------------------------------------------ 物品

    @Transactional
    public ModerationResult auditItem(User seller, Item item, List<String> images, List<String> tags, Category cat) {
        BigDecimal median = categoryMedianPrice(cat == null ? null : cat.getCategoryId());
        ModerationResult r = engine.reviewItem(item.getTitle(), item.getDescription(), tags, images,
                item.getPrice(), median, cat == null ? null : cat.getName());

        LocalDateTime now = LocalDateTime.now();
        item.setAiAuditStatus(r.getResult());
        item.setAiRiskScore(r.getRiskScore());
        item.setAiAuditReason(limit(describe(r), 480));
        item.setAiAuditAt(now);
        if (r.isPass()) {
            item.setStatus(ItemService.ON_SALE);
            item.setPublishedAt(now);
        } else if (r.isReject()) {
            item.setStatus(ItemService.REJECTED);
        } else {
            item.setStatus(ItemService.PENDING);
        }
        item.setUpdatedAt(now);
        itemMapper.updateById(item);

        auditLog.log("ITEM", item.getItemId(), seller.getUserId(), r);

        String title = "《" + item.getTitle() + "》";
        if (r.isPass()) {
            notificationService.send(seller.getUserId(), "ITEM", "AI 审核通过，物品已上架",
                    title + r.getSummary(), "/item/" + item.getItemId());
        } else if (r.isReject()) {
            notificationService.send(seller.getUserId(), "ITEM", "AI 审核未通过",
                    title + describe(r), "/seller/items");
        } else {
            notificationService.send(seller.getUserId(), "ITEM", "AI 审核转人工复核",
                    title + describe(r) + "，管理员复核后通知你", "/seller/items");
        }
        return r;
    }

    /** 同类在售/已售物品价格中位数，样本不足 3 个时不做价格异常判断 */
    private BigDecimal categoryMedianPrice(Long categoryId) {
        if (categoryId == null) return null;
        List<Item> same = itemMapper.selectList(Wrappers.<Item>lambdaQuery()
                .eq(Item::getCategoryId, categoryId)
                .in(Item::getStatus, ItemService.ON_SALE, ItemService.RESERVED, ItemService.SOLD)
                .isNotNull(Item::getPrice));
        if (same.size() < 3) return null;
        List<BigDecimal> prices = new ArrayList<>(same.stream().map(Item::getPrice).toList());
        prices.sort(Comparator.naturalOrder());
        return prices.get(prices.size() / 2);
    }

    // ------------------------------------------------------------------ 实名

    @Transactional
    public ModerationResult auditRealname(User user, RealnameAuth auth, boolean atRegister) {
        String cardHash = engine.uploadSha256(auth.getCardImageUrl());
        boolean cardTaken = false;
        if (cardHash != null) {
            Long c = realnameAuthMapper.selectCount(Wrappers.<RealnameAuth>lambdaQuery()
                    .eq(RealnameAuth::getCardHash, cardHash)
                    .ne(auth.getAuthId() != null, RealnameAuth::getAuthId, auth.getAuthId()));
            cardTaken = c > 0;
        }
        boolean studentTaken = false;
        if (auth.getStudentNo() != null) {
            Long c = realnameAuthMapper.selectCount(Wrappers.<RealnameAuth>lambdaQuery()
                    .eq(RealnameAuth::getStudentNo, auth.getStudentNo())
                    .ne(auth.getAuthId() != null, RealnameAuth::getAuthId, auth.getAuthId()));
            studentTaken = c > 0;
        }

        ModerationResult r = engine.reviewRealname(auth.getRealName(), auth.getStudentNo(), user.getStudentNo(),
                user.getPhone(), user.getNickname(), auth.getCardImageUrl(), studentTaken, cardTaken);

        LocalDateTime now = LocalDateTime.now();
        auth.setAiResult(r.getResult());
        auth.setAiRiskScore(r.getRiskScore());
        auth.setAiReason(limit(describe(r), 480));
        auth.setCardHash(cardHash);
        if (r.isPass()) {
            auth.setStatus(1);
            auth.setRejectReason(null);
            auth.setAuditedAt(now);
            auth.setAuditorId(null);   // 空表示 AI 自动审核通过
            user.setAuthStatus(2);
        } else if (r.isReject()) {
            auth.setStatus(2);
            auth.setRejectReason(limit(describe(r), 100));
            auth.setAuditedAt(now);
            user.setAuthStatus(3);
        } else {
            auth.setStatus(0);
            auth.setRejectReason(null);
            user.setAuthStatus(1);
        }
        realnameAuthMapper.updateById(auth);
        user.setUpdatedAt(now);
        userMapper.updateById(user);

        auditLog.log("REALNAME", auth.getAuthId(), user.getUserId(), r);

        if (r.isPass()) {
            notificationService.send(user.getUserId(), "AUTH", "AI 实名审核通过",
                    "你的实名认证已通过，现在可以发布物品和下单了", "/profile");
        } else if (r.isReject()) {
            notificationService.send(user.getUserId(), "AUTH", "AI 实名审核未通过",
                    describe(r) + "，请核对信息后重新提交", "/profile");
        } else {
            notificationService.send(user.getUserId(), "AUTH", "实名信息转人工复核",
                    describe(r) + "，管理员复核后通知你", "/profile");
        }
        return r;
    }

    // ------------------------------------------------------------------ 展示辅助

    /** 摘要 + 依据，用于驳回原因/通知文本 */
    public static String describe(ModerationResult r) {
        StringBuilder sb = new StringBuilder(r.getSummary() == null ? "" : r.getSummary());
        if (!r.getHits().isEmpty()) {
            List<String> details = r.getHits().stream()
                    .limit(3)
                    .map(h -> h.getName() + ("LOW".equals(h.getLevel()) ? "" : "（" + h.getDetail() + "）"))
                    .toList();
            sb.append("。").append(String.join("；", details));
        }
        return sb.toString();
    }

    /** 给前端/接口的审核结果结构 */
    public static Map<String, Object> toVo(ModerationResult r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", r.getResult());
        m.put("riskScore", r.getRiskScore());
        m.put("riskLevel", r.getRiskLevel());
        m.put("summary", r.getSummary());
        m.put("detail", describe(r));
        m.put("engine", r.getEngine());
        m.put("costMs", r.getCostMs());
        List<Map<String, Object>> hits = new ArrayList<>();
        for (ModerationResult.Hit h : r.getHits()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("code", h.getCode());
            x.put("name", h.getName());
            x.put("level", h.getLevel());
            x.put("detail", h.getDetail());
            hits.add(x);
        }
        m.put("hits", hits);
        return m;
    }

    private static String limit(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
