package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 工单证据附件（t_ticket_evidence）：取件验货异常的照片凭证
 */
@Data
@TableName("t_ticket_evidence")
public class TicketEvidence {

    /** 证据主键 */
    @TableId(value = "evidence_id", type = IdType.AUTO)
    private Long evidenceId;

    /** 所属工单 */
    private Long ticketId;

    /** 证据图片地址 */
    private String url;

    /** 上传人 */
    private Long uploaderId;

    /** 上传时间 */
    private LocalDateTime createdAt;
}
