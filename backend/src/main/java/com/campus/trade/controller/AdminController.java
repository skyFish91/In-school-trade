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
    private final com.campus.trade.service.PickupMonitorService pickupMonitorService;
    private final com.campus.trade.service.TicketService ticketService;
    private final com.campus.trade.service.SlotService slotService;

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

    // ---------------- 实名审核 ----------------

    @GetMapping("/auths")
    public Result<PageResult<Map<String, Object>>> auths(@RequestParam(required = false) Integer status,
                                                         @RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "10") long size) {
        guard();
        return Result.ok(adminService.auths(status, Math.max(page, 1), Math.min(Math.max(size, 1), 50)));
    }

    @PutMapping("/auths/{id}/audit")
    public Result<Void> auditAuth(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        guard();
        Integer status = body.get("status") == null ? null : Integer.valueOf(body.get("status").toString());
        String reason = body.get("reason") == null ? null : body.get("reason").toString();
        adminService.auditAuth(UserContext.uid(), id, status, reason);
        return Result.ok();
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

    // ---------------- 取件核销 ----------------

    /** 管理员扫码/输码预览订单信息（只读，不消耗取件码） */
    @GetMapping("/pickup/preview")
    public Result<Map<String, Object>> pickupPreview(@RequestParam String code) {
        guard();
        return Result.ok(orderService.adminPickupPreview(code));
    }

    /** 管理员确认核销，完成交易 */
    @PostMapping("/pickup/verify")
    public Result<Map<String, Object>> pickupVerify(@RequestBody Map<String, String> body) {
        guard();
        String code = body.getOrDefault("code", "");
        return Result.ok(orderService.adminPickup(UserContext.uid(), code));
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

    // ---------------- 滞留监控（A10）与清退（A11） ----------------

    @GetMapping("/pickup/overview")
    public Result<Map<String, Object>> pickupOverview() {
        guard();
        return Result.ok(pickupMonitorService.overview());
    }

    @GetMapping("/pickup/pending")
    public Result<List<Map<String, Object>>> pickupPending(@RequestParam(required = false) Long pointId,
                                                           @RequestParam(required = false) Integer minLevel,
                                                           @RequestParam(required = false) String keyword) {
        guard();
        return Result.ok(pickupMonitorService.pending(pointId, minLevel, keyword));
    }

    @PostMapping("/pickup/{orderId}/remind")
    public Result<Void> pickupRemind(@PathVariable Long orderId) {
        guard();
        pickupMonitorService.remind(UserContext.uid(), orderId);
        return Result.ok();
    }

    @PostMapping("/pickup/{orderId}/dispose")
    public Result<Map<String, Object>> pickupDispose(@PathVariable Long orderId,
                                                     @RequestBody(required = false) Map<String, Object> body) {
        guard();
        String action = body == null || body.get("action") == null ? "return" : String.valueOf(body.get("action"));
        String remark = body == null || body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        return Result.ok(pickupMonitorService.dispose(UserContext.uid(), orderId, action, remark));
    }

    @PostMapping("/pickup/expire-scan")
    public Result<Map<String, Object>> expireScan() {
        guard();
        return Result.ok(Map.of("expired", pickupMonitorService.expireScan()));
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

    // ---------------- 自提时段维护（S07 管理侧） ----------------

    @GetMapping("/pickup-slots")
    public Result<List<com.campus.trade.entity.PickupSlot>> slots(@RequestParam(required = false) Long pointId,
                                                                  @RequestParam(required = false) String from,
                                                                  @RequestParam(required = false) String to) {
        guard();
        java.time.LocalDate f = from == null || from.isBlank() ? null : java.time.LocalDate.parse(from);
        java.time.LocalDate t = to == null || to.isBlank() ? null : java.time.LocalDate.parse(to);
        return Result.ok(slotService.adminList(pointId, f, t));
    }

    @PostMapping("/pickup-slots")
    public Result<Map<String, Object>> genSlots(@RequestBody Map<String, Object> body) {
        guard();
        Long pointId = Long.valueOf(String.valueOf(body.get("pointId")));
        java.time.LocalDate from = java.time.LocalDate.parse(String.valueOf(body.get("from")));
        java.time.LocalDate to = java.time.LocalDate.parse(String.valueOf(body.get("to")));
        int capacity = body.get("capacity") == null ? 8 : Integer.parseInt(String.valueOf(body.get("capacity")));
        return Result.ok(Map.of("created", slotService.batchCreate(pointId, from, to, capacity)));
    }

    @DeleteMapping("/pickup-slots/{id}")
    public Result<Void> deleteSlot(@PathVariable Long id) {
        guard();
        slotService.delete(id);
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

    // ---------------- 自提点维护（A05） ----------------

    @GetMapping("/pickup-points")
    public Result<List<Map<String, Object>>> points() {
        guard();
        return Result.ok(adminService.pickupPoints());
    }

    @PostMapping("/pickup-points")
    public Result<Void> savePoint(@RequestBody com.campus.trade.entity.PickupPoint p) {
        guard();
        adminService.savePickupPoint(p);
        return Result.ok();
    }

    @DeleteMapping("/pickup-points/{id}")
    public Result<Void> disablePoint(@PathVariable Long id) {
        guard();
        adminService.deletePickupPoint(id);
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
