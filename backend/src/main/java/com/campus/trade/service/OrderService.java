package com.campus.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.dto.OrderDto;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import com.campus.trade.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 订单状态机（与表 4-1 一致）：
 * 0 待卖家确认 → 1 已预定 → 2 已投放 → 3 已完成
 * 0/1 → 4 已取消      2 → 5 异常冻结
 * 关键约定：取件码在「投放」时才生成，不在下单时生成（重构结论 R1）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    public static final int WAIT_CONFIRM = 0, RESERVED = 1, DELIVERED = 2,
            FINISHED = 3, CANCELLED = 4, FROZEN = 5;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderMapper orderMapper;
    private final OrderLogMapper orderLogMapper;
    private final ItemMapper itemMapper;
    private final ItemImageMapper itemImageMapper;
    private final UserMapper userMapper;
    private final PickupCodeMapper pickupCodeMapper;
    private final DeliveryRecordMapper deliveryRecordMapper;
    private final PickupPointMapper pickupPointMapper;
    private final ReviewMapper reviewMapper;
    private final BargainMapper bargainMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final PickupSlotMapper pickupSlotMapper;
    private final SlotService slotService;
    private final NotificationService notificationService;
    private final CreditService creditService;

    @Value("${campus.pickup.code-expire-hours:72}")
    private long codeExpireHours;

    // ------------------------------------------------------------------ 下单

    @Transactional
    public Long create(Long buyerId, OrderDto.CreateReq req) {
        Item item = itemMapper.selectById(req.itemId());
        if (item == null) {
            throw BizException.notFound("物品不存在");
        }
        if (item.getSellerId().equals(buyerId)) {
            throw new BizException("不能预定自己发布的物品");
        }
        if (item.getStatus() != ItemService.ON_SALE) {
            throw new BizException("该物品当前不可预定（状态：" + itemStatusText(item.getStatus()) + "）");
        }
        User buyer = userMapper.selectById(buyerId);
        if (buyer == null) {
            throw BizException.notFound("用户不存在");
        }
        if (buyer.getAuthStatus() == null || buyer.getAuthStatus() != 2) {
            throw new BizException(40010, "请先完成实名认证后再下单");
        }
        if (buyer.getStatus() != null && buyer.getStatus() == 1) {
            throw BizException.forbidden("账号已被封禁，无法下单");
        }

        // 同一买家对同一物品存在未完结订单时不允许重复下单
        Long dup = orderMapper.selectCount(Wrappers.<Order>lambdaQuery()
                .eq(Order::getItemId, item.getItemId())
                .eq(Order::getBuyerId, buyerId)
                .in(Order::getStatus, WAIT_CONFIRM, RESERVED, DELIVERED));
        if (dup > 0) {
            throw new BizException("你已对该物品提交过预定，请勿重复操作");
        }

        Order o = new Order();
        o.setOrderNo(generateOrderNo());
        o.setItemId(item.getItemId());
        o.setBuyerId(buyerId);
        o.setSellerId(item.getSellerId());
        o.setTradeType(1);
        o.setAmount(item.getPrice());
        o.setStatus(WAIT_CONFIRM);
        o.setPayStatus(0);

        // 自提点 / 时段（B09 / S07）
        if (req.pointId() != null) {
            PickupPoint p = pickupPointMapper.selectById(req.pointId());
            if (p == null || (p.getStatus() != null && p.getStatus() == 0)) {
                throw BizException.param("自提点不存在或已停用");
            }
            o.setPointId(req.pointId());
        }
        if (req.slotId() != null) {
            PickupSlot slot = pickupSlotMapper.selectById(req.slotId());
            if (slot == null) throw BizException.param("自提时段不存在");
            if (o.getPointId() != null && !slot.getPointId().equals(o.getPointId())) {
                throw BizException.param("时段与自提点不匹配");
            }
            if (!slot.getSlotDate().isAfter(LocalDate.now().minusDays(1))) {
                throw BizException.param("不能选择已过去的时段");
            }
            slotService.acquire(req.slotId());
            o.setSlotId(req.slotId());
            if (o.getPointId() == null) o.setPointId(slot.getPointId());
        }

        // 议价成交（B06）：显式传入优先；未传则自动匹配「我与此物品已谈拢的报价」
        Long bargainId = req.bargainId();
        if (bargainId == null) {
            Bargain auto = findAcceptedBargain(item.getItemId(), buyerId);
            if (auto != null) bargainId = auto.getBargainId();
        }
        if (bargainId != null) {
            Bargain b = bargainMapper.selectById(bargainId);
            if (b == null) throw BizException.notFound("议价记录不存在");
            if (b.getStatus() == null || b.getStatus() != 1) {
                throw new BizException("该报价尚未被卖家接受");
            }
            ChatSession cs = chatSessionMapper.selectById(b.getSessionId());
            if (cs == null || !cs.getItemId().equals(item.getItemId())
                    || !cs.getBuyerId().equals(buyerId)) {
                throw BizException.param("议价记录与当前订单不匹配");
            }
            Long used = orderMapper.selectCount(Wrappers.<Order>lambdaQuery()
                    .eq(Order::getBargainId, bargainId)
                    .ne(Order::getStatus, CANCELLED));
            if (used > 0) throw new BizException("该报价已用于其他订单");
            o.setBargainId(b.getBargainId());
            o.setAmount(b.getPrice());
        }

        orderMapper.insert(o);

        // 物品锁定
        item.setStatus(ItemService.RESERVED);
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);

        writeLog(o.getOrderId(), null, WAIT_CONFIRM, buyerId,
                req.remark() == null || req.remark().isBlank() ? "买家提交预定" : "买家提交预定：" + req.remark());
        notificationService.send(item.getSellerId(), "ORDER", "收到新的预定",
                buyer.getNickname() + " 预定了「" + item.getTitle() + "」，请及时确认", "/order/" + o.getOrderId());
        return o.getOrderId();
    }

    /**
     * 找到「该买家 × 该物品」之间已接受、且未被订单占用的报价。
     * 报价可能由买家发起，也可能由卖家主动报优惠价，因此不限制 proposer。
     */
    public Bargain findAcceptedBargain(Long itemId, Long buyerId) {
        List<ChatSession> sessions = chatSessionMapper.selectList(Wrappers.<ChatSession>lambdaQuery()
                .eq(ChatSession::getItemId, itemId)
                .eq(ChatSession::getBuyerId, buyerId));
        if (sessions.isEmpty()) return null;
        List<Long> sids = sessions.stream().map(ChatSession::getSessionId).toList();
        List<Bargain> list = bargainMapper.selectList(Wrappers.<Bargain>lambdaQuery()
                .in(Bargain::getSessionId, sids)
                .eq(Bargain::getStatus, 1)
                .orderByDesc(Bargain::getBargainId));
        for (Bargain b : list) {
            Long used = orderMapper.selectCount(Wrappers.<Order>lambdaQuery()
                    .eq(Order::getBargainId, b.getBargainId())
                    .ne(Order::getStatus, CANCELLED));
            if (used == 0) return b;
        }
        return null;
    }

    private String generateOrderNo() {
        return LocalDateTime.now().format(NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    // ------------------------------------------------------------------ 卖家确认 / 取消

    @Transactional
    public void confirm(Long sellerId, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以确认预定");
        }
        if (o.getStatus() != WAIT_CONFIRM) {
            throw new BizException("当前状态不可确认（" + statusText(o.getStatus()) + "）");
        }
        o.setStatus(RESERVED);
        o.setConfirmedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        writeLog(orderId, WAIT_CONFIRM, RESERVED, sellerId, "卖家确认预定");
    }

    @Transactional
    public void cancel(Long userId, Long orderId, String reason) {
        Order o = mustGet(orderId);
        boolean isBuyer = o.getBuyerId().equals(userId);
        boolean isSeller = o.getSellerId().equals(userId);
        if (!isBuyer && !isSeller) {
            throw BizException.forbidden("无权操作该订单");
        }
        if (o.getStatus() != WAIT_CONFIRM && o.getStatus() != RESERVED) {
            throw new BizException("当前状态不可取消（" + statusText(o.getStatus()) + "）");
        }
        int from = o.getStatus();
        o.setStatus(CANCELLED);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);

        // 释放时段名额（S07）
        slotService.release(o.getSlotId());

        // 物品解锁
        Item item = itemMapper.selectById(o.getItemId());
        if (item != null && item.getStatus() == ItemService.RESERVED) {
            item.setStatus(ItemService.ON_SALE);
            item.setUpdatedAt(LocalDateTime.now());
            itemMapper.updateById(item);
        }
        // 换物单撤销时，把买家拿出的那件物品一起放回在售
        if (o.getGiveItemId() != null) {
            Item give = itemMapper.selectById(o.getGiveItemId());
            if (give != null && give.getStatus() == ItemService.RESERVED) {
                give.setStatus(ItemService.ON_SALE);
                give.setUpdatedAt(LocalDateTime.now());
                itemMapper.updateById(give);
            }
        }

        // 主动取消一方扣信用分
        creditService.change(userId, CreditService.ORDER_CANCEL, "ORDER", orderId);
        writeLog(orderId, from, CANCELLED, userId,
                (isBuyer ? "买家" : "卖家") + "取消订单" + (reason == null || reason.isBlank() ? "" : "：" + reason));
        Long peer = isBuyer ? o.getSellerId() : o.getBuyerId();
        notificationService.send(peer, "ORDER", "订单已取消",
                (isBuyer ? "买家" : "卖家") + "取消了订单" + (reason == null || reason.isBlank() ? "" : "：" + reason),
                "/order/" + orderId);
    }

    /** 卖家催取（S10）：提醒买家尽快到自提点取件 */
    public void urge(Long sellerId, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以催取");
        }
        if (o.getStatus() != DELIVERED) {
            throw new BizException("只有已投放待取件的订单可以催取");
        }
        DeliveryRecord dr = deliveryRecordMapper.selectOne(Wrappers.<DeliveryRecord>lambdaQuery()
                .eq(DeliveryRecord::getOrderId, orderId).last("limit 1"));
        long hours = dr == null || dr.getDeliveredAt() == null ? 0
                : java.time.Duration.between(dr.getDeliveredAt(), LocalDateTime.now()).toHours();
        writeLog(orderId, DELIVERED, DELIVERED, sellerId, "卖家催取（已投放 " + hours + " 小时）");
        notificationService.send(o.getBuyerId(), "PICKUP", "卖家提醒你尽快取件",
                "订单已投放 " + hours + " 小时，请尽快到自提点凭码取件", "/order/" + orderId);
    }

    /** 改约自提时段（S07）：买卖双方都可改，需在投放前 */
    @Transactional
    public Map<String, Object> changeSlot(Long uid, Long orderId, Long slotId) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(uid) && !o.getSellerId().equals(uid)) {
            throw BizException.forbidden("无权修改该订单");
        }
        if (o.getStatus() != WAIT_CONFIRM && o.getStatus() != RESERVED) {
            throw new BizException("当前状态不可改约时段（" + statusText(o.getStatus()) + "）");
        }
        PickupSlot slot = pickupSlotMapper.selectById(slotId);
        if (slot == null) throw BizException.notFound("时段不存在");
        if (o.getPointId() != null && !slot.getPointId().equals(o.getPointId())) {
            throw BizException.param("时段与约定自提点不一致");
        }
        Long old = o.getSlotId();
        slotService.acquire(slotId);
        o.setSlotId(slotId);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        slotService.release(old);
        writeLog(orderId, o.getStatus(), o.getStatus(), uid,
                "改约自提时段为 " + slot.getSlotDate() + " " + slot.getStartTime() + "-" + slot.getEndTime());
        Long peer = o.getBuyerId().equals(uid) ? o.getSellerId() : o.getBuyerId();
        notificationService.send(peer, "ORDER", "订单时段已调整",
                "订单改约到 " + slot.getSlotDate() + " " + slot.getStartTime() + "-" + slot.getEndTime(),
                "/order/" + orderId);
        return Map.of("orderId", orderId, "slotId", slotId);
    }

    // ---------------------------------------------------------- 换物转订单（Sprint 3）

    /**
     * 换物意向被接受后生成订单：
     * 差价 = 0 → trade_type 2（纯换物）；差价 > 0 → trade_type 3（换物 + 差价）。
     * 双方物品同时锁定为已预定。
     */
    @Transactional
    public Long createSwapOrder(Long buyerId, Long wantItemId, Long giveItemId,
                                java.math.BigDecimal priceDiff, Long intentId) {
        Item want = itemMapper.selectById(wantItemId);
        Item give = itemMapper.selectById(giveItemId);
        if (want == null || give == null) throw BizException.notFound("换物物品不存在");
        if (!give.getSellerId().equals(buyerId)) {
            throw BizException.param("只能用自己的物品参与换物");
        }
        if (want.getStatus() != ItemService.ON_SALE || give.getStatus() != ItemService.ON_SALE) {
            throw new BizException("换物物品当前不在售，无法成交");
        }

        Order o = new Order();
        o.setOrderNo(generateOrderNo());
        o.setItemId(wantItemId);
        o.setGiveItemId(giveItemId);
        o.setBuyerId(buyerId);
        o.setSellerId(want.getSellerId());
        o.setSwapIntentId(intentId);
        java.math.BigDecimal diff = priceDiff == null ? java.math.BigDecimal.ZERO : priceDiff;
        o.setTradeType(diff.signum() == 0 ? 2 : 3);
        o.setAmount(diff.abs());
        o.setStatus(WAIT_CONFIRM);
        o.setPayStatus(0);
        orderMapper.insert(o);

        want.setStatus(ItemService.RESERVED);
        want.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(want);
        give.setStatus(ItemService.RESERVED);
        give.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(give);

        writeLog(o.getOrderId(), null, WAIT_CONFIRM, buyerId,
                (o.getTradeType() == 2 ? "换物单" : "换物+差价单")
                        + "：用「" + give.getTitle() + "」换「" + want.getTitle() + "」"
                        + (diff.signum() == 0 ? "" : "，差价 ¥" + diff.abs().toPlainString()));
        notificationService.send(want.getSellerId(), "SWAP", "换物请求已成单",
                "「" + want.getTitle() + "」与「" + give.getTitle() + "」互换，请确认", "/order/" + o.getOrderId());
        return o.getOrderId();
    }

    /** 差价结算（S14，演示环境为线下/模拟结算） */
    @Transactional
    public void settleDiff(Long uid, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(uid) && !o.getSellerId().equals(uid)) {
            throw BizException.forbidden("无权结算该订单");
        }
        if (o.getTradeType() != 3) {
            throw new BizException("该订单不涉及差价");
        }
        if (o.getPayStatus() != null && o.getPayStatus() == 1) {
            throw new BizException("差价已结算，请勿重复操作");
        }
        o.setPayStatus(1);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        writeLog(orderId, o.getStatus(), o.getStatus(), uid,
                "差价 ¥" + o.getAmount().toPlainString() + " 已结算（线下扫码/现金）");
    }

    /** 订单时间线（B10 查看进度）：直接复用 order_log */
    public List<Map<String, Object>> timeline(Long uid, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(uid) && !o.getSellerId().equals(uid)
                && !Integer.valueOf(9).equals(com.campus.trade.common.UserContext.role())) {
            throw BizException.forbidden("无权查看该订单");
        }
        return orderLogMapper.selectList(Wrappers.<OrderLog>lambdaQuery()
                        .eq(OrderLog::getOrderId, orderId).orderByAsc(OrderLog::getCreatedAt))
                .stream().map(l -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("fromStatus", l.getFromStatus());
                    m.put("toStatus", l.getToStatus());
                    m.put("toStatusText", statusText(l.getToStatus()));
                    m.put("remark", l.getRemark());
                    m.put("createdAt", l.getCreatedAt());
                    return m;
                }).toList();
    }

    // ------------------------------------------------------------------ 投放

    @Transactional
    public String deliver(Long sellerId, Long orderId, OrderDto.DeliverReq req) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以登记投放");
        }
        if (o.getStatus() != RESERVED) {
            throw new BizException("只有已预定状态才能登记投放（当前：" + statusText(o.getStatus()) + "）");
        }
        PickupPoint point = pickupPointMapper.selectById(req.pointId());
        if (point == null || (point.getStatus() != null && point.getStatus() == 0)) {
            throw BizException.param("自提点不存在或已停用");
        }

        DeliveryRecord rec = new DeliveryRecord();
        rec.setOrderId(orderId);
        rec.setPointId(req.pointId());
        rec.setPhotoUrl(req.photoUrl());
        rec.setWatermarkTime(LocalDateTime.now());
        rec.setWatermarkLbs(point.getBuilding());
        rec.setDeliveredAt(LocalDateTime.now());
        deliveryRecordMapper.insert(rec);

        String code = issueCode(orderId);

        o.setStatus(DELIVERED);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        writeLog(orderId, RESERVED, DELIVERED, sellerId,
                "卖家投放至「" + point.getName() + "」，取件码已下发");
        notificationService.send(o.getBuyerId(), "PICKUP", "物品已到自提点",
                "「" + (itemMapper.selectById(o.getItemId()) == null ? "物品"
                        : itemMapper.selectById(o.getItemId()).getTitle())
                        + "」已投放到「" + point.getName() + "」，取件码 " + code, "/order/" + orderId);
        return code;
    }

    /** 生成 6 位数字取件码，全局唯一 */
    private String issueCode(Long orderId) {
        PickupCode exist = pickupCodeMapper.selectOne(
                Wrappers.<PickupCode>lambdaQuery().eq(PickupCode::getOrderId, orderId).last("limit 1"));
        if (exist != null) {
            exist.setStatus(exist.getStatus());
            return exist.getCode();
        }
        String code;
        int guard = 0;
        do {
            code = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
            guard++;
        } while (pickupCodeMapper.selectCount(
                Wrappers.<PickupCode>lambdaQuery().eq(PickupCode::getCode, code)) > 0 && guard < 20);

        PickupCode pc = new PickupCode();
        pc.setOrderId(orderId);
        pc.setCode(code);
        pc.setStatus(0);
        pc.setIssuedAt(LocalDateTime.now());
        pc.setExpireAt(LocalDateTime.now().plusHours(codeExpireHours));
        pickupCodeMapper.insert(pc);
        return code;
    }

    // ------------------------------------------------------------------ 核销

    @Transactional
    public void pickup(Long buyerId, Long orderId, String code) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(buyerId)) {
            throw BizException.forbidden("只有买家可以核销取件");
        }
        if (o.getStatus() != DELIVERED) {
            throw new BizException("当前状态不可取件（" + statusText(o.getStatus()) + "）");
        }
        PickupCode pc = pickupCodeMapper.selectOne(
                Wrappers.<PickupCode>lambdaQuery().eq(PickupCode::getOrderId, orderId).last("limit 1"));
        if (pc == null) {
            throw new BizException("取件码不存在，请联系卖家重新投放");
        }
        if (pc.getStatus() != null && pc.getStatus() == 1) {
            throw new BizException("该取件码已被使用");
        }
        if (pc.getStatus() != null && pc.getStatus() == 3) {
            throw new BizException("该取件码已作废");
        }
        if (pc.getExpireAt() != null && pc.getExpireAt().isBefore(LocalDateTime.now())) {
            pc.setStatus(2);
            pickupCodeMapper.updateById(pc);
            throw new BizException("取件码已过期，请联系卖家重新登记投放");
        }
        if (!pc.getCode().equals(code.trim())) {
            throw new BizException("取件码不正确");
        }

        pc.setStatus(1);
        pc.setUsedAt(LocalDateTime.now());
        pickupCodeMapper.updateById(pc);

        o.setStatus(FINISHED);
        o.setFinishedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);

        Item item = itemMapper.selectById(o.getItemId());
        if (item != null) {
            item.setStatus(ItemService.SOLD);
            item.setUpdatedAt(LocalDateTime.now());
            itemMapper.updateById(item);
        }

        creditService.change(o.getBuyerId(), CreditService.ORDER_FINISH, "ORDER", orderId);
        creditService.change(o.getSellerId(), CreditService.ORDER_FINISH, "ORDER", orderId);
        writeLog(orderId, DELIVERED, FINISHED, buyerId, "买家凭码取件成功，交易完成");
    }

    // ---------------------------------------------------------- 管理员核销

    /**
     * 管理员（自提点）扫码预览：只读，不消耗取件码。
     * 返回订单与双方信息，供前台二次确认。
     */
    public Map<String, Object> adminPickupPreview(String code) {
        PickupCode pc = findUsableCode(code);
        Order o = mustGet(pc.getOrderId());
        if (o.getStatus() != DELIVERED) {
            throw new BizException("订单当前状态不可核销（" + statusText(o.getStatus()) + "）");
        }
        Item item = itemMapper.selectById(o.getItemId());
        User buyer = userMapper.selectById(o.getBuyerId());
        User seller = userMapper.selectById(o.getSellerId());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", pc.getCode());
        m.put("expireAt", pc.getExpireAt());
        m.put("orderId", o.getOrderId());
        m.put("orderNo", o.getOrderNo());
        m.put("itemTitle", item != null ? item.getTitle() : "-");
        m.put("amount", o.getAmount());
        m.put("tradeType", o.getTradeType());
        m.put("buyerNickname", buyer != null ? buyer.getNickname() : "-");
        m.put("buyerStudentNo", buyer != null ? buyer.getStudentNo() : "-");
        m.put("sellerNickname", seller != null ? seller.getNickname() : "-");
        m.put("sellerStudentNo", seller != null ? seller.getStudentNo() : "-");
        return m;
    }

    /**
     * 管理员（自提点）凭码核销：校验码有效性与订单状态后完成交易。
     * 与买家自助核销共用状态流转，但记录的操作者是管理员。
     */
    @Transactional
    public Map<String, Object> adminPickup(Long adminId, String code) {
        PickupCode pc = findUsableCode(code);
        Order o = mustGet(pc.getOrderId());
        if (o.getStatus() != DELIVERED) {
            throw new BizException("订单当前状态不可核销（" + statusText(o.getStatus()) + "）");
        }

        pc.setStatus(1);
        pc.setUsedAt(LocalDateTime.now());
        pickupCodeMapper.updateById(pc);

        o.setStatus(FINISHED);
        o.setFinishedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);

        Item item = itemMapper.selectById(o.getItemId());
        if (item != null) {
            item.setStatus(ItemService.SOLD);
            item.setUpdatedAt(LocalDateTime.now());
            itemMapper.updateById(item);
        }

        creditService.change(o.getBuyerId(), CreditService.ORDER_FINISH, "ORDER", o.getOrderId());
        creditService.change(o.getSellerId(), CreditService.ORDER_FINISH, "ORDER", o.getOrderId());
        writeLog(o.getOrderId(), DELIVERED, FINISHED, adminId,
                "自提点管理员核销取件码 " + pc.getCode() + "，交易完成");

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderId", o.getOrderId());
        m.put("orderNo", o.getOrderNo());
        m.put("itemTitle", item != null ? item.getTitle() : "-");
        return m;
    }

    /** 按码查找取件码记录并校验状态/有效期（预览与核销共用） */
    private PickupCode findUsableCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new BizException("请输入取件码");
        }
        PickupCode pc = pickupCodeMapper.selectOne(Wrappers.<PickupCode>lambdaQuery()
                .eq(PickupCode::getCode, code.trim()).last("limit 1"));
        if (pc == null) {
            throw new BizException("取件码不存在，请核对后重试");
        }
        if (pc.getStatus() != null && pc.getStatus() == 1) {
            throw new BizException("该取件码已被使用");
        }
        if (pc.getStatus() != null && pc.getStatus() == 3) {
            throw new BizException("该取件码已作废");
        }
        if (pc.getExpireAt() != null && pc.getExpireAt().isBefore(LocalDateTime.now())) {
            pc.setStatus(2);
            pickupCodeMapper.updateById(pc);
            throw new BizException("取件码已过期，请联系卖家重新登记投放");
        }
        return pc;
    }

    // ------------------------------------------------------------------ 评价

    @Transactional
    public void review(Long fromUserId, Long orderId, OrderDto.ReviewReq req) {
        Order o = mustGet(orderId);
        if (o.getStatus() != FINISHED) {
            throw new BizException("订单完成后才能评价");
        }
        boolean isBuyer = o.getBuyerId().equals(fromUserId);
        boolean isSeller = o.getSellerId().equals(fromUserId);
        if (!isBuyer && !isSeller) {
            throw BizException.forbidden("无权评价该订单");
        }
        Long toUserId = isBuyer ? o.getSellerId() : o.getBuyerId();

        Long dup = reviewMapper.selectCount(Wrappers.<Review>lambdaQuery()
                .eq(Review::getOrderId, orderId)
                .eq(Review::getFromUserId, fromUserId));
        if (dup > 0) {
            throw new BizException("你已评价过该订单");
        }

        Review r = new Review();
        r.setOrderId(orderId);
        r.setFromUserId(fromUserId);
        r.setToUserId(toUserId);
        r.setScore(req.score());
        r.setContent(req.content());
        r.setVisible(1);
        reviewMapper.insert(r);

        if (req.score() == 5) {
            creditService.change(toUserId, CreditService.REVIEW_FIVE_STAR, "REVIEW", r.getReviewId());
        } else if (req.score() == 4) {
            creditService.change(toUserId, CreditService.REVIEW_FOUR_STAR, "REVIEW", r.getReviewId());
        } else if (req.score() <= 2) {
            creditService.change(toUserId, -3, "REVIEW", r.getReviewId());
        }
        writeLog(orderId, FINISHED, FINISHED, fromUserId,
                (isBuyer ? "买家" : "卖家") + "提交评价 " + req.score() + " 星");
    }

    // ------------------------------------------------------------------ 查询

    public PageResult<OrderVO> list(Long userId, String side, Integer status, long page, long size) {
        LambdaQueryWrapper<Order> qw = Wrappers.<Order>lambdaQuery();
        if ("seller".equals(side)) {
            qw.eq(Order::getSellerId, userId);
        } else if ("buyer".equals(side)) {
            qw.eq(Order::getBuyerId, userId);
        } else {
            qw.and(w -> w.eq(Order::getBuyerId, userId).or().eq(Order::getSellerId, userId));
        }
        qw.eq(status != null, Order::getStatus, status)
                .orderByDesc(Order::getCreatedAt);
        Page<Order> p = orderMapper.selectPage(new Page<>(page, size), qw);
        return new PageResult<>(assemble(p.getRecords(), userId, false), p.getTotal(), page, size);
    }

    public OrderVO detail(Long orderId, Long viewerId) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(viewerId) && !o.getSellerId().equals(viewerId)) {
            throw BizException.forbidden("无权查看该订单");
        }
        return assemble(List.of(o), viewerId, true).get(0);
    }

    public List<OrderVO> assemble(List<Order> orders, Long viewerId, boolean withLogs) {
        if (orders.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> orderIds = orders.stream().map(Order::getOrderId).toList();
        List<Long> itemIds = orders.stream().map(Order::getItemId).distinct().toList();
        Set<Long> userIds = new HashSet<>();
        orders.forEach(o -> {
            userIds.add(o.getBuyerId());
            userIds.add(o.getSellerId());
        });

        Map<Long, Item> itemMap = itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity(), (a, b) -> a));
        Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity(), (a, b) -> a));

        Map<Long, String> coverMap = new HashMap<>();
        for (ItemImage img : itemImageMapper.selectList(Wrappers.<ItemImage>lambdaQuery()
                .in(ItemImage::getItemId, itemIds).orderByAsc(ItemImage::getSortNo))) {
            coverMap.putIfAbsent(img.getItemId(), img.getUrl());
        }

        Map<Long, PickupCode> codeMap = new HashMap<>();
        for (PickupCode pc : pickupCodeMapper.selectList(
                Wrappers.<PickupCode>lambdaQuery().in(PickupCode::getOrderId, orderIds))) {
            codeMap.put(pc.getOrderId(), pc);
        }

        Map<Long, DeliveryRecord> recMap = new HashMap<>();
        for (DeliveryRecord dr : deliveryRecordMapper.selectList(
                Wrappers.<DeliveryRecord>lambdaQuery().in(DeliveryRecord::getOrderId, orderIds))) {
            recMap.put(dr.getOrderId(), dr);
        }

        Set<Long> pointIds = new HashSet<>();
        recMap.values().forEach(r -> pointIds.add(r.getPointId()));
        orders.forEach(o -> {
            if (o.getPointId() != null) pointIds.add(o.getPointId());
        });
        Map<Long, PickupPoint> pointMap = pointIds.isEmpty() ? Map.of()
                : pickupPointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(PickupPoint::getPointId, Function.identity(), (a, b) -> a));

        Set<Long> slotIds = orders.stream().map(Order::getSlotId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, PickupSlot> slotMap = slotIds.isEmpty() ? Map.of()
                : pickupSlotMapper.selectBatchIds(slotIds).stream()
                .collect(Collectors.toMap(PickupSlot::getSlotId, Function.identity(), (a, b) -> a));

        Set<Long> giveIds = orders.stream().map(Order::getGiveItemId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Item> giveMap = giveIds.isEmpty() ? Map.of()
                : itemMapper.selectBatchIds(giveIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity(), (a, b) -> a));
        Map<Long, String> giveCover = new HashMap<>();
        if (!giveIds.isEmpty()) {
            for (ItemImage img : itemImageMapper.selectList(Wrappers.<ItemImage>lambdaQuery()
                    .in(ItemImage::getItemId, giveIds).orderByAsc(ItemImage::getSortNo))) {
                giveCover.putIfAbsent(img.getItemId(), img.getUrl());
            }
        }

        List<Review> reviews = reviewMapper.selectList(
                Wrappers.<Review>lambdaQuery().in(Review::getOrderId, orderIds));
        Map<Long, Review> myReview = new HashMap<>();
        Map<Long, Set<Long>> reviewedWho = new HashMap<>();
        for (Review r : reviews) {
            if (viewerId != null && r.getFromUserId().equals(viewerId)) {
                myReview.put(r.getOrderId(), r);
            }
            reviewedWho.computeIfAbsent(r.getOrderId(), k -> new HashSet<>()).add(r.getFromUserId());
        }

        Map<Long, List<OrderLog>> logMap = new HashMap<>();
        if (withLogs) {
            for (OrderLog l : orderLogMapper.selectList(Wrappers.<OrderLog>lambdaQuery()
                    .in(OrderLog::getOrderId, orderIds).orderByAsc(OrderLog::getCreatedAt))) {
                logMap.computeIfAbsent(l.getOrderId(), k -> new ArrayList<>()).add(l);
            }
        }

        List<OrderVO> out = new ArrayList<>();
        for (Order o : orders) {
            OrderVO vo = new OrderVO();
            vo.setOrderId(o.getOrderId());
            vo.setOrderNo(o.getOrderNo());
            vo.setItemId(o.getItemId());
            vo.setBuyerId(o.getBuyerId());
            vo.setSellerId(o.getSellerId());
            vo.setTradeType(o.getTradeType());
            vo.setAmount(o.getAmount());
            vo.setStatus(o.getStatus());
            vo.setStatusText(statusText(o.getStatus()));
            vo.setConfirmedAt(o.getConfirmedAt());
            vo.setFinishedAt(o.getFinishedAt());
            vo.setCreatedAt(o.getCreatedAt());

            Item it = itemMap.get(o.getItemId());
            vo.setItemTitle(it == null ? "物品已删除" : it.getTitle());
            vo.setItemCover(coverMap.get(o.getItemId()));

            User buyer = userMap.get(o.getBuyerId());
            User seller = userMap.get(o.getSellerId());
            vo.setBuyerNickname(buyer == null ? "-" : buyer.getNickname());
            vo.setSellerNickname(seller == null ? "-" : seller.getNickname());

            boolean viewerIsBuyer = viewerId != null && viewerId.equals(o.getBuyerId());
            User counter = viewerIsBuyer ? seller : buyer;
            vo.setCounterpartNickname(counter == null ? "-" : counter.getNickname());
            vo.setCounterpartCredit(counter == null ? null : counter.getCreditScore());

            PickupCode pc = codeMap.get(o.getOrderId());
            if (pc != null) {
                // 取件码只给买家看；卖家在投放时已知道，也可见无妨，但为隐私只给买家
                if (viewerIsBuyer) {
                    vo.setPickupCode(pc.getCode());
                }
                vo.setCodeStatus(pc.getStatus());
                vo.setCodeExpireAt(pc.getExpireAt());
            }

            DeliveryRecord dr = recMap.get(o.getOrderId());
            if (dr != null) {
                vo.setPointName(pointMap.get(dr.getPointId()) == null ? null
                        : pointMap.get(dr.getPointId()).getName());
                vo.setDeliveryPhoto(dr.getPhotoUrl());
                vo.setDeliveredAt(dr.getDeliveredAt());
            }
            vo.setPointId(o.getPointId());
            PickupPoint pp = o.getPointId() == null ? null : pointMap.get(o.getPointId());
            if (vo.getPointName() == null && pp != null) {
                vo.setPointName(pp.getName());
            }
            vo.setSlotId(o.getSlotId());
            PickupSlot slot = o.getSlotId() == null ? null : slotMap.get(o.getSlotId());
            if (slot != null) {
                vo.setSlotText(slot.getSlotDate() + " " + slot.getStartTime() + "-" + slot.getEndTime());
            }
            vo.setPayStatus(o.getPayStatus());
            vo.setTradeTypeText(o.getTradeType() == null ? "-" : switch (o.getTradeType()) {
                case 1 -> "现金购买";
                case 2 -> "以物换物";
                case 3 -> "换物 + 差价";
                default -> "未知";
            });
            if (o.getGiveItemId() != null) {
                vo.setGiveItemId(o.getGiveItemId());
                Item gi = giveMap.get(o.getGiveItemId());
                vo.setGiveItemTitle(gi == null ? "物品已删除" : gi.getTitle());
                vo.setGiveItemCover(giveCover.get(o.getGiveItemId()));
            }

            Review mine = myReview.get(o.getOrderId());
            vo.setMyScore(mine == null ? null : mine.getScore());

            Set<Long> who = reviewedWho.getOrDefault(o.getOrderId(), Set.of());
            Long peerId = viewerIsBuyer ? o.getSellerId() : o.getBuyerId();
            vo.setPeerReviewed(who.contains(peerId));

            if (withLogs) {
                vo.setLogs(logMap.getOrDefault(o.getOrderId(), List.of()).stream().map(l -> {
                    OrderVO.LogVO lv = new OrderVO.LogVO();
                    lv.setFromStatus(l.getFromStatus());
                    lv.setToStatus(l.getToStatus());
                    lv.setRemark(l.getRemark());
                    lv.setCreatedAt(l.getCreatedAt());
                    return lv;
                }).collect(Collectors.toList()));
            }
            out.add(vo);
        }
        return out;
    }

    private void writeLog(Long orderId, Integer from, Integer to, Long operatorId, String remark) {
        OrderLog l = new OrderLog();
        l.setOrderId(orderId);
        l.setFromStatus(from == null ? -1 : from);
        l.setToStatus(to);
        l.setOperatorId(operatorId);
        l.setRemark(remark);
        orderLogMapper.insert(l);
    }

    private Order mustGet(Long orderId) {
        Order o = orderMapper.selectById(orderId);
        if (o == null) {
            throw BizException.notFound("订单不存在");
        }
        return o;
    }

    public static String statusText(Integer s) {
        if (s == null) return "-";
        return switch (s) {
            case WAIT_CONFIRM -> "待卖家确认";
            case RESERVED -> "已预定";
            case DELIVERED -> "已投放待取件";
            case FINISHED -> "已完成";
            case CANCELLED -> "已取消";
            case FROZEN -> "异常冻结";
            default -> "未知";
        };
    }

    public static String itemStatusText(Integer s) {
        if (s == null) return "-";
        return switch (s) {
            case ItemService.DRAFT -> "草稿";
            case ItemService.PENDING -> "待审核";
            case ItemService.ON_SALE -> "在售";
            case ItemService.RESERVED -> "已预定";
            case ItemService.OFF_SHELF -> "已下架";
            case ItemService.SOLD -> "已售出";
            case ItemService.REJECTED -> "审核不通过";
            default -> "未知";
        };
    }
}
