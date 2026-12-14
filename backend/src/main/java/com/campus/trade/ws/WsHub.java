package com.campus.trade.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线连接注册表：一个用户可能同时开多个标签页，用 Set 保存。
 * 只做服务端 → 客户端的单向推送，客户端发消息仍走 REST（更易校验与落库）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WsHub {

    private final ObjectMapper objectMapper;
    private final Map<Long, Set<WebSocketSession>> online = new ConcurrentHashMap<>();

    public void register(Long userId, WebSocketSession session) {
        online.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void unregister(Long userId, WebSocketSession session) {
        Set<WebSocketSession> set = online.get(userId);
        if (set == null) return;
        set.remove(session);
        if (set.isEmpty()) online.remove(userId);
    }

    public boolean isOnline(Long userId) {
        Set<WebSocketSession> set = online.get(userId);
        return set != null && !set.isEmpty();
    }

    /** 推送给单个用户；离线则静默丢弃（消息已落库，进页面时拉取） */
    public void push(Long userId, String type, Object data) {
        Set<WebSocketSession> set = online.get(userId);
        if (set == null || set.isEmpty()) return;
        String json;
        try {
            json = objectMapper.writeValueAsString(Map.of("type", type, "data", data));
        } catch (Exception e) {
            log.warn("ws payload 序列化失败", e);
            return;
        }
        for (WebSocketSession s : set) {
            try {
                if (s.isOpen()) {
                    synchronized (s) {
                        s.sendMessage(new TextMessage(json));
                    }
                }
            } catch (IOException e) {
                log.debug("ws 推送失败 user={}", userId);
            }
        }
    }

    public void pushBoth(Long a, Long b, String type, Object data) {
        push(a, type, data);
        push(b, type, data);
    }
}
