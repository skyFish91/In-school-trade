package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单（t_order）
 */
@Data
@TableName("t_order")
public class Order {

    /** 订单主键 */
    @TableId(value = "order_id", type = IdType.AUTO)
    private Long orderId;

    /** 订单号，业务唯一 */
    private String orderNo;

    /** 交易物品 */
    private Long itemId;

    /** 买家 */
    private Long buyerId;

    /** 卖家 */
    private Long sellerId;

    /** 来源会话 */
    private Long sessionId;

    /** 交易类型：1 现金购买 2 以物换物 3 换物+差价 */
    private Integer tradeType;

    /** 成交金额（差价），纯换物为 0 */
    private BigDecimal amount;

    /** 状态：0 待卖家确认 1 已预定 2 已投放 3 已完成 4 已取消 5 异常冻结 */
    private Integer status;

    /** 约定自提点（下单时选定，S07） */
    private Long pointId;

    /** 约定自提时段（S07） */
    private Long slotId;

    /** 议价成交来源（B06） */
    private Long bargainId;

    /** 换物意向来源（B18） */
    private Long swapIntentId;

    /** 换物单中买家拿出的物品（B18） */
    private Long giveItemId;

    /** 差价结算状态：0 无差价/未结算 1 已结算 */
    private Integer payStatus;

    /** 卖家确认预定时间 */
    private LocalDateTime confirmedAt;

    /** 订单完成时间 */
    private LocalDateTime finishedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}