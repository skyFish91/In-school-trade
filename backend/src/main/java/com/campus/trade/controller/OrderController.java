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

    /** 租借下单：选择租期（1-30 天） */
    @PostMapping("/rent")
    public Result<Map<String, Object>> rent(@Valid @RequestBody OrderDto.RentReq req) {
        Long id = orderService.createRent(UserContext.requireUid(), req);
        return Result.ok(Map.of("orderId", id));
    }

    /** 租借单：买家申请归还 */
    @PostMapping("/{id}/return-apply")
    public Result<Void> applyReturn(@PathVariable Long id) {
        orderService.applyReturn(UserContext.requireUid(), id);
        return Result.ok();
    }

    /** 租借单：卖家确认收回并结算押金 */
    @PostMapping("/{id}/return-confirm")
    public Result<Void> confirmReturn(@PathVariable Long id) {
        orderService.confirmReturn(UserContext.requireUid(), id);
        return Result.ok();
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

    /** 买家当面验货登记：完好签收（登记后待卖家输码完成） / 质量拒收 / 不想要拒收 */
    @PostMapping("/{id}/pickup")
    public Result<Void> pickup(@PathVariable Long id, @Valid @RequestBody OrderDto.PickupReq req) {
        orderService.pickup(UserContext.requireUid(), id, req);
        return Result.ok();
    }

    /** 卖家输码确认完成交易（需买家已验货完好） */
    @PostMapping("/{id}/seller-confirm")
    public Result<Void> sellerConfirm(@PathVariable Long id, @Valid @RequestBody OrderDto.SellerConfirmReq req) {
        orderService.sellerConfirm(UserContext.requireUid(), id, req.code());
        return Result.ok();
    }

    /** 卖家对「不想要拒收」的买家评价一次差评 */
    @PostMapping("/{id}/refuse-review")
    public Result<Void> refuseReview(@PathVariable Long id, @Valid @RequestBody OrderDto.RefuseReviewReq req) {
        orderService.refuseReview(UserContext.requireUid(), id, req);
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

    /** 卖家催买家验货签收（S10） */
    @PostMapping("/{id}/urge")
    public Result<Void> urge(@PathVariable Long id) {
        orderService.urge(UserContext.requireUid(), id);
        return Result.ok();
    }

    /** 差价结算（S14） */
    @PostMapping("/{id}/settle")
    public Result<Void> settle(@PathVariable Long id) {
        orderService.settleDiff(UserContext.requireUid(), id);
        return Result.ok();
    }
}
