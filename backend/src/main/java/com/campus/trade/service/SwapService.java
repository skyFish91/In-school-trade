package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.common.StudentLifecycle;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 以物换物（B18 发起 / S13 卖家响应 / S14 差价 / B07 候选匹配）。
 * 状态：0 待回应 1 已接受 2 已拒绝 3 已转订单 4 已失效
 */
@Service
@RequiredArgsConstructor
public class SwapService {

    private final SwapIntentMapper intentMapper;
    private final ItemMapper itemMapper;
    private final ItemImageMapper itemImageMapper;
    private final UserMapper userMapper;
    private final OrderService orderService;
    private final NotificationService notificationService;
    private final CreditService creditService;
    private final StudentLifecycle studentLifecycle;

    @Transactional
    public Map<String, Object> create(Long uid, Long wantItemId, Long giveItemId, BigDecimal priceDiff, String remark) {
        Item want = itemMapper.selectById(wantItemId);
        Item give = itemMapper.selectById(giveItemId);
        if (want == null) throw BizException.notFound("想换的物品不存在");
        if (give == null) throw BizException.notFound("用于交换的物品不存在");
        // 信用分受限（< 60）时禁止发起换物
        User initiator = userMapper.selectById(uid);
        creditService.assertNotRestricted(initiator, "发起换物");
        // 已毕业学生账号仅可浏览，不能发起换物
        studentLifecycle.assertCanTrade(initiator, "发起换物");
        if (!give.getSellerId().equals(uid)) throw BizException.param("只能用自己的物品参与交换");
        if (want.getSellerId().equals(uid)) throw BizException.param("不能与自己换物");
        if (want.getStatus() != ItemService.ON_SALE) throw new BizException("想换的物品已不在售");
        if (give.getStatus() != ItemService.ON_SALE) throw new BizException("你的物品已不在售，请先上架");
        if (wantItemId.equals(giveItemId)) throw BizException.param("两件物品不能相同");

        Long dup = intentMapper.selectCount(Wrappers.<SwapIntent>lambdaQuery()
                .eq(SwapIntent::getUserId, uid)
                .eq(SwapIntent::getWantItemId, wantItemId)
                .eq(SwapIntent::getGiveItemId, giveItemId)
                .in(SwapIntent::getStatus, 0, 1, 3));
        if (dup > 0) throw new BizException("你已对该物品发起过换物请求");

        SwapIntent s = new SwapIntent();
        s.setUserId(uid);
        s.setGiveItemId(giveItemId);
        s.setWantItemId(wantItemId);
        s.setPriceDiff(priceDiff == null ? BigDecimal.ZERO : priceDiff);
        s.setStatus(0);
        s.setCreatedAt(java.time.LocalDateTime.now());
        intentMapper.insert(s);

        notificationService.send(want.getSellerId(), "SWAP", "收到换物请求",
                "有人想用「" + give.getTitle() + "」换你的「" + want.getTitle() + "」"
                        + (s.getPriceDiff().signum() == 0 ? "" : "，差价 ¥" + s.getPriceDiff().toPlainString()),
                "/swap");
        return toVO(s);
    }

    /** 发起方撤回还在待回应的换物请求 */
    @Transactional
    public void withdraw(Long uid, Long intentId) {
        SwapIntent s = intentMapper.selectById(intentId);
        if (s == null) throw BizException.notFound("换物请求不存在");
        if (!s.getUserId().equals(uid)) throw BizException.forbidden("只能撤回自己发起的请求");
        if (s.getStatus() != 0) throw new BizException("该请求已被回应，无法撤回");
        s.setStatus(4);
        intentMapper.updateById(s);
    }

