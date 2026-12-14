package com.campus.trade.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class OrderDto {

    public record CreateReq(
            @NotNull(message = "物品不能为空") Long itemId,
            @Size(max = 200, message = "留言最长 200 字") String remark,
            /** 约定自提点（可选，投放时仍以实际点位为准） */
            Long pointId,
            /** 约定自提时段（S07，可选） */
            Long slotId,
            /** 议价成交来源（B06，可选） */
            Long bargainId
    ) {}

    /** 卖家投放登记 */
    public record DeliverReq(
            @NotNull(message = "投放点位不能为空") Long pointId,
            @NotBlank(message = "现场照片不能为空") String photoUrl
    ) {}

    /** 买家核销取件码 */
    public record PickupReq(
            @NotBlank(message = "取件码不能为空") String code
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
