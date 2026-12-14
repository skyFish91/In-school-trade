package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.dto.OrderDto;
import com.campus.trade.service.OrderService;
import com.campus.trade.vo.OrderVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    public Result<Map<String, Object>> create(@Valid @RequestBody OrderDto.CreateReq req) {
        Long id = orderService.create(UserContext.requireUid(), req);
        return Result.ok(Map.of("orderId", id));
    }

    @GetMapping
    public Result<PageResult<OrderVO>> list(@RequestParam(required = false) String side,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(orderService.list(UserContext.requireUid(), side, status,
                Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/{id}")
    public Result<OrderVO> detail(@PathVariable Long id) {
        return Result.ok(orderService.detail(id, UserContext.requireUid()));
    }

    @PutMapping("/{id}/confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        orderService.confirm(UserContext.requireUid(), id);
        return Result.ok();
    }

    @PutMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id, @RequestBody(required = false) OrderDto.CancelReq req) {
        orderService.cancel(UserContext.requireUid(), id, req == null ? null : req.reason());
        return Result.ok();
    }

    @PostMapping("/{id}/deliver")
    public Result<Map<String, Object>> deliver(@PathVariable Long id,
                                               @Valid @RequestBody OrderDto.DeliverReq req) {
        String code = orderService.deliver(UserContext.requireUid(), id, req);
        return Result.ok(Map.of("pickupCode", code));
    }

    @PostMapping("/{id}/pickup")
    public Result<Void> pickup(@PathVariable Long id, @Valid @RequestBody OrderDto.PickupReq req) {
        orderService.pickup(UserContext.requireUid(), id, req.code());
        return Result.ok();
    }

    @PostMapping("/{id}/review")
    public Result<Void> review(@PathVariable Long id, @Valid @RequestBody OrderDto.ReviewReq req) {
        orderService.review(UserContext.requireUid(), id, req);
        return Result.ok();
    }

    /** 订单时间线（B10 查看进度） */
    @GetMapping("/{id}/timeline")
    public Result<java.util.List<Map<String, Object>>> timeline(@PathVariable Long id) {
        return Result.ok(orderService.timeline(UserContext.requireUid(), id));
    }

    /** 卖家催取（S10） */
    @PostMapping("/{id}/urge")
    public Result<Void> urge(@PathVariable Long id) {
        orderService.urge(UserContext.requireUid(), id);
        return Result.ok();
    }

    /** 改约自提时段（S07） */
    @PutMapping("/{id}/slot")
    public Result<Map<String, Object>> changeSlot(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Long slotId = Long.valueOf(String.valueOf(body.get("slotId")));
        return Result.ok(orderService.changeSlot(UserContext.requireUid(), id, slotId));
    }

    /** 差价结算（S14） */
    @PostMapping("/{id}/settle")
    public Result<Void> settle(@PathVariable Long id) {
        orderService.settleDiff(UserContext.requireUid(), id);
        return Result.ok();
    }
}
