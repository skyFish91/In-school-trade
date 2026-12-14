package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.PageResult;
import com.campus.trade.entity.Notification;
import com.campus.trade.mapper.NotificationMapper;
import com.campus.trade.ws.WsHub;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 站内通知：落库 + 若在线则顺带 WS 推送（红点即时刷新）。
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper notificationMapper;
    private final WsHub wsHub;

    public void send(Long userId, String type, String title, String content, String link) {
        if (userId == null) return;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setLink(link);
        n.setReadFlag(0);
        notificationMapper.insert(n);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("notifId", n.getNotifId());
        payload.put("type", type);
        payload.put("title", title);
        payload.put("content", content);
        payload.put("link", link);
        payload.put("createdAt", n.getCreatedAt());
        wsHub.push(userId, "notify", payload);
    }

    public PageResult<Notification> list(Long userId, Boolean unreadOnly, long page, long size) {
        var qw = Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, userId)
                .eq(Boolean.TRUE.equals(unreadOnly), Notification::getReadFlag, 0)
                .orderByDesc(Notification::getCreatedAt);
        var p = notificationMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(page, size), qw);
        return new PageResult<>(p.getRecords(), p.getTotal(), page, size);
    }

    public long unreadCount(Long userId) {
        return notificationMapper.selectCount(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, userId)
                .eq(Notification::getReadFlag, 0));
    }

    public void markRead(Long userId, List<Long> ids) {
        Notification u = new Notification();
        u.setReadFlag(1);
        var qw = Wrappers.<Notification>lambdaUpdate()
                .eq(Notification::getUserId, userId)
                .set(Notification::getReadFlag, 1);
        if (ids != null && !ids.isEmpty()) {
            qw.in(Notification::getNotifId, ids);
        }
        notificationMapper.update(null, qw);
    }

    public void markOneRead(Long userId, Long id) {
        Notification n = notificationMapper.selectById(id);
        if (n == null || !n.getUserId().equals(userId)) return;
        n.setReadFlag(1);
        notificationMapper.updateById(n);
    }

    /** 清理 30 天前的已读通知，避免表膨胀（由定时任务或手动触发） */
    public int purge() {
        return notificationMapper.delete(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getReadFlag, 1)
                .lt(Notification::getCreatedAt, LocalDateTime.now().minusDays(30)));
    }
}
