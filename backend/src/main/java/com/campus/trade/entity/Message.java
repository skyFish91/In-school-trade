package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 消息（t_message）
 */
@Data
@TableName("t_message")
public class Message {

    /** 消息主键 */
    @TableId(value = "msg_id", type = IdType.AUTO)
    private Long msgId;

    /** 所属会话 */
    private Long sessionId;

    /** 发送人 */
    private Long senderId;

    /** 类型：1 文本 2 图片 3 议价卡 4 订单卡 5 系统提示 */
    private Integer msgType;

    /** 内容，图片存地址 */
    private String content;

    /** 已读标记：0 未读 1 已读 */
    private Integer readFlag;

    /** 发送时间 */
    private LocalDateTime sentAt;

}