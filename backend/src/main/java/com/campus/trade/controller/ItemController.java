package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.dto.ItemDto;
import com.campus.trade.service.ItemService;
import com.campus.trade.vo.ItemVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemController {

    private final ItemService itemService;

    /** 公开列表：默认分页 10，上限 50（与 6.23 约定一致） */
    @GetMapping
    public Result<PageResult<ItemVO>> list(@RequestParam(required = false) Long categoryId,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String sort,
                                           @RequestParam(required = false) Boolean rentOnly,
                                           @RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size) {
        long s = Math.min(Math.max(size, 1), 50);
        return Result.ok(itemService.listPublic(categoryId, keyword, sort, rentOnly, Math.max(page, 1), s, UserContext.uid()));
    }

    @GetMapping("/{id}")
    public Result<ItemVO> detail(@PathVariable Long id) {
        return Result.ok(itemService.detail(id, UserContext.uid(), true));
    }

    @PostMapping
    public Result<Map<String, Object>> create(@Valid @RequestBody ItemDto.SaveReq req) {
        return Result.ok(itemService.create(UserContext.requireUid(), req));
    }

    @PutMapping("/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id, @Valid @RequestBody ItemDto.SaveReq req) {
        return Result.ok(itemService.update(UserContext.requireUid(), id, req));
    }

    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable Long id, @Valid @RequestBody ItemDto.StatusReq req) {
        itemService.changeStatus(UserContext.requireUid(), id, req.status());
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        itemService.delete(UserContext.requireUid(), id);
        return Result.ok();
    }

    @GetMapping("/mine")
    public Result<PageResult<ItemVO>> mine(@RequestParam(required = false) Integer status,
                                           @RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size) {
        return Result.ok(itemService.listMine(UserContext.requireUid(), status, Math.max(page, 1),
                Math.min(Math.max(size, 1), 50)));
    }
}
