package com.campus.trade.controller;

import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.service.CreditService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 信用档案（B17 买家 / S12 卖家同一接口，前端按角色组织文案）
 */
@RestController
@RequestMapping("/api/credit")
@RequiredArgsConstructor
public class CreditController {

    private final CreditService creditService;

    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        return Result.ok(creditService.profile(UserContext.requireUid()));
    }

    /** 每日签到：增加信用分（每天一次），用于恢复因信用分过低被限制的交易权限 */
    @PostMapping("/checkin")
    public Result<Map<String, Object>> checkin() {
        return Result.ok(creditService.checkin(UserContext.requireUid()));
    }

    /** 公开：查看某人的信用与评价（详情页调用） */
    @GetMapping("/users/{userId}")
    public Result<Map<String, Object>> of(@PathVariable Long userId) {
        return Result.ok(creditService.profile(userId));
    }
}
