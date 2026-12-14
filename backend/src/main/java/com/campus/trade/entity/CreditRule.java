package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 信用规则（t_credit_rule）
 */
@Data
@TableName("t_credit_rule")
public class CreditRule {

    /** 规则主键 */
    @TableId(value = "rule_id", type = IdType.AUTO)
    private Long ruleId;

    /** 场景标识，如 ORDER_FINISH */
    private String scene;

    /** 权重系数 */
    private BigDecimal weight;

    /** 单次最大变动 */
    private Integer maxDelta;

    /** 等级阈值配置 JSON */
    private String levelJson;

    /** 是否启用：0 否 1 是 */
    private Integer enabled;

    /** 最后修改管理员 */
    private Long updatedBy;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}