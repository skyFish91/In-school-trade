package com.campus.trade.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public class ItemDto {

    public record SaveReq(
            @NotBlank(message = "标题不能为空")
            @Size(max = 64, message = "标题最长 64 字")
            String title,

            @Size(max = 1000, message = "描述最长 1000 字")
            String description,

            @NotNull(message = "价格不能为空")
            @DecimalMin(value = "0.01", message = "价格必须大于 0")
            BigDecimal price,

            @NotNull(message = "成色不能为空")
            Integer conditionLevel,

            @NotNull(message = "分类不能为空")
            Long categoryId,

            /** 图片地址列表，第一张为封面；可为空 */
            List<String> images,

            /** 标签名列表，可为空 */
            List<String> tags,

            /** 是否支持租借 */
            Boolean rentEnabled,

            /** 日租金（元/天），开启租借时必填且大于 0 */
            @DecimalMin(value = "0.01", message = "日租金必须大于 0")
            BigDecimal rentPrice,

            /** 租借押金（元），可不填视为 0 */
            @DecimalMin(value = "0", message = "押金不能为负数")
            BigDecimal depositAmount
    ) {}

    /** 卖家改物品状态：4 下架 / 2 重新上架 */
    public record StatusReq(@NotNull Integer status) {}

    /** 管理员审核：2 通过 / 6 驳回 */
    public record AuditReq(
            @NotNull(message = "审核结论不能为空") Integer status,
            @Size(max = 100, message = "驳回原因最长 100 字") String reason
    ) {}
}
