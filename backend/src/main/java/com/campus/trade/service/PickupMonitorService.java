package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 自提点滞留监控（A10）+ 催取（S10 卖家侧复用同一通知通道）+ 清退（A11）。
 * 滞留分级：<24h 正常 / 24-48h 关注 / 48-72h 催办 / >72h 严重（取件码 72h 过期）。
 */
@Service
@RequiredArgsConstructor
public class PickupMonitorService {

    public static final int NORMAL = 0, WATCH = 1, URGENT = 2, CRITICAL = 3;

    private final OrderMapper orderMapper;
    private final OrderLogMapper orderLogMapper;
    private final DeliveryRecordMapper deliveryRecordMapper;
    private final PickupCodeMapper pickupCodeMapper;
    private final PickupPointMapper pickupPointMapper;
    private final ItemMapper itemMapper;
    private final UserMapper userMapper;
    private final SlotService slotService;
    private final NotificationService notificationService;

    /** 各点位滞留总览 */
    public Map<String, Object> overview() {
        List<Order> delivered = orderMapper.selectList(Wrappers.<Order>lambdaQuery()
                .eq(Order::getStatus, OrderService.DELIVERED));
        List<DeliveryRecord> recs = deliveryRecordMapper.selectList(null);
        Map<Long, DeliveryRecord> recMap = recs.stream()
                .collect(Collectors.toMap(DeliveryRecord::getOrderId, Function.identity(), (a, b) -> a));
        Map<Long, PickupPoint> points = pickupPointMapper.selectList(null).stream()
                .collect(Collectors.toMap(PickupPoint::getPointId, Function.identity()));

        Map<Long, Map<String, Object>> byPoint = new LinkedHashMap<>();
        for (PickupPoint p : points.values()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("pointId", p.getPointId());
            row.put("pointName", p.getName());
            row.put("building", p.getBuilding());
            row.put("status", p.getStatus());
            row.put("pending", 0);
            row.put("watch", 0);
            row.put("urgent", 0);
            row.put("critical", 0);
            row.put("maxHours", 0L);
            row.put("totalPending", 0);
            byPoint.put(p.getPointId(), row);
        }

        int tWatch = 0, tUrgent = 0, tCritical = 0;
        long maxHours = 0;
        LocalDateTime now = LocalDateTime.now();
        for (Order o : delivered) {
            DeliveryRecord r = recMap.get(o.getOrderId());
            if (r == null) continue;
            long hours = Duration.between(r.getDeliveredAt(), now).toHours();
            int level = levelOf(hours);
            Map<String, Object> row = byPoint.get(r.getPointId());
            if (row == null) continue;
            row.put("pending", (int) row.get("pending") + 1);
            row.put("totalPending", (int) row.get("totalPending") + 1);
            if (level >= WATCH) row.put("watch", (int) row.get("watch") + 1);
            if (level >= URGENT) row.put("urgent", (int) row.get("urgent") + 1);
            if (level >= CRITICAL) row.put("critical", (int) row.get("critical") + 1);
            row.put("maxHours", Math.max((long) row.get("maxHours"), hours));
            // 卡片文案是「超过 24h / 48h / 72h」，此处按累计口径统计
            if (level >= WATCH) tWatch++;
            if (level >= URGENT) tUrgent++;
            if (level >= CRITICAL) tCritical++;
            maxHours = Math.max(maxHours, hours);
        }

        // 只保留启用点位，按待取件数倒序
        List<Map<String, Object>> list = byPoint.values().stream()
                .sorted((a, b) -> Integer.compare((int) b.get("pending"), (int) a.get("pending")))
                .collect(Collectors.toList());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("points", list);
        r.put("totalPending", delivered.size());
        r.put("watch", tWatch);
        r.put("urgent", tUrgent);
        r.put("critical", tCritical);
        r.put("maxHours", maxHours);
        return r;
    }

