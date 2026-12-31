package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.common.StudentLifecycle;
import com.campus.trade.entity.Demand;
import com.campus.trade.entity.Item;
import com.campus.trade.entity.User;
import com.campus.trade.mapper.DemandMapper;
import com.campus.trade.mapper.ItemMapper;
import com.campus.trade.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 求购需求（B20 买家发布 / 卖家应答）。状态：0 征集中 1 已完成 2 已关闭
 */
@Service
@RequiredArgsConstructor
public class DemandService {

    private final DemandMapper demandMapper;
    private final UserMapper userMapper;
    private final ItemMapper itemMapper;
    private final NotificationService notificationService;
    private final CreditService creditService;
    private final StudentLifecycle studentLifecycle;

    @Transactional
    public Map<String, Object> create(Long uid, Map<String, Object> body) {
        String title = str(body.get("title"));
        if (title == null || title.isBlank()) throw BizException.param("请填写求购物品名称");
        BigDecimal min = num(body.get("budgetMin"));
        BigDecimal max = num(body.get("budgetMax"));
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw BizException.param("预算下限不能大于上限");
        }
        // 信用分受限（< 60）时禁止发布求购
        User creator = userMapper.selectById(uid);
        creditService.assertNotRestricted(creator, "发布求购");
        // 已毕业学生账号仅可浏览，不能发布求购
        studentLifecycle.assertCanTrade(creator, "发布求购");
        Demand d = new Demand();
        d.setBuyerId(uid);
        d.setCategoryId(body.get("categoryId") == null ? null : Long.valueOf(str(body.get("categoryId"))));
        d.setTitle(title.trim());
        d.setDescription(str(body.get("description")));
        d.setBudgetMin(min);
        d.setBudgetMax(max);
        d.setStatus(0);
        d.setCreatedAt(LocalDateTime.now());
        d.setUpdatedAt(LocalDateTime.now());
        demandMapper.insert(d);
        return toVO(d);
    }

    public PageResult<Map<String, Object>> list(String keyword, Long categoryId, long page, long size) {
        var p = demandMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size),
                Wrappers.<Demand>lambdaQuery()
                        .eq(Demand::getStatus, 0)
                        .eq(categoryId != null, Demand::getCategoryId, categoryId)
                        .and(keyword != null && !keyword.isBlank(),
                                w -> w.like(Demand::getTitle, keyword).or().like(Demand::getDescription, keyword))
                        .orderByDesc(Demand::getCreatedAt));
        return new PageResult<>(p.getRecords().stream().map(this::toVO).collect(Collectors.toList()),
                p.getTotal(), page, size);
    }

    public List<Map<String, Object>> mine(Long uid) {
        return demandMapper.selectList(Wrappers.<Demand>lambdaQuery()
                        .eq(Demand::getBuyerId, uid).orderByDesc(Demand::getCreatedAt))
                .stream().map(this::toVO).toList();
    }

    @Transactional
    public void close(Long uid, Long demandId) {
        Demand d = demandMapper.selectById(demandId);
        if (d == null) throw BizException.notFound("求购不存在");
        if (!d.getBuyerId().equals(uid)) throw BizException.forbidden("只能关闭自己发布的求购");
        d.setStatus(2);
        d.setUpdatedAt(LocalDateTime.now());
        demandMapper.updateById(d);
    }

    /** 卖家应答：把自己的物品推荐给求购人（发送通知，附物品链接） */
    @Transactional
    public void respond(Long uid, Long demandId, Long itemId, String message) {
        Demand d = demandMapper.selectById(demandId);
        if (d == null) throw BizException.notFound("求购不存在");
        if (d.getStatus() != 0) throw new BizException("该求购已结束");
        Item it = itemMapper.selectById(itemId);
        if (it == null) throw BizException.notFound("物品不存在");
        if (!it.getSellerId().equals(uid)) throw BizException.param("只能推荐自己的物品");
        // 已毕业学生账号仅可浏览，不能应答求购
        studentLifecycle.assertCanTrade(userMapper.selectById(uid), "应答求购");
        notificationService.send(d.getBuyerId(), "SYSTEM", "有人回应了你的求购",
                "「" + d.getTitle() + "」：同学推荐了「" + it.getTitle() + "」¥" + it.getPrice()
                        + (message == null ? "" : "，" + message), "/item/" + itemId);
    }

    private Map<String, Object> toVO(Demand d) {
        User u = userMapper.selectById(d.getBuyerId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("demandId", d.getDemandId());
        m.put("buyerId", d.getBuyerId());
        m.put("buyerNickname", u == null ? "-" : u.getNickname());
        m.put("buyerCredit", u == null ? null : u.getCreditScore());
        m.put("categoryId", d.getCategoryId());
        m.put("title", d.getTitle());
        m.put("description", d.getDescription());
        m.put("budgetMin", d.getBudgetMin());
        m.put("budgetMax", d.getBudgetMax());
        m.put("status", d.getStatus());
        m.put("statusText", d.getStatus() == 0 ? "征集中" : d.getStatus() == 1 ? "已完成" : "已关闭");
        m.put("createdAt", d.getCreatedAt());
        return m;
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private BigDecimal num(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (NumberFormatException e) {
            throw BizException.param("金额格式不正确");
        }
    }
}
