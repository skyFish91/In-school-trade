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

    /** 约定碰头地点（买卖双方协商，选填，面对面交付用） */
    private String meetPlace;

    /** 约定碰头时间（买卖双方协商，选填，面对面交付用） */
    private LocalDateTime meetTime;

    /** 约定自提点（历史字段：旧版定点投放订单仍保留展示，新订单不再填写） */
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

    /** 平台服务费（订单完成时按成交金额 × 费率计算） */
    private BigDecimal commissionAmount;

    /** 卖家实收 = 成交金额 - 平台服务费 */
    private BigDecimal sellerIncome;

    /** 当面验货结论：0 未验货 1 完好签收 2 质量拒收(买家无影响) 3 不想要拒收(卖家可差评) */
    private Integer acceptStatus;

    /** 验货说明 */
    private String acceptRemark;

    /** 拒收原因说明 */
    private String refuseReason;

    /** 卖家是否已对拒收买家评价：0 否 1 是 */
    private Integer reviewedBySeller;

    /** 验货时间 */
    private LocalDateTime acceptedAt;

    // ---- 租借（trade_type = 4） ----

    /** 租借天数 */
    private Integer rentDays;

    /** 日租金快照（元/天） */
    private BigDecimal rentPrice;

    /** 押金快照（元），不参与抽成 */
    private BigDecimal depositAmount;

    /** 应归还日期（起租日 + 租期） */
    private java.time.LocalDate rentDueDate;

    /** 买家申请归还时间 */
    private LocalDateTime returnAppliedAt;

    /** 卖家确认收回时间 */
    private LocalDateTime returnedAt;

    /** 逾期天数 */
    private Integer overdueDays;

    /** 逾期费（从押金扣除，封顶押金） */
    private BigDecimal overdueFee;

    /** 实际退还押金 = 押金 - 逾期费 */
    private BigDecimal depositRefund;

    /** 卖家确认预定时间 */
    private LocalDateTime confirmedAt;

    /** 订单完成时间 */
    private LocalDateTime finishedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}