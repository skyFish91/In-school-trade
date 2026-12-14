package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知（t_notification，Sprint 2 追加）
 */
@Data
@TableName("t_notification")
public class Notification {

    @TableId(value = "notif_id", type = IdType.AUTO)
    private Long notifId;

    private Long userId;

    /** CHAT / BARGAIN / SWAP / TICKET / PICKUP / ORDER / SYSTEM */
    private String type;

    private String title;

    private String content;

    private String link;

    private Integer readFlag;

    private LocalDateTime createdAt;
}
