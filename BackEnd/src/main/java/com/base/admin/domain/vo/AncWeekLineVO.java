package com.base.admin.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "已核算的一笔销售明细提成")
public class AncWeekLineVO {

    @Schema(description = "渠道编码")
    private String channelCode;

    @Schema(description = "渠道名称")
    private String channelLabel;

    @Schema(description = "主播")
    private Long anchorId;

    @Schema(description = "主播姓名")
    private String anchorName;

    @Schema(description = "子订单编号")
    private String subOrderNo;

    @Schema(description = "支付完成时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime payTime;

    @Schema(description = "选购商品")
    private String productName;

    @Schema(description = "规格")
    private String spec;

    @Schema(description = "标准品名")
    private String standardName;

    @Schema(description = "商品分类")
    private String categoryLabel;

    @Schema(description = "数量")
    private BigDecimal qty;

    @Schema(description = "净销售额")
    private BigDecimal netAmount;

    @Schema(description = "单品提成")
    private BigDecimal productCommission;
}
