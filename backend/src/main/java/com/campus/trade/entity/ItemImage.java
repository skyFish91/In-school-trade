package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 物品图片（t_item_image）
 */
@Data
@TableName("t_item_image")
public class ItemImage {

    /** 图片主键 */
    @TableId(value = "image_id", type = IdType.AUTO)
    private Long imageId;

    /** 所属物品 */
    private Long itemId;

    /** OSS 图片地址 */
    private String url;

    /** 展示顺序 */
    private Integer sortNo;

    /** 是否封面：0 否 1 是 */
    private Integer coverFlag;

    /** 创建时间 */
    private LocalDateTime createdAt;

}