package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.common.StudentLifecycle;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import com.campus.trade.ws.WsHub;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 实时聊天（B05 买家咨询 / S04 卖家回复 / S05 推送）。
 * 约定：消息一律先落库再推送，保证「断线重连不丢消息」。
 */
@Service
@RequiredArgsConstructor
public class ChatService {

    public static final int TEXT = 1, IMAGE = 2, BARGAIN_CARD = 3, ORDER_CARD = 4, SYSTEM = 5;

    private final ChatSessionMapper sessionMapper;
    private final MessageMapper messageMapper;
    private final ItemMapper itemMapper;
    private final ItemImageMapper itemImageMapper;
    private final UserMapper userMapper;
    private final BargainMapper bargainMapper;
    private final NotificationService notificationService;
    private final WsHub wsHub;
    private final StudentLifecycle studentLifecycle;

    // ------------------------------------------------------------ 会话

    /** 买家对某物品发起咨询；已存在则复用（唯一键 item+buyer） */
    @Transactional
    public Map<String, Object> openSession(Long uid, Long itemId) {
        Item item = itemMapper.selectById(itemId);
        if (item == null) throw BizException.notFound("物品不存在");
        if (item.getSellerId().equals(uid)) {
            throw BizException.param("不能与自己发起会话");
        }
        ChatSession s = sessionMapper.selectOne(Wrappers.<ChatSession>lambdaQuery()
                .eq(ChatSession::getItemId, itemId).eq(ChatSession::getBuyerId, uid).last("limit 1"));
        if (s == null) {
            s = new ChatSession();
            s.setItemId(itemId);
            s.setBuyerId(uid);
            s.setSellerId(item.getSellerId());
            s.setUnreadNum(0);
            s.setLastMsgAt(LocalDateTime.now());
            sessionMapper.insert(s);
            notificationService.send(item.getSellerId(), "CHAT", "新的咨询",
                    "有同学在咨询「" + item.getTitle() + "」", "/chat/" + s.getSessionId());
            wsHub.push(item.getSellerId(), "session", Map.of("sessionId", s.getSessionId()));
        }
        return sessionBrief(s, uid);
    }

    /** 卖家按「物品 + 买家」直接开会话（如从订单跳转） */
    @Transactional
    public Map<String, Object> openSessionFor(Long uid, Long itemId, Long buyerId) {
        Item item = itemMapper.selectById(itemId);
        if (item == null) throw BizException.notFound("物品不存在");
        if (!item.getSellerId().equals(uid) && !uid.equals(buyerId)) {
            throw BizException.forbidden("无权发起该会话");
        }
        ChatSession s = sessionMapper.selectOne(Wrappers.<ChatSession>lambdaQuery()
                .eq(ChatSession::getItemId, itemId).eq(ChatSession::getBuyerId, buyerId).last("limit 1"));
        if (s == null) {
            s = new ChatSession();
            s.setItemId(itemId);
            s.setBuyerId(buyerId);
            s.setSellerId(item.getSellerId());
            s.setUnreadNum(0);
            s.setLastMsgAt(LocalDateTime.now());
            sessionMapper.insert(s);
        }
        return sessionBrief(s, uid);
    }

