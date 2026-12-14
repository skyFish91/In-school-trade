package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 异常 / 纠纷工单（t_ticket）
 */
@Data
@TableName("t_ticket")
public class Ticket {

    /** 工单主键 */
    @TableId(value = "ticket_id", type = IdType.AUTO)
    private Long ticketId;

    /** 工单号 */
    private String ticketNo;

    /** 关联订单 */
    private Long orderId;

    /** 申请人 */
    private Long applicantId;

    /** 类型：1 取件异常 2 物品不符 3 交易纠纷 4 其他 */
    private Integer ticketType;

    /** 工单标题 */
    private String title;

    /** 问题描述 */
    private String content;

    /** 状态：0 待受理 1 处理中 2 已解决 3 已驳回 4 已关闭 */
    private Integer status;

    /** 受理管理员 */
    private Long handlerId;

    /** 关闭时间 */
    private LocalDateTime closedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}