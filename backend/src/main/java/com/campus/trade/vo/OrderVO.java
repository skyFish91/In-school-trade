package com.campus.trade.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class OrderVO {

    private Long orderId;
    private String orderNo;
    private Long itemId;
    private Long buyerId;
    private Long sellerId;
    private Integer tradeType;
    private BigDecimal amount;
    /** 平台服务费（订单完成时结算，未完成/已取消为 0） */
    private BigDecimal commissionAmount;
    /** 卖家实收（成交金额 - 平台服务费） */
    private BigDecimal sellerIncome;
    private Integer status;
    private LocalDateTime confirmedAt;
    private LocalDateTime finishedAt;
    private LocalDateTime createdAt;

    // ---- 聚合展示字段 ----
    private String itemTitle;
    private String itemCover;
    private String buyerNickname;
    private String sellerNickname;
    private String counterpartNickname;
    private Integer counterpartCredit;

    /** 取件码（仅买家可见未核销的） */
    private String pickupCode;
    private Integer codeStatus;
    private LocalDateTime codeExpireAt;

    /** 约定碰头地点（买卖双方协商，选填） */
    private String meetPlace;
    /** 约定碰头时间（买卖双方协商，选填） */
    private LocalDateTime meetTime;
    /** 投放信息 */
    private String pointName;
    private String deliveryPhoto;
    private LocalDateTime deliveredAt;

    /** 约定自提点 / 时段（S07） */
    private Long pointId;
    private Long slotId;
    private String slotText;
    /** 差价结算状态（S14） */
    private Integer payStatus;
    /** 当面验货结论：0 未验货 1 完好签收 2 质量拒收 3 不想要拒收 */
    private Integer acceptStatus;
    /** 拒收原因说明 */
    private String refuseReason;
    /** 卖家是否已对拒收买家评价：0 否 1 是 */
    private Integer reviewedBySeller;
    /** 当面验货时间（租借单即起租时间） */
    private LocalDateTime acceptedAt;
    /** 验货说明 */
    private String acceptRemark;
    /** 换物单：买家拿出的物品 */
    private Long giveItemId;
    private String giveItemTitle;
    private String giveItemCover;

    // ---- 租借（tradeType = 4） ----
    private Integer rentDays;
    private BigDecimal rentPrice;
    private BigDecimal depositAmount;
    private java.time.LocalDate rentDueDate;
    private LocalDateTime returnAppliedAt;
    private LocalDateTime returnedAt;
    private Integer overdueDays;
    private BigDecimal overdueFee;
    private BigDecimal depositRefund;
    /** 交易类型中文 */
    private String tradeTypeText;

    /** 当前用户已提交的评价评分，null 表示未评 */
    private Integer myScore;
    /** 对方是否已评价 */
    private Boolean peerReviewed;

    private List<LogVO> logs;
    /** 状态中文名 */
    private String statusText;

    @Data
    public static class LogVO {
        private Integer fromStatus;
        private Integer toStatus;
        private String remark;
        private LocalDateTime createdAt;
    }
}
