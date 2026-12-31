package com.campus.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.common.StudentLifecycle;
import com.campus.trade.dto.OrderDto;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import com.campus.trade.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
            FINISHED = 3, CANCELLED = 4, FROZEN = 5, RENTING = 6, RETURNING = 7;

    /** 交易类型：4 物品租借（1 现金购买 2 以物换物 3 换物+差价） */
    public static final int TRADE_RENT = 4;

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
    private final WalletService walletService;
    private final StudentLifecycle studentLifecycle;

    @Value("${campus.pickup.code-expire-hours:72}")
    private long codeExpireHours;

    /**
     * 原子锁定物品：仅当物品仍为「在售」时才置为「已预定」。
     * 影响行数为 0 说明物品已被其他买家抢先锁定，抛异常并由事务回滚本次下单，
     * 从根本上避免「一物二卖」。调用方需处于事务中且已做前置校验。
     */
    private void lockItemAtomic(Long itemId) {
        LambdaUpdateWrapper<Item> uw = Wrappers.<Item>lambdaUpdate()
                .eq(Item::getItemId, itemId)
                .eq(Item::getStatus, ItemService.ON_SALE)
                .set(Item::getStatus, ItemService.RESERVED)
                .set(Item::getUpdatedAt, LocalDateTime.now());
        int rows = itemMapper.update(null, uw);
        if (rows == 0) {
            throw new BizException("手慢了，该物品已被其他同学预定");
        }
    }

    /** 平台抽成费率：0.05 表示成交金额的 5% */
    @Value("${campus.commission.rate:0.05}")
    private BigDecimal commissionRate;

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
        // 信用分受限（< 60）时禁止下单购买
        creditService.assertNotRestricted(buyer, "下单购买");
        // 已毕业学生账号仅可浏览，不能下单购买
        studentLifecycle.assertCanTrade(buyer, "下单购买");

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

        // 约定碰头地点 / 时间（面对面交付：双方自行协商，选填）
        if (req.meetPlace() != null && !req.meetPlace().isBlank()) {
            o.setMeetPlace(req.meetPlace().trim());
        }
        if (req.meetTime() != null) {
            o.setMeetTime(req.meetTime());
        }

        // 历史字段：自提点 / 时段（B09 / S07，新版界面不再传，保留兼容旧接口）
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

        // 原子锁定物品：并发下只有一个买家能把「在售」改成「已预定」，其余回滚
        lockItemAtomic(item.getItemId());

        orderMapper.insert(o);

        writeLog(o.getOrderId(), null, WAIT_CONFIRM, buyerId,
                req.remark() == null || req.remark().isBlank() ? "买家提交预定" : "买家提交预定：" + req.remark());
        notificationService.send(item.getSellerId(), "ORDER", "收到新的预定",
                buyer.getNickname() + " 预定了「" + item.getTitle() + "」，请及时确认", "/order/" + o.getOrderId());
        return o.getOrderId();
    }

    /**
     * 提交租借申请：物品须开启租借且在售；租金合计 = 日租金 × 租期，押金按物品当前配置快照。
     * 后续流程复用 卖家确认 → 投放 → 当面验货签收，签收后进入「租借中」而非直接完成。
     */
    @Transactional
    public Long createRent(Long buyerId, OrderDto.RentReq req) {
        Item item = itemMapper.selectById(req.itemId());
        if (item == null) {
            throw BizException.notFound("物品不存在");
        }
        if (item.getSellerId().equals(buyerId)) {
            throw new BizException("不能租借自己发布的物品");
        }
        if (item.getRentEnabled() == null || item.getRentEnabled() != 1
                || item.getRentPrice() == null || item.getRentPrice().signum() <= 0) {
            throw new BizException("该物品未开启租借");
        }
        if (item.getStatus() != ItemService.ON_SALE) {
            throw new BizException("该物品当前不可租借（状态：" + itemStatusText(item.getStatus()) + "）");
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
        // 信用分受限（< 60）时禁止下单租借
        creditService.assertNotRestricted(buyer, "下单租借");
        // 已毕业学生账号仅可浏览，不能下单租借
        studentLifecycle.assertCanTrade(buyer, "下单租借");
        Long dup = orderMapper.selectCount(Wrappers.<Order>lambdaQuery()
                .eq(Order::getItemId, item.getItemId())
                .eq(Order::getBuyerId, buyerId)
                .in(Order::getStatus, WAIT_CONFIRM, RESERVED, DELIVERED, RENTING, RETURNING));
        if (dup > 0) {
            throw new BizException("你已对该物品提交过申请，请勿重复操作");
        }

        int days = req.days();
        BigDecimal rent = item.getRentPrice().multiply(BigDecimal.valueOf(days)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal deposit = item.getDepositAmount() == null ? BigDecimal.ZERO : item.getDepositAmount();

        Order o = new Order();
        o.setOrderNo(generateOrderNo());
        o.setItemId(item.getItemId());
        o.setBuyerId(buyerId);
        o.setSellerId(item.getSellerId());
        o.setTradeType(TRADE_RENT);
        o.setAmount(rent);
        o.setStatus(WAIT_CONFIRM);
        o.setPayStatus(0);
        o.setRentDays(days);
        o.setRentPrice(item.getRentPrice());
        o.setDepositAmount(deposit);

        // 约定碰头地点 / 时间（面对面交付：双方自行协商，选填）
        if (req.meetPlace() != null && !req.meetPlace().isBlank()) {
            o.setMeetPlace(req.meetPlace().trim());
        }
        if (req.meetTime() != null) {
            o.setMeetTime(req.meetTime());
        }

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

        // 原子锁定物品：并发下只有一个租借申请能把「在售」改成「已预定」，其余回滚
        lockItemAtomic(item.getItemId());

        orderMapper.insert(o);

        // 线上结算：租金 + 押金从买家余额一次性支付，余额不足直接抛异常并回滚下单（含物品锁）
        BigDecimal payable = rent.add(deposit).setScale(2, RoundingMode.HALF_UP);
        walletService.pay(buyerId, payable, o.getOrderId(),
                "租借预付：租金 ¥" + rent + " + 押金 ¥" + deposit);
        o.setPayStatus(1);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);

        writeLog(o.getOrderId(), null, WAIT_CONFIRM, buyerId,
                "买家提交租借申请：租期 " + days + " 天，租金 ¥" + rent + "，押金 ¥" + deposit
                        + "；已在线支付 ¥" + payable
                        + (req.remark() == null || req.remark().isBlank() ? "" : "；留言：" + req.remark()));
        notificationService.send(item.getSellerId(), "ORDER", "收到新的租借申请",
                buyer.getNickname() + " 想租「" + item.getTitle() + "」" + days + " 天，请及时确认",
                "/order/" + o.getOrderId());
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
        // 租借单取消：已在线支付的租金+押金原路退回买家余额
        BigDecimal refunded = refundRentPrepay(o);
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
        String cancelText = (isBuyer ? "买家" : "卖家") + "取消订单"
                + (reason == null || reason.isBlank() ? "" : "：" + reason)
                + (refunded.signum() > 0 ? "；已在线支付的 ¥" + refunded + " 原路退回买家余额" : "");
        writeLog(orderId, from, CANCELLED, userId, cancelText);
        Long peer = isBuyer ? o.getSellerId() : o.getBuyerId();
        notificationService.send(peer, "ORDER", "订单已取消", cancelText, "/order/" + orderId);
        if (refunded.signum() > 0 && !isBuyer) {
            notificationService.send(o.getBuyerId(), "WALLET", "租借预付款已退回",
                    "卖家取消了租借订单，已在线支付的 ¥" + refunded + " 已原路退回你的钱包余额", "/wallet");
        }
    }

    /** 卖家催签收（S10）：提醒买家尽快碰头验货签收 */
    public void urge(Long sellerId, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以催签收");
        }
        if (o.getStatus() != DELIVERED) {
            throw new BizException("只有待收货的订单可以催签收");
        }
        DeliveryRecord dr = deliveryRecordMapper.selectOne(Wrappers.<DeliveryRecord>lambdaQuery()
                .eq(DeliveryRecord::getOrderId, orderId).last("limit 1"));
        long hours = dr == null || dr.getDeliveredAt() == null ? 0
                : java.time.Duration.between(dr.getDeliveredAt(), LocalDateTime.now()).toHours();
        writeLog(orderId, DELIVERED, DELIVERED, sellerId, "卖家催签收（已交付 " + hours + " 小时）");
        notificationService.send(o.getBuyerId(), "ORDER", "卖家提醒你尽快验货签收",
                "订单已交付 " + hours + " 小时，请与卖家碰头验货并凭码签收", "/order/" + orderId);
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
        // 信用分受限（< 60）时禁止换物成交
        User initiator = userMapper.selectById(buyerId);
        creditService.assertNotRestricted(initiator, "发起换物");
        // 已毕业学生账号仅可浏览，不能发起或参与换物
        studentLifecycle.assertCanTrade(initiator, "发起换物");
        studentLifecycle.assertCanTrade(userMapper.selectById(want.getSellerId()), "参与换物");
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
            throw BizException.forbidden("只有卖家可以登记交付");
        }
        if (o.getStatus() != RESERVED) {
            throw new BizException("只有已预定状态才能登记交付（当前：" + statusText(o.getStatus()) + "）");
        }
        // 面对面交付不绑定固定点位：历史接口若传了 pointId 仍校验；不传则用双方约定的碰头地点
        PickupPoint point = req.pointId() == null ? null : pickupPointMapper.selectById(req.pointId());
        if (req.pointId() != null && (point == null || (point.getStatus() != null && point.getStatus() == 0))) {
            throw BizException.param("自提点不存在或已停用");
        }
        // 交付时卖家可补充/确认约定碰头地点，优先于下单时填的地点
        String meetPlace = req.meetPlace() == null ? null : req.meetPlace().trim();
        if (meetPlace != null && !meetPlace.isEmpty()) {
            o.setMeetPlace(meetPlace);
        }
        if (req.meetTime() != null) {
            o.setMeetTime(req.meetTime());
        }
        String meetText = o.getMeetPlace();
        if (meetText == null || meetText.isBlank()) {
            meetText = point != null ? point.getName() : "双方当面协商地点";
        }

        DeliveryRecord rec = new DeliveryRecord();
        rec.setOrderId(orderId);
        rec.setPointId(req.pointId());
        rec.setPhotoUrl(req.photoUrl());
        rec.setWatermarkTime(LocalDateTime.now());
        rec.setWatermarkLbs(meetText.length() > 60 ? meetText.substring(0, 60) : meetText);
        rec.setDeliveredAt(LocalDateTime.now());
        deliveryRecordMapper.insert(rec);

        String code = issueCode(orderId);

        o.setStatus(DELIVERED);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);
        writeLog(orderId, RESERVED, DELIVERED, sellerId,
                "卖家登记当面交付（碰头地点：" + meetText + "），取件码已下发");
        Item item = itemMapper.selectById(o.getItemId());
        String title = item == null ? "物品" : item.getTitle();
        notificationService.send(o.getBuyerId(), "PICKUP", "卖家已登记交付，请碰头验货",
                "「" + title + "」约定在「" + meetText + "」碰头，取件码 " + code + "，请当面验货后签收", "/order/" + orderId);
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

    // ------------------------------------------------------------------ 面对面验货签收

    /** 验收结论：1 完好签收 2 质量拒收（买家无影响） 3 不想要拒收（卖家可差评） */
    public static final int ACCEPT_OK = 1, ACCEPT_QUALITY = 2, ACCEPT_UNWANTED = 3;

    /**
     * 买家当面验货并提交结论（面对面交付）。
     * 新流程：买家负责验货并登记结论，卖家负责输码确认完成。
     *  - 完好签收：仅登记「买家已验货完好」，订单仍停在待收货，等卖家输入取件码才真正完成；
     *  - 质量拒收：对买家无任何影响，订单立即退回卖家重新上架（无需卖家输码）；
     *  - 不想要拒收：同质量拒收退回卖家，且标记卖家可对买家评价一次差评。
     * 取件码只作为碰头凭证，是否完成交易由「买家验货完好 + 卖家输码」两步共同决定。
     */
    @Transactional
    public void pickup(Long buyerId, Long orderId, OrderDto.PickupReq req) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(buyerId)) {
            throw BizException.forbidden("只有买家可以验货签收");
        }
        if (o.getStatus() != DELIVERED) {
            throw new BizException("当前状态不可验货签收（" + statusText(o.getStatus()) + "）");
        }

        Integer result = req.acceptResult();
        if (result == null || (result != ACCEPT_OK && result != ACCEPT_QUALITY && result != ACCEPT_UNWANTED)) {
            throw BizException.param("请选择验货结论：完好签收 / 质量拒收 / 不想要拒收");
        }
        String remark = req.remark() == null ? "" : req.remark().trim();
        LocalDateTime now = LocalDateTime.now();

        // 原子占用订单状态：并发下只有一个验货请求能改走 DELIVERED，其余直接失败，避免重复处理。
        LambdaUpdateWrapper<Order> occ = Wrappers.<Order>lambdaUpdate()
                .eq(Order::getOrderId, orderId)
                .eq(Order::getStatus, DELIVERED)
                .set(Order::getUpdatedAt, now);
        if (result == ACCEPT_OK) {
            // 完好签收：仅记录买家已验货完好，订单状态保持待收货，等卖家输码确认完成
            occ.set(Order::getAcceptStatus, ACCEPT_OK)
               .set(Order::getAcceptedAt, now)
               .set(Order::getAcceptRemark, remark);
            if (orderMapper.update(null, occ) == 0) {
                throw new BizException("该订单正在处理中或已被验货，请勿重复操作");
            }
            writeLog(orderId, DELIVERED, DELIVERED, buyerId,
                    "买家当面验货完好，已登记签收结论，等待卖家输码确认完成"
                            + (remark.isEmpty() ? "" : "；备注：" + remark));
            notificationService.send(o.getSellerId(), "ORDER", "买家已验货完好，请输码完成交易",
                    "买家当面验货完好，请把取件码在平台输入以完成交易。订单 #" + orderId, "/order/" + orderId);
            return;
        }

        // 拒收：立即退回卖家重新上架，买家不受任何信用处罚，无需卖家输码
        occ.set(Order::getStatus, CANCELLED)
           .set(Order::getAcceptStatus, result)
           .set(Order::getAcceptRemark, remark)
           .set(Order::getRefuseReason, remark)
           .set(Order::getReviewedBySeller, 0)
           .set(Order::getAcceptedAt, now);
        if (orderMapper.update(null, occ) == 0) {
            throw new BizException("该订单正在处理中或已被验货，请勿重复操作");
        }
        o.setStatus(CANCELLED);
        o.setAcceptStatus(result);
        o.setAcceptRemark(remark);
        o.setRefuseReason(remark);
        o.setReviewedBySeller(0);
        o.setAcceptedAt(now);
        // 租借单拒收：已在线支付的租金+押金原路退回买家余额
        BigDecimal refunded = refundRentPrepay(o);
        orderMapper.updateById(o);

        slotService.release(o.getSlotId());
        releaseItemForCancel(o);

        String label = result == ACCEPT_QUALITY ? "物品质量问题拒收" : "不想要了拒收";
        writeLog(orderId, DELIVERED, CANCELLED, buyerId,
                "买家当面验货后" + label + "，订单退回卖家，买家无信用影响"
                        + (refunded.signum() > 0 ? "；已在线支付的 ¥" + refunded + " 原路退回买家余额" : "")
                        + (remark.isEmpty() ? "" : "：" + remark));

        if (result == ACCEPT_QUALITY) {
            notificationService.send(o.getSellerId(), "ORDER", "买家因质量问题拒收",
                    "买家当面验货发现质量问题拒收，物品已退回，请检查后重新上架"
                            + (remark.isEmpty() ? "" : "。原因：" + remark), "/order/" + orderId);
        } else {
            notificationService.send(o.getSellerId(), "ORDER", "买家不想要了拒收",
                    "买家当面验货后表示不想要而拒收，物品已退回，你可以在订单中对买家评价一次差评"
                            + (remark.isEmpty() ? "" : "。原因：" + remark), "/order/" + orderId);
        }
    }

    /** 卖家凭买家告知的取件码确认完成交易（SellerConfirmedCodeReq.code 必填）。
     *  前置条件：买家已登记验货完好（acceptStatus = 1）。卖家无法绕过买家验货直接完成。 */
    @Transactional
    public void sellerConfirm(Long sellerId, Long orderId, String code) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以输码确认完成");
        }
        if (o.getStatus() != DELIVERED) {
            throw new BizException("当前状态不可输码确认（" + statusText(o.getStatus()) + "）");
        }
        if (o.getAcceptStatus() == null || o.getAcceptStatus() != ACCEPT_OK) {
            throw new BizException("买家尚未验货完好，不能输码完成");
        }

        // 校验取件码有效性
        PickupCode pc = pickupCodeMapper.selectOne(
                Wrappers.<PickupCode>lambdaQuery().eq(PickupCode::getOrderId, orderId).last("limit 1"));
        if (pc == null) {
            throw new BizException("取件码不存在，请重新登记交付");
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
            throw new BizException("取件码已过期，请联系买家重新登记交付");
        }
        if (code == null || !pc.getCode().equals(code.trim())) {
            throw new BizException("取件码不正确");
        }

        LocalDateTime now = LocalDateTime.now();
        int targetStatus = (o.getTradeType() != null && o.getTradeType() == TRADE_RENT) ? RENTING : FINISHED;
        // 原子占用：只有卖家这一笔输码能把 DELIVERED 改走，避免重复结算/加信用
        LambdaUpdateWrapper<Order> occ = Wrappers.<Order>lambdaUpdate()
                .eq(Order::getOrderId, orderId)
                .eq(Order::getStatus, DELIVERED)
                .eq(Order::getAcceptStatus, ACCEPT_OK)
                .set(Order::getStatus, targetStatus)
                .set(Order::getUpdatedAt, now);
        if (orderMapper.update(null, occ) == 0) {
            throw new BizException("该订单正在处理中或已被确认，请勿重复操作");
        }
        o.setStatus(targetStatus);

        // 消耗取件码
        pc.setStatus(1);
        pc.setUsedAt(now);
        pc.setUsedBy(sellerId);
        pc.setUsedWay(2); // 2 = 卖家输码确认（原枚举 2 管理员核销已停用，此处复用为卖家输码）
        pickupCodeMapper.updateById(pc);

        String remark = o.getAcceptRemark() == null ? "" : o.getAcceptRemark();

        if (o.getTradeType() != null && o.getTradeType() == TRADE_RENT) {
            // 租借单：卖家输码确认后起租，进入「租借中」，到期归还后再结算
            int days = o.getRentDays() == null ? 1 : o.getRentDays();
            LocalDate due = now.toLocalDate().plusDays(days);
            o.setStatus(RENTING);
            o.setRentDueDate(due);
            o.setUpdatedAt(now);
            orderMapper.updateById(o);

            Item item = itemMapper.selectById(o.getItemId());
            if (item != null) {
                item.setStatus(ItemService.RENTED);
                item.setUpdatedAt(now);
                itemMapper.updateById(item);
            }
            writeLog(orderId, DELIVERED, RENTING, sellerId,
                    "卖家输码确认，买家验货完好起租：租期 " + days + " 天，应于 " + due + " 前归还"
                            + (remark.isEmpty() ? "" : "；验货备注：" + remark));
            notificationService.send(o.getBuyerId(), "ORDER", "卖家已确认，租借开始",
                    "卖家已输入取件码确认，买家验货完好，租期 " + days + " 天，应于 " + due + " 前归还", "/order/" + orderId);
            return;
        }

        // 普通单：卖家输码确认后完成
        o.setStatus(FINISHED);
        o.setFinishedAt(now);
        o.setUpdatedAt(now);
        settleCommission(o);
        orderMapper.updateById(o);

        Item item = itemMapper.selectById(o.getItemId());
        if (item != null) {
            item.setStatus(ItemService.SOLD);
            item.setUpdatedAt(now);
            itemMapper.updateById(item);
        }
        creditService.change(o.getBuyerId(), CreditService.ORDER_FINISH, "ORDER", orderId);
        creditService.change(o.getSellerId(), CreditService.ORDER_FINISH, "ORDER", orderId);
        writeLog(orderId, DELIVERED, FINISHED, sellerId, "卖家输码确认，买家验货完好，交易完成"
                + (remark.isEmpty() ? "" : "；验货备注：" + remark));
        notificationService.send(o.getBuyerId(), "ORDER", "交易已完成",
                "卖家已输入取件码确认，买家验货完好，交易已完成，取件码已核销", "/order/" + orderId);
    }

    // ------------------------------------------------------------------ 租借归还

    /** 租借单：买家申请归还（租借中 → 待归还确认） */
    @Transactional
    public void applyReturn(Long buyerId, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getBuyerId().equals(buyerId)) {
            throw BizException.forbidden("只有买家可以申请归还");
        }
        if (o.getTradeType() == null || o.getTradeType() != TRADE_RENT) {
            throw new BizException("只有租借订单可以归还");
        }
        if (o.getStatus() != RENTING) {
            throw new BizException("当前状态不可归还（" + statusText(o.getStatus()) + "）");
        }
        LocalDateTime now = LocalDateTime.now();
        o.setStatus(RETURNING);
        o.setReturnAppliedAt(now);
        o.setUpdatedAt(now);
        orderMapper.updateById(o);

        writeLog(orderId, RENTING, RETURNING, buyerId, "买家申请归还物品，等待卖家确认收回");
        notificationService.send(o.getSellerId(), "ORDER", "买家申请归还",
                "买家申请归还租借的物品，请当面验收后确认收回", "/order/" + orderId);
    }

    /**
     * 租借单：卖家确认收回。
     * 逾期费 = 逾期天数 × 日租金（封顶押金）；押金退还 = 押金 - 逾期费；
     * 订单完成、物品重新上架、按租金合计结算平台服务费（押金不计入抽成）。
     */
    @Transactional
    public void confirmReturn(Long sellerId, Long orderId) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以确认收回");
        }
        if (o.getTradeType() == null || o.getTradeType() != TRADE_RENT) {
            throw new BizException("只有租借订单可以确认收回");
        }
        if (o.getStatus() != RETURNING) {
            throw new BizException("当前状态不可确认收回（" + statusText(o.getStatus()) + "）");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        int overdueDays = 0;
        if (o.getRentDueDate() != null && today.isAfter(o.getRentDueDate())) {
            overdueDays = (int) java.time.temporal.ChronoUnit.DAYS.between(o.getRentDueDate(), today);
        }
        BigDecimal deposit = o.getDepositAmount() == null ? BigDecimal.ZERO : o.getDepositAmount();
        BigDecimal daily = o.getRentPrice() != null ? o.getRentPrice()
                : (o.getRentDays() != null && o.getRentDays() > 0 && o.getAmount() != null
                ? o.getAmount().divide(BigDecimal.valueOf(o.getRentDays()), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO);
        BigDecimal overdueFee = daily.multiply(BigDecimal.valueOf(overdueDays)).setScale(2, RoundingMode.HALF_UP);
        if (overdueFee.compareTo(deposit) > 0) {
            overdueFee = deposit;
        }
        BigDecimal refund = deposit.subtract(overdueFee).setScale(2, RoundingMode.HALF_UP);

        o.setStatus(FINISHED);
        o.setFinishedAt(now);
        o.setReturnedAt(now);
        o.setOverdueDays(overdueDays);
        o.setOverdueFee(overdueFee);
        o.setDepositRefund(refund);
        o.setUpdatedAt(now);
        settleCommission(o);
        orderMapper.updateById(o);

        // 线上结算：买家押金退回余额；卖家获得租金（扣除平台服务费）及逾期费
        BigDecimal rentIncome = o.getSellerIncome() == null ? BigDecimal.ZERO : o.getSellerIncome();
        walletService.credit(o.getSellerId(), rentIncome, "RENT_INCOME", orderId,
                "租借租金收入：租金 ¥" + o.getAmount() + "，扣除平台服务费 ¥" + o.getCommissionAmount());
        if (overdueFee.signum() > 0) {
            walletService.credit(o.getSellerId(), overdueFee, "OVERDUE_INCOME", orderId,
                    "租借逾期费：逾期 " + overdueDays + " 天，从押金扣除");
        }
        walletService.credit(o.getBuyerId(), refund, "DEPOSIT_REFUND", orderId,
                "租借押金退回" + (overdueFee.signum() > 0
                        ? "（押金 ¥" + deposit + "，扣除逾期费 ¥" + overdueFee + "）" : "（按期归还）"));

        Item item = itemMapper.selectById(o.getItemId());
        if (item != null) {
            // 归还后重新上架，可继续出售或出租
            item.setStatus(ItemService.ON_SALE);
            item.setUpdatedAt(now);
            itemMapper.updateById(item);
        }

        creditService.change(o.getBuyerId(), CreditService.ORDER_FINISH, "ORDER", orderId);
        creditService.change(o.getSellerId(), CreditService.ORDER_FINISH, "ORDER", orderId);
        writeLog(orderId, RETURNING, FINISHED, sellerId,
                "卖家确认收回，租借完成：租金 ¥" + o.getAmount()
                        + (overdueDays > 0 ? "；逾期 " + overdueDays + " 天，扣押金 ¥" + overdueFee : "；按期归还")
                        + "，退还押金 ¥" + refund + " 已退回买家余额");
        notificationService.send(o.getBuyerId(), "ORDER", "卖家已确认收回",
                "租借已完成，押金应退 ¥" + refund
                        + (overdueDays > 0 ? "（逾期 " + overdueDays + " 天扣除 ¥" + overdueFee + "）" : "（按期归还）")
                        + "，已原路退回你的钱包余额",
                "/order/" + orderId);
        notificationService.send(o.getSellerId(), "ORDER", "租借已完成",
                "物品已收回并重新上架；租金 ¥" + o.getAmount() + "，平台服务费 ¥" + o.getCommissionAmount()
                        + "，卖家实收 ¥" + o.getSellerIncome()
                        + (overdueFee.signum() > 0 ? "，逾期费 ¥" + overdueFee : "")
                        + " 已结算到钱包余额", "/order/" + orderId);
    }

    /**
     * 卖家对「不想要拒收」的买家评价一次差评（扣买家信用 3 分），一次性。
     */
    @Transactional
    public void refuseReview(Long sellerId, Long orderId, OrderDto.RefuseReviewReq req) {
        Order o = mustGet(orderId);
        if (!o.getSellerId().equals(sellerId)) {
            throw BizException.forbidden("只有卖家可以评价拒收的买家");
        }
        if (o.getStatus() != CANCELLED || o.getAcceptStatus() == null || o.getAcceptStatus() != ACCEPT_UNWANTED) {
            throw new BizException("只有「不想要拒收」的订单，卖家才能评价买家");
        }
        if (o.getReviewedBySeller() != null && o.getReviewedBySeller() == 1) {
            throw new BizException("你已经评价过该买家了");
        }

        Review r = new Review();
        r.setOrderId(orderId);
        r.setFromUserId(sellerId);
        r.setToUserId(o.getBuyerId());
        r.setScore(req.score());
        r.setContent(req.content());
        r.setVisible(1);
        reviewMapper.insert(r);

        o.setReviewedBySeller(1);
        o.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(o);

        creditService.change(o.getBuyerId(), -3, "REVIEW", r.getReviewId());
        writeLog(orderId, CANCELLED, CANCELLED, sellerId,
                "卖家因买家不想要拒收，给出差评 " + req.score() + " 星，买家信用 -3");
        notificationService.send(o.getBuyerId(), "REVIEW", "收到卖家差评",
                "卖家因本次拒收评价了你：" + req.score() + " 星，信用 -3", "/order/" + orderId);
    }

    /** 取消/拒收后把主物品与换物回赠放回在售 */
    private void releaseItemForCancel(Order o) {
        Item item = itemMapper.selectById(o.getItemId());
        if (item != null && item.getStatus() == ItemService.RESERVED) {
            item.setStatus(ItemService.ON_SALE);
            item.setUpdatedAt(LocalDateTime.now());
            itemMapper.updateById(item);
        }
        if (o.getGiveItemId() != null) {
            Item give = itemMapper.selectById(o.getGiveItemId());
            if (give != null && give.getStatus() == ItemService.RESERVED) {
                give.setStatus(ItemService.ON_SALE);
                give.setUpdatedAt(LocalDateTime.now());
                itemMapper.updateById(give);
            }
        }
    }

    /**
     * 订单成交（进入已完成）时结算平台服务费：
     * 平台服务费 = 成交金额 × 配置费率（四舍五入到分），卖家实收 = 成交金额 - 平台服务费。
     * 换物单金额为 0，服务费自然为 0；拒收/取消订单不会调用本方法。
     */
    private void settleCommission(Order o) {
        BigDecimal amount = o.getAmount() == null ? BigDecimal.ZERO : o.getAmount();
        BigDecimal rate = commissionRate == null ? BigDecimal.ZERO : commissionRate;
        BigDecimal fee = amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        o.setCommissionAmount(fee);
        o.setSellerIncome(amount.subtract(fee));
    }

    /**
     * 租借订单取消/拒收时退回已在线支付的预付款（租金 + 押金）：
     * 仅当该单 pay_status = 1（已支付）时退回，退回后置 pay_status = 2（已退款，防重复退）。
     * 调用方需在 orderMapper.updateById(o) 之前调用，使 pay_status 一起落库。
     */
    private BigDecimal refundRentPrepay(Order o) {
        if (o.getTradeType() == null || o.getTradeType() != TRADE_RENT) {
            return BigDecimal.ZERO;
        }
        if (o.getPayStatus() == null || o.getPayStatus() != 1) {
            return BigDecimal.ZERO;
        }
        BigDecimal paid = (o.getAmount() == null ? BigDecimal.ZERO : o.getAmount())
                .add(o.getDepositAmount() == null ? BigDecimal.ZERO : o.getDepositAmount())
                .setScale(2, RoundingMode.HALF_UP);
        if (paid.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        walletService.credit(o.getBuyerId(), paid, "RENT_REFUND", o.getOrderId(),
                "租借订单取消，预付款原路退回（租金 ¥" + o.getAmount() + " + 押金 ¥" + o.getDepositAmount() + "）");
        o.setPayStatus(2);
        return paid;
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
            vo.setCommissionAmount(o.getCommissionAmount());
            vo.setSellerIncome(o.getSellerIncome());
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
                // 取件码对交易双方可见：买家凭码碰头、告知卖家；卖家也可在页面核对后输码完成
                boolean viewerIsSeller = viewerId != null && viewerId.equals(o.getSellerId());
                if (viewerIsBuyer || viewerIsSeller) {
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
            vo.setMeetPlace(o.getMeetPlace());
            vo.setMeetTime(o.getMeetTime());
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
            vo.setAcceptStatus(o.getAcceptStatus());
            vo.setRefuseReason(o.getRefuseReason());
            vo.setReviewedBySeller(o.getReviewedBySeller());
            vo.setAcceptedAt(o.getAcceptedAt());
            vo.setAcceptRemark(o.getAcceptRemark());
            vo.setRentDays(o.getRentDays());
            vo.setRentPrice(o.getRentPrice());
            vo.setDepositAmount(o.getDepositAmount());
            vo.setRentDueDate(o.getRentDueDate());
            vo.setReturnAppliedAt(o.getReturnAppliedAt());
            vo.setReturnedAt(o.getReturnedAt());
            vo.setOverdueDays(o.getOverdueDays());
            vo.setOverdueFee(o.getOverdueFee());
            vo.setDepositRefund(o.getDepositRefund());
            vo.setTradeTypeText(o.getTradeType() == null ? "-" : switch (o.getTradeType()) {
                case 1 -> "现金购买";
                case 2 -> "以物换物";
                case 3 -> "换物 + 差价";
                case 4 -> "物品租借";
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
            case DELIVERED -> "已交付待收货";
            case FINISHED -> "已完成";
            case CANCELLED -> "已取消";
            case FROZEN -> "异常冻结";
            case RENTING -> "租借中";
            case RETURNING -> "待归还确认";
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
            case ItemService.RENTED -> "租借中";
            default -> "未知";
        };
    }
}
