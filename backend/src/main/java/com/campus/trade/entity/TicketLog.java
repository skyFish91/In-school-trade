package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 工单流转记录（t_ticket_log）
 */
@Data
@TableName("t_ticket_log")
public class TicketLog {

    /** 记录主键 */
    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    /** 所属工单 */
    private Long ticketId;

    /** 动作：CREATE / ASSIGN / REPLY / RESOLVE / CLOSE */
    private String action;

    /** 操作人 */
    private Long operatorId;

    /** 处理说明 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdAt;

}