    /** 滞留明细，可按点位与级别过滤 */
    public List<Map<String, Object>> pending(Long pointId, Integer minLevel, String keyword) {
        List<Order> delivered = orderMapper.selectList(Wrappers.<Order>lambdaQuery()
                .eq(Order::getStatus, OrderService.DELIVERED)
                .orderByAsc(Order::getCreatedAt));
        if (delivered.isEmpty()) return List.of();

        Map<Long, DeliveryRecord> recMap = deliveryRecordMapper.selectList(null).stream()
                .collect(Collectors.toMap(DeliveryRecord::getOrderId, Function.identity(), (a, b) -> a));
        Map<Long, PickupPoint> points = pickupPointMapper.selectList(null).stream()
                .collect(Collectors.toMap(PickupPoint::getPointId, Function.identity()));
        Set<Long> itemIds = delivered.stream().map(Order::getItemId).collect(Collectors.toSet());
        Map<Long, Item> items = itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity(), (a, b) -> a));
        Set<Long> uids = new HashSet<>();
        delivered.forEach(o -> {
            uids.add(o.getBuyerId());
            uids.add(o.getSellerId());
        });
        Map<Long, User> users = userMapper.selectBatchIds(uids).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, PickupCode> codes = pickupCodeMapper.selectList(null).stream()
                .collect(Collectors.toMap(PickupCode::getOrderId, Function.identity(), (a, b) -> a));

        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Order o : delivered) {
            DeliveryRecord r = recMap.get(o.getOrderId());
            if (r == null) continue;
            if (pointId != null && !pointId.equals(r.getPointId())) continue;
            long hours = Duration.between(r.getDeliveredAt(), now).toHours();
            int level = levelOf(hours);
            if (minLevel != null && level < minLevel) continue;

            Item it = items.get(o.getItemId());
            User buyer = users.get(o.getBuyerId());
            User seller = users.get(o.getSellerId());
            PickupCode pc = codes.get(o.getOrderId());
            String kw = keyword == null ? "" : keyword.trim();

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderId", o.getOrderId());
            m.put("orderNo", o.getOrderNo());
            m.put("itemTitle", it == null ? "-" : it.getTitle());
            m.put("buyerNickname", buyer == null ? "-" : buyer.getNickname());
            m.put("sellerNickname", seller == null ? "-" : seller.getNickname());
            m.put("pointId", r.getPointId());
            m.put("pointName", points.get(r.getPointId()) == null ? "-" : points.get(r.getPointId()).getName());
            m.put("code", pc == null ? "-" : pc.getCode());
            m.put("codeExpireAt", pc == null ? null : pc.getExpireAt());
            m.put("deliveredAt", r.getDeliveredAt());
            m.put("hours", hours);
            m.put("level", level);
            m.put("levelText", levelText(level));
            if (!kw.isEmpty() && !(m.get("itemTitle") + "").contains(kw)
                    && !(m.get("orderNo") + "").contains(kw)
                    && !(m.get("buyerNickname") + "").contains(kw)) {
                continue;
            }
            out.add(m);
        }
        out.sort((a, b) -> Long.compare((long) b.get("hours"), (long) a.get("hours")));
        return out;
    }

    public static int levelOf(long hours) {
        if (hours >= 72) return CRITICAL;
        if (hours >= 48) return URGENT;
        if (hours >= 24) return WATCH;
        return NORMAL;
    }

    public static String levelText(int level) {
        return switch (level) {
            case WATCH -> "关注";
            case URGENT -> "催办";
            case CRITICAL -> "严重";
            default -> "正常";
        };
    }

    /** 管理员催取：通知买家 + 留痕 */
    @Transactional
    public void remind(Long adminId, Long orderId) {
        Order o = orderMapper.selectById(orderId);
        if (o == null) throw BizException.notFound("订单不存在");
        if (o.getStatus() != OrderService.DELIVERED) {
            throw new BizException("只有已投放待取件的订单可以催取");
        }
        DeliveryRecord r = deliveryRecordMapper.selectOne(Wrappers.<DeliveryRecord>lambdaQuery()
                .eq(DeliveryRecord::getOrderId, orderId).last("limit 1"));
        long hours = r == null ? 0 : Duration.between(r.getDeliveredAt(), LocalDateTime.now()).toHours();
        PickupCode pc = pickupCodeMapper.selectOne(Wrappers.<PickupCode>lambdaQuery()
                .eq(PickupCode::getOrderId, orderId).last("limit 1"));
        notificationService.send(o.getBuyerId(), "PICKUP", "自提点提醒取件",
                "你的物品已在自提点滞留 " + hours + " 小时" + (pc == null ? "" : "（取件码 " + pc.getCode() + "）")
                        + "，请尽快取件，超时将按规则清退", "/order/" + orderId);

        OrderLog l = new OrderLog();
        l.setOrderId(orderId);
        l.setFromStatus(OrderService.DELIVERED);
        l.setToStatus(OrderService.DELIVERED);
        l.setOperatorId(adminId);
        l.setRemark("管理员催取（滞留 " + hours + " 小时）");
        l.setCreatedAt(LocalDateTime.now());
        orderLogMapper.insert(l);
    }

    /**
     * 清退处置（A11）：
     * action = return  → 作废取件码、订单回滚为已取消、物品重新上架（不扣信用）
     * action = freeze  → 作废取件码、订单转为异常冻结，等待人工介入
     */
    @Transactional
    public Map<String, Object> dispose(Long adminId, Long orderId, String action, String remark) {
        Order o = orderMapper.selectById(orderId);
        if (o == null) throw BizException.notFound("订单不存在");
        if (o.getStatus() != OrderService.DELIVERED) {
            throw new BizException("只有已投放待取件的订单可以清退");
        }
        PickupCode pc = pickupCodeMapper.selectOne(Wrappers.<PickupCode>lambdaQuery()
                .eq(PickupCode::getOrderId, orderId).last("limit 1"));
        if (pc != null && pc.getStatus() != null && pc.getStatus() == 0) {
            pc.setStatus(3);
            pickupCodeMapper.updateById(pc);
        }

        int from = o.getStatus();
        String act = action == null ? "return" : action;
        if ("freeze".equals(act)) {
            o.setStatus(OrderService.FROZEN);
        } else {
            o.setStatus(OrderService.CANCELLED);
            Item item = itemMapper.selectById(o.getItemId());
            if (item != null && item.getStatus() == ItemService.RESERVED) {
                item.setStatus(ItemService.ON_SALE);
                item.setUpdatedAt(LocalDateTime.now());
                itemMapper.updateById(item);
            }
            slotService.release(o.getSlotId());
        }
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);

        OrderLog l = new OrderLog();
        l.setOrderId(orderId);
        l.setFromStatus(from);
        l.setToStatus(o.getStatus());
        l.setOperatorId(adminId);
        l.setRemark(("freeze".equals(act) ? "管理员清退：转异常冻结" : "管理员清退：退回卖家重新上架")
                + (remark == null || remark.isBlank() ? "" : "（" + remark + "）"));
        l.setCreatedAt(LocalDateTime.now());
        orderLogMapper.insert(l);

        notificationService.send(o.getBuyerId(), "PICKUP", "订单已被清退",
                "长期未取件，订单已由管理员清退。" + (remark == null ? "" : remark), "/order/" + orderId);
        notificationService.send(o.getSellerId(), "PICKUP", "滞留订单已处理",
                "订单 " + o.getOrderNo() + " 因长期未取件被清退", "/order/" + orderId);

        return Map.of("orderId", orderId, "status", o.getStatus(), "action", act);
    }

    /** 扫描过期取件码，置为已过期（可由定时任务调用） */
    @Transactional
    public int expireScan() {
        List<PickupCode> list = pickupCodeMapper.selectList(Wrappers.<PickupCode>lambdaQuery()
                .eq(PickupCode::getStatus, 0)
                .lt(PickupCode::getExpireAt, LocalDateTime.now()));
        for (PickupCode pc : list) {
            pc.setStatus(2);
            pickupCodeMapper.updateById(pc);
        }
        return list.size();
    }
}
