package com.campus.trade.dto;

import com.campus.trade.common.FlexibleLocalDateTimeDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class OrderDto {

    public record CreateReq(
            @NotNull(message = "物品不能为空") Long itemId,
            @Size(max = 200, message = "留言最长 200 字") String remark,
            /** 约定碰头地点（面对面交付，买卖双方协商，选填） */
            @Size(max = 100, message = "碰头地点最长 100 字") String meetPlace,
            /** 约定碰头时间（面对面交付，买卖双方协商，选填） */
            @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class) LocalDateTime meetTime,
            /** 历史字段：约定自提点（新版界面不再传） */
            Long pointId,
            /** 历史字段：约定自提时段（新版界面不再传） */
            Long slotId,
            /** 议价成交来源（B06，可选） */
            Long bargainId
    ) {}

    /** 租借下单：选择租期（1-30 天），租金 = 日租金 × 天数，另记押金 */
    public record RentReq(
            @NotNull(message = "物品不能为空") Long itemId,
            @NotNull(message = "租期不能为空")
            @Min(value = 1, message = "租期至少 1 天")
            @Max(value = 30, message = "租期最长 30 天")
            Integer days,
            @Size(max = 200, message = "留言最长 200 字") String remark,
            /** 约定碰头地点（面对面交付，买卖双方协商，选填） */
            @Size(max = 100, message = "碰头地点最长 100 字") String meetPlace,
            /** 约定碰头时间（面对面交付，买卖双方协商，选填） */
            @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class) LocalDateTime meetTime,
            Long pointId,
            Long slotId
    ) {}

    /** 卖家当面交付登记：现场照片留证，系统生成取件码（碰头凭证） */
    public record DeliverReq(
            /** 历史字段：投放点位（面对面交付不再必填） */
            Long pointId,
            /** 交付时补充/确认约定碰头地点（选填） */
            @Size(max = 100, message = "碰头地点最长 100 字") String meetPlace,
            /** 交付时补充/确认约定碰头时间（选填） */
            @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class) LocalDateTime meetTime,
            /** 旧版单图字段，保留兼容 */
            String photoUrl,
            /** 投放凭证多图：物品全貌 + 封口/封条特写 */
            List<String> photos,
            @Size(max = 32, message = "封条编号最长 32 位") String sealNo,
            /** 卖家承诺物品与描述一致、无破损 */
            Boolean conditionDeclare
    ) {}

    /**
     * 买家当面验货后提交签收结论。
     * acceptResult：1 完好签收（消耗取件码、订单完成、双方加信用）；
     *              2 质量拒收（对买家无影响，取件码不消耗，订单退回卖家重新上架）；
     *              3 不想要拒收（同 2 退回卖家，且卖家可对买家评价一次差评）。
     */
    public record PickupReq(
            /** 验收结论：1 完好签收 2 质量拒收 3 不想要拒收；必须显式提交 */
            Integer acceptResult,
            @Size(max = 255, message = "说明最长 255 字") String remark
    ) {}

    /** 卖家凭买家告知的取件码确认完成交易 */
    public record SellerConfirmReq(
            @NotBlank(message = "取件码不能为空") String code
    ) {}

    /** 卖家对「不想要拒收」的买家评价（只允许差评 1-2 星，一次性） */
    public record RefuseReviewReq(
            @NotNull(message = "评分不能为空")
            @Min(value = 1, message = "评分 1-2")
            @Max(value = 2, message = "差评只能 1-2 星")
            Integer score,
            @Size(max = 300, message = "评价最长 300 字") String content
    ) {}

    /** 管理员仲裁：恢复取件 / 退回卖家 */
    public record DisputeResolveReq(
            @NotBlank(message = "处置动作不能为空") String action,
            @Size(max = 255, message = "说明最长 255 字") String remark
    ) {}

    public record ReviewReq(
            @NotNull(message = "评分不能为空")
            @Min(value = 1, message = "评分 1-5")
            @Max(value = 5, message = "评分 1-5")
            Integer score,
            @Size(max = 300, message = "评价最长 300 字") String content
    ) {}

    /** 卖家拒绝预定 */
    public record CancelReq(@Size(max = 100, message = "原因最长 100 字") String reason) {}
}
