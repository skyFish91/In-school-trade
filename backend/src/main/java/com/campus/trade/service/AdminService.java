package com.campus.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import com.campus.trade.vo.ItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserMapper userMapper;
    private final ItemMapper itemMapper;
    private final OrderMapper orderMapper;
    private final RealnameAuthMapper realnameAuthMapper;
    private final BanRecordMapper banRecordMapper;
    private final ItemService itemService;
    private final AnnouncementMapper announcementMapper;
    private final com.campus.trade.mapper.CategoryMapper categoryMapper;
    private final com.campus.trade.mapper.CreditRuleMapper creditRuleMapper;
    private final com.campus.trade.mapper.TicketMapper ticketMapper;
    private final com.campus.trade.mapper.ReportMapper reportMapper;

    /** 平台抽成费率（仅用于看板展示，成交时由 OrderService 按同一配置计算） */
    @Value("${campus.commission.rate:0.05}")
    private BigDecimal commissionRate;

    // ------------------------------------------------------------------ 看板

    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();

        long userTotal = userMapper.selectCount(null);
        long sellerCount = userMapper.selectCount(Wrappers.<User>lambdaQuery().eq(User::getRole, 2));
        long itemTotal = itemMapper.selectCount(null);
        long onSale = itemMapper.selectCount(Wrappers.<Item>lambdaQuery().eq(Item::getStatus, ItemService.ON_SALE));
        long pendingAudit = itemMapper.selectCount(Wrappers.<Item>lambdaQuery().eq(Item::getStatus, ItemService.PENDING));
        long orderTotal = orderMapper.selectCount(null);
        long finished = orderMapper.selectCount(Wrappers.<Order>lambdaQuery().eq(Order::getStatus, OrderService.FINISHED));

        List<Order> doneOrders = orderMapper.selectList(
                Wrappers.<Order>lambdaQuery().eq(Order::getStatus, OrderService.FINISHED));
        BigDecimal gmv = doneOrders.stream()
                .map(o -> o.getAmount() == null ? BigDecimal.ZERO : o.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal commissionTotal = doneOrders.stream()
                .map(o -> o.getCommissionAmount() == null ? BigDecimal.ZERO : o.getCommissionAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        long todayOrders = orderMapper.selectCount(
                Wrappers.<Order>lambdaQuery().ge(Order::getCreatedAt, todayStart));
        long todayUsers = userMapper.selectCount(
                Wrappers.<User>lambdaQuery().ge(User::getCreatedAt, todayStart));
        long pendingAuth = realnameAuthMapper.selectCount(
                Wrappers.<RealnameAuth>lambdaQuery().eq(RealnameAuth::getStatus, 0));

        m.put("userTotal", userTotal);
        m.put("sellerCount", sellerCount);
        m.put("itemTotal", itemTotal);
        m.put("onSale", onSale);
        m.put("pendingAudit", pendingAudit);
        m.put("orderTotal", orderTotal);
        m.put("finishedOrders", finished);
        m.put("gmv", gmv);
        m.put("commissionTotal", commissionTotal);
        m.put("commissionRate", commissionRate);
        m.put("todayOrders", todayOrders);
        m.put("todayUsers", todayUsers);
        m.put("pendingAuth", pendingAuth);
        m.put("finishRate", orderTotal == 0 ? 0 : Math.round(finished * 1000.0 / orderTotal) / 10.0);

        // Sprint 2 新增指标：待收货滞留、待受理工单、待处理举报、换物单量
        m.put("pendingPickup", orderMapper.selectCount(
                Wrappers.<Order>lambdaQuery().eq(Order::getStatus, OrderService.DELIVERED)));
        m.put("openTickets", ticketMapper.selectCount(
                Wrappers.<Ticket>lambdaQuery().in(Ticket::getStatus, 0, 1)));
        m.put("openReports", reportMapper.selectCount(
                Wrappers.<Report>lambdaQuery().eq(Report::getStatus, 0)));
        m.put("swapOrders", orderMapper.selectCount(
                Wrappers.<Order>lambdaQuery().in(Order::getTradeType, 2, 3)));

        // 订单状态分布
        List<Map<String, Object>> dist = new ArrayList<>();
        for (int s = 0; s <= 7; s++) {
            final int st = s;
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("status", s);
            d.put("name", OrderService.statusText(s));
            d.put("count", orderMapper.selectCount(Wrappers.<Order>lambdaQuery().eq(Order::getStatus, st)));
            dist.add(d);
        }
        m.put("orderDist", dist);

        // 近 7 天成交趋势
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = LocalDate.now().minusDays(i);
            long c = orderMapper.selectCount(Wrappers.<Order>lambdaQuery()
                    .eq(Order::getStatus, OrderService.FINISHED)
                    .ge(Order::getFinishedAt, day.atStartOfDay())
                    .lt(Order::getFinishedAt, day.plusDays(1).atStartOfDay()));
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("date", day.toString().substring(5));
            t.put("count", c);
            trend.add(t);
        }
        m.put("trend", trend);

        // 分类占比
        List<Map<String, Object>> catDist = new ArrayList<>();
        List<Item> items = itemMapper.selectList(null);
        Map<Long, Long> byCat = new HashMap<>();
        items.forEach(i -> byCat.merge(i.getCategoryId(), 1L, Long::sum));
        byCat.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .limit(6)
                .forEach(e -> {
                    Map<String, Object> c = new LinkedHashMap<>();
                    c.put("categoryId", e.getKey());
                    c.put("count", e.getValue());
                    catDist.add(c);
                });
        m.put("categoryDist", catDist);

        return m;
    }

    // ------------------------------------------------------------------ 物品审核

    public PageResult<ItemVO> items(Integer status, String keyword, long page, long size) {
        LambdaQueryWrapper<Item> qw = Wrappers.<Item>lambdaQuery()
                .eq(status != null, Item::getStatus, status)
                .orderByDesc(Item::getCreatedAt);
        if (keyword != null && !keyword.isBlank()) {
            qw.like(Item::getTitle, keyword.trim());
        }
        Page<Item> p = itemMapper.selectPage(new Page<>(page, size), qw);
        return new PageResult<>(itemService.assemble(p.getRecords(), null), p.getTotal(), page, size);
    }

    @Transactional
    public void auditItem(Long adminId, Long itemId, Integer status, String reason) {
        if (status != ItemService.ON_SALE && status != ItemService.REJECTED) {
            throw BizException.param("审核结论只能是 2（通过）或 6（驳回）");
        }
        Item item = itemMapper.selectById(itemId);
        if (item == null) {
            throw BizException.notFound("物品不存在");
        }
        if (item.getStatus() != ItemService.PENDING) {
            throw new BizException("只有待审核的物品可以审核（当前：" + OrderService.itemStatusText(item.getStatus()) + "）");
        }
        item.setStatus(status);
        if (status == ItemService.ON_SALE) {
            item.setPublishedAt(LocalDateTime.now());
        }
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);
    }

    // ------------------------------------------------------------------ 实名审核

    @Transactional
    public void auditAuth(Long adminId, Long authId, Integer status, String reason) {
        if (status != 1 && status != 2) {
            throw BizException.param("审核结论只能是 1（通过）或 2（驳回）");
        }
        RealnameAuth a = realnameAuthMapper.selectById(authId);
        if (a == null) {
            throw BizException.notFound("认证申请不存在");
        }
        if (a.getStatus() != null && a.getStatus() != 0) {
            throw new BizException("该申请已处理过");
        }
        a.setStatus(status);
        a.setRejectReason(status == 2 ? reason : null);
        a.setAuditorId(adminId);
        a.setAuditedAt(LocalDateTime.now());
        realnameAuthMapper.updateById(a);

        User u = userMapper.selectById(a.getUserId());
        if (u != null) {
            u.setAuthStatus(status == 1 ? 2 : 3);
            u.setUpdatedAt(LocalDateTime.now());
            userMapper.updateById(u);
        }
    }

    // ------------------------------------------------------------------ 用户管理

    public PageResult<Map<String, Object>> users(String keyword, Integer status, long page, long size) {
        LambdaQueryWrapper<User> qw = Wrappers.<User>lambdaQuery()
                .eq(status != null, User::getStatus, status)
                .orderByDesc(User::getCreatedAt);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            qw.and(w -> w.like(User::getNickname, kw)
                    .or().like(User::getStudentNo, kw)
                    .or().like(User::getPhone, kw));
        }
        Page<User> p = userMapper.selectPage(new Page<>(page, size), qw);
        List<Map<String, Object>> list = new ArrayList<>();
        for (User u : p.getRecords()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", u.getUserId());
            m.put("nickname", u.getNickname());
            m.put("avatarUrl", u.getAvatarUrl());
            m.put("studentNo", u.getStudentNo());
            m.put("phone", u.getPhone());
            m.put("role", u.getRole());
            m.put("creditScore", u.getCreditScore());
            m.put("creditLevel", u.getCreditLevel());
            m.put("authStatus", u.getAuthStatus());
            m.put("status", u.getStatus());
            m.put("createdAt", u.getCreatedAt());
            m.put("itemCount", itemMapper.selectCount(
                    Wrappers.<Item>lambdaQuery().eq(Item::getSellerId, u.getUserId())));
            list.add(m);
        }
        return new PageResult<>(list, p.getTotal(), page, size);
    }

    @Transactional
    public void banUser(Long adminId, Long userId, Integer status, String reason) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        if (u.getRole() != null && u.getRole() == 9) {
            throw BizException.forbidden("不能封禁管理员账号");
        }
        u.setStatus(status);
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);

        if (status != null && status == 1) {
            BanRecord b = new BanRecord();
            b.setUserId(userId);
            b.setBanType(3);
            b.setReason(reason == null || reason.isBlank() ? "管理员封禁" : reason);
            b.setOperatorId(adminId);
            b.setStatus(0);
            banRecordMapper.insert(b);
        } else {
            banRecordMapper.update(null, Wrappers.<BanRecord>lambdaUpdate()
                    .eq(BanRecord::getUserId, userId)
                    .eq(BanRecord::getStatus, 0)
                    .set(BanRecord::getStatus, 1));
        }
    }

    // ------------------------------------------------------------------ 订单监控

    public PageResult<Map<String, Object>> orders(Integer status, long page, long size) {
        LambdaQueryWrapper<Order> qw = Wrappers.<Order>lambdaQuery()
                .eq(status != null, Order::getStatus, status)
                .orderByDesc(Order::getCreatedAt);
        Page<Order> p = orderMapper.selectPage(new Page<>(page, size), qw);

        List<Map<String, Object>> list = new ArrayList<>();
        for (Order o : p.getRecords()) {
            Item it = itemMapper.selectById(o.getItemId());
            User buyer = userMapper.selectById(o.getBuyerId());
            User seller = userMapper.selectById(o.getSellerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderId", o.getOrderId());
            m.put("orderNo", o.getOrderNo());
            m.put("itemTitle", it == null ? "-" : it.getTitle());
            m.put("buyerNickname", buyer == null ? "-" : buyer.getNickname());
            m.put("sellerNickname", seller == null ? "-" : seller.getNickname());
            m.put("amount", o.getAmount());
            m.put("commissionAmount", o.getCommissionAmount());
            m.put("sellerIncome", o.getSellerIncome());
            m.put("status", o.getStatus());
            m.put("statusText", OrderService.statusText(o.getStatus()));
            m.put("createdAt", o.getCreatedAt());
            list.add(m);
        }
        return new PageResult<>(list, p.getTotal(), page, size);
    }

    // ------------------------------------------------------------------ 平台抽成

    /** 平台抽成汇总：只统计已完成（已结算服务费）的订单 */
    public Map<String, Object> commissionSummary() {
        List<Order> doneOrders = orderMapper.selectList(
                Wrappers.<Order>lambdaQuery().eq(Order::getStatus, OrderService.FINISHED));
        BigDecimal gmv = doneOrders.stream()
                .map(o -> o.getAmount() == null ? BigDecimal.ZERO : o.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal commissionTotal = doneOrders.stream()
                .map(o -> o.getCommissionAmount() == null ? BigDecimal.ZERO : o.getCommissionAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal sellerIncomeTotal = doneOrders.stream()
                .map(o -> o.getSellerIncome() == null ? BigDecimal.ZERO : o.getSellerIncome())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        BigDecimal todayCommission = doneOrders.stream()
                .filter(o -> o.getFinishedAt() != null && !o.getFinishedAt().isBefore(todayStart))
                .map(o -> o.getCommissionAmount() == null ? BigDecimal.ZERO : o.getCommissionAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("commissionRate", commissionRate);
        m.put("commissionTotal", commissionTotal);
        m.put("gmv", gmv);
        m.put("sellerIncomeTotal", sellerIncomeTotal);
        m.put("settledOrders", doneOrders.size());
        m.put("todayCommission", todayCommission);
        return m;
    }

    /** 平台抽成明细：成交订单的成交额 / 服务费 / 卖家实收，可按订单号或物品名搜索 */
    public PageResult<Map<String, Object>> commissions(String keyword, long page, long size) {
        LambdaQueryWrapper<Order> qw = Wrappers.<Order>lambdaQuery()
                .eq(Order::getStatus, OrderService.FINISHED)
                .orderByDesc(Order::getFinishedAt);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            List<Long> itemIds = itemMapper.selectList(Wrappers.<Item>lambdaQuery()
                            .like(Item::getTitle, kw).select(Item::getItemId))
                    .stream().map(Item::getItemId).toList();
            qw.and(w -> {
                w.like(Order::getOrderNo, kw);
                if (!itemIds.isEmpty()) {
                    w.or().in(Order::getItemId, itemIds);
                }
            });
        }
        Page<Order> p = orderMapper.selectPage(new Page<>(page, size), qw);

        List<Map<String, Object>> list = new ArrayList<>();
        for (Order o : p.getRecords()) {
            Item it = itemMapper.selectById(o.getItemId());
            User seller = userMapper.selectById(o.getSellerId());
            User buyer = userMapper.selectById(o.getBuyerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderId", o.getOrderId());
            m.put("orderNo", o.getOrderNo());
            m.put("itemTitle", it == null ? "-" : it.getTitle());
            m.put("sellerNickname", seller == null ? "-" : seller.getNickname());
            m.put("buyerNickname", buyer == null ? "-" : buyer.getNickname());
            m.put("amount", o.getAmount());
            m.put("commissionAmount", o.getCommissionAmount());
            m.put("sellerIncome", o.getSellerIncome());
            m.put("commissionRate", commissionRate);
            m.put("finishedAt", o.getFinishedAt());
            list.add(m);
        }
        return new PageResult<>(list, p.getTotal(), page, size);
    }

    // ------------------------------------------------------------------ 公告

    public List<Announcement> announcements() {
        return announcementMapper.selectList(Wrappers.<Announcement>lambdaQuery()
                .orderByDesc(Announcement::getTopFlag)
                .orderByDesc(Announcement::getPublishAt));
    }

    @Transactional
    public void saveAnnouncement(Long adminId, Announcement a) {
        if (a.getTitle() == null || a.getTitle().isBlank()) {
            throw BizException.param("标题不能为空");
        }
        // 平台不再区分买家/卖家身份，公告统一面向全部用户
        a.setScope("ALL");
        if (a.getAnnId() == null) {
            a.setPublisherId(adminId);
            a.setPublishAt(LocalDateTime.now());
            if (a.getStatus() == null) a.setStatus(1);
            if (a.getScope() == null) a.setScope("ALL");
            if (a.getTopFlag() == null) a.setTopFlag(0);
            announcementMapper.insert(a);
        } else {
            announcementMapper.updateById(a);
        }
    }

    @Transactional
    public void deleteAnnouncement(Long annId) {
        announcementMapper.deleteById(annId);
    }

    // ------------------------------------------------------------------ 分类维护（A04）

    public List<Map<String, Object>> categories() {
        List<com.campus.trade.entity.Category> all = categoryMapper.selectList(
                Wrappers.<com.campus.trade.entity.Category>lambdaQuery()
                        .orderByAsc(com.campus.trade.entity.Category::getParentId)
                        .orderByAsc(com.campus.trade.entity.Category::getSortNo));
        Map<Long, String> nameMap = new HashMap<>();
        all.forEach(c -> nameMap.put(c.getCategoryId(), c.getName()));
        return all.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("categoryId", c.getCategoryId());
            m.put("parentId", c.getParentId());
            m.put("parentName", c.getParentId() == null || c.getParentId() == 0 ? "顶级"
                    : nameMap.getOrDefault(c.getParentId(), "-"));
            m.put("name", c.getName());
            m.put("sortNo", c.getSortNo());
            m.put("enabled", c.getEnabled());
            Long used = itemMapper.selectCount(Wrappers.<com.campus.trade.entity.Item>lambdaQuery()
                    .eq(com.campus.trade.entity.Item::getCategoryId, c.getCategoryId()));
            m.put("itemCount", used);
            return m;
        }).collect(Collectors.toList());
    }

    @Transactional
    public void saveCategory(com.campus.trade.entity.Category c) {
        if (c.getName() == null || c.getName().isBlank()) {
            throw BizException.param("分类名称不能为空");
        }
        // 顶级分类：前端约定用 0 表示，落库统一存 NULL，避免触发 parent_id 外键约束
        if (c.getParentId() != null && c.getParentId() == 0L) {
            c.setParentId(null);
        }
        if (c.getCategoryId() == null) {
            if (c.getSortNo() == null) c.setSortNo(99);
            if (c.getEnabled() == null) c.setEnabled(1);
            categoryMapper.insert(c);
        } else {
            // updateById 默认忽略 null，改为顶级分类需显式置空
            if (c.getParentId() == null) {
                categoryMapper.update(null, Wrappers.<com.campus.trade.entity.Category>lambdaUpdate()
                        .eq(com.campus.trade.entity.Category::getCategoryId, c.getCategoryId())
                        .set(com.campus.trade.entity.Category::getParentId, null));
            }
            categoryMapper.updateById(c);
        }
    }

    @Transactional
    public void deleteCategory(Long categoryId) {
        Long items = itemMapper.selectCount(Wrappers.<com.campus.trade.entity.Item>lambdaQuery()
                .eq(com.campus.trade.entity.Item::getCategoryId, categoryId));
        if (items > 0) throw new BizException("该分类下还有 " + items + " 件物品，不能删除，可改为停用");
        Long children = categoryMapper.selectCount(Wrappers.<com.campus.trade.entity.Category>lambdaQuery()
                .eq(com.campus.trade.entity.Category::getParentId, categoryId));
        if (children > 0) throw new BizException("请先删除子分类");
        categoryMapper.deleteById(categoryId);
    }

    // ------------------------------------------------------------------ 信用规则（A06）

    public List<com.campus.trade.entity.CreditRule> creditRules() {
        return creditRuleMapper.selectList(Wrappers.<com.campus.trade.entity.CreditRule>lambdaQuery()
                .orderByAsc(com.campus.trade.entity.CreditRule::getRuleId));
    }

    @Transactional
    public void saveCreditRule(Long adminId, com.campus.trade.entity.CreditRule r) {
        if (r.getRuleId() == null) throw BizException.param("缺少规则编号");
        com.campus.trade.entity.CreditRule old = creditRuleMapper.selectById(r.getRuleId());
        if (old == null) throw BizException.notFound("规则不存在");
        old.setWeight(r.getWeight() == null ? old.getWeight() : r.getWeight());
        old.setMaxDelta(r.getMaxDelta() == null ? old.getMaxDelta() : r.getMaxDelta());
        old.setLevelJson(r.getLevelJson() == null ? old.getLevelJson() : r.getLevelJson());
        old.setEnabled(r.getEnabled() == null ? old.getEnabled() : r.getEnabled());
        old.setUpdatedBy(adminId);
        old.setUpdatedAt(LocalDateTime.now());
        creditRuleMapper.updateById(old);
    }
}
