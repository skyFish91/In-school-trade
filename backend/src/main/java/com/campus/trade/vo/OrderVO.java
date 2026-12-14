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
    /** 换物单：买家拿出的物品 */
    private Long giveItemId;
    private String giveItemTitle;
    private String giveItemCover;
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
