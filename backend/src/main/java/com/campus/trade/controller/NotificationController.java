package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.entity.Notification;
import com.campus.trade.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    private Long uid() {
        return UserContext.requireUid();
    }

    @GetMapping
    public Result<PageResult<Notification>> list(@RequestParam(required = false) Boolean unreadOnly,
                                                 @RequestParam(defaultValue = "1") long page,
                                                 @RequestParam(defaultValue = "20") long size) {
        return Result.ok(notificationService.list(uid(), unreadOnly, page, size));
    }

    @GetMapping("/unread-count")
    public Result<Map<String, Object>> unread() {
        return Result.ok(Map.of("count", notificationService.unreadCount(uid())));
    }

    @PostMapping("/read")
    public Result<Void> read(@RequestBody(required = false) Map<String, List<Long>> body) {
        notificationService.markRead(uid(), body == null ? null : body.get("ids"));
        return Result.ok();
    }

    @PostMapping("/{id}/read")
    public Result<Void> readOne(@PathVariable Long id) {
        notificationService.markOneRead(uid(), id);
        return Result.ok();
    }
}