    public List<Map<String, Object>> mine(Long uid, String box) {        var qw = Wrappers.<SwapIntent>lambdaQuery().orderByDesc(SwapIntent::getCreatedAt);
        List<SwapIntent> all = intentMapper.selectList(qw);
        List<Map<String, Object>> out = new ArrayList<>();
        for (SwapIntent s : all) {
            Map<String, Object> m = toVO(s);
            boolean incoming = uid.equals(m.get("wantOwnerId"));
            boolean outgoing = s.getUserId().equals(uid);
            if ("in".equals(box) && !incoming) continue;
            if ("out".equals(box) && !outgoing) continue;
            if (box == null && !incoming && !outgoing) continue;
            m.put("incoming", incoming);
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> respond(Long uid, Long intentId, String action, BigDecimal counterDiff, String remark) {
        SwapIntent s = intentMapper.selectById(intentId);
        if (s == null) throw BizException.notFound("换物请求不存在");
        Item want = itemMapper.selectById(s.getWantItemId());
        if (want == null) throw BizException.notFound("物品不存在");
        if (!want.getSellerId().equals(uid)) throw BizException.forbidden("只有物品所有者可以回应换物请求");
        if (s.getStatus() != 0) throw new BizException("该请求已处理");
        // 已毕业学生账号仅可浏览，不能回应换物请求
        studentLifecycle.assertCanTrade(userMapper.selectById(uid), "回应换物请求");

        switch (action == null ? "" : action) {
            case "accept" -> {
                Long orderId = orderService.createSwapOrder(s.getUserId(), s.getWantItemId(),
                        s.getGiveItemId(), s.getPriceDiff(), s.getIntentId());
                s.setStatus(3);
                intentMapper.updateById(s);
                notificationService.send(s.getUserId(), "SWAP", "换物请求被接受",
                        "「" + want.getTitle() + "」的换物请求已被接受，订单已生成，请确认", "/order/" + orderId);
                Map<String, Object> m = toVO(s);
                m.put("orderId", orderId);
                return m;
            }
            case "reject" -> {
                s.setStatus(2);
                intentMapper.updateById(s);
                notificationService.send(s.getUserId(), "SWAP", "换物请求被拒绝",
                        "「" + want.getTitle() + "」的换物请求被拒绝", "/swap");
            }
            case "counter" -> {
                // 还价：更新差价后重新置为待回应（发起方需再次确认）
                s.setPriceDiff(counterDiff == null ? BigDecimal.ZERO : counterDiff);
                s.setStatus(0);
                intentMapper.updateById(s);
                notificationService.send(s.getUserId(), "SWAP", "对方提出新的差价",
                        "「" + want.getTitle() + "」换物差价调整为 ¥" + s.getPriceDiff().toPlainString()
                                + (remark == null ? "" : "（" + remark + "）"), "/swap");
            }
            default -> throw BizException.param("未知操作：" + action);
        }
        return toVO(s);
    }

    /** B07 简化版换物匹配：从我的在售物品里找同分类的作为候选 */
    public Map<String, Object> candidates(Long wantItemId, Long uid) {
        Item want = itemMapper.selectById(wantItemId);
        if (want == null) throw BizException.notFound("物品不存在");
        List<Item> mine = itemMapper.selectList(Wrappers.<Item>lambdaQuery()
                .eq(Item::getSellerId, uid)
                .eq(Item::getStatus, ItemService.ON_SALE));
        Map<Long, String> covers = new HashMap<>();
        if (!mine.isEmpty()) {
            for (ItemImage img : itemImageMapper.selectList(Wrappers.<ItemImage>lambdaQuery()
                    .in(ItemImage::getItemId, mine.stream().map(Item::getItemId).toList())
                    .orderByAsc(ItemImage::getSortNo))) {
                covers.putIfAbsent(img.getItemId(), img.getUrl());
            }
        }
        List<Map<String, Object>> list = mine.stream().map(i -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("itemId", i.getItemId());
            m.put("title", i.getTitle());
            m.put("price", i.getPrice());
            m.put("cover", covers.get(i.getItemId()));
            m.put("categoryId", i.getCategoryId());
            m.put("sameCategory", Objects.equals(i.getCategoryId(), want.getCategoryId()));
            // 差价建议：用两件物品标价差估算
            m.put("suggestDiff", want.getPrice() == null || i.getPrice() == null ? BigDecimal.ZERO
                    : i.getPrice().subtract(want.getPrice()));
            return m;
        }).sorted((a, b) -> Boolean.compare((boolean) b.get("sameCategory"), (boolean) a.get("sameCategory")))
                .collect(Collectors.toList());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("wantItemId", wantItemId);
        r.put("wantTitle", want.getTitle());
        r.put("wantPrice", want.getPrice());
        r.put("wantOwnerId", want.getSellerId());
        r.put("candidates", list);
        return r;
    }

    private Map<String, Object> toVO(SwapIntent s) {
        Item want = itemMapper.selectById(s.getWantItemId());
        Item give = itemMapper.selectById(s.getGiveItemId());
        User proposer = userMapper.selectById(s.getUserId());
        User owner = want == null ? null : userMapper.selectById(want.getSellerId());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("intentId", s.getIntentId());
        m.put("userId", s.getUserId());
        m.put("proposerNickname", proposer == null ? "-" : proposer.getNickname());
        m.put("wantItemId", s.getWantItemId());
        m.put("wantTitle", want == null ? "物品已删除" : want.getTitle());
        m.put("wantPrice", want == null ? null : want.getPrice());
        m.put("wantOwnerId", want == null ? null : want.getSellerId());
        m.put("wantOwnerNickname", owner == null ? "-" : owner.getNickname());
        m.put("giveItemId", s.getGiveItemId());
        m.put("giveTitle", give == null ? "物品已删除" : give.getTitle());
        m.put("givePrice", give == null ? null : give.getPrice());
        m.put("priceDiff", s.getPriceDiff());
        m.put("status", s.getStatus());
        m.put("statusText", statusText(s.getStatus()));
        m.put("createdAt", s.getCreatedAt());
        return m;
    }

    public static String statusText(Integer s) {
        if (s == null) return "-";
        return switch (s) {
            case 0 -> "待回应";
            case 1 -> "已接受";
            case 2 -> "已拒绝";
            case 3 -> "已转订单";
            case 4 -> "已撤回";
            default -> "未知";
        };
    }
}