    public List<Map<String, Object>> mySessions(Long uid) {
        List<ChatSession> list = sessionMapper.selectList(Wrappers.<ChatSession>lambdaQuery()
                .and(w -> w.eq(ChatSession::getBuyerId, uid).or().eq(ChatSession::getSellerId, uid))
                .orderByDesc(ChatSession::getLastMsgAt));
        if (list.isEmpty()) return List.of();

        Set<Long> itemIds = list.stream().map(ChatSession::getItemId).collect(Collectors.toSet());
        Set<Long> uids = new HashSet<>();
        list.forEach(s -> {
            uids.add(s.getBuyerId());
            uids.add(s.getSellerId());
        });

        Map<Long, Item> items = itemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity(), (a, b) -> a));
        Map<Long, User> users = userMapper.selectBatchIds(uids).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity(), (a, b) -> a));
        Map<Long, String> covers = new HashMap<>();
        for (ItemImage img : itemImageMapper.selectList(Wrappers.<ItemImage>lambdaQuery()
                .in(ItemImage::getItemId, itemIds).orderByAsc(ItemImage::getSortNo))) {
            covers.putIfAbsent(img.getItemId(), img.getUrl());
        }

        Map<Long, Message> lastMsg = new HashMap<>();
        Map<Long, Long> unread = new HashMap<>();
        List<Long> sids = list.stream().map(ChatSession::getSessionId).toList();
        for (Message m : messageMapper.selectList(Wrappers.<Message>lambdaQuery()
                .in(Message::getSessionId, sids).orderByAsc(Message::getSentAt))) {
            lastMsg.put(m.getSessionId(), m);
            if (!m.getSenderId().equals(uid) && (m.getReadFlag() == null || m.getReadFlag() == 0)) {
                unread.merge(m.getSessionId(), 1L, Long::sum);
            }
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (ChatSession s : list) {
            boolean isBuyer = s.getBuyerId().equals(uid);
            Long peerId = isBuyer ? s.getSellerId() : s.getBuyerId();
            User peer = users.get(peerId);
            Item it = items.get(s.getItemId());
            Message lm = lastMsg.get(s.getSessionId());

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sessionId", s.getSessionId());
            m.put("itemId", s.getItemId());
            m.put("itemTitle", it == null ? "物品已删除" : it.getTitle());
            m.put("itemCover", covers.get(s.getItemId()));
            m.put("itemPrice", it == null ? null : it.getPrice());
            m.put("peerId", peerId);
            m.put("peerNickname", peer == null ? "-" : peer.getNickname());
            m.put("peerAvatar", peer == null ? null : peer.getAvatarUrl());
            m.put("peerRole", isBuyer ? "卖家" : "买家");
            m.put("lastMsg", lm == null ? "" : previewText(lm));
            m.put("lastMsgType", lm == null ? null : lm.getMsgType());
            m.put("lastMsgAt", lm == null ? s.getCreatedAt() : lm.getSentAt());
            m.put("unread", unread.getOrDefault(s.getSessionId(), 0L));
            out.add(m);
        }
        out.sort((a, b) -> String.valueOf(b.get("lastMsgAt")).compareTo(String.valueOf(a.get("lastMsgAt"))));
        return out;
    }

    private String previewText(Message m) {
        return switch (m.getMsgType()) {
            case IMAGE -> "[图片]";
            case BARGAIN_CARD -> "[议价]";
            case ORDER_CARD -> "[订单]";
            default -> m.getContent();
        };
    }

    private Map<String, Object> sessionBrief(ChatSession s, Long uid) {
        boolean isBuyer = s.getBuyerId().equals(uid);
        Long peerId = isBuyer ? s.getSellerId() : s.getBuyerId();
        User peer = userMapper.selectById(peerId);
        Item it = itemMapper.selectById(s.getItemId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessionId", s.getSessionId());
        m.put("itemId", s.getItemId());
        m.put("itemTitle", it == null ? "-" : it.getTitle());
        m.put("itemPrice", it == null ? null : it.getPrice());
        m.put("itemStatus", it == null ? null : it.getStatus());
        m.put("peerId", peerId);
        m.put("peerNickname", peer == null ? "-" : peer.getNickname());
        m.put("peerCredit", peer == null ? null : peer.getCreditScore());
        m.put("peerRole", isBuyer ? "卖家" : "买家");
        m.put("iAmBuyer", isBuyer);
        return m;
    }

    public Map<String, Object> sessionDetail(Long sid, Long uid) {
        ChatSession s = mustGet(sid, uid);
        return sessionBrief(s, uid);
    }

    // ------------------------------------------------------------ 消息

    public PageResult<Map<String, Object>> messages(Long sid, Long uid, Long before, long size) {
        mustGet(sid, uid);
        var qw = Wrappers.<Message>lambdaQuery()
                .eq(Message::getSessionId, sid)
                .lt(before != null && before > 0, Message::getMsgId, before)
                .orderByDesc(Message::getMsgId)
                .last("limit " + Math.min(Math.max(size, 1), 100));
        List<Message> rows = messageMapper.selectList(qw);
        Collections.reverse(rows);

        ChatSession s = sessionMapper.selectById(sid);
        Map<Long, User> users = new HashMap<>();
        Set<Long> uids = new HashSet<>(List.of(s.getBuyerId(), s.getSellerId()));
        for (User u : userMapper.selectBatchIds(uids)) users.put(u.getUserId(), u);

        List<Map<String, Object>> list = rows.stream().map(m -> toVO(m, uid, users)).collect(Collectors.toList());
        long total = messageMapper.selectCount(Wrappers.<Message>lambdaQuery().eq(Message::getSessionId, sid));
        return new PageResult<>(list, total, 1, size);
    }

    private Map<String, Object> toVO(Message m, Long uid, Map<Long, User> users) {
        User sender = users.get(m.getSenderId());
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("msgId", m.getMsgId());
        v.put("sessionId", m.getSessionId());
        v.put("senderId", m.getSenderId());
        v.put("mine", m.getSenderId().equals(uid));
        v.put("senderName", sender == null ? "-" : sender.getNickname());
        v.put("senderAvatar", sender == null ? null : sender.getAvatarUrl());
        v.put("msgType", m.getMsgType());
        v.put("content", m.getContent());
        v.put("readFlag", m.getReadFlag());
        v.put("sentAt", m.getSentAt());
        return v;
    }

    @Transactional
    public Map<String, Object> send(Long sid, Long uid, Integer msgType, String content) {
        ChatSession s = mustGet(sid, uid);
        if (content == null || content.isBlank()) {
            throw BizException.param("消息内容不能为空");
        }
        if (content.length() > 500) {
            throw BizException.param("消息过长（上限 500 字）");
        }
        Message m = new Message();
        m.setSessionId(sid);
        m.setSenderId(uid);
        m.setMsgType(msgType == null ? TEXT : msgType);
        m.setContent(content.trim());
        m.setReadFlag(0);
        m.setSentAt(LocalDateTime.now());
        messageMapper.insert(m);

        s.setLastMsgAt(m.getSentAt());
        sessionMapper.updateById(s);

        Long peerId = s.getBuyerId().equals(uid) ? s.getSellerId() : s.getBuyerId();
        Map<Long, User> users = new HashMap<>();
        for (User u : userMapper.selectBatchIds(List.of(s.getBuyerId(), s.getSellerId()))) {
            users.put(u.getUserId(), u);
        }
        Map<String, Object> vo = toVO(m, uid, users);

        // 双方都推：自己多端同步，对方实时收到。
        // mine 是「相对收件人」的视角，不能复用同一个 VO，否则对方会把自己的消息渲染成对方气泡。
        wsHub.push(s.getBuyerId(), "message", toVO(m, s.getBuyerId(), users));
        wsHub.push(s.getSellerId(), "message", toVO(m, s.getSellerId(), users));
        if (!wsHub.isOnline(peerId)) {
            notificationService.send(peerId, "CHAT", "新消息",
                    (users.get(uid) == null ? "对方" : users.get(uid).getNickname()) + "：" + previewText(m),
                    "/chat/" + sid);
        }
        return vo;
    }

    public void markRead(Long sid, Long uid) {
        ChatSession s = mustGet(sid, uid);
        messageMapper.update(null, Wrappers.<Message>lambdaUpdate()
                .eq(Message::getSessionId, sid)
                .ne(Message::getSenderId, uid)
                .eq(Message::getReadFlag, 0)
                .set(Message::getReadFlag, 1));
        s.setUnreadNum(0);
        sessionMapper.updateById(s);
    }

    public long unreadTotal(Long uid) {
        List<ChatSession> list = sessionMapper.selectList(Wrappers.<ChatSession>lambdaQuery()
                .and(w -> w.eq(ChatSession::getBuyerId, uid).or().eq(ChatSession::getSellerId, uid)));
        if (list.isEmpty()) return 0;
        return messageMapper.selectCount(Wrappers.<Message>lambdaQuery()
                .in(Message::getSessionId, list.stream().map(ChatSession::getSessionId).toList())
                .ne(Message::getSenderId, uid)
                .eq(Message::getReadFlag, 0));
    }

    // ------------------------------------------------------------ 议价（B06）

    /** 会话内报价：写入 bargain + 发一张议价卡消息 */
    @Transactional
    public Map<String, Object> quote(Long sid, Long uid, java.math.BigDecimal price) {
        ChatSession s = mustGet(sid, uid);
        // 已毕业学生账号仅可浏览，不能发起报价
        studentLifecycle.assertCanTrade(userMapper.selectById(uid), "发起议价");
        if (price == null || price.signum() <= 0) {
            throw BizException.param("报价必须大于 0");
        }
        Item item = itemMapper.selectById(s.getItemId());
        if (item == null) throw BizException.notFound("物品不存在");

        Bargain b = new Bargain();
        b.setSessionId(sid);
        b.setProposerId(uid);
        b.setPrice(price);
        b.setStatus(0);
        b.setExpireAt(LocalDateTime.now().plusHours(24));
        b.setCreatedAt(LocalDateTime.now());
        bargainMapper.insert(b);

        String card = String.format("{\"bargainId\":%d,\"price\":%s,\"status\":0,\"proposerId\":%d}",
                b.getBargainId(), price.toPlainString(), uid);
        send(sid, uid, BARGAIN_CARD, card);

        Long peerId = s.getBuyerId().equals(uid) ? s.getSellerId() : s.getBuyerId();
        notificationService.send(peerId, "BARGAIN", "收到新的报价",
                "「" + item.getTitle() + "」报价 ¥" + price.toPlainString(), "/chat/" + sid);
        return bargainVO(b, item);
    }

    @Transactional
    public Map<String, Object> respond(Long uid, Long bargainId, String action, java.math.BigDecimal counterPrice) {
        Bargain b = bargainMapper.selectById(bargainId);
        if (b == null) throw BizException.notFound("议价记录不存在");
        ChatSession s = mustGet(b.getSessionId(), uid);
        if (b.getStatus() != 0) {
            throw new BizException("该报价已处理（" + bargainStatusText(b.getStatus()) + "）");
        }
        // 已毕业学生账号仅可浏览，不能回应报价
        studentLifecycle.assertCanTrade(userMapper.selectById(uid), "回应议价");
        if (b.getProposerId().equals(uid)) {
            throw BizException.param("不能回应自己发起的报价");
        }
        Item item = itemMapper.selectById(s.getItemId());

        switch (action == null ? "" : action) {
            case "accept" -> {
                b.setStatus(1);
                bargainMapper.updateById(b);
                String card = String.format("{\"bargainId\":%d,\"price\":%s,\"status\":1,\"proposerId\":%d}",
                        b.getBargainId(), b.getPrice().toPlainString(), b.getProposerId());
                send(b.getSessionId(), uid, BARGAIN_CARD, card);
                send(b.getSessionId(), uid, SYSTEM,
                        "卖家已接受报价 ¥" + b.getPrice().toPlainString() + "，买家可凭此价下单");
                notificationService.send(b.getProposerId(), "BARGAIN", "报价被接受",
                        "「" + (item == null ? "物品" : item.getTitle()) + "」接受了你的报价 ¥"
                                + b.getPrice().toPlainString() + "，可立即下单", "/chat/" + b.getSessionId());
            }
            case "reject" -> {
                b.setStatus(2);
                bargainMapper.updateById(b);
                String card = String.format("{\"bargainId\":%d,\"price\":%s,\"status\":2,\"proposerId\":%d}",
                        b.getBargainId(), b.getPrice().toPlainString(), b.getProposerId());
                send(b.getSessionId(), uid, BARGAIN_CARD, card);
                notificationService.send(b.getProposerId(), "BARGAIN", "报价被拒绝",
                        "「" + (item == null ? "物品" : item.getTitle()) + "」拒绝了报价 ¥"
                                + b.getPrice().toPlainString(), "/chat/" + b.getSessionId());
            }
            case "counter" -> {
                if (counterPrice == null || counterPrice.signum() <= 0) {
                    throw BizException.param("还价金额必须大于 0");
                }
                b.setStatus(3);
                bargainMapper.updateById(b);
                quote(b.getSessionId(), uid, counterPrice);
            }
            default -> throw BizException.param("未知操作：" + action);
        }
        return bargainVO(b, item);
    }

    private Map<String, Object> bargainVO(Bargain b, Item item) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bargainId", b.getBargainId());
        m.put("sessionId", b.getSessionId());
        m.put("price", b.getPrice());
        m.put("status", b.getStatus());
        m.put("statusText", bargainStatusText(b.getStatus()));
        m.put("proposerId", b.getProposerId());
        m.put("itemTitle", item == null ? "-" : item.getTitle());
        m.put("itemPrice", item == null ? null : item.getPrice());
        m.put("expireAt", b.getExpireAt());
        m.put("createdAt", b.getCreatedAt());
        return m;
    }

    public static String bargainStatusText(Integer s) {
        if (s == null) return "-";
        return switch (s) {
            case 0 -> "待回应";
            case 1 -> "已接受";
            case 2 -> "已拒绝";
            case 3 -> "已失效";
            default -> "未知";
        };
    }

    public List<Map<String, Object>> bargains(Long sid, Long uid) {
        mustGet(sid, uid);
        Item item = itemMapper.selectById(sessionMapper.selectById(sid).getItemId());
        return bargainMapper.selectList(Wrappers.<Bargain>lambdaQuery()
                        .eq(Bargain::getSessionId, sid).orderByDesc(Bargain::getCreatedAt))
                .stream().map(b -> bargainVO(b, item)).toList();
    }

    private ChatSession mustGet(Long sid, Long uid) {
        ChatSession s = sessionMapper.selectById(sid);
        if (s == null) throw BizException.notFound("会话不存在");
        if (!s.getBuyerId().equals(uid) && !s.getSellerId().equals(uid)) {
            throw BizException.forbidden("无权访问该会话");
        }
        return s;
    }
}
