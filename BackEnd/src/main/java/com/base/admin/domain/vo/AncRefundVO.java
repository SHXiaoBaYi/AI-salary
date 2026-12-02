package com.base.admin.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "售后退款，字段与抖店售后单导出一致")
public class AncRefundVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "售后单号")
    private String afterSaleNo;

    @Schema(description = "订单号")
    private String orderNo;

    @Schema(description = "商品单号")
    private String subOrderNo;

    @Schema(description = "商品名称")
    private String productName;

    @Schema(description = "商品ID")
    private String productId;

    @Schema(description = "应付金额（元）")
    private BigDecimal payableAmount;

    @Schema(description = "商品运费（元）")
    private BigDecimal freightAmount;

    @Schema(description = "商品发货状态")
    private String shipStatus;

    @Schema(description = "售后类型")
    private String afterSaleType;

    @Schema(description = "退商品金额（元）")
    private BigDecimal refundGoodsAmount;

    @Schema(description = "退运费金额（元）")
    private BigDecimal refundFreightAmount;

    @Schema(description = "售后状态")
    private String afterSaleStatus;

    @Schema(description = "是否进入周净销售额")
    private Boolean agreed;

    @Schema(description = "售后申请时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime applyTime;

    @Schema(description = "退款方式")
    private String refundMethod;

    @Schema(description = "售后原因")
    private String afterSaleReason;

    @Schema(description = "同意售后申请时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime agreeTime;

    @Schema(description = "商家退款时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime merchantRefundTime;

    @Schema(description = "用户到账时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime arrivalTime;

    @Schema(description = "售后完结时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishTime;

    @Schema(description = "商家编码")
    private String merchantCode;

    @Schema(description = "门店名称")
    private String shopName;

    @Schema(description = "用户到账时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime refundTime;

    @Schema(description = "售后备注")
    private String remark;
}
