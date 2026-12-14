package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 信用分变动流水（t_credit_record）
 */
@Data
@TableName("t_credit_record")
public class CreditRecord {

    /** 流水主键 */
    @TableId(value = "record_id", type = IdType.AUTO)
    private Long recordId;

    /** 用户 */
    private Long userId;

    /** 来源类型：REVIEW / ORDER / TICKET / ADMIN */
    private String sourceType;

    /** 来源业务主键 */
    private Long sourceId;

    /** 适用规则 */
    private Long ruleId;

    /** 分值变动，可正可负 */
    private Integer delta;

    /** 变动后分值，冗余快照 */
    private Integer scoreAfter;

    /** 创建时间 */
    private LocalDateTime createdAt;

}