package com.campus.trade.controller;

import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.service.SwapService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/swaps")
@RequiredArgsConstructor
public class SwapController {

    private final SwapService swapService;

    /** 发起换物意向（B18 / S03） */
    @PostMapping
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        Long wantItemId = Long.valueOf(String.valueOf(body.get("wantItemId")));
        Long giveItemId = Long.valueOf(String.valueOf(body.get("giveItemId")));
        BigDecimal diff = body.get("priceDiff") == null ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(body.get("priceDiff")));
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        return Result.ok(swapService.create(UserContext.requireUid(), wantItemId, giveItemId, diff, remark));
    }

    /** 我的换物：box = in 收到的 / out 我发起的 */
    @GetMapping
    public Result<List<Map<String, Object>>> mine(@RequestParam(required = false) String box) {
        return Result.ok(swapService.mine(UserContext.requireUid(), box));
    }

    /** 卖家响应：accept / reject / counter（S13 / S14） */
    @PutMapping("/{id}/respond")
    public Result<Map<String, Object>> respond(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String action = String.valueOf(body.get("action"));
        BigDecimal diff = body.get("priceDiff") == null ? null
                : new BigDecimal(String.valueOf(body.get("priceDiff")));
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        return Result.ok(swapService.respond(UserContext.requireUid(), id, action, diff, remark));
    }

    /** 换物候选（B07 简化匹配）：拿我的在售物品去换 */
    @GetMapping("/candidates/{wantItemId}")
    public Result<Map<String, Object>> candidates(@PathVariable Long wantItemId) {
        return Result.ok(swapService.candidates(wantItemId, UserContext.requireUid()));
    }

    /** 发起方撤回换物请求 */
    @PutMapping("/{id}/withdraw")
    public Result<Void> withdraw(@PathVariable Long id) {
        swapService.withdraw(UserContext.requireUid(), id);
        return Result.ok();
    }
}
