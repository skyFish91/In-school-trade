package com.campus.trade.controller;

import com.campus.trade.common.Result;
import com.campus.trade.service.SlotService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 自提时段查询（公开）。写操作在订单与管理员接口下。
 */
@RestController
@RequestMapping("/api/pickup-points")
@RequiredArgsConstructor
public class PickupSlotController {

    private final SlotService slotService;

    /** S07：某点位未来 N 天的可交付时段 */
    @GetMapping("/{pointId}/slots")
    public Result<Map<String, Object>> slots(@PathVariable Long pointId,
                                             @RequestParam(defaultValue = "3") int days) {
        return Result.ok(slotService.listByPoint(pointId, Math.min(Math.max(days, 1), 14)));
    }
}
