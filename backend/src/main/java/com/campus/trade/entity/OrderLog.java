package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 订单流转记录（t_order_log）
 */
@Data
@TableName("t_order_log")
public class OrderLog {

    /** 记录主键 */
    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    /** 所属订单 */
    private Long orderId;

    /** 原状态 */
    private Integer fromStatus;

    /** 新状态 */
    private Integer toStatus;

    /** 操作人，系统触发为 NULL */
    private Long operatorId;

    /** 备注 / 触发来源 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdAt;

}