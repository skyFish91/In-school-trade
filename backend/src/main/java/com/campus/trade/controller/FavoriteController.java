package com.campus.trade.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.entity.Favorite;
import com.campus.trade.entity.Item;
import com.campus.trade.mapper.FavoriteMapper;
import com.campus.trade.mapper.ItemMapper;
import com.campus.trade.service.ItemService;
import com.campus.trade.vo.ItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteMapper favoriteMapper;
    private final ItemMapper itemMapper;
    private final ItemService itemService;

    @PostMapping("/{itemId}")
    public Result<Void> add(@PathVariable Long itemId) {
        Long uid = UserContext.requireUid();
        if (itemMapper.selectById(itemId) == null) {
            return Result.ok();
        }
        Long exist = favoriteMapper.selectCount(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, uid).eq(Favorite::getItemId, itemId));
        if (exist == 0) {
            Favorite f = new Favorite();
            f.setUserId(uid);
            f.setItemId(itemId);
            f.setRemindFlag(1);
            favoriteMapper.insert(f);
        }
        return Result.ok();
    }

    @DeleteMapping("/{itemId}")
    public Result<Void> remove(@PathVariable Long itemId) {
        favoriteMapper.delete(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, UserContext.requireUid())
                .eq(Favorite::getItemId, itemId));
        return Result.ok();
    }

    @GetMapping
    public Result<PageResult<ItemVO>> list(@RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size) {
        Long uid = UserContext.requireUid();
        Page<Favorite> p = favoriteMapper.selectPage(new Page<>(page, size),
                Wrappers.<Favorite>lambdaQuery().eq(Favorite::getUserId, uid)
                        .orderByDesc(Favorite::getCreatedAt));
        if (p.getRecords().isEmpty()) {
            return Result.ok(new PageResult<>(List.of(), 0, page, size));
        }
        List<Long> ids = p.getRecords().stream().map(Favorite::getItemId).toList();
        List<Item> items = itemMapper.selectBatchIds(ids);
        // 保持收藏时间倒序
        items.sort((a, b) -> Integer.compare(ids.indexOf(a.getItemId()), ids.indexOf(b.getItemId())));
        return Result.ok(new PageResult<>(itemService.assemble(items, uid), p.getTotal(), page, size));
    }
}
