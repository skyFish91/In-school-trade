package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 求购需求（t_demand）
 */
@Data
@TableName("t_demand")
public class Demand {

    /** 求购主键 */
    @TableId(value = "demand_id", type = IdType.AUTO)
    private Long demandId;

    /** 求购买家 */
    private Long buyerId;

    /** 期望分类 */
    private Long categoryId;

    /** 需求标题 */
    private String title;

    /** 需求说明 */
    private String description;

    /** 预算下限 */
    private BigDecimal budgetMin;

    /** 预算上限 */
    private BigDecimal budgetMax;

    /** 状态：0 已发布 1 已满足 2 已关闭 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}