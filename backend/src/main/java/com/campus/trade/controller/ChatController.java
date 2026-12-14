package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    private Long uid() {
        return UserContext.requireUid();
    }

    /** 买家对物品发起/复用会话 */
    @PostMapping("/sessions")
    public Result<Map<String, Object>> open(@RequestBody Map<String, Object> body) {
        Long itemId = Long.valueOf(String.valueOf(body.get("itemId")));
        if (body.get("buyerId") != null) {
            return Result.ok(chatService.openSessionFor(uid(), itemId, Long.valueOf(String.valueOf(body.get("buyerId")))));
        }
        return Result.ok(chatService.openSession(uid(), itemId));
    }

    @GetMapping("/sessions")
    public Result<List<Map<String, Object>>> sessions() {
        return Result.ok(chatService.mySessions(uid()));
    }

    @GetMapping("/sessions/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(chatService.sessionDetail(id, uid()));
    }

    @GetMapping("/sessions/{id}/messages")
    public Result<PageResult<Map<String, Object>>> messages(@PathVariable Long id,
                                                            @RequestParam(required = false) Long before,
                                                            @RequestParam(defaultValue = "30") long size) {
        return Result.ok(chatService.messages(id, uid(), before, size));
    }

    @PostMapping("/sessions/{id}/messages")
    public Result<Map<String, Object>> send(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Integer type = body.get("msgType") == null ? 1 : Integer.valueOf(String.valueOf(body.get("msgType")));
        String content = body.get("content") == null ? "" : String.valueOf(body.get("content"));
        return Result.ok(chatService.send(id, uid(), type, content));
    }

    @PostMapping("/sessions/{id}/read")
    public Result<Void> read(@PathVariable Long id) {
        chatService.markRead(id, uid());
        return Result.ok();
    }

    @GetMapping("/unread")
    public Result<Map<String, Object>> unread() {
        return Result.ok(Map.of("count", chatService.unreadTotal(uid())));
    }

    // ---------------------------------------------------------------- 议价

    @PostMapping("/sessions/{id}/bargains")
    public Result<Map<String, Object>> quote(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        BigDecimal price = new BigDecimal(String.valueOf(body.get("price")));
        return Result.ok(chatService.quote(id, uid(), price));
    }

    @GetMapping("/sessions/{id}/bargains")
    public Result<List<Map<String, Object>>> bargains(@PathVariable Long id) {
        return Result.ok(chatService.bargains(id, uid()));
    }

    @PutMapping("/bargains/{bargainId}/respond")
    public Result<Map<String, Object>> respond(@PathVariable Long bargainId, @RequestBody Map<String, Object> body) {
        String action = String.valueOf(body.get("action"));
        BigDecimal counter = body.get("price") == null ? null : new BigDecimal(String.valueOf(body.get("price")));
        return Result.ok(chatService.respond(uid(), bargainId, action, counter));
    }
}
