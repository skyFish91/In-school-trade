package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.service.DemandService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demands")
@RequiredArgsConstructor
public class DemandController {

    private final DemandService demandService;

    @PostMapping
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        return Result.ok(demandService.create(UserContext.requireUid(), body));
    }

    /** 求购广场（公开） */
    @GetMapping
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) Long categoryId,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size) {
        return Result.ok(demandService.list(keyword, categoryId, Math.max(page, 1),
                Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/mine")
    public Result<List<Map<String, Object>>> mine() {
        return Result.ok(demandService.mine(UserContext.requireUid()));
    }

    @PutMapping("/{id}/close")
    public Result<Void> close(@PathVariable Long id) {
        demandService.close(UserContext.requireUid(), id);
        return Result.ok();
    }

    /** 卖家应答求购，推荐自己的物品 */
    @PostMapping("/{id}/respond")
    public Result<Void> respond(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Long itemId = Long.valueOf(String.valueOf(body.get("itemId")));
        String message = body.get("message") == null ? null : String.valueOf(body.get("message"));
        demandService.respond(UserContext.requireUid(), id, itemId, message);
        return Result.ok();
    }
}
