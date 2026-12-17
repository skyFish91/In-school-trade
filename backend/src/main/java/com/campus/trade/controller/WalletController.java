package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.entity.WalletRecord;
import com.campus.trade.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    private Long uid() {
        return UserContext.requireUid();
    }

    /** 钱包概览（当前余额） */
    @GetMapping
    public Result<Map<String, Object>> overview() {
        return Result.ok(walletService.overview(uid()));
    }

    /** 钱包流水 */
    @GetMapping("/records")
    public Result<PageResult<WalletRecord>> records(@RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "20") long size) {
        return Result.ok(walletService.records(uid(), page, size));
    }

    /** 在线充值（模拟支付通道，即时到账） */
    @PostMapping("/recharge")
    public Result<Map<String, Object>> recharge(@RequestBody RechargeReq req) {
        return Result.ok(walletService.recharge(uid(), req == null ? null : req.amount()));
    }

    public record RechargeReq(BigDecimal amount) {}
}
