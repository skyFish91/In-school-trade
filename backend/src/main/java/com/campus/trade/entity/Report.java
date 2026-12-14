package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 举报 / 申诉（t_report）
 */
@Data
@TableName("t_report")
public class Report {

    /** 举报主键 */
    @TableId(value = "report_id", type = IdType.AUTO)
    private Long reportId;

    /** 举报人 */
    private Long reporterId;

    /** 对象类型：ITEM / USER / MESSAGE */
    private String targetType;

    /** 对象主键 */
    private Long targetId;

    /** 举报理由 */
    private String reason;

    /** 状态：0 待处理 1 已受理 2 已驳回 */
    private Integer status;

    /** 处理时间 */
    private LocalDateTime handledAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}