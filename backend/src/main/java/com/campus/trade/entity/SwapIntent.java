package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 换物意向（t_swap_intent）
 */
@Data
@TableName("t_swap_intent")
public class SwapIntent {

    /** 换物意向主键 */
    @TableId(value = "intent_id", type = IdType.AUTO)
    private Long intentId;

    /** 发起人 */
    private Long userId;

    /** 我拿出的物品 */
    private Long giveItemId;

    /** 我想换的物品 */
    private Long wantItemId;

    /** 差价：正数我方补，负数对方补 */
    private BigDecimal priceDiff;

    /** 状态：0 待回应 1 已接受 2 已拒绝 3 已转订单 4 已失效 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

}