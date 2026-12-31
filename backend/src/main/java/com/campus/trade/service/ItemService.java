package com.campus.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.common.StudentLifecycle;
import com.campus.trade.dto.ItemDto;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import com.campus.trade.moderation.ModerationResult;
import com.campus.trade.vo.ItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ItemService {

    /** 物品状态 */
    public static final int DRAFT = 0, PENDING = 1, ON_SALE = 2, RESERVED = 3,
            OFF_SHELF = 4, SOLD = 5, REJECTED = 6, RENTED = 7;

    private final ItemMapper itemMapper;
    private final ItemImageMapper itemImageMapper;
    private final CategoryMapper categoryMapper;
    private final UserMapper userMapper;
    private final FavoriteMapper favoriteMapper;
    private final TagMapper tagMapper;
    private final ItemTagMapper itemTagMapper;
    private final OrderMapper orderMapper;
    private final BargainMapper bargainMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final AiReviewService aiReviewService;
    private final CreditService creditService;
    private final StudentLifecycle studentLifecycle;

    // ------------------------------------------------------------------ 发布

    @Transactional
    public Map<String, Object> create(Long sellerId, ItemDto.SaveReq req) {
        User seller = userMapper.selectById(sellerId);
        if (seller == null) {
            throw BizException.notFound("用户不存在");
        }
        // 发布门槛：需实名认证通过（与故事 B/A 的准入前置一致）
        if (seller.getAuthStatus() == null || seller.getAuthStatus() != 2) {
            throw new BizException(40010, "请先完成实名认证后再发布物品");
        }
        if (seller.getStatus() != null && seller.getStatus() == 1) {
            throw BizException.forbidden("账号已被封禁，无法发布");
        }
        // 信用分受限（< 60）时禁止发布
        creditService.assertNotRestricted(seller, "发布闲置物品");
        // 已毕业学生账号仅可浏览，不能发布闲置
        studentLifecycle.assertCanTrade(seller, "发布闲置物品");

        Category cat = categoryMapper.selectById(req.categoryId());
        if (cat == null || (cat.getEnabled() != null && cat.getEnabled() == 0)) {
            throw BizException.param("分类不存在或已停用");
        }

        Item item = new Item();
        item.setSellerId(sellerId);
        item.setCategoryId(req.categoryId());
        item.setTitle(req.title().trim());
        item.setDescription(req.description());
        item.setPrice(req.price());
        item.setConditionLevel(req.conditionLevel());
        item.setStatus(PENDING);          // 发布即进待审核
        item.setViewCount(0);
        applyRentFields(item, req);
        item.setPublishedAt(LocalDateTime.now());
        itemMapper.insert(item);

        saveImages(item.getItemId(), req.images());
        saveTags(item.getItemId(), req.tags());

        // AI 合规审核：通过直接上架，疑点转人工复核，违规直接驳回并记录原因
        ModerationResult r = aiReviewService.auditItem(seller, item, req.images(), req.tags(), cat);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("itemId", item.getItemId());
        out.put("aiAudit", AiReviewService.toVo(r));
        return out;
    }

    @Transactional
    public Map<String, Object> update(Long userId, Long itemId, ItemDto.SaveReq req) {
        Item item = mustOwn(userId, itemId);
        // 编辑后会重新进入审核上架，受限用户同样不允许
        creditService.assertNotRestricted(userMapper.selectById(userId), "编辑并重新上架闲置物品");
        studentLifecycle.assertCanTrade(userMapper.selectById(userId), "编辑并重新上架闲置物品");
        if (item.getStatus() == SOLD || item.getStatus() == RESERVED || item.getStatus() == RENTED) {
            throw new BizException("已售出、已预定或租借中的物品不可编辑");
        }
        item.setTitle(req.title().trim());
        item.setDescription(req.description());
        item.setPrice(req.price());
        item.setConditionLevel(req.conditionLevel());
        item.setCategoryId(req.categoryId());
        applyRentFields(item, req);
        item.setStatus(PENDING);          // 改完重新走审核
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);

        if (req.images() != null) {
            itemImageMapper.delete(Wrappers.<ItemImage>lambdaQuery().eq(ItemImage::getItemId, itemId));
            saveImages(itemId, req.images());
        }
        if (req.tags() != null) {
            itemTagMapper.delete(Wrappers.<ItemTag>lambdaQuery().eq(ItemTag::getItemId, itemId));
            saveTags(itemId, req.tags());
        }

        Category cat = categoryMapper.selectById(item.getCategoryId());
        List<String> images = req.images() != null ? req.images() : loadImageUrls(itemId);
        List<String> tags = req.tags() != null ? req.tags() : List.of();
        ModerationResult r = aiReviewService.auditItem(userMapper.selectById(userId), item, images, tags, cat);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("itemId", itemId);
        out.put("aiAudit", AiReviewService.toVo(r));
        return out;
    }

    /** 写入租借配置：开启租借时要求日租金 > 0，押金缺省为 0；关闭时清空相关字段 */
    private void applyRentFields(Item item, ItemDto.SaveReq req) {
        boolean enabled = Boolean.TRUE.equals(req.rentEnabled());
        if (!enabled) {
            item.setRentEnabled(0);
            item.setRentPrice(null);
            item.setDepositAmount(null);
            return;
        }
        if (req.rentPrice() == null || req.rentPrice().signum() <= 0) {
            throw BizException.param("开启租借时请填写大于 0 的日租金");
        }
        BigDecimal deposit = req.depositAmount() == null ? BigDecimal.ZERO : req.depositAmount();
        if (deposit.signum() < 0) {
            throw BizException.param("押金不能为负数");
        }
        item.setRentEnabled(1);
        item.setRentPrice(req.rentPrice().setScale(2, java.math.RoundingMode.HALF_UP));
        item.setDepositAmount(deposit.setScale(2, java.math.RoundingMode.HALF_UP));
    }

    private List<String> loadImageUrls(Long itemId) {
        return itemImageMapper.selectList(Wrappers.<ItemImage>lambdaQuery()
                        .eq(ItemImage::getItemId, itemId).orderByAsc(ItemImage::getSortNo))
                .stream().map(ItemImage::getUrl).toList();
    }

    private void saveImages(Long itemId, List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return;
        }
        int i = 0;
        for (String url : urls) {
            if (url == null || url.isBlank()) continue;
            ItemImage img = new ItemImage();
            img.setItemId(itemId);
            img.setUrl(url);
            img.setSortNo(i);
            img.setCoverFlag(i == 0 ? 1 : 0);
            itemImageMapper.insert(img);
            i++;
        }
    }

    private void saveTags(Long itemId, List<String> names) {
        if (names == null || names.isEmpty()) {
            return;
        }
        for (String raw : names) {
            if (raw == null || raw.isBlank()) continue;
            String name = raw.trim();
            Tag tag = tagMapper.selectOne(Wrappers.<Tag>lambdaQuery().eq(Tag::getName, name).last("limit 1"));
            if (tag == null) {
                tag = new Tag();
                tag.setName(name);
                tag.setRefCount(1);
                tagMapper.insert(tag);
            } else {
                tag.setRefCount((tag.getRefCount() == null ? 0 : tag.getRefCount()) + 1);
                tagMapper.updateById(tag);
            }
            ItemTag rel = new ItemTag();
            rel.setItemId(itemId);
            rel.setTagId(tag.getTagId());
            itemTagMapper.insert(rel);
        }
    }

    // ------------------------------------------------------------------ 查询

    /** 公开列表：只在售 */
    public PageResult<ItemVO> listPublic(Long categoryId, String keyword, String sort,
                                         Boolean rentOnly, long page, long size, Long viewerId) {
        LambdaQueryWrapper<Item> qw = Wrappers.<Item>lambdaQuery()
                .eq(Item::getStatus, ON_SALE);

        if (Boolean.TRUE.equals(rentOnly)) {
            qw.eq(Item::getRentEnabled, 1);
        }
        if (categoryId != null) {
            List<Long> ids = collectCategoryTree(categoryId);
            qw.in(Item::getCategoryId, ids);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            qw.and(w -> w.like(Item::getTitle, kw).or().like(Item::getDescription, kw));
        }
        switch (sort == null ? "" : sort) {
            case "price_asc" -> qw.orderByAsc(Item::getPrice);
            case "price_desc" -> qw.orderByDesc(Item::getPrice);
            case "hot" -> qw.orderByDesc(Item::getViewCount);
            default -> qw.orderByDesc(Item::getPublishedAt).orderByDesc(Item::getItemId);
        }

        Page<Item> p = itemMapper.selectPage(new Page<>(page, size), qw);
        return new PageResult<>(assemble(p.getRecords(), viewerId), p.getTotal(), page, size);
    }

    /** 我的物品：全状态 */
    public PageResult<ItemVO> listMine(Long sellerId, Integer status, long page, long size) {
        LambdaQueryWrapper<Item> qw = Wrappers.<Item>lambdaQuery()
                .eq(Item::getSellerId, sellerId)
                .eq(status != null, Item::getStatus, status)
                .orderByDesc(Item::getCreatedAt);
        Page<Item> p = itemMapper.selectPage(new Page<>(page, size), qw);
        return new PageResult<>(assemble(p.getRecords(), sellerId), p.getTotal(), page, size);
    }

    public ItemVO detail(Long itemId, Long viewerId, boolean increaseView) {
        Item item = itemMapper.selectById(itemId);
        if (item == null) {
            throw BizException.notFound("物品不存在");
        }
        if (increaseView) {
            item.setViewCount((item.getViewCount() == null ? 0 : item.getViewCount()) + 1);
            itemMapper.updateById(item);
        }
        List<ItemVO> one = assemble(List.of(item), viewerId);
        ItemVO vo = one.get(0);

        // 详情页带上「我与此物品已谈拢的议价」，让下单界面直接显示谈好的价格
        if (viewerId != null && !viewerId.equals(item.getSellerId())) {
            Bargain b = findAcceptedBargain(item.getItemId(), viewerId);
            if (b != null) {
                vo.setBargainId(b.getBargainId());
                vo.setBargainPrice(b.getPrice());
            }
        }
        return vo;
    }

    /** 该买家与此物品之间已接受、且未被订单占用的报价（买卖双方谁发起都算） */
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
                    .ne(Order::getStatus, OrderService.CANCELLED));
            if (used == 0) return b;
        }
        return null;
    }

    public List<ItemVO> assemble(List<Item> items, Long viewerId) {
        if (items.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> itemIds = items.stream().map(Item::getItemId).toList();
        List<Long> sellerIds = items.stream().map(Item::getSellerId).distinct().toList();
        List<Long> catIds = items.stream().map(Item::getCategoryId).distinct().toList();

        Map<Long, String> catMap = categoryMapper.selectBatchIds(catIds).stream()
                .collect(Collectors.toMap(Category::getCategoryId, Category::getName, (a, b) -> a));
        Map<Long, User> sellerMap = userMapper.selectBatchIds(sellerIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity(), (a, b) -> a));

        Map<Long, List<String>> imgMap = new HashMap<>();
        for (ItemImage img : itemImageMapper.selectList(
                Wrappers.<ItemImage>lambdaQuery().in(ItemImage::getItemId, itemIds)
                        .orderByAsc(ItemImage::getSortNo))) {
            imgMap.computeIfAbsent(img.getItemId(), k -> new ArrayList<>()).add(img.getUrl());
        }

        Map<Long, List<String>> tagMap = new HashMap<>();
        List<ItemTag> rels = itemTagMapper.selectList(
                Wrappers.<ItemTag>lambdaQuery().in(ItemTag::getItemId, itemIds));
        if (!rels.isEmpty()) {
            Map<Long, String> tagNames = tagMapper.selectBatchIds(
                            rels.stream().map(ItemTag::getTagId).distinct().toList()).stream()
                    .collect(Collectors.toMap(Tag::getTagId, Tag::getName, (a, b) -> a));
            for (ItemTag r : rels) {
                String n = tagNames.get(r.getTagId());
                if (n != null) {
                    tagMap.computeIfAbsent(r.getItemId(), k -> new ArrayList<>()).add(n);
                }
            }
        }

        Set<Long> favSet = new HashSet<>();
        if (viewerId != null) {
            favoriteMapper.selectList(Wrappers.<Favorite>lambdaQuery()
                            .eq(Favorite::getUserId, viewerId)
                            .in(Favorite::getItemId, itemIds))
                    .forEach(f -> favSet.add(f.getItemId()));
        }

        // 卖家成单数
        Map<Long, Long> dealMap = new HashMap<>();
        for (Long sid : sellerIds) {
            Long c = orderMapper.selectCount(Wrappers.<Order>lambdaQuery()
                    .eq(Order::getSellerId, sid).eq(Order::getStatus, 3));
            dealMap.put(sid, c);
        }

        List<ItemVO> out = new ArrayList<>();
        for (Item it : items) {
            ItemVO vo = new ItemVO();
            vo.setItemId(it.getItemId());
            vo.setSellerId(it.getSellerId());
            vo.setCategoryId(it.getCategoryId());
            vo.setTitle(it.getTitle());
            vo.setDescription(it.getDescription());
            vo.setPrice(it.getPrice());
            vo.setConditionLevel(it.getConditionLevel());
            vo.setStatus(it.getStatus());
            vo.setViewCount(it.getViewCount());
            vo.setPublishedAt(it.getPublishedAt());
            vo.setCreatedAt(it.getCreatedAt());
            vo.setAiAuditStatus(it.getAiAuditStatus());
            vo.setAiRiskScore(it.getAiRiskScore());
            vo.setAiAuditReason(it.getAiAuditReason());
            vo.setAiAuditAt(it.getAiAuditAt());
            vo.setRentEnabled(it.getRentEnabled());
            vo.setRentPrice(it.getRentPrice());
            vo.setDepositAmount(it.getDepositAmount());
            vo.setCategoryName(catMap.get(it.getCategoryId()));

            User s = sellerMap.get(it.getSellerId());
            if (s != null) {
                vo.setSellerNickname(s.getNickname());
                vo.setSellerCredit(s.getCreditScore());
            }
            vo.setSellerDealCount(dealMap.getOrDefault(it.getSellerId(), 0L));

            List<String> imgs = imgMap.getOrDefault(it.getItemId(), List.of());
            vo.setImages(imgs);
            vo.setCoverUrl(imgs.isEmpty() ? null : imgs.get(0));
            vo.setTags(tagMap.getOrDefault(it.getItemId(), List.of()));
            vo.setFavorited(favSet.contains(it.getItemId()));
            vo.setMine(viewerId != null && viewerId.equals(it.getSellerId()));
            out.add(vo);
        }
        return out;
    }

    // ------------------------------------------------------------------ 状态

    @Transactional
    public void changeStatus(Long userId, Long itemId, int target) {
        Item item = mustOwn(userId, itemId);
        if (target != OFF_SHELF && target != ON_SALE) {
            throw BizException.param("只支持下架(4)或重新上架(2)");
        }
        if (target == OFF_SHELF) {
            if (item.getStatus() == SOLD || item.getStatus() == RESERVED) {
                throw new BizException("已售出或已预定的物品不能下架");
            }
            item.setStatus(OFF_SHELF);
        } else {
            if (item.getStatus() != OFF_SHELF && item.getStatus() != REJECTED) {
                throw new BizException("只有已下架或被驳回的物品可以重新上架");
            }
            // 信用分受限（< 60）时禁止重新上架
            creditService.assertNotRestricted(userMapper.selectById(userId), "重新上架闲置物品");
            // 已毕业学生账号仅可浏览，不能重新上架
            studentLifecycle.assertCanTrade(userMapper.selectById(userId), "重新上架闲置物品");
            item.setStatus(PENDING);
        }
        item.setUpdatedAt(LocalDateTime.now());
        itemMapper.updateById(item);

        if (target == ON_SALE) {
            // 重新上架同样走 AI 合规审核
            aiReviewService.auditItem(userMapper.selectById(userId), item, loadImageUrls(itemId),
                    List.of(), categoryMapper.selectById(item.getCategoryId()));
        }
    }

    @Transactional
    public void delete(Long userId, Long itemId) {
        Item item = mustOwn(userId, itemId);
        if (item.getStatus() == RESERVED) {
            throw new BizException("物品已被预定，请先处理订单");
        }
        Long related = orderMapper.selectCount(Wrappers.<Order>lambdaQuery().eq(Order::getItemId, itemId));
        if (related > 0) {
            // 有历史订单，只下架不物理删除，保留追溯
            item.setStatus(OFF_SHELF);
            itemMapper.updateById(item);
            return;
        }
        itemImageMapper.delete(Wrappers.<ItemImage>lambdaQuery().eq(ItemImage::getItemId, itemId));
        itemTagMapper.delete(Wrappers.<ItemTag>lambdaQuery().eq(ItemTag::getItemId, itemId));
        itemMapper.deleteById(itemId);
    }

    private Item mustOwn(Long userId, Long itemId) {
        Item item = itemMapper.selectById(itemId);
        if (item == null) {
            throw BizException.notFound("物品不存在");
        }
        if (!item.getSellerId().equals(userId)) {
            throw BizException.forbidden("只能操作自己发布的物品");
        }
        return item;
    }

    /** 取分类及其所有子分类 */
    public List<Long> collectCategoryTree(Long rootId) {
        List<Long> result = new ArrayList<>();
        result.add(rootId);
        List<Category> all = categoryMapper.selectList(null);
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            Long cur = queue.poll();
            for (Category c : all) {
                if (cur.equals(c.getParentId()) && !result.contains(c.getCategoryId())) {
                    result.add(c.getCategoryId());
                    queue.add(c.getCategoryId());
                }
            }
        }
        return result;
    }
}
