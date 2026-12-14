package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.service.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    /** 提交异常反馈工单（B13） */
    @PostMapping
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        Long orderId = Long.valueOf(String.valueOf(body.get("orderId")));
        Integer type = body.get("ticketType") == null ? 4 : Integer.valueOf(String.valueOf(body.get("ticketType")));
        String title = body.get("title") == null ? null : String.valueOf(body.get("title"));
        String content = body.get("content") == null ? null : String.valueOf(body.get("content"));
        return Result.ok(ticketService.create(UserContext.requireUid(), orderId, type, title, content));
    }

    @GetMapping
    public Result<PageResult<Map<String, Object>>> mine(@RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size) {
        return Result.ok(ticketService.myTickets(UserContext.requireUid(), Math.max(page, 1),
                Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(ticketService.detail(UserContext.requireUid(), id, false));
    }

    /** 举报物品 / 用户 / 消息（S12） */
    @PostMapping("/reports")
    public Result<Void> report(@RequestBody Map<String, Object> body) {
        String targetType = String.valueOf(body.get("targetType"));
        Long targetId = Long.valueOf(String.valueOf(body.get("targetId")));
        String reason = body.get("reason") == null ? null : String.valueOf(body.get("reason"));
        ticketService.report(UserContext.requireUid(), targetType, targetId, reason);
        return Result.ok();
    }
}
