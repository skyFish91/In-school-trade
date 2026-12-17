package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 异常反馈工单（B13 买家发起 / A07 管理员处理）与举报（S12）。
 */
@Service
@RequiredArgsConstructor
public class TicketService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final TicketMapper ticketMapper;
    private final TicketLogMapper ticketLogMapper;
    private final TicketEvidenceMapper ticketEvidenceMapper;
    private final ReportMapper reportMapper;
    private final OrderMapper orderMapper;
    private final ItemMapper itemMapper;
    private final UserMapper userMapper;
    private final NotificationService notificationService;
    private final CreditService creditService;

    // ------------------------------------------------------------ 工单

    @Transactional
    public Map<String, Object> create(Long uid, Long orderId, Integer ticketType, String title, String content) {
        Order o = orderMapper.selectById(orderId);
        if (o == null) throw BizException.notFound("订单不存在");
        if (!o.getBuyerId().equals(uid) && !o.getSellerId().equals(uid)) {
            throw BizException.forbidden("只能对自己参与的订单提交异常");
        }
        if (title == null || title.isBlank()) throw BizException.param("请填写问题标题");
        if (content != null && content.length() > 1000) throw BizException.param("描述过长（上限 1000 字）");

        Long dup = ticketMapper.selectCount(Wrappers.<Ticket>lambdaQuery()
                .eq(Ticket::getOrderId, orderId)
                .eq(Ticket::getApplicantId, uid)
                .in(Ticket::getStatus, 0, 1));
        if (dup > 0) {
            throw new BizException("该订单已有处理中的工单，请等待管理员受理");
        }

        Ticket t = new Ticket();
        t.setTicketNo("T" + LocalDateTime.now().format(NO_FMT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
        t.setOrderId(orderId);
        t.setApplicantId(uid);
        t.setTicketType(ticketType == null ? 4 : ticketType);
        t.setTitle(title.trim());
        t.setContent(content);
        t.setStatus(0);
        ticketMapper.insert(t);

        TicketLog l = new TicketLog();
        l.setTicketId(t.getTicketId());
        l.setAction("CREATE");
        l.setOperatorId(uid);
        l.setRemark("提交工单：" + t.getTitle());
        l.setCreatedAt(LocalDateTime.now());
        ticketLogMapper.insert(l);

        Long peer = o.getBuyerId().equals(uid) ? o.getSellerId() : o.getBuyerId();
        notificationService.send(peer, "TICKET", "对方提交了异常反馈",
                "订单 " + o.getOrderNo() + "：" + t.getTitle(), "/tickets");
        return toVO(t, uid);
    }

    public PageResult<Map<String, Object>> myTickets(Long uid, long page, long size) {
        var p = ticketMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size),
                Wrappers.<Ticket>lambdaQuery().eq(Ticket::getApplicantId, uid).orderByDesc(Ticket::getCreatedAt));
        return new PageResult<>(p.getRecords().stream().map(t -> toVO(t, uid)).collect(Collectors.toList()),
                p.getTotal(), page, size);
    }

    /** 管理端工单列表，可按状态过滤，返回带订单与被投诉双方信息 */
    public PageResult<Map<String, Object>> adminList(Integer status, String keyword, long page, long size) {
        var p = ticketMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size),
                Wrappers.<Ticket>lambdaQuery()
                        .eq(status != null, Ticket::getStatus, status)
                        .like(keyword != null && !keyword.isBlank(), Ticket::getTitle, keyword)
                        .orderByAsc(Ticket::getStatus)
                        .orderByDesc(Ticket::getCreatedAt));
        List<Ticket> rows = p.getRecords();
        if (rows.isEmpty()) return new PageResult<>(List.of(), p.getTotal(), page, size);

        Set<Long> orderIds = rows.stream().map(Ticket::getOrderId).collect(Collectors.toSet());
        Map<Long, Order> orders = orderMapper.selectBatchIds(orderIds).stream()
                .collect(Collectors.toMap(Order::getOrderId, Function.identity(), (a, b) -> a));
        Set<Long> itemIds = orders.values().stream().map(Order::getItemId).collect(Collectors.toSet());
        Map<Long, Item> items = itemIds.isEmpty() ? Map.of()
                : itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity(), (a, b) -> a));
        Set<Long> uids = new HashSet<>();
        orders.values().forEach(o -> {
            uids.add(o.getBuyerId());
            uids.add(o.getSellerId());
        });
        rows.forEach(t -> uids.add(t.getApplicantId()));
        Map<Long, User> users = userMapper.selectBatchIds(uids).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity(), (a, b) -> a));

        List<Map<String, Object>> out = new ArrayList<>();
        for (Ticket t : rows) {
            Map<String, Object> m = toVO(t, null);
            Order o = orders.get(t.getOrderId());
            if (o != null) {
                m.put("orderNo", o.getOrderNo());
                m.put("orderStatus", o.getStatus());
                m.put("amount", o.getAmount());
                m.put("itemTitle", items.get(o.getItemId()) == null ? "-" : items.get(o.getItemId()).getTitle());
                User buyer = users.get(o.getBuyerId());
                User seller = users.get(o.getSellerId());
                m.put("buyerNickname", buyer == null ? "-" : buyer.getNickname());
                m.put("sellerNickname", seller == null ? "-" : seller.getNickname());
                m.put("buyerId", o.getBuyerId());
                m.put("sellerId", o.getSellerId());
            }
            out.add(m);
        }
        return new PageResult<>(out, p.getTotal(), page, size);
    }

    public Map<String, Object> detail(Long uid, Long ticketId, boolean admin) {
        Ticket t = ticketMapper.selectById(ticketId);
        if (t == null) throw BizException.notFound("工单不存在");
        if (!admin && !t.getApplicantId().equals(uid)) throw BizException.forbidden("无权查看该工单");
        Map<String, Object> m = toVO(t, uid);
        m.put("logs", ticketLogMapper.selectList(Wrappers.<TicketLog>lambdaQuery()
                .eq(TicketLog::getTicketId, ticketId).orderByAsc(TicketLog::getCreatedAt)));
        return m;
    }

    /**
     * 管理员处理：resolve 解决 / reject 驳回 / process 受理。
     * 解决时可附带信用分调整（责任方），用于纠纷处置。
     */
    @Transactional
    public Map<String, Object> handle(Long adminId, Long ticketId, String action,
                                      String remark, Long blameUserId, Integer creditDelta) {
        Ticket t = ticketMapper.selectById(ticketId);
        if (t == null) throw BizException.notFound("工单不存在");
        if (t.getStatus() != null && (t.getStatus() == 2 || t.getStatus() == 3)) {
            throw new BizException("该工单已结束（" + statusText(t.getStatus()) + "）");
        }
        String act = action == null ? "resolve" : action;
        int toStatus;
        switch (act) {
            case "process" -> toStatus = 1;
            case "resolve" -> toStatus = 2;
            case "reject" -> toStatus = 3;
            case "close" -> toStatus = 4;
            default -> throw BizException.param("未知处理动作：" + act);
        }
        t.setStatus(toStatus);
        t.setHandlerId(adminId);
        if (toStatus >= 2) t.setClosedAt(LocalDateTime.now());
        ticketMapper.updateById(t);

        TicketLog l = new TicketLog();
        l.setTicketId(ticketId);
        l.setAction(act.toUpperCase());
        l.setOperatorId(adminId);
        l.setRemark(remark);
        l.setCreatedAt(LocalDateTime.now());
        ticketLogMapper.insert(l);

        if (creditDelta != null && creditDelta != 0 && blameUserId != null) {
            creditService.change(blameUserId, creditDelta, "TICKET", ticketId);
        }

        notificationService.send(t.getApplicantId(), "TICKET", "工单状态更新：" + statusText(toStatus),
                t.getTitle() + (remark == null ? "" : "：" + remark), "/tickets");
        return toVO(t, null);
    }

    private Map<String, Object> toVO(Ticket t, Long viewer) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ticketId", t.getTicketId());
        m.put("ticketNo", t.getTicketNo());
        m.put("orderId", t.getOrderId());
        m.put("applicantId", t.getApplicantId());
        m.put("ticketType", t.getTicketType());
        m.put("ticketTypeText", typeText(t.getTicketType()));
        m.put("title", t.getTitle());
        m.put("content", t.getContent());
        m.put("status", t.getStatus());
        m.put("statusText", statusText(t.getStatus()));
        m.put("handlerId", t.getHandlerId());
        m.put("closedAt", t.getClosedAt());
        m.put("createdAt", t.getCreatedAt());
        return m;
    }

    public static String typeText(Integer t) {
        if (t == null) return "其他";
        return switch (t) {
            case 1 -> "取件异常";
            case 2 -> "物品不符";
            case 3 -> "交易纠纷";
            default -> "其他";
        };
    }

    public static String statusText(Integer s) {
        if (s == null) return "-";
        return switch (s) {
            case 0 -> "待受理";
            case 1 -> "处理中";
            case 2 -> "已解决";
            case 3 -> "已驳回";
            case 4 -> "已关闭";
            default -> "未知";
        };
    }

    // ------------------------------------------------------------ 举报

    public void report(Long uid, String targetType, Long targetId, String reason) {
        if (targetType == null || !List.of("ITEM", "USER", "MESSAGE").contains(targetType)) {
            throw BizException.param("举报对象类型不合法");
        }
        if (reason == null || reason.isBlank()) throw BizException.param("请填写举报理由");
        Report r = new Report();
        r.setReporterId(uid);
        r.setTargetType(targetType);
        r.setTargetId(targetId);
        r.setReason(reason.trim());
        r.setStatus(0);
        reportMapper.insert(r);
    }

    public PageResult<Map<String, Object>> adminReports(Integer status, long page, long size) {
        var p = reportMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size),
                Wrappers.<Report>lambdaQuery()
                        .eq(status != null, Report::getStatus, status)
                        .orderByAsc(Report::getStatus)
                        .orderByDesc(Report::getCreatedAt));
        List<Report> rows = p.getRecords();
        Map<Long, User> users = rows.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(rows.stream().map(Report::getReporterId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getUserId, Function.identity(), (a, b) -> a));
        Set<Long> itemIds = rows.stream().filter(r -> "ITEM".equals(r.getTargetType()))
                .map(Report::getTargetId).collect(Collectors.toSet());
        Map<Long, Item> items = itemIds.isEmpty() ? Map.of()
                : itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity(), (a, b) -> a));

        List<Map<String, Object>> out = new ArrayList<>();
        for (Report r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reportId", r.getReportId());
            m.put("reporterId", r.getReporterId());
            m.put("reporterNickname", users.get(r.getReporterId()) == null ? "-" : users.get(r.getReporterId()).getNickname());
            m.put("targetType", r.getTargetType());
            m.put("targetId", r.getTargetId());
            m.put("targetTitle", "ITEM".equals(r.getTargetType())
                    ? (items.get(r.getTargetId()) == null ? "（物品已删除）" : items.get(r.getTargetId()).getTitle())
                    : r.getTargetType() + " #" + r.getTargetId());
            m.put("reason", r.getReason());
            m.put("status", r.getStatus());
            m.put("statusText", r.getStatus() == 0 ? "待处理" : r.getStatus() == 1 ? "已受理" : "已驳回");
            m.put("createdAt", r.getCreatedAt());
            out.add(m);
        }
        return new PageResult<>(out, p.getTotal(), page, size);
    }

    @Transactional
    public void handleReport(Long adminId, Long reportId, String action, String remark) {
        Report r = reportMapper.selectById(reportId);
        if (r == null) throw BizException.notFound("举报不存在");
        if (r.getStatus() != null && r.getStatus() != 0) {
            throw new BizException("该举报已处理");
        }
        r.setStatus("reject".equals(action) ? 2 : 1);
        r.setHandledAt(LocalDateTime.now());
        reportMapper.updateById(r);

        // 受理举报且对象是物品时，联动下架（治理动作）
        if ("accept".equals(action) && "ITEM".equals(r.getTargetType())) {
            Item it = itemMapper.selectById(r.getTargetId());
            if (it != null && it.getStatus() == ItemService.ON_SALE) {
                it.setStatus(ItemService.OFF_SHELF);
                it.setUpdatedAt(LocalDateTime.now());
                itemMapper.updateById(it);
            }
        }
        notificationService.send(r.getReporterId(), "TICKET", "举报已处理",
                "你的举报已" + ("reject".equals(action) ? "驳回" : "受理") + (remark == null ? "" : "：" + remark),
                null);
    }
}
