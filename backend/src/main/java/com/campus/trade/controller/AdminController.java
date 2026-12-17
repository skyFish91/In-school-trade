package com.campus.trade.controller;

import com.campus.trade.common.PageResult;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.dto.ItemDto;
import com.campus.trade.entity.Announcement;
import com.campus.trade.service.AdminService;
import com.campus.trade.vo.ItemVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final com.campus.trade.service.OrderService orderService;
    private final com.campus.trade.service.TicketService ticketService;
    private final com.campus.trade.service.AiAuditLogService aiAuditLogService;

    private void guard() {
        UserContext.requireUid();
        UserContext.requireAdmin();
    }

    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        guard();
        return Result.ok(adminService.stats());
    }

    // ---------------- 物品审核 ----------------

    @GetMapping("/items")
    public Result<PageResult<ItemVO>> items(@RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(adminService.items(status, keyword, Math.max(page, 1),
                Math.min(Math.max(size, 1), 50)));
    }

    @PutMapping("/items/{id}/audit")
    public Result<Void> auditItem(@PathVariable Long id, @Valid @RequestBody ItemDto.AuditReq req) {
        guard();
        adminService.auditItem(UserContext.uid(), id, req.status(), req.reason());
        return Result.ok();
    }

    // ---------------- 实名审核人工复核（AI 待复核兜底，入口在 AI 审核记录页） ----------------

    @PutMapping("/auths/{id}/audit")
    public Result<Void> auditAuth(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        guard();
        Integer status = body.get("status") == null ? null : Integer.valueOf(body.get("status").toString());
        String reason = body.get("reason") == null ? null : body.get("reason").toString();
        adminService.auditAuth(UserContext.uid(), id, status, reason);
        return Result.ok();
    }

    // ---------------- AI 审核记录 ----------------

    @GetMapping("/ai-audits")
    public Result<PageResult<Map<String, Object>>> aiAudits(@RequestParam(required = false) String bizType,
                                                            @RequestParam(required = false) Integer result,
                                                            @RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(aiAuditLogService.page(bizType, result, Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/ai-audits/stats")
    public Result<Map<String, Object>> aiAuditStats() {
        guard();
        return Result.ok(aiAuditLogService.stats());
    }

    // ---------------- 用户管理 ----------------

    @GetMapping("/users")
    public Result<PageResult<Map<String, Object>>> users(@RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Integer status,
                                                         @RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(adminService.users(keyword, status, Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    @PutMapping("/users/{id}/status")
    public Result<Void> banUser(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        guard();
        Integer status = body.get("status") == null ? 0 : Integer.valueOf(body.get("status").toString());
        String reason = body.get("reason") == null ? null : body.get("reason").toString();
        adminService.banUser(UserContext.uid(), id, status, reason);
        return Result.ok();
    }

    // ---------------- 订单监控 ----------------

    @GetMapping("/orders")
    public Result<PageResult<Map<String, Object>>> orders(@RequestParam(required = false) Integer status,
                                                          @RequestParam(defaultValue = "1") long page,
                                                          @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(adminService.orders(status, Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    // ---------------- 平台抽成 ----------------

    @GetMapping("/commissions")
    public Result<PageResult<Map<String, Object>>> commissions(@RequestParam(required = false) String keyword,
                                                               @RequestParam(defaultValue = "1") long page,
                                                               @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(adminService.commissions(keyword, Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/commissions/summary")
    public Result<Map<String, Object>> commissionSummary() {
        guard();
        return Result.ok(adminService.commissionSummary());
    }

    // ---------------- 公告 ----------------

    @GetMapping("/announcements")
    public Result<List<Announcement>> announcements() {
        guard();
        return Result.ok(adminService.announcements());
    }

    @PostMapping("/announcements")
    public Result<Void> saveAnnouncement(@RequestBody Announcement a) {
        guard();
        adminService.saveAnnouncement(UserContext.uid(), a);
        return Result.ok();
    }

    @DeleteMapping("/announcements/{id}")
    public Result<Void> deleteAnnouncement(@PathVariable Long id) {
        guard();
        adminService.deleteAnnouncement(id);
        return Result.ok();
    }

    // ---------------- 工单与举报（A07） ----------------

    @GetMapping("/tickets")
    public Result<PageResult<Map<String, Object>>> tickets(@RequestParam(required = false) Integer status,
                                                           @RequestParam(required = false) String keyword,
                                                           @RequestParam(defaultValue = "1") long page,
                                                           @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(ticketService.adminList(status, keyword, Math.max(page, 1),
                Math.min(Math.max(size, 1), 50)));
    }

    @GetMapping("/tickets/{id}")
    public Result<Map<String, Object>> ticketDetail(@PathVariable Long id) {
        guard();
        return Result.ok(ticketService.detail(UserContext.uid(), id, true));
    }

    @PutMapping("/tickets/{id}/handle")
    public Result<Map<String, Object>> handleTicket(@PathVariable Long id,
                                                    @RequestBody Map<String, Object> body) {
        guard();
        String action = String.valueOf(body.getOrDefault("action", "resolve"));
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        Long blame = body.get("blameUserId") == null ? null : Long.valueOf(String.valueOf(body.get("blameUserId")));
        Integer delta = body.get("creditDelta") == null ? null : Integer.valueOf(String.valueOf(body.get("creditDelta")));
        return Result.ok(ticketService.handle(UserContext.uid(), id, action, remark, blame, delta));
    }

    @GetMapping("/reports")
    public Result<PageResult<Map<String, Object>>> reports(@RequestParam(required = false) Integer status,
                                                           @RequestParam(defaultValue = "1") long page,
                                                           @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(ticketService.adminReports(status, Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    @PutMapping("/reports/{id}/handle")
    public Result<Void> handleReport(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        guard();
        String action = String.valueOf(body.getOrDefault("action", "accept"));
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        ticketService.handleReport(UserContext.uid(), id, action, remark);
        return Result.ok();
    }

    // ---------------- 分类维护（A04） ----------------

    @GetMapping("/categories")
    public Result<List<Map<String, Object>>> categories() {
        guard();
        return Result.ok(adminService.categories());
    }

    @PostMapping("/categories")
    public Result<Void> saveCategory(@RequestBody com.campus.trade.entity.Category c) {
        guard();
        adminService.saveCategory(c);
        return Result.ok();
    }

    @DeleteMapping("/categories/{id}")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        guard();
        adminService.deleteCategory(id);
        return Result.ok();
    }

    // ---------------- 信用规则（A06） ----------------

    @GetMapping("/credit-rules")
    public Result<List<com.campus.trade.entity.CreditRule>> creditRules() {
        guard();
        return Result.ok(adminService.creditRules());
    }

    @PutMapping("/credit-rules/{id}")
    public Result<Void> saveCreditRule(@PathVariable Long id,
                                       @RequestBody com.campus.trade.entity.CreditRule r) {
        guard();
        r.setRuleId(id);
        adminService.saveCreditRule(UserContext.uid(), r);
        return Result.ok();
    }
}
