package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 会话（t_chat_session）
 */
@Data
@TableName("t_chat_session")
public class ChatSession {

    /** 会话主键 */
    @TableId(value = "session_id", type = IdType.AUTO)
    private Long sessionId;

    /** 关联物品 */
    private Long itemId;

    /** 买家 */
    private Long buyerId;

    /** 卖家 */
    private Long sellerId;

    /** 最后消息时间，列表排序用 */
    private LocalDateTime lastMsgAt;

    /** 买家侧未读数（快照） */
    private Integer unreadNum;

    /** 创建时间 */
    private LocalDateTime createdAt;

}