package com.campus.trade.ws;

import com.campus.trade.security.JwtUtil;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * /ws/chat?token=xxx
 * 握手时用 JWT 认人；之后仅接收心跳（ping），消息发送一律走 REST。
 */
@Component
@RequiredArgsConstructor
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final String UID = "uid";

    private final JwtUtil jwtUtil;
    private final WsHub hub;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long uid = (Long) session.getAttributes().get(UID);
        if (uid == null) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("unauthorized"));
            return;
        }
        hub.register(uid, session);
        session.sendMessage(new TextMessage("{\"type\":\"ready\",\"data\":{\"uid\":" + uid + "}}"));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        // 仅用于保活
        if ("ping".equalsIgnoreCase(message.getPayload())) {
            session.sendMessage(new TextMessage("{\"type\":\"pong\",\"data\":null}"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long uid = (Long) session.getAttributes().get(UID);
        if (uid != null) {
            hub.unregister(uid, session);
        }
    }

    /** 供握手拦截器调用 */
    public Long resolveUid(String token) {
        if (token == null || token.isBlank()) return null;
        Claims c = jwtUtil.parse(token);
        if (c == null) return null;
        try {
            return Long.valueOf(c.getSubject());
        } catch (Exception e) {
            return null;
        }
    }

    public static String uidKey() {
        return UID;
    }
}
